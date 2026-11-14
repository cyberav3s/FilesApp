package com.cyberav3s.core.model

sealed interface FileOperation {
    val sources: List<String>

    data class Copy(override val sources: List<String>, val destination: String) : FileOperation
    data class Move(override val sources: List<String>, val destination: String) : FileOperation

    data class Compress(
        override val sources: List<String>,
        val destination: String,
        val archiveName: String,
        val format: ArchiveFormat = ArchiveFormat.Zip,
        val level: CompressionLevel = CompressionLevel.Normal,
        val password: String? = null,
        val splitSizeMb: Int? = null,
        val options: ArchiveOptions = ArchiveOptions(),
    ) : FileOperation

    data class Extract(
        val archive: String,
        val entries: Set<String>?,
        val destination: String,
        val password: String? = null,
        val tolerant: Boolean = false,
    ) : FileOperation {
        override val sources: List<String> get() = listOf(archive)
    }
}

enum class OperationKind { Copy, Move, Compress, Extract }

data class ConflictInfo(
    val name: String,
    val incomingSize: Long? = null,
    val incomingModified: Long? = null,
    val existingSize: Long? = null,
    val existingModified: Long? = null,
    val remaining: Int = 0,
)

sealed interface OperationProblem {
    data class ReadOnly(val folder: String) : OperationProblem
    data class NoSpace(val needed: Long, val free: Long, val volume: StorageVolumeKind) : OperationProblem
    data object SameFolder : OperationProblem
    data class ArchiveExists(val name: String, val keepBothName: String) : OperationProblem
}

enum class StorageVolumeKind { Phone, SdCard, Usb }

enum class ProblemChoice { Proceed, Replace, Cancel }
enum class OperationPhase { Running, Done, Cancelled, Failed }

data class OperationState(
    val kind: OperationKind,
    val totalItems: Int,
    val currentItem: Int,
    val currentName: String,
    val bytesDone: Long,
    val bytesTotal: Long,
    val bytesPerSecond: Long,
    val phase: OperationPhase,
    val message: String? = null,
    val inBackground: Boolean = false,
    val conflict: ConflictInfo? = null,
    val problem: OperationProblem? = null,
    val detail: String? = null,
    val sources: List<String> = emptyList(),
    val skippedUnsafe: List<String> = emptyList(),
    val skippedDamaged: Int = 0,
    val resultPath: String? = null,
    val resultCount: Int = 0,
) {
    val fraction: Float get() = if (bytesTotal <= 0) 0f else (bytesDone.toDouble() / bytesTotal).toFloat().coerceIn(0f, 1f)
}
