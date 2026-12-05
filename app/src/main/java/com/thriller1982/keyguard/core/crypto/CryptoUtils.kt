package com.thriller1982.keyguard.core.crypto

import com.thriller1982.keyguard.core.i18n.I18n
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.max
import kotlin.math.min

data class Argon2Params(
    val timeCost: Int = 3,
    val memoryCostKib: Int = 65536,
    val parallelism: Int = 2,
)

data class KdfSpec(
    val algorithm: String,
    val saltHex: String,
    val params: Argon2Params = Argon2Params(),
)

data class PasswordStrengthResult(
    val strength: String, // "weak" | "medium" | "strong"
    val score: Int,       // 0..100
    val suggestions: List<String>,
)

enum class TotpStatus {
    OK,
    EMPTY,
    INVALID,
}

data class TotpResult(
    val code: String,
    val remainingSeconds: Int,
    val status: TotpStatus,
)

object CryptoUtils {
    val DEFAULT_ARGON2_PARAMS = Argon2Params(
        timeCost = 3,
        memoryCostKib = 65536,
        parallelism = 2,
    )

    const val ASCII_UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    const val ASCII_LOWERCASE = "abcdefghijklmnopqrstuvwxyz"
    const val DIGITS = "0123456789"
    // 与 Python string.punctuation 完全一致
    const val PUNCTUATION = "!\"#\$%&'()*+,-./:;<=>?@[\\]^_`{|}~"

    private val secureRandom = SecureRandom()

    private val COMMON_PASSWORDS = setOf(
        "123456", "password", "12345678", "qwerty", "123456789", "12345", "1234",
        "111111", "1234567", "dragon", "123123", "baseball", "iloveyou", "trustno1",
        "sunshine", "master", "welcome", "shadow", "ashley", "football", "jesus",
        "michael", "ninja", "mustang", "password1", "123456a", "password123", "admin",
        "letmein", "login", "passw0rd", "hello", "monkey", "whatever", "abc123",
        "starwars", "1234567890", "computer", "internet", "princess", "qwerty123",
        "solo", "hottie", "loveme", "flower", "zaq1zaq1", "password2", "fuckyou",
        "fuckoff", "test", "testing", "temp", "master123", "root", "toor", "pass",
        "changeme", "default", "q1w2e3r4", "q1w2e3r4t5", "1q2w3e4r", "1q2w3e4r5t",
        "qwe123", "qwe123456", "admin123", "root123", "pass123", "user123",
        "test123", "demo123", "server", "mysql", "oracle", "postgres", "ubuntu",
        "debian", "centos", "redhat", "fedora", "windows", "office", "excel",
        "word", "powerpoint", "access", "outlook", "skype", "teams", "zoom",
        "gmail", "yahoo", "hotmail", "mail", "facebook", "twitter", "instagram",
        "linkedin", "tiktok", "youtube", "google", "baidu", "amazon", "ebay",
    )

    private val SEQUENCES = listOf(
        "123", "234", "345", "456", "567", "678", "789", "890",
        "abc", "bcd", "cde", "def", "efg", "fgh", "ghi", "hij",
        "ijk", "jkl", "klm", "lmn", "mno", "nop", "opq", "pqr",
        "qrs", "rst", "stu", "tuv", "uvw", "vwx", "wxy", "xyz",
    )

    fun generateSalt(): ByteArray =
        ByteArray(16).also { secureRandom.nextBytes(it) }

    fun deriveKeyArgon2id(
        password: String,
        salt: ByteArray,
        params: Argon2Params? = null,
        deriver: Argon2Deriver,
    ): ByteArray {
        val p = params ?: DEFAULT_ARGON2_PARAMS
        val raw32 = deriver.deriveRaw32(
            passwordBytes = password.toByteArray(Charsets.UTF_8),
            salt = salt,
            timeCost = p.timeCost,
            memoryCostKib = p.memoryCostKib,
            parallelism = p.parallelism,
        )
        return Base64.getUrlEncoder().encode(raw32)
    }

    fun deriveKeyForKdf(
        password: String,
        salt: ByteArray,
        kdfSpec: KdfSpec,
        deriver: Argon2Deriver,
    ): ByteArray {
        if (kdfSpec.algorithm == "argon2id") {
            return deriveKeyArgon2id(password, salt, kdfSpec.params, deriver)
        }
        throw IllegalArgumentException("unsupported kdf algorithm: ${kdfSpec.algorithm}")
    }

    fun generateRandomPassword(
        length: Int,
        includeUppercase: Boolean,
        includeLowercase: Boolean,
        includeDigits: Boolean,
        includeSymbols: Boolean,
    ): String {
        val alphabet = buildString {
            if (includeUppercase) append(ASCII_UPPERCASE)
            if (includeLowercase) append(ASCII_LOWERCASE)
            if (includeDigits) append(DIGITS)
            if (includeSymbols) append(PUNCTUATION)
        }
        require(alphabet.isNotEmpty()) { "Alphabet must not be empty" }
        require(length in 1..128) { "Length must be 1..128" }
        return buildString(length) {
            repeat(length) {
                append(alphabet[secureRandom.nextInt(alphabet.length)])
            }
        }
    }

