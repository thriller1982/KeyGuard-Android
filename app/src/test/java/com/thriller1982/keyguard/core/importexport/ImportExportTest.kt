package com.thriller1982.keyguard.core.importexport

import com.thriller1982.keyguard.core.model.EntryCategory
import com.thriller1982.keyguard.core.model.PasswordEntry
import com.thriller1982.keyguard.core.model.PasswordHistoryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportExportTest {
    @Test
    fun markdownRoundtripPreservesMultilineNotes() {
        val entries = listOf(
            PasswordEntry(
                name = "GitHub",
                url = "https://github.com",
                username = "alice",
                password = "p@ss#123",
                notes = "line 1\nline 2",
                category = EntryCategory.WEBSITE,
                updatedAt = "2026-12-05 20:00:00",
            ),
            PasswordEntry(
                name = "Mail",
                url = "https://mail.example.com",
                username = "bob",
                password = "secret",
                notes = "single note",
                category = EntryCategory.EMAIL,
            ),
        )

        val md = ImportExport.exportMarkdown(entries)
        val parsed = ImportExport.importMarkdown(md)
        assertEquals(2, parsed.size)
        assertEquals("GitHub", parsed[0].name)
        assertEquals("https://github.com", parsed[0].url)
        assertEquals("alice", parsed[0].username)
        assertEquals("p@ss#123", parsed[0].password)
        assertEquals(EntryCategory.WEBSITE, parsed[0].category)
        assertEquals("line 1\nline 2", parsed[0].notes)
        assertEquals("2026-12-05 20:00:00", parsed[0].updatedAt)
        assertEquals("Mail", parsed[1].name)
        assertEquals("single note", parsed[1].notes)
    }

    @Test
    fun csvRoundtripHandlesCommasQuotesAndNewlines() {
        val entries = listOf(
            PasswordEntry(
                name = "Bank, \"Main\"",
                url = "https://bank.local",
                username = "u1",
                password = "a,b\"c",
                notes = "row1\nrow2",
                category = EntryCategory.BANK,
                updatedAt = "2026-12-05 21:00:00",
            ),
        )
        val csv = ImportExport.exportCsv(entries)
        val parsed = ImportExport.importCsv(csv)
        assertEquals(1, parsed.size)
        assertEquals("Bank, \"Main\"", parsed[0].name)
        assertEquals("a,b\"c", parsed[0].password)
        assertEquals("row1\nrow2", parsed[0].notes)
        assertEquals(EntryCategory.BANK, parsed[0].category)
    }

    @Test
    fun jsonImportSanitizesCategoryHistoryAndEmptyNames() {
        val longHistory = (1..15).map { PasswordHistoryItem("old$it", "2026-01-01 00:00:00") }
        val entries = listOf(
            PasswordEntry(
                name = "Valid",
                category = "unknown_cat",
                passwordHistory = longHistory,
            ),
            PasswordEntry(name = "   ", password = "ignored"),
        )
        val json = ImportExport.exportJson(entries)
        val parsed = ImportExport.importJson(json)
        assertEquals(1, parsed.size)
        assertEquals("Valid", parsed[0].name)
        assertEquals(EntryCategory.OTHER, parsed[0].category)
        assertEquals(10, parsed[0].passwordHistory.size)
        assertTrue(parsed[0].id.isNotBlank())
    }
}
