package com.benji.partybell

import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CryptoTest {
    private val secret = ByteArray(32) { it.toByte() }
    private val nonce = ByteArray(Crypto.NONCE_SIZE)
    private val keys = SessionKeys(ByteArray(32) { 1 }, ByteArray(32) { 2 })
    private val phone = Sealer(keys)
    private val pc = Sealer(SessionKeys(toPhone = keys.toPc, toPc = keys.toPhone))

    private fun serverKey() = KeyPairGenerator.getInstance("EC").run {
        initialize(ECGenParameterSpec("secp256r1"))
        generateKeyPair().public.encoded
    }

    @Test
    fun handshakeUsesFreshKeysEachTime() {
        val server = serverKey()
        val first = Crypto.handshake(secret, nonce, server)!!
        val second = Crypto.handshake(secret, nonce, server)!!

        assertEquals(32, first.keys.toPc.size)
        assertFalse(first.keys.toPc.contentEquals(first.keys.toPhone))
        assertFalse(first.keys.toPc.contentEquals(second.keys.toPc))
        assertFalse(first.ephemeral.contentEquals(second.ephemeral))
    }

    @Test
    fun invalidServerKeyIsRefused() {
        assertNull(Crypto.handshake(secret, nonce, ByteArray(0)))
        assertNull(Crypto.handshake(secret, nonce, ByteArray(91)))
    }

    @Test
    fun messagesArriveInOrder() {
        listOf("one", "two").forEach { assertEquals(it, pc.open(phone.seal(it.toByteArray()))?.decodeToString()) }
        assertArrayEquals(ByteArray(0), phone.open(pc.seal(ByteArray(0))))
    }

    @Test
    fun changedOrRepeatedMessagesAreRefused() {
        val sealed = phone.seal("hello".toByteArray())
        val changed = sealed.copyOf().also { it[0] = (it[0] + 1).toByte() }

        assertNull(pc.open(changed))
        assertNotNull(pc.open(sealed))
        assertNull(pc.open(sealed))
    }

    // The plugin seals this same answer in BeaconReplyTests.cs.
    @Test
    fun opensTheCharacterAGameClientSealed() {
        val secret = ByteArray(32) { it.toByte() }
        val probe = "PartyBell#abcd1234".toByteArray() + ByteArray(8) { it.toByte() }
        val sealed = "0102030405060708090A0B0C138632CB0D240EA6C5BF24E97A1D7B2DBA417637AC6F8F1646579DD016F8E18D3D14".chunked(2).map { it.toInt(16).toByte() }.toByteArray()

        assertEquals("Name Surname@World", Crypto.introduction(secret, probe, sealed))
        assertNull(Crypto.introduction(secret, probe.copyOf().also { it[it.lastIndex]++ }, sealed))
        assertNull(Crypto.introduction(secret, probe, ByteArray(4)))
    }
}
