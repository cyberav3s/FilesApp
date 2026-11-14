package com.cyberav3s.core.data.archive

import com.cyberav3s.core.archive.ArchiveEntry
import com.cyberav3s.core.archive.ArchiveDetails
import com.cyberav3s.core.archive.ArchiveListing
import com.cyberav3s.core.archive.NativeArchiveWriter
import com.cyberav3s.core.archive.NativeItem
import com.cyberav3s.core.archive.CorruptArchiveException
import com.cyberav3s.core.archive.NativeArchiveBackend
import com.cyberav3s.core.archive.PasswordRequiredException
import com.cyberav3s.core.archive.UnsupportedArchiveException
import com.cyberav3s.core.archive.WrongPasswordException
import com.cyberav3s.core.model.ArchiveFormat
import java.io.File
import java.io.InputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.io.RandomAccessFile
import java.util.Date
import kotlin.concurrent.thread
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveOpenCallback
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.SevenZipException
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import net.sf.sevenzipjbinding.impl.RandomAccessFileOutStream
import net.sf.sevenzipjbinding.IOutCreateCallback
import net.sf.sevenzipjbinding.IOutItem7z
import net.sf.sevenzipjbinding.ISequentialInStream
import net.sf.sevenzipjbinding.impl.OutItemFactory
import net.sf.sevenzipjbinding.ArchiveFormat as SzFormat

class SevenZipRar5Backend : NativeArchiveBackend, NativeArchiveWriter {

    override fun list(file: File, password: String?): ArchiveListing = open(file, password, SzFormat.RAR5) { a ->
        val entries = (0 until a.numberOfItems).map { i -> entry(a, i) }
        val encryptedIdx = (0 until a.numberOfItems).firstOrNull { i -> a.getProperty(i, PropID.ENCRYPTED) as? Boolean == true && !isFolder(a, i) }
        if (encryptedIdx != null) {
            if (password == null) throw PasswordRequiredException()
            probePassword(a, encryptedIdx, password)
        }
        val solid = runCatching { a.getArchiveProperty(PropID.SOLID) as? Boolean }.getOrNull() == true
        ArchiveListing(
            ArchiveFormat.Rar, entries, encryptedIdx != null,
            ArchiveDetails(badges = listOfNotNull("RAR5", if (solid) "Solid" else null), extractOnly = true),
        )
    }

    override fun listNative(file: File, password: String?, format: ArchiveFormat): ArchiveListing = open(file, password, null) { a ->
        val entries = (0 until a.numberOfItems).map { i -> entry(a, i) }.filter { it.path.isNotEmpty() }
        val encryptedIdx = (0 until a.numberOfItems).firstOrNull { i -> a.getProperty(i, PropID.ENCRYPTED) as? Boolean == true && !isFolder(a, i) }
        if (encryptedIdx != null) {
            if (password == null) throw PasswordRequiredException()
            probePassword(a, encryptedIdx, password)
        }
        val detected = runCatching { a.archiveFormat?.methodName }.getOrNull()
        ArchiveListing(format, entries, encryptedIdx != null, ArchiveDetails(badges = listOfNotNull(detected?.uppercase()?.takeIf { it != format.label }, format.label).distinct(), extractOnly = true))
    }

    override fun extractNative(file: File, password: String?, format: ArchiveFormat, wanted: (String) -> Boolean, sink: (ArchiveEntry, InputStream) -> Unit) =
        extractWith(file, password, null, wanted, sink)

    override fun extract(file: File, password: String?, wanted: (String) -> Boolean, sink: (ArchiveEntry, InputStream) -> Unit) =
        extractWith(file, password, SzFormat.RAR5, wanted, sink)

    private fun extractWith(file: File, password: String?, format: SzFormat?, wanted: (String) -> Boolean, sink: (ArchiveEntry, InputStream) -> Unit) {
        open(file, password, format) { a ->
            for (i in 0 until a.numberOfItems) {
                if (isFolder(a, i)) continue
                val e = entry(a, i)
                if (!wanted(e.path)) continue
                val input = PipedInputStream(PIPE_BYTES)
                val output = PipedOutputStream(input)
                var result: ExtractOperationResult? = null
                var failure: Throwable? = null
                val worker = thread(name = "7z-extract", isDaemon = true) {
                    try {
                        result = a.extractSlow(i, ISequentialOutStream { data -> output.write(data); data.size }, password.orEmpty())
                    } catch (t: Throwable) {
                        failure = t
                    } finally {
                        runCatching { output.close() }
                    }
                }
                try {
                    sink(e, input)
                } finally {
                    runCatching { input.close() }
                    worker.join()
                }
                when (result) {
                    ExtractOperationResult.OK, null -> Unit
                    ExtractOperationResult.WRONG_PASSWORD -> throw WrongPasswordException()
                    ExtractOperationResult.DATAERROR, ExtractOperationResult.CRCERROR ->
                        throw if (a.getProperty(i, PropID.ENCRYPTED) as? Boolean == true) WrongPasswordException() else CorruptArchiveException()
                    else -> throw CorruptArchiveException(failure)
                }
            }
        }
    }

