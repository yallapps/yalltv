package com.yallapps.yalltv.core.companion

import com.yallapps.yalltv.core.testing.FakeCredentialRepository
import com.yallapps.yalltv.domain.repository.RemoteKey
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder

class LanPhoneRemoteServiceTest {

    private val credentials = FakeCredentialRepository()
    private val service = LanPhoneRemoteService(credentials, Dispatchers.IO, { InetAddress.getLoopbackAddress() }, preferredPort = 0)

    @After
    fun tearDown() = service.stop()

    private fun request(url: String, method: String = "GET", body: String? = null): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        val text = if (code == 204) "" else ((if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty())
        return code to text
    }

    @Test
    fun pageKeysAndSearchNeedTheKey() = runBlocking {
        service.start()
        val url = service.url.value!!
        val base = url.substringBefore("/?")
        val key = url.substringAfter("k=")

        val (code, page) = request(url)
        assertEquals(200, code)
        assertTrue(page.contains("YallTV remote"))
        assertEquals(403, request("$base/?k=wrong").first)

        val pressed = async(start = CoroutineStart.UNDISPATCHED) { withTimeout(5_000) { service.keys.first() } }
        assertEquals(204, request("$base/key?k=$key", "POST", "code=OK").first)
        assertEquals(RemoteKey.OK, pressed.await())
        assertEquals(400, request("$base/key?k=$key", "POST", "code=POWER").first)

        assertEquals(204, request("$base/search?k=$key", "POST", "q=" + URLEncoder.encode("Évasion", "UTF-8")).first)
        assertEquals("Évasion", service.pendingSearch.value)
        service.consumeSearch()
        assertNull(service.pendingSearch.value)

        service.stop()
        assertNull(service.url.value)
    }

    @Test
    fun keyIsKeptAcrossStartsUntilRenewed() = runBlocking {
        service.start()
        val first = service.url.value!!.substringAfter("k=")
        service.stop()
        service.start()
        assertEquals(first, service.url.value!!.substringAfter("k="))

        service.renewKey()
        assertNotEquals(first, service.url.value!!.substringAfter("k="))
    }
}
