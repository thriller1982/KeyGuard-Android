package com.thriller1982.keyguard.core.crypto

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class InvalidFernetTokenException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * 标准 Fernet 对称加密实现，与 Python `cryptography.fernet.Fernet` 字节级兼容。
 *
 * 密钥为 32 字节原始密钥经 URL-safe Base64 编码后的 44 字节 ASCII：
 * - 前 16 字节：HMAC-SHA256 签名密钥
 * - 后 16 字节：AES-128-CBC 加密密钥
 */
object Fernet {
    private const val VERSION_BYTE: Byte = 0x80.toByte()
    private const val TIMESTAMP_BYTES = 8
    private const val IV_BYTES = 16
    private const val HMAC_BYTES = 32
    private const val MIN_TOKEN_BYTES = 1 + TIMESTAMP_BYTES + IV_BYTES + 16 + HMAC_BYTES

    private val secureRandom = SecureRandom()

    fun encrypt(
        plaintext: ByteArray,
        urlSafeB64Key: ByteArray,
        timestampSeconds: Long = System.currentTimeMillis() / 1000L,
        iv: ByteArray? = null,
    ): ByteArray {
        val (signingKey, encryptionKey) = decodeKey(urlSafeB64Key)
        val actualIv = iv?.also {
            require(it.size == IV_BYTES) { "IV must be 16 bytes" }
        } ?: ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(encryptionKey, "AES"),
            IvParameterSpec(actualIv),
        )
        val ciphertext = cipher.doFinal(plaintext)

        val bodySize = 1 + TIMESTAMP_BYTES + IV_BYTES + ciphertext.size
        val body = ByteBuffer.allocate(bodySize).apply {
            put(VERSION_BYTE)
            putLong(timestampSeconds)
            put(actualIv)
            put(ciphertext)
        }.array()

        val hmac = computeHmac(signingKey, body)
        val fullToken = ByteArray(body.size + hmac.size)
        System.arraycopy(body, 0, fullToken, 0, body.size)
        System.arraycopy(hmac, 0, fullToken, body.size, hmac.size)

        return Base64.getUrlEncoder().encode(fullToken)
    }

    fun decrypt(tokenBytes: ByteArray, urlSafeB64Key: ByteArray): ByteArray {
        val (signingKey, encryptionKey) = decodeKey(urlSafeB64Key)

        val raw = try {
            Base64.getUrlDecoder().decode(tokenBytes)
        } catch (e: IllegalArgumentException) {
            throw InvalidFernetTokenException("Invalid base64url Fernet token", e)
        }

        if (raw.size < MIN_TOKEN_BYTES) {
            throw InvalidFernetTokenException("Fernet token too short: ${raw.size}")
        }
        if (raw[0] != VERSION_BYTE) {
            throw InvalidFernetTokenException("Unsupported Fernet version: ${raw[0]}")
        }

        val payloadEnd = raw.size - HMAC_BYTES
        val body = raw.copyOfRange(0, payloadEnd)
        val providedHmac = raw.copyOfRange(payloadEnd, raw.size)
        val expectedHmac = computeHmac(signingKey, body)
        if (!MessageDigest.isEqual(expectedHmac, providedHmac)) {
            throw InvalidFernetTokenException("Fernet HMAC verification failed")
        }

        val ivOffset = 1 + TIMESTAMP_BYTES
        val ciphertextOffset = ivOffset + IV_BYTES
        val ciphertextLen = payloadEnd - ciphertextOffset
        if (ciphertextLen <= 0 || ciphertextLen % 16 != 0) {
            throw InvalidFernetTokenException("Invalid ciphertext block length: $ciphertextLen")
        }

        val iv = raw.copyOfRange(ivOffset, ciphertextOffset)
        val ciphertext = raw.copyOfRange(ciphertextOffset, payloadEnd)

        return try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(encryptionKey, "AES"),
                IvParameterSpec(iv),
            )
            cipher.doFinal(ciphertext)
        } catch (e: Exception) {
            throw InvalidFernetTokenException("Fernet AES decryption failed", e)
        }
    }

    private fun decodeKey(urlSafeB64Key: ByteArray): Pair<ByteArray, ByteArray> {
        val decoded = try {
            Base64.getUrlDecoder().decode(urlSafeB64Key)
        } catch (e: IllegalArgumentException) {
            throw InvalidFernetTokenException("Invalid Fernet key encoding", e)
        }
        if (decoded.size != 32) {
            throw InvalidFernetTokenException("Fernet key must decode to 32 bytes, got ${decoded.size}")
        }
        return decoded.copyOfRange(0, 16) to decoded.copyOfRange(16, 32)
    }

    private fun computeHmac(signingKey: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(signingKey, "HmacSHA256"))
        return mac.doFinal(data)
    }
}
