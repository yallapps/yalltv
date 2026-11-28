package com.yallapps.yalltv.data.xtream

import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Movies, series and episodes with the inconsistencies seen across panels (synthetic data). */
class XtreamVodTest {

    private val server = MockWebServer()
    private lateinit var credentials: XtreamCredentials

    @Before
    fun setUp() {
        server.start()
        credentials = XtreamCredentials(server.url("/").toString(), "synthetic-user", "synthetic-pass")
    }

    @After
    fun tearDown() = server.shutdown()

    private fun kotlinx.coroutines.test.TestScope.client() = XtreamClient(OkHttpClient(), UnconfinedTestDispatcher(testScheduler))
    private fun enqueue(body: String) = server.enqueue(MockResponse().setBody(body))

    @Test
    fun `streams movies with defensive field parsing`() = runTest {
        enqueue(
            """[
              {"stream_id":"10","name":"Synthetic Movie","stream_icon":"https://example.invalid/p.jpg","category_id":3,"container_extension":"mkv","rating":"7.4","added":"1700000000"},
              {"stream_id":11,"name":"Five Based","rating_5based":4,"container_extension":"../evil"},
              {"name":"no id"}
            ]""",
        )
        val movies = mutableListOf<XtreamVodStream>()
        var skipped = 0
        client().forEachVodStream(credentials, onSkipped = { skipped++ }) { movies += it }

        assertEquals(1, skipped)
        assertEquals(XtreamVodStream(10, "Synthetic Movie", "https://example.invalid/p.jpg", "3", "mkv", 7.4, 1_700_000_000_000), movies[0])
        assertEquals(8.0, movies[1].rating!!, 0.001)
        assertEquals("mp4", movies[1].containerExtension) // unsafe extension replaced
        assertEquals("get_vod_streams", server.takeRequest().requestUrl!!.queryParameter("action"))
    }

    @Test
    fun `series list and episodes grouped by season object or flat array`() = runTest {
        enqueue("""[{"series_id":5,"name":"Synthetic Show","cover":"https://example.invalid/c.jpg","plot":"Plot","releaseDate":"2021-05-01","category_id":"2"}]""")
        val series = mutableListOf<XtreamSeries>()
        client().forEachSeries(credentials) { series += it }
        assertEquals(XtreamSeries(5, "Synthetic Show", "https://example.invalid/c.jpg", "2", "Plot", 2021, null), series.single())

        enqueue(
            """{"episodes":{"2":[{"id":"202","episode_num":1,"title":"S2E1","container_extension":"mp4","info":{"duration_secs":"1500","plot":"p"}}],
                            "1":[{"id":"102","episode_num":"2","title":"","season":1},{"id":"101","episode_num":1,"title":"First","season":1}]}}""",
        )
        val episodes = client().seriesInfo(credentials, 5)
        assertEquals(listOf(101L, 102L, 202L), episodes.map { it.id })
        assertEquals("Episode 2", episodes[1].title)
        assertEquals(1500L, episodes[2].durationSeconds)
        assertEquals("5", server.run { takeRequest(); takeRequest().requestUrl!!.queryParameter("series_id") })

        enqueue("""{"episodes":[[{"id":"9","episode_num":1,"season":1,"title":"Flat"}]]}""")
        assertEquals(listOf(9L), client().seriesInfo(credentials, 6).map { it.id })

        enqueue("""{"info":{}}""")
        assertTrue(client().seriesInfo(credentials, 7).isEmpty())
    }

    @Test
    fun `movie details and urls`() = runTest {
        enqueue("""{"info":{"plot":"A synthetic plot","duration_secs":5400,"releasedate":"2020-01-01","genre":"Drama"},"movie_data":{"stream_id":10}}""")
        assertEquals(XtreamVodInfo("A synthetic plot", 5400, 2020, "Drama"), client().vodInfo(credentials, 10))
        enqueue("[]")
        assertNull(client().vodInfo(credentials, 11))

        val c = XtreamCredentials("http://example.invalid:8080", "u", "p")
        val api = XtreamClient(OkHttpClient())
        assertEquals("http://example.invalid:8080/movie/u/p/10.mkv", api.movieUrl(c, 10, "mkv"))
        assertEquals("http://example.invalid:8080/series/u/p/202.mp4", api.episodeUrl(c, 202, "mp4"))
        assertEquals("http://example.invalid:8080/xmltv.php?username=u&password=p", api.xmltvUrl(c))
    }
}
