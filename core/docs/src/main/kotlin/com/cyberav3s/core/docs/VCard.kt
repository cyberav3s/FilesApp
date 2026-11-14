package com.cyberav3s.core.docs

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Base64

data class VContact(
    val formattedName: String,
    val name: StructuredName? = null,
    val phones: List<Labeled> = emptyList(),
    val emails: List<Labeled> = emptyList(),
    val addresses: List<Labeled> = emptyList(),
    val organization: String? = null,
    val title: String? = null,
    val birthday: String? = null,
    val note: String? = null,
    val urls: List<String> = emptyList(),
    val photo: ByteArray? = null,
    val uid: String? = null,
) {
    val displayName: String get() = formattedName.ifBlank {
        name?.let { listOf(it.prefix, it.given, it.middle, it.family, it.suffix).filter(String::isNotBlank).joinToString(" ") }?.ifBlank { null }
            ?: organization ?: phones.firstOrNull()?.value ?: emails.firstOrNull()?.value ?: ""
    }

    val initials: String get() {
        val parts = displayName.split(' ', '-', '.').filter { it.isNotBlank() && it.first().isLetter() }
        return when {
            parts.isEmpty() -> "#"
            parts.size == 1 -> parts[0].take(1).uppercase()
            else -> (parts.first().take(1) + parts.last().take(1)).uppercase()
        }
    }

    fun birthdayParts(): Triple<Int?, Int, Int>? {
        val b = birthday?.substringBefore('T')?.trim() ?: return null
        val digits = b.filter(Char::isDigit)
        return runCatching {
            when {
                b.startsWith("--") && digits.length == 4 -> Triple(null, digits.substring(0, 2).toInt(), digits.substring(2, 4).toInt())
                digits.length == 8 -> Triple(digits.substring(0, 4).toInt(), digits.substring(4, 6).toInt(), digits.substring(6, 8).toInt())
                else -> null
            }
        }.getOrNull()?.takeIf { it.second in 1..12 && it.third in 1..31 }
    }

    fun sameAs(other: VContact): Boolean {
        val n1 = displayName.lowercase().filter(Char::isLetterOrDigit); val n2 = other.displayName.lowercase().filter(Char::isLetterOrDigit)
        if (n1.isNotEmpty() && n1 == n2) return true
        val p1 = phones.map { normalizePhone(it.value) }.filter { it.length >= 6 }.toSet()
        if (other.phones.any { normalizePhone(it.value) in p1 }) return true
        val e1 = emails.map { it.value.lowercase().trim() }.toSet()
        return other.emails.any { it.value.lowercase().trim() in e1 }
    }

    fun mergedWith(other: VContact): VContact = copy(
        name = name ?: other.name,
        phones = (phones + other.phones).distinctBy { normalizePhone(it.value) },
        emails = (emails + other.emails).distinctBy { it.value.lowercase().trim() },
        addresses = (addresses + other.addresses).distinctBy { it.value.lowercase() },
        organization = organization ?: other.organization,
        title = title ?: other.title,
        birthday = birthday ?: other.birthday,
        note = listOfNotNull(note, other.note).distinct().joinToString("\n").ifEmpty { null },
        urls = (urls + other.urls).distinct(),
        photo = photo ?: other.photo,
    )

    override fun equals(other: Any?) = other is VContact && formattedName == other.formattedName && name == other.name &&
        phones == other.phones && emails == other.emails && addresses == other.addresses && organization == other.organization &&
        title == other.title && birthday == other.birthday && note == other.note && urls == other.urls && uid == other.uid &&
        (photo?.contentEquals(other.photo ?: ByteArray(0)) ?: (other.photo == null))

    override fun hashCode() = listOf(formattedName, name, phones, emails, organization, birthday, uid).hashCode()

    companion object {
        fun normalizePhone(p: String) = p.filter { it.isDigit() || it == '+' }.let { if (it.length > 9) it.takeLast(9) else it }
    }
}

data class StructuredName(val family: String = "", val given: String = "", val middle: String = "", val prefix: String = "", val suffix: String = "")

data class Labeled(val value: String, val type: String = "other")

enum class VCardVersion(val label: String) { V21("2.1"), V30("3.0"), V40("4.0") }

data class VCardFile(val contacts: List<VContact>, val version: VCardVersion?, val broken: Int) {
    val isCorrupt: Boolean get() = broken > 0
}

class InvalidVCardException(message: String) : Exception(message)

object VCard {

