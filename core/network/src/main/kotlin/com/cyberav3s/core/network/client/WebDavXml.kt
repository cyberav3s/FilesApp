package com.cyberav3s.core.network.client

import com.cyberav3s.core.network.RemoteEntry
import com.cyberav3s.core.network.nameOf
import com.cyberav3s.core.network.normalizePath
import java.io.InputStream
import java.net.URI
import java.net.URLDecoder
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

internal object WebDavXml {
    private const val DAV = "DAV:"

    fun parseMultistatus(input: InputStream): List<RemoteEntry> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            isExpandEntityReferences = false
        }
        val doc = factory.newDocumentBuilder().parse(input)
        val responses = doc.getElementsByTagNameNS(DAV, "response")
        return (0 until responses.length).mapNotNull { i ->
            val r = responses.item(i) as Element
            val href = r.child("href")?.textContent?.trim() ?: return@mapNotNull null
            val prop = r.children("propstat").firstOrNull { it.child("status")?.textContent?.contains(" 200") != false }?.child("prop")
            val isDir = prop?.child("resourcetype")?.child("collection") != null
            val size = prop?.child("getcontentlength")?.textContent?.trim()?.toLongOrNull() ?: 0L
            val modified = prop?.child("getlastmodified")?.textContent?.trim()?.let(::parseDate) ?: 0L
            val path = hrefToPath(href)
            RemoteEntry(nameOf(path), path, isDir, size, modified)
        }
    }

    fun hrefToPath(href: String): String {
        val raw = runCatching { URI(href).rawPath }.getOrNull() ?: href
        return normalizePath(raw.split('/').joinToString("/") { URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") })
    }

    private fun parseDate(s: String): Long? = runCatching { ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()

    private fun Element.children(local: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.namespaceURI == DAV && it.localName == local }

    private fun Element.child(local: String): Element? = children(local).firstOrNull()
}
