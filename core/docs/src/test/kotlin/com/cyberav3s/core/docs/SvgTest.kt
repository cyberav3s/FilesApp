package com.cyberav3s.core.docs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SvgTest {
    private val logo = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 240 240">
<defs><linearGradient id="g"><stop offset="0" stop-color="#db2777"/><stop offset="1" stop-color="#2563eb"/></linearGradient></defs>
<circle cx="120" cy="120" r="120" fill="url(#g)"/><rect x="65" y="65" width="110" height="110" rx="24" fill="#fff"/></svg>"""

    @Test fun detailsLikeFigmaV6() {
        val info = SvgDocument.parse(logo).info
        assertEquals(listOf(0f, 0f, 240f, 240f), info.viewBox)
        assertEquals(2, info.shapeCount)
        assertEquals(1, info.gradientCount)
        assertFalse(info.hasScripts)
        assertFalse(info.animated)
        assertEquals(1f, info.aspect)
    }

    @Test fun scriptsAreDetectedAndStripped() {
        val evil = """<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="10" height="20" onload="alert(1)">
<script>alert(2)</script><a xlink:href="javascript:alert(3)"><rect width="5" height="5" onclick="x()"/></a>
<foreignObject><div xmlns="http://www.w3.org/1999/xhtml">hi</div></foreignObject></svg>"""
        val svg = SvgDocument.parse(evil)
        assertTrue(svg.info.hasScripts)
        val clean = svg.sanitized()
        listOf("<script", "onload", "onclick", "javascript:", "foreignObject").forEach { assertFalse("still has $it: $clean", it in clean) }
        assertTrue("viewBox added from width/height", "viewBox=\"0 0 10 20\"" in clean)
        assertEquals(0.5f, svg.info.aspect)
    }

    @Test fun animationDurations() {
        val a = """<svg xmlns="http://www.w3.org/2000/svg"><circle r="5"><animate attributeName="r" dur="1.5s" begin="500ms" repeatCount="indefinite"/></circle></svg>"""
        val info = SvgDocument.parse(a).info
        assertTrue(info.animated)
        assertEquals(2f, info.animationSeconds, 0.001f)
        assertEquals(90f, SvgDocument.parseDuration("0:01:30")!!, 0.001f)
    }

    @Test(expected = InvalidSvgException::class) fun brokenMarkup() { SvgDocument.parse("<svg><g></svg>") }

    @Test(expected = InvalidSvgException::class) fun notAnSvg() { SvgDocument.parse("<html/>") }

    @Test fun externalEntitiesAreNotResolved() {
        val xxe = """<?xml version="1.0"?><!DOCTYPE svg [<!ENTITY x SYSTEM "file:///etc/passwd">]><svg xmlns="http://www.w3.org/2000/svg"><text>&x;</text></svg>"""
        val clean = runCatching { SvgDocument.parse(xxe).sanitized() }.getOrDefault("")
        assertFalse("root:" in clean)
    }
}
