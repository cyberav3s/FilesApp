package com.cyberav3s.core.media

import java.io.File

object LrcParser {
    private val stamp = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(text: String): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        text.lineSequence().forEach { raw ->
            val stamps = stamp.findAll(raw).toList()
            if (stamps.isEmpty()) return@forEach
            val lyric = raw.substring(stamps.last().range.last + 1).trim()
            stamps.forEach { m ->
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3].let { if (it.isEmpty()) 0L else (it.padEnd(3, '0').take(3)).toLong() }
                out += LyricLine(min * 60_000 + sec * 1_000 + frac, lyric)
            }
        }
        return out.sortedBy { it.timeMs }
    }

    fun loadFor(audioPath: String): List<LyricLine>? {
        val audio = File(audioPath)
        val dir = audio.parentFile ?: return null
        val wanted = audio.nameWithoutExtension + ".lrc"
        val file = dir.listFiles()?.firstOrNull { it.name.equals(wanted, ignoreCase = true) } ?: return null
        return runCatching { parse(file.readText()) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun currentIndex(lines: List<LyricLine>, positionMs: Long): Int {
        var lo = 0; var hi = lines.lastIndex; var ans = -1
        while (lo <= hi) { val mid = (lo + hi) ushr 1; if (lines[mid].timeMs <= positionMs) { ans = mid; lo = mid + 1 } else hi = mid - 1 }
        return ans
    }
}
