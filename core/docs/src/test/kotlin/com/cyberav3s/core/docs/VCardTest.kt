package com.cyberav3s.core.docs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VCardTest {

    @Test fun `reads 3_0 with folding, types and escapes`() {
        val f = VCard.parse(
            "BEGIN:VCARD\r\nVERSION:3.0\r\nN:Kapoor;Aanya;;;\r\nFN:Aanya Kapoor\r\nORG:Northwind;Design\r\n" +
                "TEL;TYPE=CELL:+91 98200 11223\r\nTEL;TYPE=WORK,VOICE:022 4000 1000\r\nEMAIL;TYPE=INTERNET,WORK:aanya@northwind.example\r\n" +
                "ADR;TYPE=HOME:;;12 Marine Dr;Mumbai;MH;400020;India\r\nBDAY:1994-03-18\r\nNOTE:Met at the\\, conference\\nBring slides\r\n" +
                "URL:https://exam\r\n ple.com\r\nEND:VCARD\r\n",
        )
        assertEquals(VCardVersion.V30, f.version)
        assertFalse(f.isCorrupt)
        val c = f.contacts.single()
        assertEquals("Aanya Kapoor", c.displayName)
        assertEquals("AK", c.initials)
        assertEquals(listOf(Labeled("+91 98200 11223", "mobile"), Labeled("022 4000 1000", "work")), c.phones)
        assertEquals("work", c.emails.single().type)
        assertEquals("12 Marine Dr, Mumbai, MH, 400020, India", c.addresses.single().value)
        assertEquals("Northwind · Design", c.organization)
        assertEquals("Met at the, conference\nBring slides", c.note)
        assertEquals(listOf("https://example.com"), c.urls)
        assertEquals(Triple(1994, 3, 18), c.birthdayParts())
    }

    @Test fun `reads 2_1 quoted printable and bare types`() {
        val f = VCard.parse(
            "BEGIN:VCARD\nVERSION:2.1\nN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:M=C3=BCller;J=C3=BCrgen\n" +
                "TEL;CELL;PREF:0176 1234567\nNOTE;ENCODING=QUOTED-PRINTABLE:line one=0D=0A=\nline two\nEND:VCARD\n",
        )
        val c = f.contacts.single()
        assertEquals(VCardVersion.V21, f.version)
        assertEquals("Jürgen Müller", c.displayName)
        assertEquals("mobile", c.phones.single().type)
        assertEquals("line one\r\nline two", c.note)
    }

    @Test fun `reads 4_0 uri values and apple labels`() {
        val c = VCard.parse(
            "BEGIN:VCARD\nVERSION:4.0\nFN:Leo\nTEL;VALUE=uri;TYPE=\"voice,home\":tel:+1-555-0100\n" +
                "item1.TEL:+1 555 0199\nitem1.X-ABLABEL:_\$!<Assistant>!\$_\nBDAY:--0412\nEND:VCARD",
        ).contacts.single()
        assertEquals(listOf(Labeled("+1-555-0100", "home"), Labeled("+1 555 0199", "assistant")), c.phones)
        assertEquals(Triple(null, 4, 12), c.birthdayParts())
    }

    @Test fun `damaged cards are counted, readable ones kept`() {
        val f = VCard.parse("BEGIN:VCARD\nVERSION:3.0\nFN:Ok One\nEND:VCARD\nBEGIN:VCARD\nVERSION:3.0\nEND:VCARD\nBEGIN:VCARD\nFN:Cut off\nTEL:123")
        assertEquals(listOf("Ok One", "Cut off"), f.contacts.map { it.displayName })
        assertEquals(2, f.broken)
        assertTrue(f.isCorrupt)
    }

    @Test(expected = InvalidVCardException::class) fun `not a vcard`() { VCard.parse("hello\nworld") }

    @Test fun `round trips every version`() {
        val c = VContact(
            "Zoë O'Neil", StructuredName("O'Neil", "Zoë"), listOf(Labeled("+44 20 7946 0000", "mobile"), Labeled("020 1", "work")),
            listOf(Labeled("zoe@example.com", "home")), listOf(Labeled("1 High St; Flat 2", "home")), "Acme, Ltd", "CTO",
            "1988-11-02", "Line 1\nLine 2 with a much longer tail so that the folding logic has to kick in at some point, really", listOf("https://acme.example"),
            byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3), "uid-1",
        )
        for (v in VCardVersion.entries) {
            val text = VCard.write(listOf(c), v)
            text.split("\r\n").forEach { assertTrue("line too long in $v: $it", it.toByteArray().size <= 76 || it.contains("QUOTED")) }
            val back = VCard.parse(text)
            assertEquals(v, back.version)
            assertEquals("$v", c, back.contacts.single())
        }
    }

    @Test fun `duplicate detection and merge`() {
        val a = VContact("Sam Lee", phones = listOf(Labeled("+1 (555) 010-2000", "mobile")))
        val b = VContact("Samuel", phones = listOf(Labeled("555 010 2000", "work")), emails = listOf(Labeled("s@x.io")))
        assertTrue(a.sameAs(b))
        val m = a.mergedWith(b)
        assertEquals(1, m.phones.size)
        assertEquals("s@x.io", m.emails.single().value)
        assertFalse(a.sameAs(VContact("Other")))
        assertNull(VContact("x", birthday = "garbage").birthdayParts())
    }
}
