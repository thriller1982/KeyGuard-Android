package com.thriller1982.keyguard.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoUtilsTest {
    private val deriver = BouncyCastleArgon2Deriver()

    @Test
    fun deriveKeyArgon2idStable() {
        val salt = "1234567890abcdef".toByteArray(Charsets.UTF_8)
        val k1 = CryptoUtils.deriveKeyArgon2id("master-password", salt, deriver = deriver)
        val k2 = CryptoUtils.deriveKeyArgon2id("master-password", salt, deriver = deriver)
        assertArrayEquals(k1, k2)
        assertEquals(44, k1.size)
    }

    @Test
    fun deriveKeyChangesWithPasswordAndSalt() {
        val salt1 = "salt-one-16byte!".toByteArray(Charsets.UTF_8)
        val salt2 = "salt-two-16byte!".toByteArray(Charsets.UTF_8)
        val k1 = CryptoUtils.deriveKeyArgon2id("master-password", salt1, deriver = deriver)
        val k2 = CryptoUtils.deriveKeyArgon2id("different-password", salt1, deriver = deriver)
        val k3 = CryptoUtils.deriveKeyArgon2id("master-password", salt2, deriver = deriver)
        assertFalse(k1.contentEquals(k2))
        assertFalse(k1.contentEquals(k3))
    }

    @Test
    fun deriveKeyCustomParams() {
        val salt = "1234567890abcdef".toByteArray(Charsets.UTF_8)
        val kDefault = CryptoUtils.deriveKeyArgon2id("pw", salt, deriver = deriver)
        val kCustom = CryptoUtils.deriveKeyArgon2id(
            "pw",
            salt,
            Argon2Params(timeCost = 1, memoryCostKib = 8192, parallelism = 1),
            deriver = deriver,
        )
        assertFalse(kDefault.contentEquals(kCustom))
    }

    @Test(expected = IllegalArgumentException::class)
    fun deriveKeyUnknownAlgorithmThrows() {
        val salt = "salt-16bytes!!!!".toByteArray(Charsets.UTF_8)
        CryptoUtils.deriveKeyForKdf("pw", salt, KdfSpec("scrypt", "00"), deriver)
    }

    @Test
    fun fernetRoundtripAndTamperDetection() {
        val salt = "1234567890abcdef".toByteArray(Charsets.UTF_8)
        val key = CryptoUtils.deriveKeyArgon2id(
            "pw",
            salt,
            Argon2Params(timeCost = 1, memoryCostKib = 8192, parallelism = 1),
            deriver = deriver,
        )
        val plaintext = """{"hello":"世界"}""".toByteArray(Charsets.UTF_8)
        val token = Fernet.encrypt(plaintext, key)
        val decrypted = Fernet.decrypt(token, key)
        assertArrayEquals(plaintext, decrypted)

        // Wrong key should fail
        val wrongKey = CryptoUtils.deriveKeyArgon2id(
            "wrong",
            salt,
            Argon2Params(timeCost = 1, memoryCostKib = 8192, parallelism = 1),
            deriver = deriver,
        )
        var failed = false
        try {
            Fernet.decrypt(token, wrongKey)
        } catch (_: InvalidFernetTokenException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun generateTotpRfc6238Vectors() {
        val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
        val r1 = CryptoUtils.generateTotp(secret, forTimeSeconds = 59.0)
        assertEquals(TotpStatus.OK, r1.status)
        assertEquals("287082", r1.code)
        assertEquals(1, r1.remainingSeconds)

        val r2 = CryptoUtils.generateTotp(secret, forTimeSeconds = 1111111109.0)
        assertEquals(TotpStatus.OK, r2.status)
        assertEquals("081804", r2.code)

        val r3 = CryptoUtils.generateTotp(secret, forTimeSeconds = 1234567890.0)
        assertEquals(TotpStatus.OK, r3.status)
        assertEquals("005924", r3.code)
    }

    @Test
    fun generateTotpHandlesSpacesLowercaseAndInvalid() {
        val rOk = CryptoUtils.generateTotp("gezd gnbv gy3t qojq gezd gnbv gy3t qojq", forTimeSeconds = 59.0)
        assertEquals(TotpStatus.OK, rOk.status)
        assertEquals("287082", rOk.code)

        val rEmpty = CryptoUtils.generateTotp("   ")
        assertEquals(TotpStatus.EMPTY, rEmpty.status)

        val rInvalid = CryptoUtils.generateTotp("invalid189!!!")
        assertEquals(TotpStatus.INVALID, rInvalid.status)
    }

    @Test
    fun masterPasswordPolicyMatchesDesktop() {
        assertFalse(CryptoUtils.isMasterPasswordAcceptable(""))
        assertFalse(CryptoUtils.isMasterPasswordAcceptable("aB1!xY"))
        assertFalse(CryptoUtils.isMasterPasswordAcceptable("abcdefg"))
        assertFalse(CryptoUtils.isMasterPasswordAcceptable("aaaaaaaa"))
        assertFalse(CryptoUtils.isMasterPasswordAcceptable("12345678"))
        assertTrue(CryptoUtils.isMasterPasswordAcceptable("MyStr0ng!Pass"))
        assertNotEquals("weak", CryptoUtils.evaluatePasswordStrength("MyStr0ng!Pass").strength)
    }
}
