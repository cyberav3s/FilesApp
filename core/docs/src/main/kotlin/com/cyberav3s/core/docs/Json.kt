package com.cyberav3s.core.docs

sealed interface JsonNode {
    data class Obj(val entries: List<Pair<String, JsonNode>>) : JsonNode
    data class Arr(val items: List<JsonNode>) : JsonNode
    data class Str(val value: String) : JsonNode
    data class Num(val raw: String) : JsonNode
    data class Bool(val value: Boolean) : JsonNode
    data object Null : JsonNode
}

class JsonParseException(val line: Int, val column: Int, message: String) : Exception(message)

object JsonParser {
    fun parse(text: String): JsonNode = Impl(text).run()

    private class Impl(val s: String) {
        var i = 0
        fun run(): JsonNode { ws(); val v = value(0); ws(); if (i < s.length) fail("Unexpected content after the JSON value"); return v }

        fun fail(msg: String, at: Int = i): Nothing {
            var line = 1; var col = 1
            for (k in 0 until minOf(at, s.length)) { if (s[k] == '\n') { line++; col = 1 } else col++ }
            throw JsonParseException(line, col, msg)
        }
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(depth: Int): JsonNode {
            if (depth > 200) fail("Nesting is too deep")
            if (i >= s.length) fail("Unexpected end of file")
            return when (val c = s[i]) {
                '{' -> obj(depth); '[' -> arr(depth); '"' -> JsonNode.Str(str())
                't' -> lit("true", JsonNode.Bool(true)); 'f' -> lit("false", JsonNode.Bool(false)); 'n' -> lit("null", JsonNode.Null)
                else -> if (c == '-' || c.isDigit()) num() else fail("Unexpected '$c'")
            }
        }
        fun lit(w: String, v: JsonNode): JsonNode { if (!s.startsWith(w, i)) fail("Unexpected token"); i += w.length; return v }
        fun num(): JsonNode {
            val st = i; if (s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            val raw = s.substring(st, i); if (raw.toDoubleOrNull() == null) fail("Invalid number", st); return JsonNode.Num(raw)
        }
        fun str(): String {
            val sb = StringBuilder(); i++
            while (true) {
                if (i >= s.length) fail("Unterminated string")
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\n' -> fail("Unterminated string", i - 1)
                    c == '\\' -> {
                        if (i >= s.length) fail("Unterminated string")
                        when (val e = s[i++]) {
                            'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r'); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000c')
                            'u' -> { if (i + 4 > s.length) fail("Bad unicode escape"); sb.append(s.substring(i, i + 4).toIntOrNull(16)?.toChar() ?: fail("Bad unicode escape")); i += 4 }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }
        fun arr(depth: Int): JsonNode {
            i++; val items = ArrayList<JsonNode>(); ws()
            if (i < s.length && s[i] == ']') { i++; return JsonNode.Arr(items) }
            while (true) {
                ws(); items += value(depth + 1); ws()
                if (i >= s.length) fail("Unexpected end of file")
                when (s[i]) { ',' -> i++; ']' -> { i++; return JsonNode.Arr(items) }; else -> fail("Expected ',' or ']'") }
            }
        }
        fun obj(depth: Int): JsonNode {
            i++; val entries = ArrayList<Pair<String, JsonNode>>(); ws()
            if (i < s.length && s[i] == '}') { i++; return JsonNode.Obj(entries) }
            while (true) {
                ws(); if (i >= s.length || s[i] != '"') fail("Expected a property name in quotes")
                val k = str(); ws()
                if (i >= s.length || s[i] != ':') fail("Expected ':' after the property name"); i++
                ws(); entries += k to value(depth + 1); ws()
                if (i >= s.length) fail("Unexpected end of file")
                when (s[i]) { ',' -> i++; '}' -> { i++; return JsonNode.Obj(entries) }; else -> fail("Expected ',' or '}'") }
            }
        }
    }
}

enum class JsonKind { Container, String, Number, Bool, Null }

data class JsonRow(val path: String, val key: String?, val depth: Int, val kind: JsonKind, val summary: String, val expandable: Boolean, val expanded: Boolean)

object JsonTree {
    fun flatten(root: JsonNode, expanded: Set<String>): List<JsonRow> {
        val out = ArrayList<JsonRow>()
        fun walk(node: JsonNode, path: String, key: String?, depth: Int) {
            when (node) {
                is JsonNode.Obj -> { val open = path in expanded; out += JsonRow(path, key, depth, JsonKind.Container, "{${node.entries.size}}", node.entries.isNotEmpty(), open); if (open) node.entries.forEach { (k, v) -> walk(v, "$path.$k", k, depth + 1) } }
                is JsonNode.Arr -> { val open = path in expanded; out += JsonRow(path, key, depth, JsonKind.Container, "[${node.items.size}]", node.items.isNotEmpty(), open); if (open) node.items.forEachIndexed { idx, v -> walk(v, "$path[$idx]", "$idx", depth + 1) } }
                is JsonNode.Str -> out += JsonRow(path, key, depth, JsonKind.String, "\"${node.value}\"", false, false)
                is JsonNode.Num -> out += JsonRow(path, key, depth, JsonKind.Number, node.raw, false, false)
                is JsonNode.Bool -> out += JsonRow(path, key, depth, JsonKind.Bool, node.value.toString(), false, false)
                JsonNode.Null -> out += JsonRow(path, key, depth, JsonKind.Null, "null", false, false)
            }
        }
        walk(root, "$", "root", 0)
        return out
    }

    fun containerPaths(root: JsonNode): Set<String> {
        val out = HashSet<String>()
        fun walk(n: JsonNode, p: String) {
            when (n) {
                is JsonNode.Obj -> { out += p; n.entries.forEach { (k, v) -> walk(v, "$p.$k") } }
                is JsonNode.Arr -> { out += p; n.items.forEachIndexed { i, v -> walk(v, "$p[$i]") } }
                else -> Unit
            }
        }
        walk(root, "$")
        return out
    }
}
