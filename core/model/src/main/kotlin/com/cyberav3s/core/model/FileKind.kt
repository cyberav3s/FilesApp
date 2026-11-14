package com.cyberav3s.core.model

enum class FileKind { Folder, Image, Video, Audio, Document, Archive, Apk, Code, Contact, Other }

object FileTypes {
    val viewableImage: Set<String> = setOf(
        "jpg", "jpeg", "jpe", "jfif", "png", "apng", "gif", "webp", "bmp", "dib", "wbmp", "ico", "cur",
        "heic", "heif", "avif", "tif", "tiff", "psd",
        "dng", "cr2", "cr3", "crw", "nef", "nrw", "arw", "srf", "sr2", "srw", "orf", "rw2", "raf", "pef",
        "raw", "3fr", "erf", "kdc", "dcr", "mrw", "mos", "x3f", "iiq", "rwl", "hif",
        "dds", "exr", "fts", "fits", "fit", "hdr", "xbm",
    )
    val image: Set<String> = viewableImage + setOf("svg", "svgz", "ai", "eps", "xcf", "jxl", "jp2", "j2k", "jpf", "jpx")

    val playableVideo: Set<String> = setOf(
        "mp4", "m4v", "mkv", "webm", "mov", "qt", "3gp", "3gpp", "3g2", "avi", "flv", "f4v",
        "ts", "m2ts", "mts", "mpeg", "mpg", "mpe", "m1v", "m2v", "vob",
    )
    val video: Set<String> = playableVideo + setOf("wmv", "asf", "ogv", "rm", "rmvb", "dv", "mxf", "roq", "divx")

    val playableAudio: Set<String> = setOf(
        "mp3", "mp2", "m4a", "m4b", "aac", "adts", "wav", "flac", "ogg", "oga", "opus", "weba",
        "amr", "awb", "3ga", "ac3", "eac3", "mka",
    )
    val audio: Set<String> = playableAudio + setOf("wma", "mid", "midi", "aiff", "aif", "aifc", "dts", "ape", "alac", "dsf", "dff", "caf")

    val viewableDocument: Set<String> = setOf(
        "pdf", "docx", "docm", "dotx", "xlsx", "xlsm", "xltx", "pptx", "pptm", "ppsx", "potx",
        "odt", "ott", "ods", "ots", "odp", "otp", "rtf", "txt", "text", "csv", "tsv", "epub",
        "pages", "numbers", "key", "ttf", "otf", "db", "sqlite", "sqlite3", "db3",
    )
    val document: Set<String> = viewableDocument + setOf(
        "doc", "dot", "xls", "xlsb", "ppt", "pps", "wpd", "wps", "mobi", "azw", "azw3", "djvu", "xps", "oxps",
        "woff", "woff2", "eot", "mdb", "accdb",
    )

    val archive: Set<String> = setOf(
        "zip", "zipx", "jar", "war", "ear", "aar", "7z", "rar", "tar", "gz", "tgz", "bz2", "tbz2", "tbz", "xz", "txz",
        "zst", "tzst", "lz", "tlz", "lzma", "lz4", "z", "cab", "iso", "img", "dmg", "arj", "wim", "udf",
        "lzh", "lha", "cpio", "rpm", "deb", "xar", "vhd",
    ) + (1..99).map { "z%02d".format(it) } + (0..99).map { "r%02d".format(it) }

    val apk: Set<String> = setOf("apk", "xapk", "apks", "apkm", "aab")
    val contact: Set<String> = setOf("vcf", "vcard")

    val code: Set<String> = setOf(
        "kt", "kts", "java", "groovy", "gradle", "scala", "sc", "py", "pyw", "pyi", "js", "jsx", "mjs", "cjs", "ts", "mts", "cts", "tsx",
        "json", "jsonc", "json5", "geojson", "ipynb", "xml", "xsd", "xsl", "plist", "html", "htm", "xhtml", "vue", "svelte",
        "css", "scss", "sass", "less", "c", "h", "cpp", "hpp", "cc", "cxx", "hh", "m", "mm", "cs", "go", "rs", "swift",
        "php", "rb", "pl", "pm", "r", "lua", "dart", "sh", "bash", "zsh", "fish", "ps1", "psm1", "bat", "cmd",
        "sql", "graphql", "gql", "proto", "yaml", "yml", "toml", "ini", "cfg", "conf", "env", "properties",
        "md", "markdown", "tex", "bib", "log", "gitignore", "gitattributes", "editorconfig", "dockerfile", "makefile", "cmake",
        "srt", "vtt", "ass", "ssa", "sub", "lrc", "m3u", "m3u8", "pls", "cue", "ics", "eml", "pem", "crt", "cer", "csr",
        "obj", "mtl", "gltf", "dae", "stl", "patch", "diff",
    )

    private val textNames = setOf("dockerfile", "makefile", "license", "readme", "changelog", "gemfile", "procfile")

    fun extensionOf(name: String): String =
        name.substringAfterLast('.', missingDelimiterValue = "").lowercase()

    fun kindOf(name: String, isDirectory: Boolean): FileKind {
        if (isDirectory) return FileKind.Folder
        val lower = name.lowercase()
        if (lower.endsWith(".tar.zst") || lower.endsWith(".tar.lz4") || lower.endsWith(".tar.lzma") || lower.endsWith(".tar.lz") || lower.endsWith(".tar.z")) return FileKind.Archive
        val ext = extensionOf(name)
        return when (ext) {
            in image -> FileKind.Image
            in video -> FileKind.Video
            in audio -> FileKind.Audio
            in document -> FileKind.Document
            in archive -> FileKind.Archive
            in apk -> FileKind.Apk
            in contact -> FileKind.Contact
            in code -> FileKind.Code
            else -> if (lower.substringAfterLast('/') in textNames) FileKind.Code else FileKind.Other
        }
    }

    fun isPlayable(name: String): Boolean = extensionOf(name).let { it in playableAudio || it in playableVideo }

    fun extensionsOf(kind: FileKind): Set<String> = when (kind) {
        FileKind.Image -> image
        FileKind.Video -> video
        FileKind.Audio -> audio
        FileKind.Document -> document
        FileKind.Archive -> archive
        FileKind.Apk -> apk
        FileKind.Code -> code
        FileKind.Contact -> contact
        else -> emptySet()
    }
}