    fun evaluatePasswordStrength(password: String): PasswordStrengthResult {
        if (password.isEmpty()) {
            return PasswordStrengthResult(
                strength = "weak",
                score = 0,
                suggestions = listOf(I18n.t("strength_suggest_enter_password")),
            )
        }
        if (password.length < 6) {
            return PasswordStrengthResult(
                strength = "weak",
                score = max(5, password.length * 3),
                suggestions = listOf(I18n.t("strength_suggest_min_length")),
            )
        }

        var score = 0
        val suggestions = mutableListOf<String>()

        val length = password.length
        when {
            length >= 16 -> score += 25
            length >= 12 -> score += 20
            length >= 8 -> score += 15
            else -> {
                score += 10
                suggestions.add(I18n.t("strength_suggest_min_length"))
            }
        }

        val hasLower = password.any { it in 'a'..'z' || it.isLowerCase() }
        val hasUpper = password.any { it in 'A'..'Z' || it.isUpperCase() }
        val hasDigit = password.any { it in '0'..'9' || it.isDigit() }
        val hasSpecial = password.any { it in PUNCTUATION }
        val typeCount = listOf(hasLower, hasUpper, hasDigit, hasSpecial).count { it }

        if (hasLower) score += 10
        if (hasUpper) score += 10
        if (hasDigit) score += 10
        if (hasSpecial) score += 10

        if (typeCount < 3) {
            suggestions.add(I18n.t("strength_suggest_mix_chars"))
        }

        var maxConsecutive = 1
        var currentConsecutive = 1
        var prevChar: Char? = null
        for (c in password) {
            if (c == prevChar) {
                currentConsecutive++
                if (currentConsecutive > maxConsecutive) {
                    maxConsecutive = currentConsecutive
                }
            } else {
                currentConsecutive = 1
            }
            prevChar = c
        }

        if (maxConsecutive >= 4) {
            score -= 5
            suggestions.add(I18n.t("strength_suggest_no_repeat"))
            if (maxConsecutive == length) {
                score -= 40
            }
        } else {
            score += 15
        }

        val passwordLower = password.lowercase()
        val hasSequential = SEQUENCES.any { seq ->
            seq in passwordLower || seq.reversed() in passwordLower
        }

        if (hasSequential) {
            score -= 5
            suggestions.add(I18n.t("strength_suggest_no_sequential"))
        } else {
            score += 10
        }

        if (passwordLower in COMMON_PASSWORDS) {
            score = max(score - 30, 5)
            suggestions.add(I18n.t("strength_suggest_not_common"))
        } else {
            score += 10
        }

        score = max(0, min(100, score))

        val strength = when {
            score < 40 -> "weak"
            score < 70 -> "medium"
            else -> "strong"
        }

        return PasswordStrengthResult(
            strength = strength,
            score = score,
            suggestions = suggestions,
        )
    }

    fun isMasterPasswordAcceptable(password: String): Boolean {
        if (password.length < 8) return false
        return evaluatePasswordStrength(password).strength != "weak"
    }

    fun generateTotp(
        secretStr: String,
        forTimeSeconds: Double? = null,
        digits: Int = 6,
        interval: Int = 30,
    ): TotpResult {
        val cleaned = secretStr
            .trim()
            .replace(" ", "")
            .replace("-", "")
            .uppercase()
            .trimEnd('=')

        if (cleaned.isEmpty()) {
            return TotpResult("", 0, TotpStatus.EMPTY)
        }

        val key = decodeBase32(cleaned) ?: return TotpResult("", 0, TotpStatus.INVALID)
        val nowSeconds = forTimeSeconds ?: (System.currentTimeMillis() / 1000.0)
        val counter = (nowSeconds / interval).toLong()
        val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()

        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        val digest = mac.doFinal(counterBytes)

        val offset = digest.last().toInt() and 0x0F
        val binary = ((digest[offset].toInt() and 0x7F) shl 24) or
            ((digest[offset + 1].toInt() and 0xFF) shl 16) or
            ((digest[offset + 2].toInt() and 0xFF) shl 8) or
            (digest[offset + 3].toInt() and 0xFF)

        var mod = 1
        repeat(digits) { mod *= 10 }
        val code = (binary % mod).toString().padStart(digits, '0')
        val remaining = interval - (nowSeconds.toLong() % interval).toInt()
        return TotpResult(code, remaining, TotpStatus.OK)
    }

    private fun decodeBase32(cleanedUpperNoPadding: String): ByteArray? {
        if (cleanedUpperNoPadding.isEmpty()) return ByteArray(0)
        // Base32 length mod 8 cannot be 1, 3, or 6
        val rem = cleanedUpperNoPadding.length % 8
        if (rem == 1 || rem == 3 || rem == 6) return null

        val out = ArrayList<Byte>((cleanedUpperNoPadding.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0

        for (ch in cleanedUpperNoPadding) {
            val value = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in '2'..'7' -> ch - '2' + 26
                else -> return null
            }
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.add(((buffer ushr bitsLeft) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }
}