    override fun create7z(
        sources: List<NativeItem>,
        output: File,
        level: Int,
        solid: Boolean,
        password: String?,
        encryptNames: Boolean,
        onBytes: (Long) -> Unit,
        checkCancelled: () -> Unit,
    ) {
        try {
            RandomAccessFile(output, "rw").use { raf ->
                raf.setLength(0)
                val out = SevenZip.openOutArchive7z()
                try {
                    out.setLevel(level.coerceIn(0, 9))
                    out.setSolid(solid)
                    out.setHeaderEncryption(encryptNames)
                    var last = 0L
                    out.createArchive(RandomAccessFileOutStream(raf), sources.size, object : IOutCreateCallback<IOutItem7z>, ICryptoGetTextPassword {
                        override fun setOperationResult(operationResultOk: Boolean) = Unit
                        override fun setTotal(total: Long) = Unit
                        override fun setCompleted(complete: Long) {
                            checkCancelled()
                            if (complete > last) { onBytes(complete - last); last = complete }
                        }
                        override fun getItemInformation(index: Int, factory: OutItemFactory<IOutItem7z>): IOutItem7z {
                            val src = sources[index]
                            return factory.createOutItem().apply {
                                propertyPath = src.name
                                propertyLastModificationTime = Date(src.file.lastModified())
                                if (src.file.isDirectory) propertyIsDir = true else dataSize = src.file.length()
                            }
                        }
                        override fun getStream(index: Int): ISequentialInStream? {
                            val f = sources[index].file
                            return if (f.isDirectory) null else RandomAccessFileInStream(RandomAccessFile(f, "r"))
                        }
                        override fun cryptoGetTextPassword(): String = password.orEmpty()
                    })
                } finally { runCatching { out.close() } }
            }
        } catch (e: UnsatisfiedLinkError) {
            output.delete(); throw UnsupportedArchiveException()
        } catch (e: SevenZipException) {
            output.delete()
            (generateSequence(e as Throwable) { it.cause }.firstOrNull { it is java.util.concurrent.CancellationException })?.let { throw it }
            throw com.cyberav3s.core.archive.ArchiveException("7-Zip couldn't create the archive", e)
        }
    }

    private fun <T> open(file: File, password: String?, format: SzFormat?, block: (IInArchive) -> T): T {
        val callback = OpenCallback(password)
        RandomAccessFile(file, "r").use { raf ->
            val archive = try {
                SevenZip.openInArchive(format, RandomAccessFileInStream(raf), callback)
            } catch (e: UnsatisfiedLinkError) {
                throw UnsupportedArchiveException()
            } catch (e: SevenZipException) {
                throw when {
                    callback.asked && password == null -> PasswordRequiredException()
                    callback.asked -> WrongPasswordException()
                    else -> CorruptArchiveException(e)
                }
            }
            try { return block(archive) } finally { runCatching { archive.close() } }
        }
    }

    private class OpenCallback(private val password: String?) : IArchiveOpenCallback, ICryptoGetTextPassword {
        var asked = false
        override fun setTotal(files: Long?, bytes: Long?) = Unit
        override fun setCompleted(files: Long?, bytes: Long?) = Unit
        override fun cryptoGetTextPassword(): String {
            asked = true
            return password ?: throw SevenZipException("Password required")
        }
    }

    private fun probePassword(a: IInArchive, index: Int, password: String) {
        val stop = SevenZipException("probe ok")
        val result = try {
            a.extractSlow(index, ISequentialOutStream { throw stop }, password)
        } catch (e: SevenZipException) {
            if (e === stop || e.cause === stop || e.message == stop.message) return else throw WrongPasswordException()
        }
        if (result != ExtractOperationResult.OK) throw WrongPasswordException()
    }

    private fun isFolder(a: IInArchive, i: Int) = a.getProperty(i, PropID.IS_FOLDER) as? Boolean == true

    private fun entry(a: IInArchive, i: Int) = ArchiveEntry(
        path = (a.getStringProperty(i, PropID.PATH) ?: "item$i").replace('\\', '/').trim('/'),
        isDirectory = isFolder(a, i),
        size = (a.getProperty(i, PropID.SIZE) as? Long) ?: 0L,
        compressedSize = (a.getProperty(i, PropID.PACKED_SIZE) as? Long) ?: 0L,
        modifiedMillis = (a.getProperty(i, PropID.LAST_MODIFICATION_TIME) as? Date)?.time ?: 0L,
    )

    private companion object { const val PIPE_BYTES = 256 * 1024 }
}
