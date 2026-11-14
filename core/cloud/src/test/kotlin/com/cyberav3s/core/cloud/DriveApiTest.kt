package com.cyberav3s.core.cloud

import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveApiTest {
    private val server = MockWebServer().apply { start() }
    private var tokens = mutableListOf("t1", "t2")
    private val invalidated = mutableListOf<String>()
    private val api = DriveApi(token = { tokens.first() }, onUnauthorized = { invalidated += it; tokens.removeAt(0) }, base = server.url("/"))

    @After fun tearDown() = server.shutdown()

    @Test fun listFollowsPagesAndQueriesTheFolder() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"files":[{"id":"a","name":"Docs","mimeType":"application/vnd.google-apps.folder"}],"nextPageToken":"p2"}"""))
        server.enqueue(MockResponse().setBody("""{"files":[{"id":"b","name":"x.pdf","mimeType":"application/pdf","size":"42","modifiedTime":"2026-11-11T10:00:00Z"}]}"""))
        val items = api.list("root")
        assertEquals(listOf("Docs", "x.pdf"), items.map { it.name })
        assertTrue(items[0].isFolder)
        assertEquals(42L, items[1].sizeBytes)
        assertEquals(1794391200000L, items[1].modifiedMillis)
        val first = server.takeRequest()
        assertEquals("'root' in parents and trashed = false", first.requestUrl!!.queryParameter("q"))
        assertEquals("Bearer t1", first.getHeader("Authorization"))
        assertEquals("p2", server.takeRequest().requestUrl!!.queryParameter("pageToken"))
    }

    @Test fun googleDocsAreExportedAsOffice() = runBlocking {
        server.enqueue(MockResponse().setBody("docx-bytes"))
        val doc = DriveItem("d1", "Plan", "application/vnd.google-apps.document", 0, 0)
        val out = ByteArrayOutputStream()
        api.download(doc, out, {}, {})
        val r = server.takeRequest()
        assertTrue(r.path!!.startsWith("/drive/v3/files/d1/export"))
        assertEquals(DriveExport.Doc.exportMime, r.requestUrl!!.queryParameter("mimeType"))
        assertEquals("Plan.docx", doc.localName)
        assertEquals("docx-bytes", out.toString())
    }

    @Test fun expiredTokenIsRefreshedOnce() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setBody("""{"files":[]}"""))
        api.list("root")
        assertEquals(listOf("t1"), invalidated)
        server.takeRequest()
        assertEquals("Bearer t2", server.takeRequest().getHeader("Authorization"))
    }

    @Test(expected = DriveException.QuotaExceeded::class)
    fun fullDriveIsReported() = runBlocking<Unit> {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}"""))
        api.createFolder("root", "x")
    }

    @Test fun uploadUsesResumableSession() = runBlocking {
        server.enqueue(MockResponse().setHeader("Location", server.url("/upload/session/1").toString()))
        server.enqueue(MockResponse().setBody("""{"id":"n","name":"a.txt","mimeType":"text/plain","size":"5"}"""))
        val item = api.upload("root", "a.txt", "text/plain", 5, "hello".byteInputStream(), {}, {})
        assertEquals("n", item.id)
        val start = server.takeRequest()
        assertEquals("resumable", start.requestUrl!!.queryParameter("uploadType"))
        assertTrue(start.body.readUtf8().contains("\"parents\":[\"root\"]"))
        val put = server.takeRequest()
        assertEquals("PUT", put.method); assertEquals("hello", put.body.readUtf8())
    }

    @Test fun deleteMovesToTrash() = runBlocking {
        server.enqueue(MockResponse().setBody("{}"))
        api.trash("f1")
        val r = server.takeRequest()
        assertEquals("PATCH", r.method); assertEquals("""{"trashed":true}""", r.body.readUtf8())
    }
}
