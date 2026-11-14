package com.cyberav3s.core.docs

import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object TextFile {
    fun looksBinary(b: ByteArray, len: Int = b.size): Boolean {
        if (len == 0) return false
        if (len >= 2 && ((b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) || (b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()))) return false
        var ctrl = 0
        for (k in 0 until len) {
            val v = b[k].toInt() and 0xFF
            if (v == 0) return true
            if (v < 9 || (v in 14..31 && v != 27)) ctrl++
        }
        return ctrl * 100 / len > 30
    }

    fun detectCharset(sample: ByteArray, len: Int = sample.size): Pair<Charset, String> {
        if (len >= 3 && sample[0] == 0xEF.toByte() && sample[1] == 0xBB.toByte() && sample[2] == 0xBF.toByte()) return Charsets.UTF_8 to "UTF-8"
        if (len >= 2 && sample[0] == 0xFF.toByte() && sample[1] == 0xFE.toByte()) return Charsets.UTF_16LE to "UTF-16"
        if (len >= 2 && sample[0] == 0xFE.toByte() && sample[1] == 0xFF.toByte()) return Charsets.UTF_16BE to "UTF-16"
        val dec = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        for (cut in 0..3) {
            if (len - cut <= 0) break
            try { dec.reset(); dec.decode(ByteBuffer.wrap(sample, 0, len - cut)); return Charsets.UTF_8 to "UTF-8" } catch (_: CharacterCodingException) {}
        }
        return Charset.forName("windows-1252") to "Windows-1252"
    }

    fun readSample(file: File, max: Int = 8192): ByteArray = FileInputStream(file).use { ins -> val buf = ByteArray(max); val n = ins.read(buf).coerceAtLeast(0); buf.copyOf(n) }

    class LineReader(file: File, charset: Charset) : AutoCloseable {
        private val reader = BufferedReader(InputStreamReader(FileInputStream(file), charset), 64 * 1024)
        var finished = false; private set
        private var first = true

        fun next(count: Int): List<String> {
            val out = ArrayList<String>(minOf(count, 8192))
            while (out.size < count) {
                var line = reader.readLine() ?: run { finished = true; null } ?: break
                if (first) { line = line.removePrefix("\uFEFF"); first = false }
                out += line
            }
            return out
        }
        override fun close() = reader.close()
    }
}
