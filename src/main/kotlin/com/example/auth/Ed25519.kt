package com.example.auth

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

object Ed25519 {
    const val PUBLIC_KEY_SIZE = 32
    const val SIGNATURE_SIZE = 64

    /** X.509 SubjectPublicKeyInfo prefix for a raw 32-byte Ed25519 key. */
    private val X509_PREFIX = byteArrayOf(
        0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00,
    )

    fun verify(
        publicKeyRaw: ByteArray,
        message: ByteArray,
        signature: ByteArray,
    ): Boolean {
        return !(publicKeyRaw.size != PUBLIC_KEY_SIZE || signature.size != SIGNATURE_SIZE) && try {
            val publicKey = KeyFactory.getInstance("Ed25519")
                .generatePublic(X509EncodedKeySpec(X509_PREFIX + publicKeyRaw))
            val verifier = Signature.getInstance("Ed25519")
            verifier.initVerify(publicKey)
            verifier.update(message)
            verifier.verify(signature)
        } catch (_: Exception) {
            false
        }
    }

    fun signedPayload(timestampMillis: Long, rawBody: String): ByteArray {
        return "$timestampMillis\n$rawBody".toByteArray(Charsets.UTF_8)
    }

    fun isTimestampFresh(
        timestampMillis: Long,
        now: Instant = Instant.now(),
        maxSkew: Duration = Duration.ofMinutes(5),
    ): Boolean {
        val skewMs = abs(now.toEpochMilli() - timestampMillis)
        return skewMs <= maxSkew.toMillis()
    }
}
