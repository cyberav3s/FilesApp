package com.cyberav3s.core.docs

enum class TokenKind { Plain, Keyword, Type, String, Comment, Number, Function, Tag, Attribute, Property, Color }

data class Span(val start: Int, val end: Int, val kind: TokenKind, val argb: Int = 0)

class LangSpec(
    val id: String,
    val label: String,
    val extensions: Set<String>,
    val keywords: Set<String> = emptySet(),
    val types: Set<String> = emptySet(),
    val lineComments: List<String> = emptyList(),
    val blockComment: Pair<String, String>? = null,
    val quotes: String = "\"'",
    val triple: Boolean = false,
    val backtick: Boolean = false,
    val hexColors: Boolean = false,
    val ignoreCase: Boolean = false,
    val markup: Boolean = false,
    val atRules: Boolean = false,
)

private fun words(s: String) = s.split(' ', '\n').filter { it.isNotBlank() }.toSet()

object Languages {
    private val c = words("auto break case char const continue default do double else enum extern float for goto if inline int long register return short signed sizeof static struct switch typedef union unsigned void volatile while class namespace template typename public private protected virtual new delete this using nullptr true false bool try catch throw")
    val all: List<LangSpec> = listOf(
        LangSpec("python", "Python", setOf("py", "pyw"), words("and as assert async await break class continue def del elif else except finally for from global if import in is lambda None nonlocal not or pass raise return True False try while with yield self"), words("int str float bool list dict set tuple bytes object type"), listOf("#"), quotes = "\"'", triple = true),
        LangSpec("dart", "Dart", setOf("dart"), words("abstract as assert async await break case catch class const continue default do else enum export extends extension external factory false final finally for get if implements import in interface is late library mixin new null on operator part required rethrow return set static super switch sync this throw true try typedef var void while with yield"), words("int double String bool List Map Set dynamic num Object Widget Future Stream Key BuildContext"), listOf("//"), "/*" to "*/", triple = true),
        LangSpec("js", "JS / TS", setOf("js", "jsx", "mjs", "cjs", "ts", "tsx", "mts", "cts"), words("async await break case catch class const continue debugger default delete do else export extends false finally for from function get if implements import in instanceof interface let new null of private protected public readonly return set static super switch this throw true try type typeof var void while with yield enum as"), words("string number boolean any void never unknown Promise Array Map Set Object"), listOf("//"), "/*" to "*/", backtick = true),
        LangSpec("html", "HTML", setOf("html", "htm", "xml", "svg", "xhtml", "xsd", "xsl", "plist", "vue", "svelte", "dae", "gpx", "kml"), markup = true),
        LangSpec("css", "CSS", setOf("css", "scss", "sass", "less"), words("important"), emptySet(), listOf("//"), "/*" to "*/", hexColors = true, atRules = true),
        LangSpec("json", "JSON", setOf("json", "jsonc", "json5", "geojson", "ipynb", "gltf"), words("true false null"), quotes = "\""),
        LangSpec("java", "Java", setOf("java"), words("abstract assert boolean break byte case catch char class const continue default do double else enum extends final finally float for goto if implements import instanceof int interface long native new package private protected public return short static strictfp super switch synchronized this throw throws transient try void volatile while true false null var record"), words("String Integer Long Double Boolean List Map Set Object Optional"), listOf("//"), "/*" to "*/", triple = true),
        LangSpec("kotlin", "Kotlin", setOf("kt", "kts"), words("fun val var class object interface when is in as if else for while do return break continue try catch finally throw package import override open abstract data sealed enum companion suspend inline private public protected internal null true false this super by init constructor lateinit typealias"), words("Int String Boolean Long Double Float List Map Set Unit Any Nothing"), listOf("//"), "/*" to "*/", triple = true),
        LangSpec("go", "Go", setOf("go"), words("break case chan const continue default defer else fallthrough for func go goto if import interface map package range return select struct switch type var true false nil iota"), words("int int8 int16 int32 int64 uint string bool byte rune float32 float64 error any"), listOf("//"), "/*" to "*/", backtick = true),
        LangSpec("c", "C / C++", setOf("c", "h", "cpp", "hpp", "cc", "cxx", "hh", "m", "mm"), c, words("size_t string vector map"), listOf("//"), "/*" to "*/"),
        LangSpec("csharp", "C#", setOf("cs"), words("abstract as base bool break byte case catch char class const continue decimal default delegate do double else enum event false finally fixed float for foreach if in int interface internal is lock long namespace new null object operator out override params private protected public readonly ref return sealed short static string struct switch this throw true try typeof uint ulong using var virtual void while async await"), emptySet(), listOf("//"), "/*" to "*/"),
        LangSpec("rust", "Rust", setOf("rs"), words("as async await break const continue crate dyn else enum extern false fn for if impl in let loop match mod move mut pub ref return self Self static struct super trait true type unsafe use where while"), words("i8 i16 i32 i64 u8 u16 u32 u64 usize isize f32 f64 bool str String Vec Option Result"), listOf("//"), "/*" to "*/"),
        LangSpec("swift", "Swift", setOf("swift"), words("associatedtype class deinit enum extension fileprivate func import init inout internal let open operator private protocol public rethrows static struct subscript typealias var break case continue default defer do else fallthrough for guard if in repeat return switch where while as false is nil self super throw throws true try catch"), words("Int String Bool Double Float Array Dictionary Set Optional Any"), listOf("//"), "/*" to "*/", triple = true),
        LangSpec("php", "PHP", setOf("php"), words("abstract and array as break case catch class clone const continue declare default do echo else elseif empty extends final finally for foreach function global if implements include interface isset namespace new null or print private protected public require return static switch throw trait try use var while true false"), emptySet(), listOf("//", "#"), "/*" to "*/"),
        LangSpec("ruby", "Ruby", setOf("rb"), words("alias and begin break case class def defined do else elsif end ensure false for if in module next nil not or redo rescue retry return self super then true undef unless until when while yield"), emptySet(), listOf("#")),
        LangSpec("shell", "Shell", setOf("sh", "bash", "zsh", "fish"), words("if then else elif fi for while do done case esac function in return exit export local echo cd"), emptySet(), listOf("#")),
        LangSpec("sql", "SQL", setOf("sql"), words("select from where insert into values update set delete create table drop alter add join left right inner outer on group by order having limit as and or not null primary key foreign references index distinct union all case when then else end"), words("int integer text varchar char date timestamp boolean real"), listOf("--"), "/*" to "*/", ignoreCase = true),
        LangSpec("yaml", "YAML", setOf("yaml", "yml"), words("true false null yes no"), emptySet(), listOf("#")),
        LangSpec("toml", "TOML", setOf("toml", "ini", "properties", "cfg", "conf", "env", "editorconfig", "gitattributes"), words("true false"), emptySet(), listOf("#", ";")),
        LangSpec("groovy", "Groovy", setOf("groovy", "gradle"), words("abstract as assert boolean break byte case catch char class const continue def default do double else enum extends false final finally float for goto if implements import in instanceof int interface long native new null package private protected public return short static super switch synchronized this throw throws trait true try var void volatile while"), words("String Integer List Map Object"), listOf("//"), "/*" to "*/", triple = true),
        LangSpec("scala", "Scala", setOf("scala", "sc"), words("abstract case catch class def do else extends false final finally for forSome if implicit import lazy match new null object override package private protected return sealed super this throw trait true try type val var while with yield given using enum then export"), words("Int String Boolean Long Double Float List Map Set Option Unit Any Nothing Seq"), listOf("//"), "/*" to "*/", triple = true),
        LangSpec("perl", "Perl", setOf("pl", "pm"), words("my our local sub if elsif else unless while until for foreach do last next redo return use require package and or not eq ne lt gt le ge"), emptySet(), listOf("#")),
        LangSpec("r", "R", setOf("r"), words("if else repeat while function for in next break TRUE FALSE NULL Inf NaN NA return library"), emptySet(), listOf("#")),
        LangSpec("powershell", "PowerShell", setOf("ps1", "psm1"), words("begin break catch class continue data do dynamicparam else elseif end exit filter finally for foreach from function if in param process return switch throw trap try until using var while"), emptySet(), listOf("#"), "<#" to "#>", ignoreCase = true),
        LangSpec("batch", "Batch", setOf("bat", "cmd"), words("echo set if else goto call exit for in do not exist defined errorlevel rem pause cd setlocal endlocal shift"), emptySet(), listOf("::", "REM ", "rem "), ignoreCase = true),
        LangSpec("graphql", "GraphQL", setOf("graphql", "gql"), words("query mutation subscription fragment on type input enum interface union scalar schema extend implements directive true false null"), words("ID String Int Float Boolean"), listOf("#")),
        LangSpec("proto", "Protobuf", setOf("proto"), words("syntax package import option message enum service rpc returns repeated optional required oneof map reserved extend stream true false"), words("int32 int64 uint32 uint64 sint32 sint64 fixed32 fixed64 bool string bytes double float"), listOf("//"), "/*" to "*/"),
        LangSpec("tex", "TeX", setOf("tex", "bib", "sty", "cls"), emptySet(), emptySet(), listOf("%"), quotes = ""),
        LangSpec("lua", "Lua", setOf("lua"), words("and break do else elseif end false for function goto if in local nil not or repeat return then true until while"), emptySet(), listOf("--")),
    )

