package com.thriller1982.keyguard.core.storage

import android.content.ContentResolver
import android.net.Uri
import com.thriller1982.keyguard.core.crypto.Argon2Deriver
import com.thriller1982.keyguard.core.crypto.Argon2Params
import com.thriller1982.keyguard.core.crypto.CryptoUtils
import com.thriller1982.keyguard.core.crypto.Fernet
import com.thriller1982.keyguard.core.crypto.InvalidFernetTokenException
import com.thriller1982.keyguard.core.crypto.KdfSpec
import com.thriller1982.keyguard.core.model.EntryCategory
import com.thriller1982.keyguard.core.model.PasswordEntry
import com.thriller1982.keyguard.core.model.PasswordHistoryItem
import com.thriller1982.keyguard.core.model.TrashEntry
import com.thriller1982.keyguard.core.model.VaultData
import com.thriller1982.keyguard.core.model.VaultPreferences
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

enum class VaultErrorReason {
    MISSING_FILE,
    READ_FAILED,
    INVALID_JSON,
    INVALID_FORMAT,
    UNSUPPORTED_FORMAT,
    UNSUPPORTED_VERSION,
    WRONG_PASSWORD,
    DECRYPT_FAILED,
    INVALID_DATA,
    WRITE_FAILED,
    VERIFY_FAILED,
}

class VaultException(
    val reason: VaultErrorReason,
    message: String = reason.name,
    cause: Throwable? = null,
) : Exception(message, cause)

object VaultStorage {
    const val VAULT_MAGIC = "KGVLT"
    const val VAULT_VERSION = 3
    const val VAULT_EXT = ".kgvault"
    const val DEFAULT_VAULT_FILENAME = "KeyGuard.kgvault"
    const val PASSWORD_HISTORY_LIMIT = 10

