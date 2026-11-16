package com.cyberav3s.core.data.operation

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.cyberav3s.core.model.ConflictDecision
import com.cyberav3s.core.model.ConflictInfo
import com.cyberav3s.core.model.OperationProblem
import com.cyberav3s.core.model.ProblemChoice
import com.cyberav3s.core.model.FileOperation
import com.cyberav3s.core.model.OperationKind
import com.cyberav3s.core.model.OperationPhase
import com.cyberav3s.core.model.OperationState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Singleton
class FileOperationManager @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val engine: FileOperationEngine,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var pendingConflict: CompletableDeferred<ConflictDecision>? = null
    private var pendingProblem: CompletableDeferred<ProblemChoice>? = null
    private var applyToAll: ConflictDecision? = null
    private val _state = MutableStateFlow<OperationState?>(null)
    val state: StateFlow<OperationState?> = _state.asStateFlow()

    /**
     * Every finished operation (Done, Cancelled or Failed), delivered once. [state] can't be relied on for this:
     * the operation host acknowledges a finished state right away, so a slower collector may only ever see null.
     */
    private val _finished = kotlinx.coroutines.flow.MutableSharedFlow<OperationState>(extraBufferCapacity = 8)
    val finished: kotlinx.coroutines.flow.SharedFlow<OperationState> = _finished

    fun start(op: FileOperation): Boolean {
        if (job?.isActive == true) return false
        applyToAll = null
        val kind = when (op) { is FileOperation.Copy -> OperationKind.Copy; is FileOperation.Move -> OperationKind.Move; is FileOperation.Compress -> OperationKind.Compress; is FileOperation.Extract -> OperationKind.Extract }
        val detail = (op as? FileOperation.Compress)?.let { "${it.format.label} · ${it.level.name}" }
        _state.value = OperationState(kind, op.sources.size, 1, "", 0, 0, 0, OperationPhase.Running, detail = detail, sources = op.sources)
        runCatching { ContextCompat.startForegroundService(context, Intent(context, FileOperationService::class.java)) }
        val startedAt = SystemClock.elapsedRealtime()
        val movedFiles = if (op is FileOperation.Move) LocalChanges.filesUnder(op.sources) else emptyList()
        job = scope.launch {
            try {
                val result = engine.execute(op, onProgress = { p ->
                    val seconds = ((SystemClock.elapsedRealtime() - startedAt) / 1000.0).coerceAtLeast(0.25)
                    _state.update { cur ->
                        cur?.copy(
                            totalItems = p.itemCount, currentItem = (p.itemIndex + 1).coerceAtMost(p.itemCount), currentName = p.itemName,
                            bytesDone = p.bytesDone, bytesTotal = p.bytesTotal, bytesPerSecond = (p.bytesDone / seconds).toLong(),
                        )
                    }
                }, onConflict = ::askConflict, onProblem = ::askProblem)
                _state.update { it?.copy(phase = OperationPhase.Done, bytesDone = it.bytesTotal, resultPath = result.resultPath, resultCount = result.count, skippedUnsafe = result.unsafe, skippedDamaged = result.damaged) }
                _state.value?.let { _finished.tryEmit(it) }
                LocalChanges.scan(context, movedFiles + LocalChanges.filesUnder(result.targets + listOfNotNull(result.resultPath.takeIf { op is FileOperation.Extract })))
                if (op is FileOperation.Move) com.cyberav3s.core.common.FileRemovals.notify(op.sources.filterNot { java.io.File(it).exists() })
            } catch (e: CancellationException) {
                _state.update { it?.copy(phase = OperationPhase.Cancelled) }
                _state.value?.let { _finished.tryEmit(it) }
                throw e
            } catch (e: Exception) {
                _state.update { it?.copy(phase = OperationPhase.Failed, message = e.message) }
                _state.value?.let { _finished.tryEmit(it) }
            } finally {
                LocalChanges.parentsOf(op.sources)
                LocalChanges.folders(destinationOf(op))
            }
        }
        return true
    }

    private fun askConflict(info: ConflictInfo): ConflictDecision {
        applyToAll?.let { return it }
        val d = CompletableDeferred<ConflictDecision>()
        pendingConflict = d
        _state.update { it?.copy(conflict = info) }
        return runBlocking { d.await() }.also { _state.update { s -> s?.copy(conflict = null) } }
    }

    private suspend fun askProblem(problem: OperationProblem): ProblemChoice {
        val d = CompletableDeferred<ProblemChoice>()
        pendingProblem = d
        _state.update { it?.copy(problem = problem, inBackground = false) }
        return d.await().also { _state.update { s -> s?.copy(problem = null) } }
    }

    fun resolveProblem(choice: ProblemChoice) { pendingProblem?.complete(choice) }

    fun resolveConflict(decision: ConflictDecision, applyToAll: Boolean) {
        if (applyToAll) this.applyToAll = decision
        pendingConflict?.complete(decision)
    }

    fun cancel() {
        pendingConflict?.complete(ConflictDecision.Skip)
        pendingProblem?.complete(ProblemChoice.Cancel)
        job?.cancel()
    }

    fun sendToBackground() { _state.update { it?.copy(inBackground = true) } }

    fun acknowledge() { _state.update { if (it?.phase == OperationPhase.Running) it else null } }

    private fun destinationOf(op: FileOperation): String = when (op) {
        is FileOperation.Copy -> op.destination
        is FileOperation.Move -> op.destination
        is FileOperation.Compress -> op.destination
        is FileOperation.Extract -> op.destination
    }
}
