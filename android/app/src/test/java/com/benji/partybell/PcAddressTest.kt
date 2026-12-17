package com.benji.partybell

import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PcAddressTest {
    @Test
    fun nameLeadsBackToTheSameAddress() {
        val name = PcAddress.name("192.168.1.20")!!

        assertEquals(listOf("192.168.1.20"), PcAddress.lookup(name).map { it.hostAddress })
    }

    @Test
    fun onlyPlainAddressesGetAName() {
        listOf("", "example.com", "1.2.3", "1.2.3.4.5", "256.1.1.1", "1.2.3.-4", "::1").forEach { assertNull(it, PcAddress.name(it)) }
    }

    @Test
    fun otherHostNamesAreRefused() {
        listOf("example.com", "192.168.1.20", "evil.192-168-1-20.partybell.invalid", "999-1-1-1.partybell.invalid", ".partybell.invalid").forEach {
            assertThrows(it, UnknownHostException::class.java) { PcAddress.lookup(it) }
        }
    }

    @Test
    fun tailscaleAddressesAreTunnels() {
        assertTrue(PcAddress.isTunnel("100.64.0.1"))
        assertTrue(PcAddress.isTunnel("100.127.255.254"))
        assertFalse(PcAddress.isTunnel("100.63.0.1"))
        assertFalse(PcAddress.isTunnel("100.128.0.1"))
        assertFalse(PcAddress.isTunnel("192.168.1.20"))
    }
}
