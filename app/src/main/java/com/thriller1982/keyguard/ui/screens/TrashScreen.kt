package com.thriller1982.keyguard.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thriller1982.keyguard.core.i18n.I18n
import com.thriller1982.keyguard.core.model.TrashEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    trash: List<TrashEntry>,
    onBack: () -> Unit,
    onRestore: (Set<String>) -> Unit,
    onDeletePermanently: (Set<String>) -> Unit,
    onEmptyTrash: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var confirmPermDelete by remember { mutableStateOf(false) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }

    val filteredTrash = remember(trash, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            trash
        } else {
            trash.filter { item ->
                val catText = categoryDisplayName(item.category)
                listOf(
                    item.name,
                    item.username,
                    item.url,
                    item.notes,
                    item.category,
                    catText,
                    item.deletedAt,
                    item.updatedAt,
                ).any { it.isNotEmpty() && q in it.lowercase() }
            }
        }
    }

    LaunchedEffect(trash) {
        val validIds = trash.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(validIds)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(I18n.t("trash_title")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = I18n.t("btn_ok"))
                    }
                },
                actions = {
                    if (filteredTrash.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val ids = filteredTrash.map { it.id }.toSet()
                                selectedIds = if (ids.all { it in selectedIds }) emptySet() else ids
                            },
                        ) {
                            Icon(Icons.Filled.SelectAll, contentDescription = I18n.t("select_all"))
                        }
                    }
                    TextButton(
                        onClick = { confirmEmptyTrash = true },
                        enabled = trash.isNotEmpty(),
                    ) {
                        Text(I18n.t("trash_empty_btn"))
                    }
                },
            )
        },
        bottomBar = {
            if (selectedIds.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onRestore(selectedIds) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.RestoreFromTrash, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("${I18n.t("trash_restore_btn")} (${selectedIds.size})")
                    }
                    OutlinedButton(
                        onClick = { confirmPermDelete = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(I18n.t("trash_permanent_delete_btn"))
                    }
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
                onValueChange = { searchQuery = it },
                placeholder = { Text(I18n.t("trash_search_placeholder")) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            val statusText = when {
                trash.isEmpty() -> I18n.t("trash_empty_hint")
                searchQuery.isNotBlank() && filteredTrash.size != trash.size ->
                    I18n.tNamed("status_count", "shown" to filteredTrash.size, "total" to trash.size)
                else -> I18n.t("trash_status_count", trash.size)
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            if (filteredTrash.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = I18n.t("trash_empty_hint"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filteredTrash, key = { it.id }) { item ->
                        val checked = item.id in selectedIds
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                                },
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
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                                    },
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (item.username.isNotEmpty()) {
                                        Text(
                                            text = item.username,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = "${categoryDisplayName(item.category)} · ${I18n.t("trash_deleted_at", item.deletedAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmPermDelete && selectedIds.isNotEmpty()) {
        val msg = if (selectedIds.size == 1) {
            val item = trash.firstOrNull { it.id in selectedIds }
            I18n.t("confirm_perm_delete_msg", item?.name.orEmpty())
        } else {
            I18n.t("confirm_perm_delete_msg_plural", selectedIds.size)
        }
        AlertDialog(
            onDismissRequest = { confirmPermDelete = false },
            title = { Text(I18n.t("confirm_perm_delete_title")) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmPermDelete = false
                        onDeletePermanently(selectedIds)
                    },
                ) {
                    Text(I18n.t("confirm_delete_yes"))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmPermDelete = false }) {
                    Text(I18n.t("confirm_delete_no"))
                }
            },
        )
    }

    if (confirmEmptyTrash) {
        AlertDialog(
            onDismissRequest = { confirmEmptyTrash = false },
            title = { Text(I18n.t("confirm_empty_trash_title")) },
            text = { Text(I18n.t("confirm_empty_trash_msg")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmEmptyTrash = false
                        onEmptyTrash()
                    },
                ) {
                    Text(I18n.t("confirm_delete_yes"))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmptyTrash = false }) {
                    Text(I18n.t("confirm_delete_no"))
                }
            },
        )
    }
}
