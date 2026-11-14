package com.cyberav3s.core.docs

object CsvParser {
    fun detectDelimiter(sample: String): Char {
        val head = sample.lineSequence().take(5).toList()
        return listOf(',', ';', '\t', '|').maxByOrNull { d -> head.sumOf { l -> l.count { it == d } } }?.takeIf { d -> head.any { it.contains(d) } } ?: ','
    }

    fun parse(text: String, delimiter: Char = detectDelimiter(text)): List<List<String>> {
        val rows = ArrayList<List<String>>(); var row = ArrayList<String>(); val f = StringBuilder(); var q = false; var i = 0
        fun endField() { row.add(f.toString()); f.clear() }
        fun endRow() { endField(); if (!(row.size == 1 && row[0].isEmpty())) rows += row; row = ArrayList() }
        while (i < text.length) {
            val c = text[i]
            when {
                q -> if (c == '"') { if (i + 1 < text.length && text[i + 1] == '"') { f.append('"'); i++ } else q = false } else f.append(c)
                c == '"' && f.isEmpty() -> q = true
                c == delimiter -> endField()
                c == '\r' -> { if (i + 1 < text.length && text[i + 1] == '\n') i++; endRow() }
                c == '\n' -> endRow()
                else -> f.append(c)
            }
            i++
        }
        if (f.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }
}
