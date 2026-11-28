package com.yallapps.yalltv.core.network

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Redirects are followed (many providers rely on them), but a request that started on HTTPS must
 * never silently end on plain HTTP: that would expose credentials carried in the URL.
 */
class HttpsDowngradeGuard : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (chain.request().isHttps && !response.request.isHttps) {
            response.body?.close()
            throw InsecureRedirectException()
        }
        return response
    }
}

class InsecureRedirectException : IOException("Redirect from HTTPS to HTTP refused")
