package com.cyberav3s.core.data

import com.cyberav3s.core.data.operation.FileOperationEngine
import com.cyberav3s.core.model.FileOperation
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileOperationEngineTest {
    private val engine = FileOperationEngine(Dispatchers.Unconfined, com.cyberav3s.core.archive.ArchiveEngine())

    private fun tree(): Path {
        val root = Files.createTempDirectory("engine")
        val src = Files.createDirectories(root.resolve("src/inner"))
        Files.write(root.resolve("src/a.txt"), ByteArray(1000) { 1 })
        Files.write(src.resolve("b.bin"), ByteArray(2000) { 2 })
        Files.createDirectories(root.resolve("dest"))
        return root
    }

    @Test fun copyDuplicatesTreeAndKeepsSource() = runTest {
        val root = tree()
        var last: Long = 0
        engine.execute(FileOperation.Copy(listOf(root.resolve("src").toString()), root.resolve("dest").toString())) { last = it.bytesDone }
        assertTrue(Files.exists(root.resolve("dest/src/inner/b.bin")))
        assertTrue(Files.exists(root.resolve("src/a.txt")))
        assertEquals(3000L, last)
    }

    @Test fun copyNeverOverwritesAndRenamesIncomingItem() = runTest {
        val root = tree()
        val op = FileOperation.Copy(listOf(root.resolve("src/a.txt").toString()), root.resolve("dest").toString())
        engine.execute(op) {}
        engine.execute(op) {}
        assertTrue(Files.exists(root.resolve("dest/a.txt")))
        assertTrue(Files.exists(root.resolve("dest/a (1).txt")))
    }

    @Test fun moveRemovesSource() = runTest {
        val root = tree()
        engine.execute(FileOperation.Move(listOf(root.resolve("src").toString()), root.resolve("dest").toString())) {}
        assertFalse(Files.exists(root.resolve("src")))
        assertTrue(Files.exists(root.resolve("dest/src/a.txt")))
    }

    @Test fun cannotCopyFolderIntoItself() = runTest {
        val root = tree()
        val failure = runCatching {
            engine.execute(FileOperation.Copy(listOf(root.resolve("src").toString()), root.resolve("src/inner").toString())) {}
        }.exceptionOrNull()
        assertTrue(failure is java.io.IOException)
    }

    @Test fun compressWritesZipWithRelativeEntries() = runTest {
        val root = tree()
        engine.execute(FileOperation.Compress(listOf(root.resolve("src").toString()), root.resolve("dest").toString(), "bundle")) {}
        ZipFile(root.resolve("dest/bundle.zip").toFile()).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            assertTrue("src/a.txt" in names)
            assertTrue("src/inner/b.bin" in names)
        }
    }

    @Test fun pastingCopyIntoSameFolderAsksThenKeepsBoth() = runTest {
        val root = tree()
        val asked = ArrayList<com.cyberav3s.core.model.OperationProblem>()
        engine.execute(FileOperation.Copy(listOf(root.resolve("src/a.txt").toString()), root.resolve("src").toString()), onProgress = {}, onProblem = { asked += it; com.cyberav3s.core.model.ProblemChoice.Proceed })
        assertEquals(listOf<com.cyberav3s.core.model.OperationProblem>(com.cyberav3s.core.model.OperationProblem.SameFolder), asked)
        assertTrue(Files.exists(root.resolve("src/a (1).txt")))
    }

    @Test fun conflictReplaceOverwritesAndSkipLeavesExisting() = runTest {
        val root = tree()
        Files.write(root.resolve("dest/a.txt"), ByteArray(10))
        var seen: com.cyberav3s.core.model.ConflictInfo? = null
        val op = FileOperation.Copy(listOf(root.resolve("src/a.txt").toString()), root.resolve("dest").toString())
        engine.execute(op, onProgress = {}, onConflict = { seen = it; com.cyberav3s.core.model.ConflictDecision.Skip })
        assertEquals(10L, Files.size(root.resolve("dest/a.txt")))
        assertEquals(1000L, seen?.incomingSize); assertEquals(10L, seen?.existingSize); assertEquals(0, seen?.remaining)
        engine.execute(op, onProgress = {}, onConflict = { com.cyberav3s.core.model.ConflictDecision.Replace })
        assertEquals(1000L, Files.size(root.resolve("dest/a.txt")))
        assertFalse(Files.exists(root.resolve("dest/a (1).txt")))
    }

    @Test fun remainingConflictsCountDown() = runTest {
        val root = tree()
        Files.write(root.resolve("dest/a.txt"), ByteArray(1)); Files.createDirectories(root.resolve("dest/inner"))
        val remaining = ArrayList<Int>()
        engine.execute(
            FileOperation.Copy(listOf(root.resolve("src/a.txt").toString(), root.resolve("src/inner").toString()), root.resolve("dest").toString()), onProgress = {},
            onConflict = { remaining += it.remaining; com.cyberav3s.core.model.ConflictDecision.KeepBoth },
        )
        assertEquals(listOf(1, 0), remaining)
    }

    @Test fun cancellingAProblemStopsBeforeWriting() = runTest {
        val root = tree()
        val failure = runCatching {
            engine.execute(FileOperation.Copy(listOf(root.resolve("src/a.txt").toString()), root.resolve("src").toString()), onProgress = {}, onProblem = { com.cyberav3s.core.model.ProblemChoice.Cancel })
        }.exceptionOrNull()
        assertTrue(failure is kotlinx.coroutines.CancellationException)
        assertFalse(Files.exists(root.resolve("src/a (1).txt")))
    }

    @Test fun archiveNameTakenCanBeReplaced() = runTest {
        val root = tree()
        val op = FileOperation.Compress(listOf(root.resolve("src").toString()), root.resolve("dest").toString(), "bundle")
        engine.execute(op) {}
        var problem: com.cyberav3s.core.model.OperationProblem? = null
        engine.execute(op, onProgress = {}, onProblem = { problem = it; com.cyberav3s.core.model.ProblemChoice.Replace })
        assertEquals(com.cyberav3s.core.model.OperationProblem.ArchiveExists("bundle.zip", "bundle (1).zip"), problem)
        assertFalse(Files.exists(root.resolve("dest/bundle (1).zip")))
        assertTrue(Files.exists(root.resolve("dest/bundle.zip")))
    }
}
