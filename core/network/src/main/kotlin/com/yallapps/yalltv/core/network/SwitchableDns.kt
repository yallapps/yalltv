package com.yallapps.yalltv.core.network

import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Name resolution used by the app: the device's DNS, or DNS-over-HTTPS from a public resolver. */
enum class DnsMode { SYSTEM, CLOUDFLARE, GOOGLE, QUAD9 }

/**
 * The app-wide [Dns], switched at runtime from Settings. Encrypted public resolvers get past ISPs that block or
 * hijack names; when one fails (unreachable, blocked), the device's DNS answers instead, so a bad choice never
 * leaves the app offline.
 */
@Singleton
class SwitchableDns internal constructor(
    private val resolverFor: (DnsMode) -> Dns,
    private val fallback: Dns,
) : Dns {

    @Inject constructor() : this(::dohResolver, Dns.SYSTEM)

    @Volatile
    var mode: DnsMode = DnsMode.SYSTEM

    private val resolvers = ConcurrentHashMap<DnsMode, Dns>()

    override fun lookup(hostname: String): List<InetAddress> {
        val current = mode
        if (current == DnsMode.SYSTEM) return fallback.lookup(hostname)
        return try {
            resolvers.getOrPut(current) { resolverFor(current) }.lookup(hostname).ifEmpty { fallback.lookup(hostname) }
        } catch (_: UnknownHostException) {
            fallback.lookup(hostname)
        } catch (_: RuntimeException) {
            fallback.lookup(hostname)
        }
    }

    private companion object {
        /** DoH endpoints with their bootstrap addresses, so reaching them needs no DNS. */
        fun dohResolver(mode: DnsMode): Dns {
            val (url, hosts) = when (mode) {
                DnsMode.CLOUDFLARE -> "https://cloudflare-dns.com/dns-query" to listOf("1.1.1.1", "1.0.0.1")
                DnsMode.GOOGLE -> "https://dns.google/dns-query" to listOf("8.8.8.8", "8.8.4.4")
                DnsMode.QUAD9 -> "https://dns.quad9.net/dns-query" to listOf("9.9.9.9", "149.112.112.112")
                DnsMode.SYSTEM -> return Dns.SYSTEM
            }
            // A separate small client: the app client resolves through this class.
            val bootstrap = OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
            return DnsOverHttps.Builder()
                .client(bootstrap)
                .url(url.toHttpUrl())
                .bootstrapDnsHosts(hosts.map(InetAddress::getByName))
                .includeIPv6(true)
                .build()
        }
    }
}
