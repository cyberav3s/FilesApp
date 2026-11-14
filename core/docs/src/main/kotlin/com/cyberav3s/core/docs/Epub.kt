package com.cyberav3s.core.docs

import java.io.File
import java.util.zip.ZipFile
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

data class EpubChapter(val title: String, val file: File)
data class EpubBook(val title: String, val chapters: List<EpubChapter>, val toc: List<EpubChapter>)

object EpubReader {
    fun open(epub: File, cacheDir: File): EpubBook {
        cacheDir.mkdirs()
        val root = cacheDir.canonicalFile
        ZipFile(epub).use { zip ->
            for (e in zip.entries()) {
                val out = File(root, e.name).canonicalFile
                if (!out.path.startsWith(root.path + File.separator)) continue
                if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); zip.getInputStream(e).use { i -> out.outputStream().use { o -> i.copyTo(o) } } }
            }
        }
        fun sax(f: File, h: DefaultHandler) = f.inputStream().use { SAXParserFactory.newInstance().apply { isNamespaceAware = false }.newSAXParser().parse(it, h) }

        var opfPath = ""
        sax(File(root, "META-INF/container.xml"), object : DefaultHandler() { override fun startElement(u: String?, l: String?, q: String, a: Attributes) { if (q == "rootfile" && opfPath.isEmpty()) opfPath = a.getValue("full-path").orEmpty() } })
        val opf = File(root, opfPath); val base = opf.parentFile ?: root
        var title = epub.nameWithoutExtension
        val manifest = LinkedHashMap<String, Pair<String, String?>>()
        val spineIds = ArrayList<String>(); var ncxId: String? = null
        sax(opf, object : DefaultHandler() {
            var inTitle = false
            override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
                when (q) {
                    "dc:title" -> inTitle = true
                    "item" -> manifest[a.getValue("id").orEmpty()] = a.getValue("href").orEmpty() to a.getValue("properties")
                    "spine" -> ncxId = a.getValue("toc")
                    "itemref" -> a.getValue("idref")?.let { spineIds += it }
                }
            }
            override fun characters(ch: CharArray, s: Int, len: Int) { if (inTitle) title = String(ch, s, len).trim().ifEmpty { title } }
            override fun endElement(u: String?, l: String?, q: String) { if (q == "dc:title") inTitle = false }
        })
        fun resolve(href: String, from: File = base) = File(from, java.net.URLDecoder.decode(href.substringBefore('#'), "UTF-8")).canonicalFile

        val labels = LinkedHashMap<File, String>()
        val navItem = manifest.values.firstOrNull { it.second?.contains("nav") == true }
        val ncxItem = ncxId?.let { manifest[it] } ?: manifest.values.firstOrNull { it.first.endsWith(".ncx") }
        runCatching {
            if (navItem != null) {
                val navFile = resolve(navItem.first)
                sax(navFile, object : DefaultHandler() {
                    var href: String? = null; val sb = StringBuilder()
                    override fun startElement(u: String?, l: String?, q: String, a: Attributes) { if (q == "a") { href = a.getValue("href"); sb.setLength(0) } }
                    override fun characters(ch: CharArray, s: Int, len: Int) { if (href != null) sb.append(ch, s, len) }
                    override fun endElement(u: String?, l: String?, q: String) { if (q == "a" && href != null) { labels.putIfAbsent(resolve(href!!, navFile.parentFile ?: base), sb.toString().trim()); href = null } }
                })
            } else if (ncxItem != null) {
                val ncx = resolve(ncxItem.first)
                sax(ncx, object : DefaultHandler() {
                    var inText = false; val sb = StringBuilder(); var label = ""
                    override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
                        when (q) { "navPoint" -> label = ""; "text" -> { inText = true; sb.setLength(0) }; "content" -> a.getValue("src")?.let { labels.putIfAbsent(resolve(it, ncx.parentFile ?: base), label) } }
                    }
                    override fun characters(ch: CharArray, s: Int, len: Int) { if (inText) sb.append(ch, s, len) }
                    override fun endElement(u: String?, l: String?, q: String) { if (q == "text") { inText = false; label = sb.toString().trim() } }
                })
            }
        }
        val chapters = spineIds.mapNotNull { manifest[it]?.first }.mapIndexed { i, href -> val f = resolve(href); EpubChapter(labels[f]?.ifBlank { null } ?: "Chapter ${i + 1}", f) }
        val toc = labels.map { (f, t) -> EpubChapter(t.ifBlank { f.nameWithoutExtension }, f) }.ifEmpty { chapters }
        return EpubBook(title, chapters, toc)
    }
}
