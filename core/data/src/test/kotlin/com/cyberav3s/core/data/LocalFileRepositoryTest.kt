package com.cyberav3s.core.data

import com.cyberav3s.core.data.repository.LocalFileRepository
import com.cyberav3s.core.model.SortField
import com.cyberav3s.core.model.SortOrder
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalFileRepositoryTest {
    private val repo = LocalFileRepository(Dispatchers.Unconfined)

    @Test fun listsFoldersFirstAndHidesDotFiles() = runTest {
        val dir = Files.createTempDirectory("files-test")
        Files.createDirectory(dir.resolve("zeta"))
        Files.writeString(dir.resolve("alpha.txt"), "hi")
        Files.writeString(dir.resolve(".hidden"), "x")

        val names = repo.listDirectory(dir.toString(), SortOrder(SortField.Name)).map { it.name }
        assertEquals(listOf("zeta", "alpha.txt"), names)

        val withHidden = repo.listDirectory(dir.toString(), SortOrder(), showHidden = true).map { it.name }
        assertEquals(listOf("zeta", ".hidden", "alpha.txt"), withHidden)
    }

    @Test fun foldersCarryChildCount() = runTest {
        val dir = Files.createTempDirectory("files-test")
        val sub = Files.createDirectory(dir.resolve("sub"))
        Files.writeString(sub.resolve("a"), "x"); Files.writeString(sub.resolve("b"), "y"); Files.writeString(sub.resolve(".h"), "z")
        val item = repo.listDirectory(dir.toString(), SortOrder()).single()
        assertEquals(2, item.childCount)
    }

    @Test fun descendingSizeKeepsFoldersOnTop() = runTest {
        val dir = Files.createTempDirectory("files-test")
        Files.createDirectory(dir.resolve("d"))
        Files.write(dir.resolve("small"), ByteArray(1))
        Files.write(dir.resolve("big"), ByteArray(100))

        val names = repo.listDirectory(dir.toString(), SortOrder(SortField.Size, ascending = false)).map { it.name }
        assertEquals(listOf("d", "big", "small"), names)
    }
}
