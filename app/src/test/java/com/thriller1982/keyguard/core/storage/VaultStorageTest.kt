package com.thriller1982.keyguard.core.storage

import com.thriller1982.keyguard.core.crypto.Argon2Params
import com.thriller1982.keyguard.core.crypto.BouncyCastleArgon2Deriver
import com.thriller1982.keyguard.core.crypto.CryptoUtils
import com.thriller1982.keyguard.core.crypto.Fernet
import com.thriller1982.keyguard.core.crypto.KdfSpec
import com.thriller1982.keyguard.core.model.EntryCategory
import com.thriller1982.keyguard.core.model.PasswordEntry
import com.thriller1982.keyguard.core.model.TrashEntry
import com.thriller1982.keyguard.core.model.VaultPreferences
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class VaultStorageTest {
    private val deriver = BouncyCastleArgon2Deriver()
    private val fastParams = Argon2Params(timeCost = 1, memoryCostKib = 8192, parallelism = 1)

    @Test
    fun loadsRealDesktopV3FixtureAndPreservesAllFields() {
        val stream = javaClass.classLoader!!.getResourceAsStream("desktop_fixture_v3.kgvault")
            ?: error("desktop_fixture_v3.kgvault missing")
        val bytes = stream.readBytes()

        assertTrue(VaultStorage.isVaultBytes(bytes))

        val loaded = VaultStorage.loadVault(bytes, "DesktopMaster!123", deriver)
        assertEquals(1, loaded.entries.size)
        val entry = loaded.entries[0]
        assertEquals("a1b2c3d4e5f6", entry.id)
        assertEquals("GitHub 中文测试", entry.name)
        assertEquals("https://github.com", entry.url)
        assertEquals("octocat", entry.username)
        assertEquals("P@ssw0rd!中文", entry.password)
        assertEquals("Line 1\nLine 2", entry.notes)
        assertEquals(EntryCategory.WEBSITE, entry.category)
        assertEquals(1, entry.passwordHistory.size)
        assertEquals("old_pw_1", entry.passwordHistory[0].password)
        assertEquals("2026-12-01 10:00:00", entry.passwordHistory[0].date)
        assertEquals("2026-11-01 08:00:00", entry.createdAt)
        assertEquals("2026-12-05 12:00:00", entry.updatedAt)

        assertEquals("zh", loaded.preferences.language)
        assertEquals(5, loaded.preferences.autoLockMinutes)
        assertEquals(listOf(120, 180, 140, 100, 80, 110, 130), loaded.preferences.columnWidths)

        assertEquals(1, loaded.trash.size)
        val trashItem = loaded.trash[0]
        assertEquals("deadbeef1234", trashItem.id)
        assertEquals("Old Mail", trashItem.name)
        assertEquals(EntryCategory.EMAIL, trashItem.category)
        assertEquals("2026-12-05 18:30:00", trashItem.deletedAt)

        // Re-serialize from Android and re-load
        val reserialized = VaultStorage.serializeVaultVerified(
            entries = loaded.entries,
            preferences = loaded.preferences,
            key = loaded.masterKey,
            salt = loaded.masterSalt,
            kdfSpec = loaded.kdfSpec,
            trash = loaded.trash,
        )
        val reloaded = VaultStorage.loadVault(reserialized, "DesktopMaster!123", deriver)
        assertEquals(loaded.entries, reloaded.entries)
        assertEquals(loaded.preferences, reloaded.preferences)
        assertEquals(loaded.trash, reloaded.trash)
    }

    @Test
    fun saveAndLoadRoundtripWithExtraPreferences() {
        val salt = "1234567890abcdef".toByteArray(Charsets.UTF_8)
        val kdfSpec = KdfSpec("argon2id", VaultStorage.bytesToHex(salt), fastParams)
        val key = CryptoUtils.deriveKeyForKdf("secret", salt, kdfSpec, deriver)
        val prefs = VaultPreferences(
            language = "en",
            autoLockMinutes = 15,
            columnWidths = listOf(80, 90),
            extra = mapOf("custom_desktop_flag" to JsonPrimitive(true)),
        )
        val entries = listOf(PasswordEntry(id = "id1", name = "demo", password = "v"))
        val trash = listOf(TrashEntry(id = "t1", name = "old", deletedAt = "2026-12-05 10:00:00"))

        val bytes = VaultStorage.serializeVaultVerified(entries, prefs, key, salt, kdfSpec, trash)
        val container = Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as JsonObject
        assertEquals("KGVLT", container["magic"]!!.jsonPrimitive.content)
        assertEquals(3, container["version"]!!.jsonPrimitive.int)

        val loaded = VaultStorage.loadVault(bytes, "secret", deriver)
        assertEquals("en", loaded.preferences.language)
        assertEquals(15, loaded.preferences.autoLockMinutes)
        assertEquals(listOf(80, 90), loaded.preferences.columnWidths)
        assertEquals(JsonPrimitive(true), loaded.preferences.extra["custom_desktop_flag"])
        assertEquals("demo", loaded.entries[0].name)
        assertEquals("old", loaded.trash[0].name)
    }

    @Test
    fun wrongPasswordThrowsWrongPasswordReason() {
        val salt = "1234567890abcdef".toByteArray(Charsets.UTF_8)
        val kdfSpec = KdfSpec("argon2id", VaultStorage.bytesToHex(salt), fastParams)
        val key = CryptoUtils.deriveKeyForKdf("secret", salt, kdfSpec, deriver)
        val bytes = VaultStorage.serializeVaultVerified(emptyList(), VaultPreferences.DEFAULT, key, salt, kdfSpec)

        try {
            VaultStorage.loadVault(bytes, "wrong", deriver)
            fail("Expected VaultException")
        } catch (e: VaultException) {
            assertEquals(VaultErrorReason.WRONG_PASSWORD, e.reason)
        }
    }

    @Test
    fun v2ContainerThrowsUnsupportedVersion() {
        val salt = "1234567890abcdef".toByteArray(Charsets.UTF_8)
        val kdfSpec = KdfSpec("argon2id", VaultStorage.bytesToHex(salt), fastParams)
        val key = CryptoUtils.deriveKeyForKdf("pw", salt, kdfSpec, deriver)
        val encHex = VaultStorage.bytesToHex(
            Fernet.encrypt("""{"entries":[],"preferences":{}}""".toByteArray(), key),
        )
        val raw = """
            {
              "magic": "KGVLT",
              "version": 2,
              "kdf": {
                "algorithm": "argon2id",
                "salt": "${kdfSpec.saltHex}",
                "params": {"time_cost": 1, "memory_cost_kib": 8192, "parallelism": 1}
              },
              "data": "$encHex"
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)

        try {
            VaultStorage.loadVault(raw, "pw", deriver)
            fail("Expected VaultException")
        } catch (e: VaultException) {
            assertEquals(VaultErrorReason.UNSUPPORTED_VERSION, e.reason)
        }
    }

    @Test
    fun missingMagicThrowsUnsupportedFormatAndIsVaultBytesFalse() {
        val bad = """{"salt":"00","data":"00"}""".toByteArray(Charsets.UTF_8)
        assertFalse(VaultStorage.isVaultBytes(bad))
        try {
            VaultStorage.loadVault(bad, "secret", deriver)
            fail("Expected VaultException")
        } catch (e: VaultException) {
            assertEquals(VaultErrorReason.UNSUPPORTED_FORMAT, e.reason)
        }
    }

    @Test
    fun createNewVaultAndEnsureIds() {
        val (data, bytes) = VaultStorage.createNewVaultBytes("Str0ng!Pass", deriver)
        assertTrue(VaultStorage.isVaultBytes(bytes))
        val reloaded = VaultStorage.loadVault(bytes, "Str0ng!Pass", deriver)
        assertTrue(reloaded.entries.isEmpty())
        assertTrue(reloaded.trash.isEmpty())
        assertEquals(data.preferences, reloaded.preferences)

        val (fixed, changed) = VaultStorage.ensureEntryIds(
            listOf(PasswordEntry(name = "a"), PasswordEntry(id = "keep", name = "b")),
        )
        assertTrue(changed)
        assertEquals(32, fixed[0].id.length)
        assertEquals("keep", fixed[1].id)
    }
}