    fun parse(text: String): VCardFile {
        val lines = unfold(text.removePrefix("\uFEFF"))
        val contacts = ArrayList<VContact>()
        var broken = 0
        val versions = HashSet<VCardVersion>()
        var current: MutableList<Prop>? = null
        var sawBegin = false
        for (raw in lines) {
            if (raw.isBlank()) continue
            val prop = parseLine(raw)
            if (prop == null) { if (current != null) current.add(Prop("X-BROKEN", emptyMap(), raw)); continue }
            when {
                prop.name == "BEGIN" && prop.value.equals("VCARD", true) -> {
                    sawBegin = true
                    if (current != null) broken++
                    current = ArrayList()
                }
                prop.name == "END" && prop.value.equals("VCARD", true) -> {
                    val props = current ?: continue
                    current = null
                    val version = props.firstOrNull { it.name == "VERSION" }?.value?.trim()?.let { v -> VCardVersion.entries.firstOrNull { it.label == v } }
                    version?.let(versions::add)
                    val c = runCatching { build(props) }.getOrNull()
                    if (c == null || c.isEmpty()) broken++ else contacts += c
                }
                else -> current?.add(prop)
            }
        }
        if (current != null) {
            runCatching { build(current) }.getOrNull()?.takeIf { !it.isEmpty() }?.let { contacts += it }
            broken++
        }
        if (!sawBegin) throw InvalidVCardException("No BEGIN:VCARD found")
        return VCardFile(contacts, versions.singleOrNull() ?: versions.maxOrNull(), broken)
    }

    fun write(contacts: List<VContact>, version: VCardVersion): String {
        val sb = StringBuilder()
        for (c in contacts) {
            sb.line("BEGIN:VCARD", version)
            sb.line("VERSION:${version.label}", version)
            val n = c.name ?: StructuredName(given = c.displayName)
            sb.prop(version, "N", listOf(n.family, n.given, n.middle, n.prefix, n.suffix).joinToString(";") { esc(it, version) }, raw = true)
            sb.prop(version, "FN", c.displayName)
            c.organization?.let { sb.prop(version, "ORG", it) }
            c.title?.let { sb.prop(version, "TITLE", it) }
            c.phones.forEach { sb.prop(version, "TEL", it.value, types = telTypes(it.type, version)) }
            c.emails.forEach { sb.prop(version, "EMAIL", it.value, types = listOf(if (version == VCardVersion.V21) "INTERNET" else "", it.type).filter(String::isNotEmpty).map { t -> typeCase(t, version) }) }
            c.addresses.forEach { a ->
                sb.prop(version, "ADR", ";;" + esc(a.value, version) + ";;;;", types = listOf(typeCase(a.type, version)), raw = true)
            }
            c.birthday?.let { sb.prop(version, "BDAY", it) }
            c.urls.forEach { sb.prop(version, "URL", it) }
            c.note?.let { sb.prop(version, "NOTE", it) }
            c.uid?.let { sb.prop(version, "UID", it) }
            c.photo?.let { bytes ->
                val b64 = Base64.getEncoder().encodeToString(bytes)
                val type = if (bytes.size > 3 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte()) "PNG" else "JPEG"
                when (version) {
                    VCardVersion.V40 -> sb.line("PHOTO:data:image/${type.lowercase()};base64,$b64", version)
                    VCardVersion.V30 -> sb.line("PHOTO;ENCODING=b;TYPE=$type:$b64", version)
                    VCardVersion.V21 -> sb.line("PHOTO;ENCODING=BASE64;$type:$b64", version).also { sb.append("\r\n") }
                }
            }
            sb.line("END:VCARD", version)
        }
        return sb.toString()
    }

    private class Prop(val name: String, val params: Map<String, List<String>>, val value: String, val group: String? = null) {
        fun types(): List<String> = (params["TYPE"].orEmpty() + params[""].orEmpty()).flatMap { it.split(',') }.map { it.trim().lowercase() }.filter(String::isNotEmpty)
    }

    private fun unfold(text: String): List<String> {
        val src = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = ArrayList<String>()
        var i = 0
        while (i < src.size) {
            var line = src[i]
            i++
            val qp = line.substringBefore(':').uppercase().contains("QUOTED-PRINTABLE")
            while (i < src.size) {
                val next = src[i]
                if (qp && line.endsWith("=")) { line = line.dropLast(1) + next; i++ }
                else if (next.startsWith(" ") || next.startsWith("\t")) { line += next.substring(1); i++ }
                else break
            }
            out += line
        }
        return out
    }

