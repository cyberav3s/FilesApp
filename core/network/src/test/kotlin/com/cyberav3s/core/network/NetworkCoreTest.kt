package com.cyberav3s.core.network

import com.cyberav3s.core.network.client.SftpFileSystem
import com.cyberav3s.core.network.client.WebDavFileSystem
import com.cyberav3s.core.network.client.WebDavXml
import java.io.ByteArrayOutputStream
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PathsAndFingerprintTest {
    @Test fun paths() {
        assertEquals("/", normalizePath(""))
        assertEquals("/a/b", normalizePath("a//b/./"))
        assertEquals("/a/b c", childPath("/a/", "b c"))
        assertEquals("/a", parentPath("/a/b"))
        assertEquals("/", parentPath("/a"))
        assertEquals("b", nameOf("/a/b/"))
    }

    @Test fun opensshFingerprintFormat() {
        assertEquals("SHA256:ungWv48Bz+pBQUDeXa4iI7ADYaOWF3qctBD/YfIAFa0", SftpFileSystem.fingerprintOf("abc".toByteArray()))
    }
}

class WebDavXmlTest {
    private val body = """<?xml version="1.0"?>
<d:multistatus xmlns:d="DAV:">
  <d:response><d:href>/dav/My%20Files/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
  <d:response><d:href>https://cloud.example.com/dav/My%20Files/Report%2B2026.pdf</d:href>
    <d:propstat><d:prop><d:resourcetype/><d:getcontentlength>2048</d:getcontentlength><d:getlastmodified>Wed, 11 Nov 2026 10:00:00 GMT</d:getlastmodified></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
    <d:propstat><d:prop><d:quota/></d:prop><d:status>HTTP/1.1 404 Not Found</d:status></d:propstat></d:response>
  <d:response><d:href>/dav/My%20Files/Photos/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
</d:multistatus>"""

    @Test fun parsesEntries() {
        val e = WebDavXml.parseMultistatus(body.byteInputStream())
        assertEquals(3, e.size)
        assertEquals("/dav/My Files", e[0].path)
        val pdf = e[1]
        assertEquals("Report+2026.pdf", pdf.name)
        assertEquals("/dav/My Files/Report+2026.pdf", pdf.path)
        assertEquals(2048L, pdf.sizeBytes)
        assertFalse(pdf.isDirectory)
        assertEquals(1794391200000L, pdf.modifiedMillis)
        assertTrue(e[2].isDirectory)
    }

    @Test(expected = Exception::class)
    fun rejectsDoctype() { WebDavXml.parseMultistatus("""<?xml version="1.0"?><!DOCTYPE x [<!ENTITY e SYSTEM "file:///etc/passwd">]><x>&e;</x>""".byteInputStream()) }
}

class WebDavFileSystemTest {
    private val server = MockWebServer().apply { start() }
    private fun fs(): WebDavFileSystem {
        val s = NetworkServer(protocol = Protocol.WebDav, name = "t", host = server.hostName, port = server.port, path = "/dav", username = "me")
        return WebDavFileSystem(s, ServerCredentials(password = "pw"), server.url("/")).also { server.enqueue(MockResponse().setResponseCode(207).setBody(EMPTY)); it.connect() }
    }

    @After fun tearDown() { server.shutdown() }

    @Test fun listSendsDepthOneAndAuth() {
        val f = fs(); server.takeRequest()
        server.enqueue(MockResponse().setResponseCode(207).setBody(LISTING))
        val entries = f.list("/dav")
        val req = server.takeRequest()
        assertEquals("PROPFIND", req.method)
        assertEquals("1", req.getHeader("Depth"))
        assertTrue(req.getHeader("Authorization")!!.startsWith("Basic "))
        assertEquals(listOf("a.txt"), entries.map { it.name })
    }

    @Test fun uploadAndDownloadRoundTrip() {
        val f = fs(); server.takeRequest()
        server.enqueue(MockResponse().setResponseCode(201))
        f.upload("hello".byteInputStream(), 5, "/dav/new file.txt", {}, {})
        val put = server.takeRequest()
        assertEquals("PUT", put.method); assertEquals("/dav/new%20file.txt", put.path); assertEquals("hello", put.body.readUtf8())
        server.enqueue(MockResponse().setBody("hello"))
        val out = ByteArrayOutputStream(); f.download("/dav/new file.txt", out, {}, {})
        assertEquals("hello", out.toString())
    }

    @Test(expected = RemoteException.AuthFailed::class)
    fun unauthorizedMapsToAuthFailed() {
        val f = fs(); server.takeRequest()
        server.enqueue(MockResponse().setResponseCode(401)); f.list("/dav")
    }

    @Test fun moveUsesDestinationWithoutOverwrite() {
        val f = fs(); server.takeRequest()
        server.enqueue(MockResponse().setResponseCode(201)); f.rename("/dav/a.txt", "/dav/b.txt")
        val r = server.takeRequest()
        assertEquals("MOVE", r.method); assertEquals("F", r.getHeader("Overwrite")); assertTrue(r.getHeader("Destination")!!.endsWith("/dav/b.txt"))
    }

    private companion object {
        const val EMPTY = """<?xml version="1.0"?><d:multistatus xmlns:d="DAV:"/>"""
        const val LISTING = """<?xml version="1.0"?><d:multistatus xmlns:d="DAV:">
<d:response><d:href>/dav/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
<d:response><d:href>/dav/a.txt</d:href><d:propstat><d:prop><d:resourcetype/><d:getcontentlength>3</d:getcontentlength></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
</d:multistatus>"""
    }
}
