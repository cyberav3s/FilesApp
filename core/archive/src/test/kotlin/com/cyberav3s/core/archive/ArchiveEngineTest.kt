package com.cyberav3s.core.archive

import com.cyberav3s.core.model.ArchiveFormat
import com.cyberav3s.core.model.CompressionLevel
import com.cyberav3s.core.model.ConflictDecision
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveEngineTest {
    private val engine = ArchiveEngine()
    private fun tmp() = Files.createTempDirectory("arc").toFile()
    private fun sample(): File {
        val root = tmp(); val src = File(root, "pack").apply { mkdirs() }
        File(src, "a.txt").writeText("alpha"); File(src, "sub").mkdirs(); File(src, "sub/b.txt").writeText("bravo".repeat(100))
        return src
    }
    private fun roundTrip(format: ArchiveFormat, name: String) {
        val src = sample(); val out = File(src.parentFile, name)
        engine.create(format, listOf(src), out, CompressionLevel.Normal, null, {}, {})
        val listing = engine.list(out)
        assertEquals(format, listing.format)
        assertTrue(listing.entries.any { it.path == "pack/sub/b.txt" && it.size == 500L })
        val dest = File(tmp(), "out")
        val n = engine.extract(out, null, null, dest, { ConflictDecision.Replace }, {}, {})
        assertEquals(2, n)
        assertEquals("alpha", File(dest, "pack/a.txt").readText())
    }

    @Test fun zipRoundTrip() = roundTrip(ArchiveFormat.Zip, "x.zip")
    @Test fun sevenZRoundTrip() = roundTrip(ArchiveFormat.SevenZ, "x.7z")
    @Test fun tarGzRoundTrip() = roundTrip(ArchiveFormat.TarGz, "x.tar.gz")
    @Test fun tarBz2RoundTrip() = roundTrip(ArchiveFormat.TarBz2, "x.tar.bz2")
    @Test fun tarXzRoundTrip() = roundTrip(ArchiveFormat.TarXz, "x.tar.xz")

    @Test fun encryptedZipNeedsTheRightPassword() {
        val src = sample(); val out = File(src.parentFile, "secret.zip")
        engine.create(ArchiveFormat.Zip, listOf(src), out, CompressionLevel.Fast, "s3cret!", {}, {})
        assertTrue(runCatching { engine.list(out) }.exceptionOrNull() is PasswordRequiredException)
        assertTrue(runCatching { engine.list(out, "nope") }.exceptionOrNull() is WrongPasswordException)
        assertTrue(engine.list(out, "s3cret!").encrypted)
        val dest = File(tmp(), "o")
        engine.extract(out, "s3cret!", null, dest, { ConflictDecision.Replace }, {}, {})
        assertEquals("alpha", File(dest, "pack/a.txt").readText())
    }

    @Test fun conflictDecisionsAreHonoured() {
        val src = sample(); val out = File(src.parentFile, "c.zip")
        engine.create(ArchiveFormat.Zip, listOf(src), out, CompressionLevel.Normal, null, {}, {})
        val dest = File(tmp(), "d")
        engine.extract(out, null, setOf("pack/a.txt"), dest, { ConflictDecision.Replace }, {}, {})
        File(dest, "pack/a.txt").writeText("changed")
        engine.extract(out, null, setOf("pack/a.txt"), dest, { ConflictDecision.Skip }, {}, {})
        assertEquals("changed", File(dest, "pack/a.txt").readText())
        engine.extract(out, null, setOf("pack/a.txt"), dest, { ConflictDecision.KeepBoth }, {}, {})
        assertEquals("alpha", File(dest, "pack/a (1).txt").readText())
    }

    @Test fun zipSlipEntriesAreIgnored() {
        val z = File(tmp(), "evil.zip")
        ZipOutputStream(z.outputStream()).use { o -> o.putNextEntry(ZipEntry("../evil.txt")); o.write(1); o.closeEntry(); o.putNextEntry(ZipEntry("ok.txt")); o.write(2); o.closeEntry() }
        val dest = File(tmp(), "safe")
        val n = engine.extract(z, null, null, dest, { ConflictDecision.Replace }, {}, {})
        assertEquals(1, n)
        assertFalse(File(dest.parentFile, "evil.txt").exists())
    }

    @Test fun cancellationStopsExtraction() {
        val src = sample(); val out = File(src.parentFile, "k.zip")
        engine.create(ArchiveFormat.Zip, listOf(src), out, CompressionLevel.Normal, null, {}, {})
        val r = runCatching { engine.extract(out, null, null, File(tmp(), "z"), { ConflictDecision.Replace }, {}, { throw IllegalStateException("stop") }) }
        assertTrue(r.exceptionOrNull() is IllegalStateException)
    }

    @Test fun virtualFoldersAndSplit() {
        val src = sample(); val out = File(src.parentFile, "v.zip")
        engine.create(ArchiveFormat.Zip, listOf(src), out, CompressionLevel.Normal, null, {}, {})
        val l = engine.list(out)
        assertEquals(listOf("pack"), l.children("").map { it.name })
        assertEquals(listOf("sub", "a.txt"), l.children("pack").map { it.name })
        val size = out.length()
        val parts = engine.split(out, size / 2 + 1)
        assertEquals(2, parts.size); assertEquals(size, parts.sumOf { it.length() }); assertFalse(out.exists())
    }

    private fun fakeRar5(): File = File(tmp(), "new.rar").apply {
        writeBytes(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00) + ByteArray(32))
    }

    @Test fun rar5IsDetectedBySignature() {
        assertTrue(isRar5(fakeRar5()))
        val rar4 = File(tmp(), "old.rar").apply { writeBytes(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00) + ByteArray(32)) }
        assertFalse(isRar5(rar4))
    }

    @Test(expected = UnsupportedArchiveException::class)
    fun rar5WithoutBackendIsUnsupportedNotCorrupt() { engine.list(fakeRar5()) }

    @Test fun rar5GoesToTheNativeBackend() {
        val entry = ArchiveEntry("docs/a.txt", false, 5, 5, 0)
        val backend = object : NativeArchiveBackend {
            override fun list(file: File, password: String?) = ArchiveListing(ArchiveFormat.Rar, listOf(entry), false)
            override fun extract(file: File, password: String?, wanted: (String) -> Boolean, sink: (ArchiveEntry, java.io.InputStream) -> Unit) {
                if (wanted(entry.path)) sink(entry, "hello".byteInputStream())
            }
        }
        val e = ArchiveEngine(backend)
        val file = fakeRar5()
        assertEquals(listOf(entry), e.list(file).entries)
        val dest = File(tmp(), "out")
        assertEquals(1, e.extract(file, null, null, dest, { ConflictDecision.Replace }, {}, {}))
        assertEquals("hello", File(dest, "docs/a.txt").readText())
    }

    @Test fun zipStoreAndZipCryptoAreReported() {
        val src = sample(); val out = File(src.parentFile, "legacy.zip")
        engine.create(ArchiveFormat.Zip, listOf(src), out, CompressionLevel.Normal, "pw", {}, {},
            com.cyberav3s.core.model.ArchiveOptions(zipMethod = com.cyberav3s.core.model.ZipMethod.Store, zipEncryption = com.cyberav3s.core.model.ZipEncryption.ZipCrypto))
        val badges = engine.list(out, "pw").details.badges
        assertTrue(badges.toString(), "Store" in badges && "ZipCrypto" in badges)
    }

    @Test fun singleFileGzRecordsNameAndSizeAndCanDropTheOriginal() {
        val dir = tmp(); val log = File(dir, "server.log").apply { writeText("line\n".repeat(10_000)) }
        val out = File(dir, "server.log.gz")
        engine.create(ArchiveFormat.Gz, listOf(log), out, CompressionLevel.Normal, null, {}, {}, com.cyberav3s.core.model.ArchiveOptions(keepOriginal = false, numericLevel = 9))
        assertFalse(log.exists())
        val single = engine.list(out).details.single!!
        assertEquals("server.log", single.innerName)
        assertEquals(50_000L, single.uncompressedBytes)
        assertEquals(50_000L, engine.verifySingle(out))
        assertEquals(200, engine.previewSingle(out).size)
    }

    @Test fun singleFileFormatsRejectFolders() {
        val src = sample()
        assertTrue(runCatching { engine.create(ArchiveFormat.Xz, listOf(src), File(src.parentFile, "x.xz"), CompressionLevel.Fast, null, {}, {}) }.exceptionOrNull() is ArchiveException)
    }

    @Test fun xzAndBz2SingleFileDetails() {
        val dir = tmp(); val sql = File(dir, "dump.sql").apply { writeText("insert;".repeat(5_000)) }
        val xz = File(dir, "dump.sql.xz"); val bz = File(dir, "dump.sql.bz2")
        engine.create(ArchiveFormat.Xz, listOf(sql), xz, CompressionLevel.Fast, null, {}, {}, com.cyberav3s.core.model.ArchiveOptions(numericLevel = 1))
        engine.create(ArchiveFormat.Bz2, listOf(sql), bz, CompressionLevel.Fast, null, {}, {}, com.cyberav3s.core.model.ArchiveOptions(numericLevel = 9))
        assertEquals(35_000L, engine.list(xz).details.single!!.uncompressedBytes)
        assertEquals(900, engine.list(bz).details.single!!.blockSizeKb)
        val (enc6, dec6) = engine.xzMemory(6, false)
        assertTrue(enc6 > dec6 && engine.xzMemory(9, false).first > enc6)
    }

    @Test fun tarKeepsModeAndOwnerAndReportsLayers() {
        val src = sample()
        File(src, "run.sh").apply { writeText("#!/bin/sh"); setExecutable(true, true) }
        val out = File(src.parentFile, "site.tar.gz")
        engine.create(ArchiveFormat.TarGz, listOf(src), out, CompressionLevel.Normal, null, {}, {})
        val listing = engine.list(out)
        assertTrue(listing.details.badges.containsAll(listOf("GZ", "TAR", "POSIX")))
        val sh = listing.entries.first { it.path == "pack/run.sh" }
        assertTrue("mode ${sh.unixMode}", (sh.unixMode ?: 0) and 0b001_000_000 != 0)
    }

    @Test fun tarStoresSymlinksAsLinksUnlessFollowing() {
        val src = sample()
        val link = File(src, "link.txt").toPath()
        runCatching { Files.createSymbolicLink(link, File(src, "a.txt").toPath()) }.onFailure { return }
        val out = File(src.parentFile, "links.tar")
        engine.create(ArchiveFormat.Tar, listOf(src), out, CompressionLevel.Normal, null, {}, {}, com.cyberav3s.core.model.ArchiveOptions(followSymlinks = false))
        org.apache.commons.compress.archivers.tar.TarArchiveInputStream(out.inputStream()).use { t ->
            var found = false
            while (true) { val e = t.nextEntry ?: break; if (e.name.endsWith("link.txt")) { assertTrue(e.isSymbolicLink); found = true } }
            assertTrue(found)
        }
    }

    @Test fun unsafeTarPathsAreReportedAndNotWritten() {
        val dir = tmp(); val out = File(dir, "evil.tar")
        org.apache.commons.compress.archivers.tar.TarArchiveOutputStream(out.outputStream()).use { t ->
            listOf("../escape.txt", "ok/fine.txt").forEach { n ->
                val bytes = "x".toByteArray()
                t.putArchiveEntry(org.apache.commons.compress.archivers.tar.TarArchiveEntry(n).apply { size = bytes.size.toLong() })
                t.write(bytes); t.closeArchiveEntry()
            }
        }
        val dest = File(dir, "dest"); val unsafe = ArrayList<String>()
        val n = engine.extract(out, null, null, dest, { ConflictDecision.Replace }, {}, {}, onUnsafe = { unsafe += it })
        assertEquals(1, n)
        assertEquals(listOf("../escape.txt"), unsafe)
        assertFalse(File(dir, "escape.txt").exists())
    }

    @Test fun splitZipPartWithoutTheMainFileListsWhatIsMissing() {
        val dir = tmp(); File(dir, "backup.z01").writeBytes(ByteArray(10)); File(dir, "backup.z02").writeBytes(ByteArray(10))
        val e = runCatching { engine.list(File(dir, "backup.z01")) }.exceptionOrNull()
        assertTrue(e is MissingPartsException)
        val parts = (e as MissingPartsException).parts
        assertEquals(listOf("backup.z01" to true, "backup.z02" to true, "backup.zip" to false), parts.map { it.name to it.present })
    }

    @Test fun formatNamesForPartsAndVolumes() {
        assertEquals(ArchiveFormat.Zip, ArchiveFormat.forName("backup.z03"))
        assertEquals(ArchiveFormat.Rar, ArchiveFormat.forName("movie.part2.rar"))
        assertEquals(ArchiveFormat.Rar, ArchiveFormat.forName("old.r00"))
        assertTrue(ArchiveFormat.Gz.singleFile && ArchiveFormat.Gz.canCreate && !ArchiveFormat.TarGz.singleFile)
    }
}
