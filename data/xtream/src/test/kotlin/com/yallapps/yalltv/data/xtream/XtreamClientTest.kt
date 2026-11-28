package com.yallapps.yalltv.data.xtream

import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Synthetic server responses only; mirrors the inconsistencies seen across Xtream-compatible panels. */
class XtreamClientTest {

    private lateinit var server: MockWebServer
    private lateinit var credentials: XtreamCredentials
    private val http = OkHttpClient.Builder().readTimeout(2, TimeUnit.SECONDS).build()

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        credentials = XtreamCredentials(server.url("/").toString(), "synthetic-user", "synthetic-pass")
    }

    @After
    fun tearDown() = server.shutdown()

    private fun client(scheduler: kotlinx.coroutines.test.TestCoroutineScheduler) =
        XtreamClient(http, UnconfinedTestDispatcher(scheduler))

    private fun enqueue(body: String, code: Int = 200) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    private suspend fun expectError(kind: XtreamErrorKind, block: suspend () -> Unit) {
        try {
            block()
            fail("Expected $kind")
        } catch (e: XtreamException) {
            assertEquals(kind, e.kind)
            assertFalse("Error message must not leak credentials", e.message.orEmpty().contains("synthetic-pass"))
        }
    }

    @Test
    fun `authenticates with string typed fields`() = runTest {
        enqueue(
            """{"user_info":{"auth":1,"status":"Active","exp_date":"1900000000","is_trial":"0","active_cons":"0",
            "max_connections":"2","allowed_output_formats":["m3u8","ts"]},"server_info":{"timezone":"UTC"}}""",
        )
        val account = client(testScheduler).authenticate(credentials)

        assertEquals("Active", account.status)
        assertEquals(1_900_000_000_000L, account.expiresAtEpochMillis)
        assertEquals(false, account.isTrial)
        assertEquals(2, account.maxConnections)
        assertEquals("m3u8", account.preferredLiveExtension)

        val request = server.takeRequest()
        assertEquals("/player_api.php", request.requestUrl!!.encodedPath)
        assertEquals("synthetic-user", request.requestUrl!!.queryParameter("username"))
        assertNull(request.requestUrl!!.queryParameter("action"))
    }

    @Test
    fun `numeric fields and null expiry are accepted`() = runTest {
        enqueue("""{"user_info":{"auth":"1","status":"Active","exp_date":null,"max_connections":1,"allowed_output_formats":["ts"]}}""")
        val account = client(testScheduler).authenticate(credentials)
        assertNull(account.expiresAtEpochMillis)
        assertEquals("ts", account.preferredLiveExtension)
    }

    @Test
    fun `authentication failures are typed`() = runTest {
        enqueue("""{"user_info":{"auth":0}}""")
        expectError(XtreamErrorKind.AUTHENTICATION_FAILED) { client(testScheduler).authenticate(credentials) }

        enqueue("", code = 403)
        expectError(XtreamErrorKind.AUTHENTICATION_FAILED) { client(testScheduler).authenticate(credentials) }

        enqueue("""{"user_info":{"auth":1,"status":"Expired"}}""")
        expectError(XtreamErrorKind.ACCOUNT_EXPIRED) { client(testScheduler).authenticate(credentials) }

        enqueue("""{"user_info":{"auth":1,"status":"Disabled"}}""")
        expectError(XtreamErrorKind.ACCOUNT_DISABLED) { client(testScheduler).authenticate(credentials) }
    }

    @Test
    fun `invalid responses and server errors are typed`() = runTest {
        enqueue("<html>Not an API</html>")
        expectError(XtreamErrorKind.INVALID_RESPONSE) { client(testScheduler).authenticate(credentials) }

        enqueue("", code = 200)
        expectError(XtreamErrorKind.INVALID_RESPONSE) { client(testScheduler).authenticate(credentials) }

        enqueue("oops", code = 500)
        expectError(XtreamErrorKind.HTTP_ERROR) { client(testScheduler).authenticate(credentials) }
    }

    @Test
    fun `unreachable server is a network error`() = runTest {
        val dead = XtreamCredentials("http://127.0.0.1:1", "u", "p")
        expectError(XtreamErrorKind.NETWORK) { client(testScheduler).authenticate(dead) }
    }

    @Test
    fun `categories accept arrays, objects and numeric ids`() = runTest {
        enqueue("""[{"category_id":"1","category_name":"News"},{"category_id":2,"category_name":" Sports "},{"category_name":"no id"}]""")
        assertEquals(
            listOf(XtreamCategory("1", "News"), XtreamCategory("2", "Sports")),
            client(testScheduler).liveCategories(credentials),
        )

        enqueue("""{"a":{"category_id":"9","category_name":"Kids"}}""")
        assertEquals(listOf(XtreamCategory("9", "Kids")), client(testScheduler).liveCategories(credentials))

        enqueue("[]")
        assertTrue(client(testScheduler).liveCategories(credentials).isEmpty())
    }

    @Test
    fun `live streams are streamed and malformed records skipped`() = runTest {
        enqueue(
            """[
              {"num":1,"name":"News","stream_id":"101","stream_icon":"https://example.invalid/n.png","category_id":"1","epg_channel_id":"news.ex"},
              {"num":"2","name":"Sport","stream_id":102,"stream_icon":"","category_id":null,"epg_channel_id":null},
              {"name":"No id"},
              {"stream_id":104,"name":"   "},
              "garbage"
            ]""",
        )
        val streams = mutableListOf<XtreamLiveStream>()
        var skipped = 0
        val delivered = client(testScheduler).forEachLiveStream(credentials, onSkipped = { skipped++ }) { streams += it }

        assertEquals(2, delivered)
        assertEquals(3, skipped)
        assertEquals(XtreamLiveStream(101, "News", "https://example.invalid/n.png", "1", "news.ex", 1), streams[0])
        assertEquals(XtreamLiveStream(102, "Sport", null, null, null, 2), streams[1])
        assertEquals("get_live_streams", server.takeRequest().requestUrl!!.queryParameter("action"))
    }

    @Test
    fun `empty or object answers for live streams yield nothing`() = runTest {
        enqueue("{}")
        assertEquals(0, client(testScheduler).forEachLiveStream(credentials) {})
        enqueue("")
        assertEquals(0, client(testScheduler).forEachLiveStream(credentials) {})
    }

    @Test
    fun `truncated stream list is an invalid response`() = runTest {
        enqueue("""[{"stream_id":1,"name":"A"},{"stream_id":2,"na""")
        expectError(XtreamErrorKind.INVALID_RESPONSE) { client(testScheduler).forEachLiveStream(credentials) {} }
    }

    @Test
    fun `builds encoded live stream urls`() {
        val url = XtreamClient(http).liveStreamUrl(
            XtreamCredentials("http://example.invalid:8080", "user name", "p/ss"),
            streamId = 42,
            extension = "m3u8",
        )
        assertEquals("http://example.invalid:8080/live/user%20name/p%2Fss/42.m3u8", url)
    }

    @Test
    fun `normalizes what users type as server url`() {
        assertEquals("http://example.invalid:8080", XtreamClient.normalizeServerUrl("example.invalid:8080"))
        assertEquals("https://example.invalid", XtreamClient.normalizeServerUrl(" https://example.invalid/ "))
        assertEquals(
            "http://example.invalid:8080",
            XtreamClient.normalizeServerUrl("http://example.invalid:8080/get.php?username=a&password=b&type=m3u_plus"),
        )
        assertEquals("http://example.invalid/panel", XtreamClient.normalizeServerUrl("http://example.invalid/panel/player_api.php"))
        assertNull(XtreamClient.normalizeServerUrl(""))
        assertNull(XtreamClient.normalizeServerUrl("not a url"))
        assertNull(XtreamClient.normalizeServerUrl("ftp://example.invalid"))
    }
}