    private val timestampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    @OptIn(ExperimentalSerializationApi::class)
    private val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
        ignoreUnknownKeys = true
    }

    fun nowTimestamp(): String = LocalDateTime.now().format(timestampFormatter)

    fun newEntryId(): String = UUID.randomUUID().toString().replace("-", "")

    fun isVaultBytes(bytes: ByteArray): Boolean {
        val text = try {
            bytes.toString(Charsets.UTF_8)
        } catch (_: Exception) {
            return false
        }
        val element = try {
            prettyJson.parseToJsonElement(text)
        } catch (_: Exception) {
            return false
        }
        val obj = element as? JsonObject ?: return false
        val magic = (obj["magic"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        return magic == VAULT_MAGIC
    }

    fun loadVault(
        bytes: ByteArray,
        password: String,
        deriver: Argon2Deriver,
    ): VaultData {
        val container = parseContainerJson(bytes)
        val kdfSpec = extractKdfSpec(container)
        val salt = hexToBytes(kdfSpec.saltHex)
            ?: throw VaultException(VaultErrorReason.INVALID_FORMAT, "Invalid salt hex")

        val encryptedHex = (container["data"] as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.contentOrNull
            ?: throw VaultException(VaultErrorReason.INVALID_FORMAT, "Missing data field")

        val key = try {
            CryptoUtils.deriveKeyForKdf(password, salt, kdfSpec, deriver)
        } catch (e: IllegalArgumentException) {
            throw VaultException(VaultErrorReason.INVALID_FORMAT, e.message ?: "Unsupported KDF", e)
        }

        val payload = decryptPayload(encryptedHex, key)
        return buildVaultData(payload, key, salt, kdfSpec)
    }

    fun loadVaultByKey(
        bytes: ByteArray,
        key: ByteArray,
    ): VaultData {
        val container = parseContainerJson(bytes)
        val kdfSpec = extractKdfSpec(container)
        val salt = hexToBytes(kdfSpec.saltHex)
            ?: throw VaultException(VaultErrorReason.INVALID_FORMAT, "Invalid salt hex")

        val encryptedHex = (container["data"] as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.contentOrNull
            ?: throw VaultException(VaultErrorReason.INVALID_FORMAT, "Missing data field")

        val payload = decryptPayload(encryptedHex, key)
        return buildVaultData(payload, key, salt, kdfSpec)
    }

    fun serializeVaultVerified(
        entries: List<PasswordEntry>,
        preferences: VaultPreferences,
        key: ByteArray,
        salt: ByteArray,
        kdfSpec: KdfSpec,
        trash: List<TrashEntry> = emptyList(),
    ): ByteArray {
        val payloadObj = buildJsonObject {
            put("entries", buildJsonArray {
                entries.forEach { add(entryToJson(it)) }
            })
            put("preferences", preferencesToJson(preferences))
            put("trash", buildJsonArray {
                trash.forEach { add(trashEntryToJson(it)) }
            })
        }
        val rawPayload = prettyJson.encodeToString(JsonObject.serializer(), payloadObj)
            .toByteArray(Charsets.UTF_8)

        val encryptedHex = bytesToHex(Fernet.encrypt(rawPayload, key))
        val containerObj = buildJsonObject {
            put("magic", VAULT_MAGIC)
            put("version", VAULT_VERSION)
            put("kdf", buildJsonObject {
                put("algorithm", kdfSpec.algorithm)
                put("salt", bytesToHex(salt))
                put("params", buildJsonObject {
                    put("time_cost", kdfSpec.params.timeCost)
                    put("memory_cost_kib", kdfSpec.params.memoryCostKib)
                    put("parallelism", kdfSpec.params.parallelism)
                })
            })
            put("data", encryptedHex)
        }
        val outBytes = prettyJson.encodeToString(JsonObject.serializer(), containerObj)
            .toByteArray(Charsets.UTF_8)

        // 写盘前在内存中反向解密自检，确保格式与密文完整可解
        try {
            loadVaultByKey(outBytes, key)
        } catch (e: Exception) {
            throw VaultException(VaultErrorReason.VERIFY_FAILED, "Self-verify failed before write", e)
        }
        return outBytes
    }

    fun createNewVaultBytes(
        password: String,
        deriver: Argon2Deriver,
        preferences: VaultPreferences = VaultPreferences.DEFAULT,
    ): Pair<VaultData, ByteArray> {
        val salt = CryptoUtils.generateSalt()
        val kdfSpec = KdfSpec(
            algorithm = "argon2id",
            saltHex = bytesToHex(salt),
            params = CryptoUtils.DEFAULT_ARGON2_PARAMS,
        )
        val key = CryptoUtils.deriveKeyForKdf(password, salt, kdfSpec, deriver)
        val bytes = serializeVaultVerified(
            entries = emptyList(),
            preferences = preferences,
            key = key,
            salt = salt,
            kdfSpec = kdfSpec,
            trash = emptyList(),
        )
        val data = VaultData(
            entries = emptyList(),
            preferences = preferences,
            masterKey = key,
            masterSalt = salt,
            kdfSpec = kdfSpec,
            trash = emptyList(),
        )
        return data to bytes
    }

    fun ensureEntryIds(entries: List<PasswordEntry>): Pair<List<PasswordEntry>, Boolean> {
        var changed = false
        val out = entries.map { entry ->
            if (entry.id.isBlank()) {
                changed = true
                entry.copy(id = newEntryId())
            } else {
                entry
            }
        }
        return out to changed
    }

    fun ensureTrashIds(trash: List<TrashEntry>): Pair<List<TrashEntry>, Boolean> {
        var changed = false
        val out = trash.map { entry ->
            if (entry.id.isBlank()) {
                changed = true
                entry.copy(id = newEntryId())
            } else {
                entry
            }
        }
        return out to changed
    }

    fun readBytesFromUri(contentResolver: ContentResolver, uri: Uri): ByteArray {
        return try {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw VaultException(VaultErrorReason.MISSING_FILE, "Cannot open input stream")
        } catch (e: VaultException) {
            throw e
        } catch (e: java.io.FileNotFoundException) {
            throw VaultException(VaultErrorReason.MISSING_FILE, e.message ?: "File not found", e)
        } catch (e: SecurityException) {
            throw VaultException(VaultErrorReason.MISSING_FILE, e.message ?: "Permission denied", e)
        } catch (e: Exception) {
            throw VaultException(VaultErrorReason.READ_FAILED, e.message ?: "Read failed", e)
        }
    }

    fun writeVerifiedBytesToUri(
        contentResolver: ContentResolver,
        uri: Uri,
        verifiedBytes: ByteArray,
    ) {
        try {
            val pfd = try {
                contentResolver.openFileDescriptor(uri, "wt")
            } catch (_: Exception) {
                null
            }
            if (pfd != null) {
                pfd.use { descriptor ->
                    FileOutputStream(descriptor.fileDescriptor).use { fos ->
                        fos.channel.truncate(0)
                        fos.write(verifiedBytes)
                        fos.flush()
                        runCatching { descriptor.fileDescriptor.sync() }
                    }
                }
                return
            }

            val stream = try {
                contentResolver.openOutputStream(uri, "wt")
            } catch (_: Exception) {
                contentResolver.openOutputStream(uri, "w")
            } ?: throw VaultException(VaultErrorReason.WRITE_FAILED, "Cannot open output stream")

            stream.use { out ->
                out.write(verifiedBytes)
                out.flush()
            }
        } catch (e: VaultException) {
            throw e
        } catch (e: Exception) {
            throw VaultException(VaultErrorReason.WRITE_FAILED, e.message ?: "Write failed", e)
        }
    }

    private fun parseContainerJson(bytes: ByteArray): JsonObject {
        val text = try {
            bytes.toString(Charsets.UTF_8)
        } catch (e: Exception) {
            throw VaultException(VaultErrorReason.INVALID_JSON, "Invalid UTF-8", e)
        }
        val elem = try {
            prettyJson.parseToJsonElement(text)
        } catch (e: Exception) {
            throw VaultException(VaultErrorReason.INVALID_JSON, "Invalid JSON", e)
        }
        val obj = elem as? JsonObject
            ?: throw VaultException(VaultErrorReason.INVALID_FORMAT, "Container is not a JSON object")

        val magic = (obj["magic"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        if (magic != VAULT_MAGIC) {
            throw VaultException(VaultErrorReason.UNSUPPORTED_FORMAT, "Invalid magic: $magic")
        }
        val version = (obj["version"] as? JsonPrimitive)?.intOrNull
        if (version != VAULT_VERSION) {
            throw VaultException(VaultErrorReason.UNSUPPORTED_VERSION, "Unsupported version: $version")
        }
        return obj
    }

    private fun extractKdfSpec(container: JsonObject): KdfSpec {
        val kdfObj = container["kdf"] as? JsonObject
            ?: throw VaultException(VaultErrorReason.INVALID_FORMAT, "Missing kdf")
        val algorithm = (kdfObj["algorithm"] as? JsonPrimitive)?.contentOrNull
            ?: throw VaultException(VaultErrorReason.INVALID_FORMAT, "Missing kdf algorithm")
        val saltHex = (kdfObj["salt"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            ?: throw VaultException(VaultErrorReason.INVALID_FORMAT, "Missing kdf salt")

        val paramsObj = kdfObj["params"] as? JsonObject
        val defaults = CryptoUtils.DEFAULT_ARGON2_PARAMS
        val params = Argon2Params(
            timeCost = (paramsObj?.get("time_cost") as? JsonPrimitive)?.intOrNull ?: defaults.timeCost,
            memoryCostKib = (paramsObj?.get("memory_cost_kib") as? JsonPrimitive)?.intOrNull
                ?: defaults.memoryCostKib,
            parallelism = (paramsObj?.get("parallelism") as? JsonPrimitive)?.intOrNull ?: defaults.parallelism,
        )
        return KdfSpec(algorithm = algorithm, saltHex = saltHex, params = params)
    }

    private fun decryptPayload(encryptedHex: String, key: ByteArray): JsonObject {
        val encryptedBytes = hexToBytes(encryptedHex)
            ?: throw VaultException(VaultErrorReason.INVALID_FORMAT, "Invalid encrypted hex")

        val decryptedText = try {
            Fernet.decrypt(encryptedBytes, key).toString(Charsets.UTF_8)
        } catch (e: InvalidFernetTokenException) {
            throw VaultException(VaultErrorReason.WRONG_PASSWORD, "Wrong password or invalid token", e)
        } catch (e: Exception) {
            throw VaultException(VaultErrorReason.DECRYPT_FAILED, "Decrypt failed", e)
        }

        val elem = try {
            prettyJson.parseToJsonElement(decryptedText)
        } catch (e: Exception) {
            throw VaultException(VaultErrorReason.INVALID_DATA, "Invalid decrypted JSON", e)
        }
        return elem as? JsonObject
            ?: throw VaultException(VaultErrorReason.INVALID_DATA, "Payload is not JSON object")
    }

    private fun buildVaultData(
        payload: JsonObject,
        key: ByteArray,
        salt: ByteArray,
        kdfSpec: KdfSpec,
    ): VaultData {
        val rawEntries = payload["entries"]
        val entriesArr = when (rawEntries) {
            null -> emptyList()
            is JsonArray -> rawEntries
            else -> throw VaultException(VaultErrorReason.INVALID_FORMAT, "entries must be array")
        }
        val entries = entriesArr.map { elem ->
            val obj = elem as? JsonObject
                ?: throw VaultException(VaultErrorReason.INVALID_FORMAT, "entry must be object")
            jsonToEntry(obj)
        }

        val prefsObj = payload["preferences"] as? JsonObject
        val preferences = if (prefsObj != null) {
            VaultPreferences.fromRawMap(prefsObj)
        } else {
            VaultPreferences.DEFAULT
        }

        val rawTrash = payload["trash"] as? JsonArray
        val trash = rawTrash?.mapNotNull { elem ->
            (elem as? JsonObject)?.let { jsonToTrashEntry(it) }
        } ?: emptyList()

        return VaultData(
            entries = entries,
            preferences = preferences,
            masterKey = key,
            masterSalt = salt,
            kdfSpec = kdfSpec,
            trash = trash,
        )
    }

    private fun jsonToHistory(elem: JsonElement?): List<PasswordHistoryItem> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            PasswordHistoryItem(
                password = obj.str("password"),
                date = obj.str("date"),
            )
        }
    }

    private fun jsonToEntry(obj: JsonObject): PasswordEntry {
        val history = jsonToHistory(obj["password_history"])
        val rawUpdatedAt = obj.str("updated_at")
        val updatedAt = rawUpdatedAt.ifEmpty {
            history.firstOrNull()?.date.orEmpty()
        }
        return PasswordEntry(
            id = obj.str("id"),
            name = obj.str("name"),
            url = obj.str("url"),
            username = obj.str("username"),
            password = obj.str("password"),
            notes = obj.str("notes"),
            category = obj.str("category").ifEmpty { EntryCategory.OTHER },
            passwordHistory = history,
            createdAt = obj.str("created_at"),
            updatedAt = updatedAt,
        )
    }

    private fun jsonToTrashEntry(obj: JsonObject): TrashEntry {
        val history = jsonToHistory(obj["password_history"])
        val rawUpdatedAt = obj.str("updated_at")
        val updatedAt = rawUpdatedAt.ifEmpty {
            history.firstOrNull()?.date.orEmpty()
        }
        val deletedAt = obj.str("deleted_at").ifEmpty { nowTimestamp() }
        return TrashEntry(
            id = obj.str("id"),
            name = obj.str("name"),
            url = obj.str("url"),
            username = obj.str("username"),
            password = obj.str("password"),
            notes = obj.str("notes"),
            category = obj.str("category").ifEmpty { EntryCategory.OTHER },
            passwordHistory = history,
            createdAt = obj.str("created_at"),
            updatedAt = updatedAt,
            deletedAt = deletedAt,
        )
    }

    private fun entryToJson(entry: PasswordEntry): JsonObject = buildJsonObject {
        if (entry.id.isNotEmpty()) put("id", entry.id)
        put("name", entry.name)
        put("url", entry.url)
        put("username", entry.username)
        put("password", entry.password)
        put("notes", entry.notes)
        put("category", entry.category)
        put("password_history", buildJsonArray {
            entry.passwordHistory.forEach { h ->
                add(buildJsonObject {
                    put("password", h.password)
                    put("date", h.date)
                })
            }
        })
        if (entry.createdAt.isNotEmpty()) put("created_at", entry.createdAt)
        put("updated_at", entry.updatedAt)
    }

    private fun trashEntryToJson(entry: TrashEntry): JsonObject = buildJsonObject {
        if (entry.id.isNotEmpty()) put("id", entry.id)
        put("name", entry.name)
        put("url", entry.url)
        put("username", entry.username)
        put("password", entry.password)
        put("notes", entry.notes)
        put("category", entry.category)
        put("password_history", buildJsonArray {
            entry.passwordHistory.forEach { h ->
                add(buildJsonObject {
                    put("password", h.password)
                    put("date", h.date)
                })
            }
        })
        if (entry.createdAt.isNotEmpty()) put("created_at", entry.createdAt)
        put("updated_at", entry.updatedAt)
        put("deleted_at", entry.deletedAt)
    }

    private fun preferencesToJson(prefs: VaultPreferences): JsonObject = buildJsonObject {
        put("language", prefs.language)
        put("auto_lock_minutes", prefs.autoLockMinutes)
        put("column_widths", buildJsonArray {
            prefs.columnWidths.forEach { add(JsonPrimitive(it)) }
        })
        prefs.extra.forEach { (k, v) -> put(k, v) }
    }

    private fun JsonObject.str(key: String): String {
        val p = this[key] as? JsonPrimitive ?: return ""
        return p.contentOrNull ?: ""
    }

    fun bytesToHex(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }

    fun hexToBytes(hex: String): ByteArray? {
        val cleaned = hex.trim()
        if (cleaned.length % 2 != 0) return null
        val out = ByteArray(cleaned.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(cleaned[i * 2], 16)
            val lo = Character.digit(cleaned[i * 2 + 1], 16)
            if (hi == -1 || lo == -1) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}