    private fun parseLine(line: String): Prop? {
        var inQuote = false; var colon = -1
        for ((idx, ch) in line.withIndex()) {
            if (ch == '"') inQuote = !inQuote
            else if (ch == ':' && !inQuote) { colon = idx; break }
        }
        if (colon <= 0) return null
        val head = line.substring(0, colon); val rawValue = line.substring(colon + 1)
        val parts = splitUnquoted(head, ';')
        var name = parts[0].trim()
        var group: String? = null
        if ('.' in name) { group = name.substringBeforeLast('.'); name = name.substringAfterLast('.') }
        if (name.isEmpty() || !name.all { it.isLetterOrDigit() || it == '-' }) return null
        val params = LinkedHashMap<String, MutableList<String>>()
        for (p in parts.drop(1)) {
            val eq = p.indexOf('=')
            if (eq < 0) params.getOrPut("") { ArrayList() } += p.trim()
            else params.getOrPut(p.substring(0, eq).trim().uppercase()) { ArrayList() } += p.substring(eq + 1).trim().removeSurrounding("\"")
        }
        val encoding = (params["ENCODING"].orEmpty() + params[""].orEmpty()).map { it.uppercase() }
        val value = if ("QUOTED-PRINTABLE" in encoding) {
            val cs = params["CHARSET"]?.firstOrNull()?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
            decodeQp(rawValue, cs)
        } else rawValue
        return Prop(name.uppercase(), params, value, group)
    }

    private fun splitUnquoted(s: String, sep: Char): List<String> {
        val out = ArrayList<String>(); val cur = StringBuilder(); var q = false
        for (c in s) { if (c == '"') q = !q; if (c == sep && !q) { out += cur.toString(); cur.clear() } else cur.append(c) }
        out += cur.toString(); return out
    }