    private val byExt: Map<String, LangSpec> = all.flatMap { s -> s.extensions.map { it to s } }.toMap()

    fun forFileName(name: String): LangSpec? = byExt[name.substringAfterLast('.', "").lowercase()]

    val filterChips: List<Pair<String, Set<String>>> = listOf(
        "Python" to setOf("py", "pyw"), "Dart" to setOf("dart"), "JS / TS" to byExtOf("js"), "HTML" to setOf("html", "htm"),
        "CSS" to setOf("css", "scss", "less"), "JSON" to setOf("json", "jsonc"), "Java" to setOf("java", "kt", "kts"), "Go" to setOf("go"),
    )
    private fun byExtOf(id: String) = all.first { it.id == id }.extensions
}

object SyntaxHighlighter {
    fun highlight(lines: List<String>, spec: LangSpec?): List<List<Span>> = when {
        spec == null -> lines.map { emptyList() }
        spec.markup -> markup(lines)
        else -> generic(lines, spec)
    }

    private fun isIdentStart(ch: Char) = ch.isLetter() || ch == '_' || ch == '$'
    private fun isIdentPart(ch: Char, css: Boolean) = ch.isLetterOrDigit() || ch == '_' || ch == '$' || (css && ch == '-')

    private fun generic(lines: List<String>, spec: LangSpec): List<List<Span>> {
        var blockEnd: String? = null
        var strEnd: String? = null
        val css = spec.hexColors
        return lines.map { line ->
            val out = ArrayList<Span>()
            var i = 0
            val n = line.length
            if (blockEnd != null) {
                val e = line.indexOf(blockEnd!!)
                if (e < 0) { out += Span(0, n, TokenKind.Comment); return@map out }
                out += Span(0, e + blockEnd!!.length, TokenKind.Comment); i = e + blockEnd!!.length; blockEnd = null
            } else if (strEnd != null) {
                val e = line.indexOf(strEnd!!)
                if (e < 0) { out += Span(0, n, TokenKind.String); return@map out }
                out += Span(0, e + strEnd!!.length, TokenKind.String); i = e + strEnd!!.length; strEnd = null
            }
            while (i < n) {
                val ch = line[i]
                val lc = spec.lineComments.firstOrNull { line.startsWith(it, i) }
                if (lc != null) { out += Span(i, n, TokenKind.Comment); break }
                val bc = spec.blockComment
                if (bc != null && line.startsWith(bc.first, i)) {
                    val e = line.indexOf(bc.second, i + bc.first.length)
                    if (e < 0) { out += Span(i, n, TokenKind.Comment); blockEnd = bc.second; break }
                    out += Span(i, e + bc.second.length, TokenKind.Comment); i = e + bc.second.length; continue
                }
                if (spec.triple && (line.startsWith("\"\"\"", i) || line.startsWith("'''", i))) {
                    val d = line.substring(i, i + 3)
                    val e = line.indexOf(d, i + 3)
                    if (e < 0) { out += Span(i, n, TokenKind.String); strEnd = d; break }
                    out += Span(i, e + 3, TokenKind.String); i = e + 3; continue
                }
                if (spec.backtick && ch == '`') {
                    val e = line.indexOf('`', i + 1)
                    if (e < 0) { out += Span(i, n, TokenKind.String); strEnd = "`"; break }
                    out += Span(i, e + 1, TokenKind.String); i = e + 1; continue
                }
                if (spec.quotes.indexOf(ch) >= 0) {
                    var j = i + 1
                    while (j < n && line[j] != ch) { if (line[j] == '\\') j++; j++ }
                    val end = minOf(j + 1, n)
                    var kind = TokenKind.String
                    if (spec.id == "json" && line.substring(end).trimStart().startsWith(":")) kind = TokenKind.Property
                    out += Span(i, end, kind); i = end; continue
                }
                if (css && ch == '#') {
                    var j = i + 1
                    while (j < n && (line[j].isDigit() || line[j].lowercaseChar() in 'a'..'f')) j++
                    val len = j - i - 1
                    if (len == 3 || len == 4 || len == 6 || len == 8) { out += Span(i, j, TokenKind.Color, parseCssHex(line.substring(i + 1, j))); i = j; continue }
                }
                if (spec.atRules && ch == '@') {
                    var j = i + 1; while (j < n && isIdentPart(line[j], true)) j++
                    out += Span(i, j, TokenKind.Keyword); i = j; continue
                }
                if (ch.isDigit() || (ch == '.' && i + 1 < n && line[i + 1].isDigit() && (i == 0 || !isIdentPart(line[i - 1], css)))) {
                    var j = i + 1; while (j < n && (line[j].isLetterOrDigit() || line[j] == '.' || line[j] == '_')) j++
                    out += Span(i, j, TokenKind.Number); i = j; continue
                }
                if (isIdentStart(ch)) {
                    var j = i + 1; while (j < n && isIdentPart(line[j], css)) j++
                    val word = line.substring(i, j)
                    val key = if (spec.ignoreCase) word.lowercase() else word
                    val kind = when {
                        key in spec.keywords -> TokenKind.Keyword
                        word in spec.types || key in spec.types -> TokenKind.Type
                        word.firstOrNull()?.isUpperCase() == true && !css && spec.id != "sql" && spec.types.isNotEmpty() && word.length > 1 && word.any { it.isLowerCase() } -> TokenKind.Type
                        line.substring(j).trimStart().startsWith("(") && !css -> TokenKind.Function
                        css && line.substring(j).trimStart().startsWith(":") -> TokenKind.Property
                        else -> TokenKind.Plain
                    }
                    if (kind != TokenKind.Plain) out += Span(i, j, kind)
                    i = j; continue
                }
                i++
            }
            out
        }
    }

