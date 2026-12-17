package com.benji.partybell

import java.util.Base64
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingTest {
    private fun key(size: Int) = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(size) { it.toByte() })

    @Test
    fun fullKeyIsAccepted() = assertTrue(Pairing.isKey(key(32)))

    @Test
    fun emptyShortLongOrInvalidKeyIsRefused() {
        listOf("", key(16), key(33), "not base64!").forEach { assertFalse(it, Pairing.isKey(it)) }
    }
}
