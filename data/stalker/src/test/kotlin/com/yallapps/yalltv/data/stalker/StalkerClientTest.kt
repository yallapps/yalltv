package com.yallapps.yalltv.data.stalker

import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class StalkerClientTest {

    private lateinit var server: MockWebServer
    private val requests = mutableListOf<RecordedRequest>()
    private var registeredMac = "00:1A:79:12:34:56"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.requestUrl!!.encodedPath
                if (path != "/stalker_portal/server/load.php") return MockResponse().setResponseCode(404)
                val known = request.getHeader("Cookie").orEmpty().contains("mac=$registeredMac")
                val body = when (request.requestUrl!!.queryParameter("action")) {
                    "handshake" -> """{"js":{"token":"T0KEN"}}"""
                    "get_profile" -> if (known) """{"js":{"id":"42","status":0}}""" else """{"js":{"status":2,"msg":"not registered"}}"""
                    "get_main_info" -> """{"js":{"end_date":"2027-01-31 00:00:00"}}"""
                    "get_genres" -> """{"js":[{"id":"*","title":"All"},{"id":"3","title":"News"}]}"""
                    "get_all_channels" -> """{"js":{"data":[
                        {"id":"1","name":"Synthetic News","number":"5","cmd":"ffmpeg http://example.invalid/ch/1","tv_genre_id":"3","logo":"http://example.invalid/1.png","xmltv_id":"news.syn"},
                        {"id":"2","name":"","cmd":"ffmpeg http://example.invalid/ch/2"},
                        {"id":"3","name":"No command"}
                    ]}}"""
                    "create_link" -> """{"js":{"cmd":"ffmpeg http://example.invalid/live/1?token=abc"}}"""
                    else -> "{}"
                }
                return MockResponse().setBody(body)
            }
        }
        server.start()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun newClient() = StalkerClient(OkHttpClient(), UnconfinedTestDispatcher())

    @Test
    fun `finds the endpoint, authenticates the MAC and reads channels`() = runTest {
        val client = newClient()
        val credentials = StalkerCredentials(server.url("/c/").toString(), "00-1a-79-12-34-56")

        val account = client.authenticate(credentials)
        assertTrue(account.expiresAtEpochMillis!! > 0)
        assertEquals(listOf(StalkerGenre("3", "News")), client.genres(credentials))

        val channels = client.channels(credentials)
        assertEquals(listOf("Synthetic News"), channels.map { it.name })
        assertEquals(5, channels.single().number)
        assertEquals("news.syn", channels.single().xmltvId)
        assertEquals("http://example.invalid/live/1?token=abc", client.createLink(credentials, channels.single().cmd))

        val profile = requests.first { it.requestUrl!!.queryParameter("action") == "get_profile" }
        assertEquals("Bearer T0KEN", profile.getHeader("Authorization"))
        assertTrue(profile.getHeader("Cookie")!!.contains("mac=00:1A:79:12:34:56"))
    }

    @Test
    fun `rejects unknown and malformed MAC addresses`() = runTest {
        val client = newClient()
        try {
            client.authenticate(StalkerCredentials(server.url("/c/").toString(), "00:1A:79:00:00:00"))
            fail()
        } catch (e: StalkerException) {
            assertEquals(StalkerErrorKind.AUTHENTICATION_FAILED, e.kind)
        }
        try {
            client.authenticate(StalkerCredentials(server.url("/c/").toString(), "not-a-mac"))
            fail()
        } catch (e: StalkerException) {
            assertEquals(StalkerErrorKind.INVALID_MAC, e.kind)
        }
    }

    @Test
    fun `normalizes addresses`() {
        assertEquals("00:1A:79:AB:CD:EF", StalkerClient.normalizeMac("001a79abcdef"))
        assertNull(StalkerClient.normalizeMac("00:1A:79:AB:CD"))
        assertEquals("http://portal.example.invalid:8080/", StalkerClient.normalizePortalUrl("portal.example.invalid:8080/c/"))
        assertEquals("http://h.invalid/stalker_portal/", StalkerClient.normalizePortalUrl("http://h.invalid/stalker_portal/c/"))
        assertEquals("http://h.invalid/x", StalkerClient.streamUrlOf("ffrt http://h.invalid/x"))
    }
}
