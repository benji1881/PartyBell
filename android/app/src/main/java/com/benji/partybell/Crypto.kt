package com.benji.partybell

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class SessionKeys(val toPhone: ByteArray, val toPc: ByteArray)

class Handshake(val nonce: ByteArray, val ephemeral: ByteArray, val proof: ByteArray, val keys: SessionKeys)

object Crypto {
    const val NONCE_SIZE = 16
    internal const val GCM = "AES/GCM/NoPadding"
    internal const val GCM_NONCE_SIZE = 12
    internal const val GCM_TAG_BITS = 128
    private const val KEY_SIZE = 32
    private const val HMAC = "HmacSHA256"
    private const val CURVE = "secp256r1"
    private val proofLabel = "partybell phone".toByteArray()
    private val toPhoneLabel = "partybell to phone".toByteArray()
    private val toPcLabel = "partybell to pc".toByteArray()
    private val beaconLabel = "partybell beacon".toByteArray()
    private val random = SecureRandom()

    fun handshake(secret: ByteArray, serverNonce: ByteArray, serverKey: ByteArray): Handshake? = try {
        val own = KeyPairGenerator.getInstance("EC").run {
            initialize(ECGenParameterSpec(CURVE), random)
            generateKeyPair()
        }
        val shared = KeyAgreement.getInstance("ECDH").run {
            init(own.private)
            doPhase(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(serverKey)), true)
            generateSecret()
        }
        val nonce = ByteArray(NONCE_SIZE).also(random::nextBytes)
        val ephemeral = own.public.encoded
        val salt = serverNonce + nonce + serverKey + ephemeral
        Handshake(nonce, ephemeral, hmac(secret, proofLabel + salt), sessionKeys(secret + shared, salt))
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalStateException) {
        null
    }

    // Opens the answer a game client sealed for this phone's discovery probe. Keep in step with plugin/BeaconReply.cs.
    fun introduction(secret: ByteArray, probe: ByteArray, sealed: ByteArray): String? = try {
        val key = hmac(hmac(ByteArray(KEY_SIZE), secret), beaconLabel + byteArrayOf(1))
        Cipher.getInstance(GCM).run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, sealed, 0, GCM_NONCE_SIZE))
            updateAAD(probe)
            doFinal(sealed, GCM_NONCE_SIZE, sealed.size - GCM_NONCE_SIZE).decodeToString()
        }
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun sessionKeys(keyMaterial: ByteArray, salt: ByteArray): SessionKeys {
        val prk = hmac(salt, keyMaterial)
        return SessionKeys(hmac(prk, toPhoneLabel + byteArrayOf(1)), hmac(prk, toPcLabel + byteArrayOf(1)))
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance(HMAC).run {
            init(SecretKeySpec(key, HMAC))
            doFinal(data)
        }
}

class Sealer(keys: SessionKeys) {
    private val openKey = SecretKeySpec(keys.toPhone, "AES")
    private val sealKey = SecretKeySpec(keys.toPc, "AES")
    private var openCounter = 0L
    private var sealCounter = 0L

    fun open(sealed: ByteArray): ByteArray? = try {
        Cipher.getInstance(Crypto.GCM).run {
            init(Cipher.DECRYPT_MODE, openKey, GCMParameterSpec(Crypto.GCM_TAG_BITS, nonce(openCounter)))
            doFinal(sealed)
        }.also { openCounter++ }
    } catch (_: GeneralSecurityException) {
        null
    }

    @Synchronized
    fun seal(plain: ByteArray): ByteArray = Cipher.getInstance(Crypto.GCM).run {
        init(Cipher.ENCRYPT_MODE, sealKey, GCMParameterSpec(Crypto.GCM_TAG_BITS, nonce(sealCounter++)))
        doFinal(plain)
    }

    private fun nonce(counter: Long) = ByteBuffer.allocate(Crypto.GCM_NONCE_SIZE).putInt(0).putLong(counter).array()
}
