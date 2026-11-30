package com.yallapps.yalltv.data.jellyfin

import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class JellyfinClientTest {

    private lateinit var server: MockWebServer
    private val requests = mutableListOf<RecordedRequest>()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val url = request.requestUrl!!
                val authorized = request.getHeader("Authorization").orEmpty().contains("Token=\"T0K\"")
                return when {
                    url.encodedPath == "/Users/AuthenticateByName" -> if (request.body.readUtf8().contains("\"Pw\":\"good\"")) {
                        MockResponse().setBody("""{"AccessToken":"T0K","User":{"Id":"u1"}}""")
                    } else {
                        MockResponse().setResponseCode(401)
                    }
                    !authorized -> MockResponse().setResponseCode(401)
                    url.encodedPath == "/Users/u1/Views" -> MockResponse().setBody("""{"Items":[{"Id":"lib1","Name":"Films","CollectionType":"movies"}]}""")
                    url.encodedPath == "/Users/u1/Items" -> {
                        val start = url.queryParameter("StartIndex")!!.toInt()
                        val body = if (start == 0) {
                            """{"TotalRecordCount":2,"Items":[{"Id":"m1","Type":"Movie","Name":"Synthetic Film","ProductionYear":2021,"CommunityRating":7.4,
                               "RunTimeTicks":54000000000,"ImageTags":{"Primary":"abc"},"UserData":{"PlaybackPositionTicks":6000000000,"Played":false}}]}"""
                        } else {
                            """{"TotalRecordCount":2,"Items":[{"Id":"m2","Type":"Movie","Name":"Second","UserData":{"Played":true,"LastPlayedDate":"2026-11-01T10:00:00.0000000Z"}}]}"""
                        }
                        MockResponse().setBody(body)
                    }
                    url.encodedPath == "/Sessions/Playing/Progress" || url.encodedPath == "/Users/u1/PlayedItems/m1" -> MockResponse().setResponseCode(204)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun client() = JellyfinClient(OkHttpClient(), "1.0", UnconfinedTestDispatcher())

    @Test
    fun `signs in, pages through items and reports progress`() = runTest {
        val client = client()
        val session = client.authenticate(server.url("/web/index.html").toString(), "me", "good")
        assertEquals("u1", session.userId)
        assertEquals(server.url("/").toString(), session.serverUrl)

        assertEquals(listOf(JellyfinLibrary("lib1", "Films", "movies")), client.libraries(session))
        val items = mutableListOf<JellyfinItem>()
        client.forEachItem(session, "lib1", "Movie") { items += it }
        assertEquals(listOf("Synthetic Film", "Second"), items.map { it.name })
        val first = items.first()
        assertEquals(2021, first.year)
        assertEquals(600_000L, first.userData!!.positionTicks / JellyfinClient.TICKS_PER_MILLI)
        assertTrue(first.imageUrl!!.contains("/Items/m1/Images/Primary"))
        assertTrue(items[1].userData!!.played)
        assertTrue(items[1].userData!!.lastPlayedMillis!! > 0)

        assertTrue(client.streamUrl(session, "m1").endsWith("/Videos/m1/stream?static=true&api_key=T0K"))
        client.reportProgress(session, "m1", positionTicks = 10, played = false)
        client.reportProgress(session, "m1", positionTicks = 0, played = true)
        assertTrue(requests.any { it.requestUrl!!.encodedPath == "/Users/u1/PlayedItems/m1" })
    }

    @Test
    fun `wrong password is an authentication failure`() = runTest {
        try {
            client().authenticate(server.url("/").toString(), "me", "bad")
            fail()
        } catch (e: JellyfinException) {
            assertEquals(JellyfinErrorKind.AUTHENTICATION_FAILED, e.kind)
        }
    }
}
