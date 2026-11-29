package com.yallapps.yalltv.core.network

import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class SwitchableDnsTest {

    private val deviceAnswer = listOf(InetAddress.getByName("10.0.0.1"))
    private val dohAnswer = listOf(InetAddress.getByName("10.0.0.2"))
    private val device = dns { deviceAnswer }

    @Test
    fun `uses the device DNS by default and the chosen resolver once selected`() {
        val created = mutableListOf<DnsMode>()
        val switchable = SwitchableDns({ mode -> created += mode; dns { dohAnswer } }, device)

        assertEquals(deviceAnswer, switchable.lookup("example.invalid"))
        switchable.mode = DnsMode.QUAD9
        assertEquals(dohAnswer, switchable.lookup("example.invalid"))
        assertEquals(dohAnswer, switchable.lookup("example.invalid"))
        assertEquals(listOf(DnsMode.QUAD9), created) // built once, then reused
    }

    @Test
    fun `falls back to the device DNS when the resolver fails`() {
        val failing = SwitchableDns({ dns { throw UnknownHostException("blocked") } }, device)
        failing.mode = DnsMode.CLOUDFLARE
        assertEquals(deviceAnswer, failing.lookup("example.invalid"))

        val empty = SwitchableDns({ dns { emptyList() } }, device).apply { mode = DnsMode.GOOGLE }
        assertEquals(deviceAnswer, empty.lookup("example.invalid"))
    }

    private fun dns(answer: (String) -> List<InetAddress>): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> = answer(hostname)
    }
}
