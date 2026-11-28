package com.yallapps.yalltv.core.network

import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class HttpsDowngradeGuardTest {

    /** Minimal chain whose final request (after redirects) is [finalUrl]. */
    private class FakeChain(private val request: Request, private val finalUrl: String) : Interceptor.Chain {
        override fun request() = request
        override fun proceed(request: Request): Response = Response.Builder()
            .request(Request.Builder().url(finalUrl).build())
            .protocol(Protocol.HTTP_1_1).code(200).message("OK").build()
        override fun connection() = null
        override fun call() = throw UnsupportedOperationException()
        override fun connectTimeoutMillis() = 0
        override fun withConnectTimeout(timeout: Int, unit: TimeUnit) = this
        override fun readTimeoutMillis() = 0
        override fun withReadTimeout(timeout: Int, unit: TimeUnit) = this
        override fun writeTimeoutMillis() = 0
        override fun withWriteTimeout(timeout: Int, unit: TimeUnit) = this
    }

    private fun run(from: String, to: String) =
        HttpsDowngradeGuard().intercept(FakeChain(Request.Builder().url(from).build(), to))

    @Test(expected = InsecureRedirectException::class)
    fun `https to http redirect is refused`() {
        run("https://example.invalid/list.m3u", "http://example.invalid/list.m3u")
    }

    @Test
    fun `upgrades and same scheme are allowed`() {
        assertEquals(200, run("http://example.invalid/a", "https://example.invalid/a").code)
        assertEquals(200, run("https://example.invalid/a", "https://cdn.example.invalid/a").code)
        assertEquals(200, run("http://example.invalid/a", "http://cdn.example.invalid/a").code)
    }
}