    private fun decodeQp(s: String, cs: Charset): String {
        val bytes = ByteArrayOutputStream(); var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '=' && i + 2 < s.length) {
                val v = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (v != null) { bytes.write(v); i += 3; continue }
            }
            bytes.write(c.toString().toByteArray(cs)); i++
        }
        return String(bytes.toByteArray(), cs)
    }

    private fun components(v: String, sep: Char = ';'): List<String> {
        val out = ArrayList<String>(); val cur = StringBuilder(); var i = 0
        while (i < v.length) {
            val c = v[i]
            if (c == '\\' && i + 1 < v.length) { cur.append('\\').append(v[i + 1]); i += 2; continue }
            if (c == sep) { out += unesc(cur.toString()); cur.clear() } else cur.append(c)
            i++
        }
        out += unesc(cur.toString()); return out
    }

    private fun unesc(s: String): String {
        if ('\\' !in s) return s
        val sb = StringBuilder(); var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) { 'n', 'N' -> sb.append('\n'); else -> sb.append(n) }
                i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    private fun build(props: List<Prop>): VContact {
        val labels = props.filter { it.name == "X-ABLABEL" && it.group != null }.associate { it.group to unesc(it.value).removeSurrounding("_\$!<", ">!\$_").lowercase() }
        fun labelOf(p: Prop, default: String, pick: (List<String>) -> String?) = p.group?.let(labels::get) ?: pick(p.types()) ?: default
        var fn = ""; var n: StructuredName? = null
        val phones = ArrayList<Labeled>(); val emails = ArrayList<Labeled>(); val adrs = ArrayList<Labeled>(); val urls = ArrayList<String>()
        var org: String? = null; var title: String? = null; var bday: String? = null; var note: String? = null; var photo: ByteArray? = null; var uid: String? = null
        for (p in props) when (p.name) {
            "FN" -> fn = unesc(p.value).trim()
            "N" -> components(p.value).let { c -> n = StructuredName(c.getOrElse(0) { "" }, c.getOrElse(1) { "" }, c.getOrElse(2) { "" }, c.getOrElse(3) { "" }, c.getOrElse(4) { "" }).takeIf { s -> listOf(s.family, s.given, s.middle, s.prefix, s.suffix).any(String::isNotBlank) } }
            "TEL" -> p.value.removePrefix("tel:").trim().takeIf(String::isNotEmpty)?.let { phones += Labeled(unesc(it), labelOf(p, "other", ::telLabel)) }
            "EMAIL" -> p.value.removePrefix("mailto:").trim().takeIf(String::isNotEmpty)?.let { emails += Labeled(unesc(it), labelOf(p, "other", ::placeLabel)) }
            "ADR" -> components(p.value).map(String::trim).filter(String::isNotEmpty).joinToString(", ").takeIf(String::isNotEmpty)?.let { adrs += Labeled(it, labelOf(p, "home", ::placeLabel)) }
            "ORG" -> org = components(p.value).filter(String::isNotBlank).joinToString(" · ").ifBlank { null }
            "TITLE" -> title = unesc(p.value).ifBlank { null }
            "BDAY" -> bday = p.value.trim().ifBlank { null }
            "NOTE" -> note = unesc(p.value).ifBlank { null }
            "URL" -> unesc(p.value).trim().takeIf(String::isNotEmpty)?.let(urls::add)
            "UID" -> uid = p.value.trim().ifBlank { null }
            "PHOTO" -> photo = decodePhoto(p) ?: photo
        }
        return VContact(fn, n, phones, emails, adrs, org, title, bday, note, urls, photo, uid)
    }

    private fun VContact.isEmpty() = displayName.isBlank() && phones.isEmpty() && emails.isEmpty()

    private fun telLabel(t: List<String>) = when {
        "cell" in t || "mobile" in t || "iphone" in t -> "mobile"
        "fax" in t -> "fax"; "pager" in t -> "pager"
        "work" in t -> "work"; "home" in t -> "home"; "main" in t || "pref" in t && t.size == 1 -> "main"
        else -> t.firstOrNull { it !in setOf("voice", "pref", "internet", "x400") }
    }

    private fun placeLabel(t: List<String>) = when {
        "work" in t -> "work"; "home" in t -> "home"
        else -> t.firstOrNull { it !in setOf("internet", "pref", "x400", "intl", "postal", "parcel", "dom") }
    }

    private fun decodePhoto(p: Prop): ByteArray? = runCatching {
        val v = p.value.trim()
        val enc = (p.params["ENCODING"].orEmpty() + p.params[""].orEmpty()).map { it.uppercase() }
        when {
            v.startsWith("data:", true) -> Base64.getMimeDecoder().decode(v.substringAfter("base64,"))
            "B" in enc || "BASE64" in enc -> Base64.getMimeDecoder().decode(v)
            else -> null
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    private fun esc(s: String, v: VCardVersion) = if (v == VCardVersion.V21) s.replace(";", "\\;").replace("\n", "\\n")
        else s.replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", "\\n")

    private fun typeCase(t: String, v: VCardVersion) = if (v == VCardVersion.V40) t.lowercase() else t.uppercase()

    private fun telTypes(type: String, v: VCardVersion): List<String> = when (type) {
        "mobile" -> listOf(if (v == VCardVersion.V40) "cell" else "CELL")
        "main" -> listOf(typeCase("voice", v), typeCase("pref", v))
        else -> listOf(typeCase(type, v))
    }.let { if (v == VCardVersion.V40) it.map(String::lowercase) else it }

    private fun StringBuilder.prop(v: VCardVersion, name: String, value: String, types: List<String> = emptyList(), raw: Boolean = false) {
        val head = StringBuilder(name)
        if (types.isNotEmpty()) when (v) {
            VCardVersion.V21 -> types.forEach { head.append(';').append(it) }
            VCardVersion.V30 -> head.append(";TYPE=").append(types.joinToString(","))
            VCardVersion.V40 -> head.append(";TYPE=").append(types.joinToString(",").let { if (',' in it) "\"$it\"" else it })
        }
        val escaped = if (raw) value else esc(value, v)
        if (v == VCardVersion.V21 && escaped.any { it.code > 126 || it == '\n' }) {
            head.append(";CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE")
            append(head).append(':').append(encodeQp(escaped.replace("\\n", "\n"))).append("\r\n")
        } else line("$head:$escaped", v)
    }

    private fun encodeQp(s: String): String {
        val sb = StringBuilder(); var col = 0
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val i = b.toInt() and 0xFF
            val tok = if (i in 33..126 && i != '='.code || i == ' '.code) i.toChar().toString() else "=%02X".format(i)
            if (col + tok.length > 74) { sb.append("=\r\n"); col = 0 }
            sb.append(tok); col += tok.length
        }
        return sb.toString()
    }

    private fun StringBuilder.line(l: String, @Suppress("UNUSED_PARAMETER") v: VCardVersion) {
        var octets = 0; var first = true
        for (ch in l) {
            val n = ch.toString().toByteArray(Charsets.UTF_8).size.let { if (ch.isHighSurrogate()) 4 else if (ch.isLowSurrogate()) 0 else it }
            if (octets + n > (if (first) 75 else 74) && n > 0) { append("\r\n "); octets = 0; first = false }
            append(ch); octets += n
        }
        append("\r\n")
    }
}
