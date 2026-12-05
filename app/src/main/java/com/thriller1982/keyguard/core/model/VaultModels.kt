package com.thriller1982.keyguard.core.model

import com.thriller1982.keyguard.core.crypto.KdfSpec
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

object EntryCategory {
    const val WEBSITE = "website"
    const val EMAIL = "email"
    const val SOCIAL = "social"
    const val BANK = "bank"
    const val OTHER = "other"

    val ALL = listOf(WEBSITE, EMAIL, SOCIAL, BANK, OTHER)
    val VALID_SET = ALL.toSet()

    fun normalize(raw: String?): String {
        val cleaned = raw?.trim()?.lowercase().orEmpty()
        return if (cleaned in VALID_SET) cleaned else OTHER
    }
}

data class PasswordHistoryItem(
    val password: String,
    val date: String,
)

data class PasswordEntry(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val username: String = "",
    val password: String = "",
    val notes: String = "",
    val category: String = EntryCategory.OTHER,
    val passwordHistory: List<PasswordHistoryItem> = emptyList(),
    val createdAt: String = "",
    val updatedAt: String = "",
)

data class TrashEntry(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val username: String = "",
    val password: String = "",
    val notes: String = "",
    val category: String = EntryCategory.OTHER,
    val passwordHistory: List<PasswordHistoryItem> = emptyList(),
    val createdAt: String = "",
    val updatedAt: String = "",
    val deletedAt: String = "",
) {
    fun toPasswordEntry(): PasswordEntry = PasswordEntry(
        id = id,
        name = name,
        url = url,
        username = username,
        password = password,
        notes = notes,
        category = category,
        passwordHistory = passwordHistory,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    companion object {
        fun fromPasswordEntry(entry: PasswordEntry, deletedAt: String): TrashEntry = TrashEntry(
            id = entry.id,
            name = entry.name,
            url = entry.url,
            username = entry.username,
            password = entry.password,
            notes = entry.notes,
            category = entry.category,
            passwordHistory = entry.passwordHistory,
            createdAt = entry.createdAt,
            updatedAt = entry.updatedAt,
            deletedAt = deletedAt,
        )
    }
}

data class VaultPreferences(
    val language: String = "zh",
    val autoLockMinutes: Int = 0,
    val columnWidths: List<Int> = emptyList(),
    val extra: Map<String, JsonElement> = emptyMap(),
) {
    companion object {
        val DEFAULT = VaultPreferences()

        fun fromRawMap(raw: Map<String, JsonElement>): VaultPreferences {
            val lang = (raw["language"] as? JsonPrimitive)?.contentOrNull ?: DEFAULT.language
            val autoLock = (raw["auto_lock_minutes"] as? JsonPrimitive)?.intOrNull ?: DEFAULT.autoLockMinutes
            val colWidths = (raw["column_widths"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }
                ?: emptyList()
            val extra = raw.filterKeys {
                it != "language" && it != "auto_lock_minutes" && it != "column_widths"
            }
            return VaultPreferences(
                language = lang,
                autoLockMinutes = autoLock,
                columnWidths = colWidths,
                extra = extra,
            )
        }
    }
}

data class VaultData(
    val entries: List<PasswordEntry>,
    val preferences: VaultPreferences,
    val masterKey: ByteArray,
    val masterSalt: ByteArray,
    val kdfSpec: KdfSpec,
    val trash: List<TrashEntry>,
)
