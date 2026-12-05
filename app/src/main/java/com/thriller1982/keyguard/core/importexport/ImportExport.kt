package com.thriller1982.keyguard.core.importexport

import com.thriller1982.keyguard.core.model.EntryCategory
import com.thriller1982.keyguard.core.model.PasswordEntry
import com.thriller1982.keyguard.core.model.PasswordHistoryItem
import com.thriller1982.keyguard.core.storage.VaultStorage
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

enum class DataFormat(val extension: String, val defaultFileName: String, val mimeType: String) {
    MARKDOWN("md", "passwords_export.md", "text/markdown"),
    CSV("csv", "passwords_export.csv", "text/csv"),
    JSON("json", "passwords_export.json", "application/json"),
}

object ImportExport {
    private val CSV_FIELDS = listOf(
        "name", "url", "username", "password", "category", "notes", "updated_at",
    )

    @OptIn(ExperimentalSerializationApi::class)
    private val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
        ignoreUnknownKeys = true
    }

    private val markdownSeparatorRegex = Regex("""(?:^|\r?\n)\s*---\s*(?:\r?\n|$)""")

    fun exportMarkdown(entries: List<PasswordEntry>): String {
        return entries.joinToString("\n\n---\n\n") { entry ->
            buildList {
                add("### ${entry.name}")
                add("- **URL**: ${entry.url}")
                add("- **Username**: ${entry.username}")
                add("- **Password**: ${entry.password}")
                add("- **Category**: ${entry.category}")
                if (entry.updatedAt.isNotEmpty()) {
                    add("- **Modified**: ${entry.updatedAt}")
                }
                val notes = entry.notes
                if ('\n' in notes) {
                    add("- **Notes**: ${notes.replace("\n", "\n  ")}")
                } else {
                    add("- **Notes**: $notes")
                }
            }.joinToString("\n")
        }
    }

    fun importMarkdown(content: String): List<PasswordEntry> {
        val sections = markdownSeparatorRegex.split(content)
        val entries = mutableListOf<PasswordEntry>()
        for (rawSection in sections) {
            val section = rawSection.trim('\r', '\n')
            if (section.isBlank()) continue
            val lines = section.lines()
            if (lines.isEmpty()) continue

            var name = ""
            var url = ""
            var username = ""
            var password = ""
            var category = EntryCategory.OTHER
            var updatedAt = ""
            val notesLines = mutableListOf<String>()
            var isNotes = false

            val firstTrimmed = lines[0].trimStart()
            if (firstTrimmed.startsWith("### ")) {
                name = firstTrimmed.removePrefix("### ").trim()
            }

            for (rawLine in lines.drop(1)) {
                val stripped = rawLine.trim()
                when {
                    stripped.startsWith("- **URL**: ") -> {
                        url = stripped.removePrefix("- **URL**: ").trim()
                        isNotes = false
                    }
                    stripped.startsWith("- **Username**: ") -> {
                        username = stripped.removePrefix("- **Username**: ").trim()
                        isNotes = false
                    }
                    stripped.startsWith("- **Password**: ") -> {
                        password = stripped.removePrefix("- **Password**: ").trim()
                        isNotes = false
                    }
                    stripped.startsWith("- **Category**: ") -> {
                        category = stripped.removePrefix("- **Category**: ").trim()
                        isNotes = false
                    }
                    stripped.startsWith("- **Modified**: ") -> {
                        updatedAt = stripped.removePrefix("- **Modified**: ").trim()
                        isNotes = false
                    }
                    stripped.startsWith("- **Notes**:") -> {
                        val firstNote = stripped.removePrefix("- **Notes**:").trim()
                        if (firstNote.isNotEmpty()) {
                            notesLines.add(firstNote)
                        }
                        isNotes = true
                    }
                    isNotes -> {
                        if (rawLine.startsWith("  ")) {
                            notesLines.add(rawLine.substring(2))
                        } else {
                            notesLines.add(rawLine)
                        }
                    }
                }
            }

            if (name.isEmpty()) continue
            entries.add(
                PasswordEntry(
                    name = name,
                    url = url,
                    username = username,
                    password = password,
                    notes = notesLines.joinToString("\n"),
                    category = category,
                    updatedAt = updatedAt,
                )
            )
        }
        return sanitizeImportEntries(entries)
    }

    fun exportCsv(entries: List<PasswordEntry>): String {
        val sb = StringBuilder()
        sb.append(CSV_FIELDS.joinToString(",")).append('\n')
        for (entry in entries) {
            val values = listOf(
                entry.name,
                entry.url,
                entry.username,
                entry.password,
                entry.category,
                entry.notes,
                entry.updatedAt,
            )
            sb.append(values.joinToString(",") { escapeCsvField(it) }).append('\n')
        }
        return sb.toString()
    }

    fun importCsv(content: String): List<PasswordEntry> {
        val rows = parseCsvRows(content)
        if (rows.isEmpty()) return emptyList()
        val headers = rows[0].mapIndexed { index, h ->
            val cleaned = if (index == 0) h.removePrefix("\uFEFF") else h
            cleaned.trim()
        }
        val headerIndex = headers.withIndex().associate { (i, h) -> h to i }

        val entries = mutableListOf<PasswordEntry>()
        for (row in rows.drop(1)) {
            fun col(key: String): String {
                val idx = headerIndex[key] ?: return ""
                return row.getOrNull(idx) ?: ""
            }
            val name = col("name")
            if (name.isEmpty()) continue
            entries.add(
                PasswordEntry(
                    name = name,
                    url = col("url"),
                    username = col("username"),
                    password = col("password"),
                    notes = col("notes"),
                    category = col("category").ifEmpty { EntryCategory.OTHER },
                    updatedAt = col("updated_at"),
                )
            )
        }
        return sanitizeImportEntries(entries)
    }

    fun exportJson(entries: List<PasswordEntry>): String {
        val arr = buildJsonArray {
            entries.forEach { entry ->
                add(buildJsonObject {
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
                })
            }
        }
        return prettyJson.encodeToString(JsonArray.serializer(), arr)
    }

    fun importJson(content: String): List<PasswordEntry> {
        val elem = prettyJson.parseToJsonElement(content)
        val arr = elem as? JsonArray ?: return emptyList()
        val raw = arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val history = (obj["password_history"] as? JsonArray)?.mapNotNull { hItem ->
                val hObj = hItem as? JsonObject ?: return@mapNotNull null
                val oldPwd = (hObj["password"] as? JsonPrimitive)?.contentOrNull ?: ""
                if (oldPwd.isEmpty()) return@mapNotNull null
                PasswordHistoryItem(
                    password = oldPwd,
                    date = (hObj["date"] as? JsonPrimitive)?.contentOrNull ?: "",
                )
            }?.take(VaultStorage.PASSWORD_HISTORY_LIMIT) ?: emptyList()

            PasswordEntry(
                id = (obj["id"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                name = (obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                url = (obj["url"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                username = (obj["username"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                password = (obj["password"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                notes = (obj["notes"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                category = (obj["category"] as? JsonPrimitive)?.contentOrNull ?: EntryCategory.OTHER,
                passwordHistory = history,
                createdAt = (obj["created_at"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                updatedAt = (obj["updated_at"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            )
        }
        return sanitizeImportEntries(raw)
    }

    fun sanitizeImportEntries(entries: List<PasswordEntry>): List<PasswordEntry> {
        return entries.mapNotNull { raw ->
            val cleanName = raw.name.trim()
            if (cleanName.isEmpty()) return@mapNotNull null
            PasswordEntry(
                id = raw.id.ifBlank { VaultStorage.newEntryId() },
                name = cleanName,
                url = raw.url.trim(),
                username = raw.username.trim(),
                password = raw.password,
                notes = raw.notes,
                category = EntryCategory.normalize(raw.category),
                passwordHistory = raw.passwordHistory
                    .filter { it.password.isNotEmpty() }
                    .take(VaultStorage.PASSWORD_HISTORY_LIMIT),
                createdAt = raw.createdAt,
                updatedAt = raw.updatedAt,
            )
        }
    }

    private fun escapeCsvField(value: String): String {
        val needsQuote = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuote) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    private fun parseCsvRows(content: String): List<List<String>> {
        if (content.isEmpty()) return emptyList()
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < content.length) {
            val ch = content[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < content.length && content[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    }
                    inQuotes = false
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                        if (i + 1 < content.length && content[i + 1] == '\n') {
                            i++
                        }
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow.toList())
        }
        return rows
    }
}
