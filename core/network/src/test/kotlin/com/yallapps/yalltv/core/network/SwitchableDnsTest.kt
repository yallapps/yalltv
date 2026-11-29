package com.yallapps.yalltv.core.network

import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class SwitchableDnsTest {

    private val deviceAnswer = listOf(InetAddress.getByName("10.0.0.1"))
    private val dohAnswer = listOf(InetAddress.getByName("10.0.0.2"))
    private val device = Dns { deviceAnswer }

    @Test
    fun `uses the device DNS by default and the chosen resolver once selected`() {
        val created = mutableListOf<DnsMode>()
        val dns = SwitchableDns({ mode -> created += mode; Dns { dohAnswer } }, device)

        assertEquals(deviceAnswer, dns.lookup("example.invalid"))
        dns.mode = DnsMode.QUAD9
        assertEquals(dohAnswer, dns.lookup("example.invalid"))
        assertEquals(dohAnswer, dns.lookup("example.invalid"))
        assertEquals(listOf(DnsMode.QUAD9), created) // built once, then reused
    }

    @Test
    fun `falls back to the device DNS when the resolver fails`() {
        val dns = SwitchableDns({ Dns { throw UnknownHostException("blocked") } }, device)
        dns.mode = DnsMode.CLOUDFLARE
        assertEquals(deviceAnswer, dns.lookup("example.invalid"))

        val empty = SwitchableDns({ Dns { emptyList() } }, device).apply { mode = DnsMode.GOOGLE }
        assertEquals(deviceAnswer, empty.lookup("example.invalid"))
    }
}
