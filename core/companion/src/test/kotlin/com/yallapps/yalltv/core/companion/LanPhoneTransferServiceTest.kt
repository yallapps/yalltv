package com.yallapps.yalltv.core.companion

import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.core.testing.FakeSourceRepository
import com.yallapps.yalltv.domain.model.AddSourceError
import com.yallapps.yalltv.domain.model.AddSourceRequest
import com.yallapps.yalltv.domain.model.AddSourceResult
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder

class LanPhoneTransferServiceTest {

    private val sources = FakeSourceRepository()
    private val service = LanPhoneTransferService(sources, Clock { 1_000L }, Dispatchers.IO) { InetAddress.getLoopbackAddress() }

    @After
    fun tearDown() = service.stop()

    private fun get(url: String, language: String? = null): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        language?.let { c.setRequestProperty("Accept-Language", it) }
        val code = c.responseCode
        val body = (if (code < 400) c.inputStream else c.errorStream).bufferedReader().readText()
        return code to body
    }

    private fun post(url: String, fields: Map<String, String>): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        val body = fields.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
        c.outputStream.use { it.write(body.toByteArray()) }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream).bufferedReader().readText()
        return code to text
    }

    @Test
    fun phoneAddsAnM3uSourceAndTheSessionCloses() = runBlocking {
        val session = service.start()!!
        val added = async(start = CoroutineStart.UNDISPATCHED) { withTimeout(5_000) { service.added.first() } }
        val base = session.url.substringBefore("/?")
        val key = session.url.substringAfter("k=")

        val (code, page) = get(session.url)
        assertEquals(200, code)
        assertTrue(page.contains("Send a source to YallTV"))

        val (postCode, done) = post("$base/add?k=$key", mapOf("type" to "m3u", "name" to "Living room", "url" to "https://example.invalid/list.m3u"))
        assertEquals(200, postCode)
        assertTrue(done.contains("Sent!"))
        assertEquals(1L, added.await())
        assertEquals(AddSourceRequest.M3uUrl("Living room", "https://example.invalid/list.m3u"), sources.addRequests.single())

        // One-time: the page is gone once a source was added.
        var closed = false
        repeat(50) {
            if (!closed) {
                closed = runCatching { get(session.url) }.isFailure
                if (!closed) Thread.sleep(100)
            }
        }
        assertTrue(closed)
    }

    @Test
    fun wrongKeyIsRefusedAndNothingIsAdded() = runBlocking {
        val session = service.start()!!
        val base = session.url.substringBefore("/?")
        val (code, page) = get("$base/?k=wrong", language = "fr-FR,fr;q=0.9")
        assertEquals(403, code)
        assertTrue(page.contains("Ce lien a expiré"))
        val (postCode, _) = post("$base/add?k=wrong", mapOf("type" to "m3u", "name" to "x", "url" to "https://example.invalid/a.m3u"))
        assertEquals(403, postCode)
        assertTrue(sources.addRequests.isEmpty())
    }

    @Test
    fun invalidSourceShowsTheErrorAndKeepsTheSessionOpen() = runBlocking {
        sources.nextAddResult = AddSourceResult.Invalid(AddSourceError.AUTHENTICATION_FAILED)
        val session = service.start()!!
        val base = session.url.substringBefore("/?")
        val key = session.url.substringAfter("k=")
        val (code, page) = post("$base/add?k=$key", mapOf("type" to "xtream", "name" to "Box", "server" to "http://provider.example:8080", "username" to "u", "password" to "secret"))
        assertEquals(400, code)
        assertTrue(page.contains("refused this username or password"))
        assertFalse("the password is never echoed back", page.contains("secret"))
        assertEquals(200, get(session.url).first) // still open for a retry
    }

    @Test
    fun noLocalNetworkMeansNoSession() = runBlocking {
        val offline = LanPhoneTransferService(sources, Clock { 0L }, Dispatchers.IO) { null }
        assertNull(offline.start())
    }

    @Test
    fun formMappingNeedsEveryFieldOfTheChosenType() {
        assertNull(formToRequest(mapOf("type" to "m3u", "name" to "a")))
        assertNull(formToRequest(mapOf("type" to "xtream", "name" to "a", "server" to "http://s", "username" to "u")))
        assertNull(formToRequest(mapOf("type" to "other")))
        assertEquals(AddSourceRequest.M3uUrl("a", "http://x/y.m3u"), formToRequest(mapOf("type" to "m3u", "name" to " a ", "url" to " http://x/y.m3u ")))
    }

    @Test
    fun requestParserRejectsOversizedBodiesAndDecodesForms() {
        val big = "POST /add?k=a HTTP/1.1\r\nContent-Length: ${LocalHttp.MAX_BODY_BYTES + 1}\r\n\r\n"
        assertNull(LocalHttp.read(ByteArrayInputStream(big.toByteArray())))
        val ok = "POST /add?k=a%2Bb HTTP/1.1\r\nContent-Length: 16\r\n\r\nname=a+b&url=%3A"
        val request = LocalHttp.read(ByteArrayInputStream(ok.toByteArray()))!!
        assertEquals("a+b", request.query["k"])
        assertEquals(mapOf("name" to "a b", "url" to ":"), request.form())
    }

    @Test
    fun htmlIsEscaped() {
        assertEquals("&lt;b&gt;&quot;x&quot; &amp; &#39;y&#39;", CompanionPage.escape("<b>\"x\" & 'y'"))
    }
}
