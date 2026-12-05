package com.thriller1982.keyguard.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thriller1982.keyguard.core.i18n.I18n
import com.thriller1982.keyguard.core.model.EntryCategory
import com.thriller1982.keyguard.core.model.PasswordEntry
import com.thriller1982.keyguard.ui.state.AppScreen

fun categoryDisplayName(category: String): String = when (category) {
    EntryCategory.WEBSITE -> I18n.t("category_website")
    EntryCategory.EMAIL -> I18n.t("category_email")
    EntryCategory.SOCIAL -> I18n.t("category_social")
    EntryCategory.BANK -> I18n.t("category_bank")
    EntryCategory.OTHER -> I18n.t("category_other")
    else -> category
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun VaultHomeScreen(
    vaultName: String,
    entries: List<PasswordEntry>,
    trashCount: Int,
    searchQuery: String,
    categoryFilter: String,
    isMultiSelectMode: Boolean,
    selectedEntryIds: Set<String>,
    onSearchChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onEntryClick: (String) -> Unit,
    onEntryLongClick: (String) -> Unit,
    onSelectAll: (List<String>) -> Unit,
    onExitMultiSelect: () -> Unit,
    onBatchDelete: (Set<String>) -> Unit,
    onAddClick: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onRequestNewVault: () -> Unit,
    onRequestOpenVault: () -> Unit,
    onRequestImport: () -> Unit,
    onRequestExport: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    val filteredEntries = remember(entries, searchQuery, categoryFilter) {
        val q = searchQuery.lowercase()
        entries.filter { entry ->
            val catText = categoryDisplayName(entry.category)
            val matchesQuery = q.isEmpty() || listOf(
                entry.name,
                entry.url,
                entry.username,
                entry.category,
                catText,
                entry.notes,
                entry.updatedAt,
            ).any { it.isNotEmpty() && q in it.lowercase() }
            val matchesCat = categoryFilter == "all" || entry.category == categoryFilter
            matchesQuery && matchesCat
        }
    }

    Scaffold(
        topBar = {
            if (isMultiSelectMode) {
                TopAppBar(
                    title = { Text(I18n.t("selected_count", selectedEntryIds.size)) },
                    navigationIcon = {
                        IconButton(onClick = onExitMultiSelect) {
                            Icon(Icons.Filled.Close, contentDescription = I18n.t("entry_cancel"))
                        }
                    },
                    actions = {
                        IconButton(onClick = { onSelectAll(filteredEntries.map { it.id }) }) {
                            Icon(Icons.Filled.SelectAll, contentDescription = I18n.t("select_all"))
                        }
                        IconButton(
                            onClick = { showBatchDeleteConfirm = true },
                            enabled = selectedEntryIds.isNotEmpty(),
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = I18n.t("delete_btn"))
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text(I18n.t("app_name"), fontWeight = FontWeight.Bold)
                            Text(
                                text = vaultName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        TextButton(onClick = { onNavigate(AppScreen.TRASH) }) {
                            Text(
                                if (trashCount > 0) {
                                    I18n.t("trash_btn_with_count", trashCount)
                                } else {
                                    I18n.t("trash_btn")
                                },
                            )
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = I18n.t("more_actions"))
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(I18n.t("generator_btn")) },
                                    onClick = {
                                        menuExpanded = false
                                        onNavigate(AppScreen.GENERATOR)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(I18n.t("totp_btn")) },
                                    onClick = {
                                        menuExpanded = false
                                        onNavigate(AppScreen.TOTP)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(I18n.t("import_btn")) },
                                    onClick = {
                                        menuExpanded = false
                                        onRequestImport()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(I18n.t("export_btn")) },
                                    onClick = {
                                        menuExpanded = false
                                        onRequestExport()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(I18n.t("vault_new_btn")) },
                                    onClick = {
                                        menuExpanded = false
                                        onRequestNewVault()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(I18n.t("vault_open_btn")) },
                                    onClick = {
                                        menuExpanded = false
                                        onRequestOpenVault()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(I18n.t("settings_btn")) },
                                    onClick = {
                                        menuExpanded = false
                                        onNavigate(AppScreen.SETTINGS)
                                    },
                                )
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!isMultiSelectMode) {
                FloatingActionButton(onClick = onAddClick) {
                    Icon(Icons.Filled.Add, contentDescription = I18n.t("add_btn"))
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(I18n.t("search_placeholder")) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val categories = listOf("all") + EntryCategory.ALL
                categories.forEach { cat ->
                    val label = if (cat == "all") I18n.t("category_all") else categoryDisplayName(cat)
                    FilterChip(
                        selected = categoryFilter == cat,
                        onClick = { onCategoryChange(cat) },
                        label = { Text(label) },
                    )
                }
            }

            Text(
                text = I18n.tNamed("status_count", "shown" to filteredEntries.size, "total" to entries.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )

            if (filteredEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = I18n.t("empty_entries_hint"),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filteredEntries, key = { it.id }) { entry ->
                        val checked = entry.id in selectedEntryIds
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onEntryClick(entry.id) },
                                    onLongClick = { onEntryLongClick(entry.id) },
                                ),
                            colors = if (checked) {
                                CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                )
                            } else {
                                CardDefaults.cardColors()
                            },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (isMultiSelectMode) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { onEntryClick(entry.id) },
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = entry.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        AssistChip(
                                            onClick = {},
                                            label = {
                                                Text(
                                                    text = categoryDisplayName(entry.category),
                                                    style = MaterialTheme.typography.labelSmall,
                                                )
                                            },
                                        )
                                    }
                                    if (entry.username.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = entry.username,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (entry.url.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = entry.url,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBatchDeleteConfirm) {
        val count = selectedEntryIds.size
        val msg = if (count == 1) {
            val singleName = entries.firstOrNull { it.id in selectedEntryIds }?.name.orEmpty()
            I18n.t("confirm_move_to_trash_msg", singleName)
        } else {
            I18n.t("confirm_move_to_trash_msg_plural", count)
        }
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text(I18n.t("confirm_move_to_trash_title")) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBatchDeleteConfirm = false
                        onBatchDelete(selectedEntryIds)
                    },
                ) {
                    Text(I18n.t("confirm_delete_yes"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text(I18n.t("confirm_delete_no"))
                }
            },
        )
    }
}
