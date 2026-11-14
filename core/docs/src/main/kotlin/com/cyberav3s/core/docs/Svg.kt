package com.cyberav3s.core.docs

import java.io.StringWriter
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node

data class SvgInfo(
    val width: Float?,
    val height: Float?,
    val viewBox: List<Float>?,
    val shapeCount: Int,
    val gradientCount: Int,
    val hasScripts: Boolean,
    val animated: Boolean,
    val animationSeconds: Float,
) {
    val aspect: Float get() = when {
        width != null && height != null && height > 0 -> width / height
        viewBox != null && viewBox[3] > 0 -> viewBox[2] / viewBox[3]
        else -> 1f
    }
}

class InvalidSvgException(message: String, cause: Throwable? = null) : Exception(message, cause)

class SvgDocument private constructor(private val doc: Document) {
    val info: SvgInfo = analyze()

    fun sanitized(): String {
        val copy = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().newDocument()
        val root = copy.importNode(doc.documentElement, true) as Element
        copy.appendChild(root)
        strip(root)
        if (!root.hasAttribute("viewBox")) {
            val w = dimension(root.getAttribute("width")); val h = dimension(root.getAttribute("height"))
            if (w != null && h != null) root.setAttribute("viewBox", "0 0 ${fmt(w)} ${fmt(h)}")
        }
        val out = StringWriter()
        TransformerFactory.newInstance().newTransformer().apply { setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes") }
            .transform(DOMSource(root), StreamResult(out))
        var text = out.toString()
        val open = Regex("<(?:[A-Za-z_][\\w.-]*:)?svg\\b").find(text)
        if (open != null && !Regex("\\sxmlns\\s*=").containsMatchIn(text.substring(open.range.first, text.indexOf('>', open.range.first).let { if (it < 0) text.length else it }))) {
            text = text.substring(0, open.range.last + 1) + " xmlns=\"http://www.w3.org/2000/svg\"" + text.substring(open.range.last + 1)
        }
        if ("xlink:" in text && "xmlns:xlink" !in text && open != null) {
            text = text.substring(0, open.range.last + 1) + " xmlns:xlink=\"http://www.w3.org/1999/xlink\"" + text.substring(open.range.last + 1)
        }
        return text
    }

    private fun strip(e: Element) {
        val attrs = e.attributes
        for (i in attrs.length - 1 downTo 0) {
            val a = attrs.item(i)
            val name = a.nodeName.lowercase()
            if (name.startsWith("on") || (name.endsWith("href") && a.nodeValue.trim().lowercase().startsWith("javascript:"))) e.removeAttributeNode(a as org.w3c.dom.Attr)
        }
        var child = e.firstChild
        while (child != null) {
            val next = child.nextSibling
            if (child is Element) {
                val local = local(child)
                if (local == "script" || local == "foreignobject") e.removeChild(child) else strip(child)
            }
            child = next
        }
    }

    private fun analyze(): SvgInfo {
        val root = doc.documentElement
        var shapes = 0; var gradients = 0; var scripts = false; var animated = false; var longest = 0f
        fun walk(e: Element) {
            when (local(e)) {
                in SHAPES -> shapes++
                "lineargradient", "radialgradient" -> gradients++
                "script" -> scripts = true
                "animate", "animatetransform", "animatemotion", "set" -> {
                    animated = true
                    parseDuration(e.getAttribute("dur"))?.let { longest = maxOf(longest, it + (parseDuration(e.getAttribute("begin")) ?: 0f)) }
                }
                "style" -> if ("@keyframes" in e.textContent || "animation" in e.textContent) animated = true
            }
            val attrs = e.attributes
            for (i in 0 until attrs.length) {
                val a = attrs.item(i); val n = a.nodeName.lowercase()
                if (n.startsWith("on")) scripts = true
                if (n.endsWith("href") && a.nodeValue.trim().lowercase().startsWith("javascript:")) scripts = true
                if (n == "style" && "animation" in a.nodeValue) animated = true
            }
            var c = e.firstChild
            while (c != null) { if (c.nodeType == Node.ELEMENT_NODE) walk(c as Element); c = c.nextSibling }
        }
        walk(root)
        val vb = root.getAttribute("viewBox").trim().split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 4 }
        return SvgInfo(dimension(root.getAttribute("width")), dimension(root.getAttribute("height")), vb, shapes, gradients, scripts, animated, longest)
    }

    companion object {
        private val SHAPES = setOf("path", "rect", "circle", "ellipse", "line", "polyline", "polygon", "text", "image", "use")

        fun parse(text: String): SvgDocument {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                isExpandEntityReferences = false
                listOf(
                    "http://xml.org/sax/features/external-general-entities" to false,
                    "http://xml.org/sax/features/external-parameter-entities" to false,
                    "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false,
                ).forEach { (f, v) -> runCatching { setFeature(f, v) } }
                runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            }
            val doc = try {
                factory.newDocumentBuilder().apply { setEntityResolver { _, _ -> org.xml.sax.InputSource(java.io.StringReader("")) } }
                    .parse(org.xml.sax.InputSource(java.io.StringReader(text)))
            } catch (e: Exception) {
                throw InvalidSvgException(e.message ?: "Malformed SVG", e)
            }
            val rootEl = doc.documentElement ?: throw InvalidSvgException("Empty document")
            if (local(rootEl) != "svg") throw InvalidSvgException("Root element is <${doc.documentElement.nodeName}>, not <svg>")
            return SvgDocument(doc)
        }

        private fun local(e: Element) = (e.localName ?: e.nodeName.substringAfter(':')).lowercase()

        internal fun dimension(raw: String?): Float? {
            val s = raw?.trim().orEmpty()
            if (s.isEmpty() || s.endsWith("%")) return null
            return Regex("^[+-]?[0-9]*\\.?[0-9]+").find(s)?.value?.toFloatOrNull()
        }

        internal fun parseDuration(raw: String?): Float? {
            val s = raw?.trim().orEmpty()
            if (s.isEmpty() || s == "indefinite" || s == "media") return null
            return when {
                s.endsWith("ms") -> s.removeSuffix("ms").toFloatOrNull()?.div(1000f)
                s.endsWith("s") && !s.endsWith("ms") -> s.removeSuffix("s").toFloatOrNull()
                s.endsWith("min") -> s.removeSuffix("min").toFloatOrNull()?.times(60f)
                ':' in s -> s.split(':').fold(0f) { acc, p -> acc * 60 + (p.toFloatOrNull() ?: return null) }
                else -> s.toFloatOrNull()
            }
        }

        private fun fmt(f: Float) = if (f == f.toInt().toFloat()) f.toInt().toString() else f.toString()
    }
}