    internal fun parseCssHex(hex: String): Int {
        val h = when (hex.length) { 3 -> hex.map { "$it$it" }.joinToString("") + "ff"; 4 -> hex.map { "$it$it" }.joinToString(""); 6 -> hex + "ff"; else -> hex }
        val r = h.substring(0, 2).toInt(16); val g = h.substring(2, 4).toInt(16); val b = h.substring(4, 6).toInt(16); val a = h.substring(6, 8).toInt(16)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun markup(lines: List<String>): List<List<Span>> {
        var inComment = false; var inTag = false
        return lines.map { line ->
            val out = ArrayList<Span>(); var i = 0; val n = line.length; var firstIdent = false
            while (i < n) {
                if (inComment) {
                    val e = line.indexOf("-->", i)
                    if (e < 0) { out += Span(i, n, TokenKind.Comment); i = n } else { out += Span(i, e + 3, TokenKind.Comment); i = e + 3; inComment = false }
                    continue
                }
                if (!inTag) {
                    if (line.startsWith("<!--", i)) { inComment = true; continue }
                    if (line[i] == '<') { inTag = true; firstIdent = true; var j = i + 1; if (j < n && (line[j] == '/' || line[j] == '!' || line[j] == '?')) j++; out += Span(i, j, TokenKind.Plain); i = j; continue }
                    i++; continue
                }
                val ch = line[i]
                when {
                    ch == '>' -> { inTag = false; i++ }
                    ch == '"' || ch == '\'' -> { var j = i + 1; while (j < n && line[j] != ch) j++; val e = minOf(j + 1, n); out += Span(i, e, TokenKind.String); i = e }
                    ch.isLetter() || ch == '_' || ch == ':' -> {
                        var j = i + 1; while (j < n && (line[j].isLetterOrDigit() || line[j] in "-_:.")) j++
                        out += Span(i, j, if (firstIdent) TokenKind.Tag else TokenKind.Attribute); firstIdent = false; i = j
                    }
                    else -> i++
                }
            }
            out
        }
    }
}
