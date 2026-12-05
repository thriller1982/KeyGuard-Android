package com.thriller1982.keyguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.thriller1982.keyguard.core.i18n.I18n
import com.thriller1982.keyguard.core.model.PasswordEntry
import com.thriller1982.keyguard.core.model.PasswordHistoryItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    entry: PasswordEntry,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCopy: (label: String, text: String, isSensitive: Boolean, message: String) -> Unit,
) {
    var showPassword by remember(entry.id) { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(I18n.t("entry_detail_title")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = I18n.t("entry_cancel"))
                    }
                },
                actions = {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = I18n.t("edit_btn"))
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = I18n.t("delete_btn"))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DetailFieldCard(
                label = I18n.t("entry_site"),
                value = entry.name,
                onCopy = if (entry.name.isNotEmpty()) {
                    {
                        onCopy(
                            I18n.t("entry_site"),
                            entry.name,
                            false,
                            "${I18n.t("entry_site")} ${I18n.t("copy_success")}",
                        )
                    }
                } else null,
            )

            DetailFieldCard(
                label = I18n.t("entry_url"),
                value = entry.url.ifEmpty { "-" },
                onCopy = if (entry.url.isNotEmpty()) {
                    {
                        onCopy(
                            I18n.t("entry_url"),
                            entry.url,
                            false,
                            "${I18n.t("entry_url")} ${I18n.t("copy_success")}",
                        )
                    }
                } else null,
            )

            DetailFieldCard(
                label = I18n.t("entry_user"),
                value = entry.username.ifEmpty { "-" },
                onCopy = if (entry.username.isNotEmpty()) {
                    {
                        onCopy(
                            I18n.t("entry_user"),
                            entry.username,
                            false,
                            I18n.t("copy_username_success"),
                        )
                    }
                } else null,
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = I18n.t("entry_pass"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = when {
                                entry.password.isEmpty() -> "-"
                                showPassword -> entry.password
                                else -> "••••••••"
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = if (showPassword) FontFamily.Monospace else FontFamily.Default,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        if (entry.password.isNotEmpty()) {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = I18n.t(if (showPassword) "hide_password" else "show_password"),
                                )
                            }
                            IconButton(
                                onClick = {
                                    onCopy(
                                        I18n.t("entry_pass"),
                                        entry.password,
                                        true,
                                        I18n.t("copy_password_success"),
                                    )
                                },
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = I18n.t("copy_pass_btn"))
                            }
                        }
                    }
                }
            }

            DetailFieldCard(
                label = I18n.t("entry_category"),
                value = categoryDisplayName(entry.category),
                onCopy = null,
            )

            DetailFieldCard(
                label = I18n.t("entry_notes"),
                value = entry.notes.ifEmpty { "-" },
                onCopy = if (entry.notes.isNotEmpty()) {
                    {
                        onCopy(
                            I18n.t("entry_notes"),
                            entry.notes,
                            false,
                            "${I18n.t("entry_notes")} ${I18n.t("copy_success")}",
                        )
                    }
                } else null,
            )

            if (entry.updatedAt.isNotEmpty()) {
                Text(
                    text = I18n.t("entry_modified_at", entry.updatedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (entry.passwordHistory.isNotEmpty()) {
                OutlinedButton(
                    onClick = { showHistoryDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.History, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("${I18n.t("entry_view_history")} (${entry.passwordHistory.size})")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(I18n.t("edit_btn"))
                }
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(I18n.t("delete_btn"))
                }
            }
        }
    }

    if (showHistoryDialog) {
        PasswordHistoryDialog(
            history = entry.passwordHistory,
            onCopyPassword = { pwd ->
                onCopy(
                    I18n.t("history_password"),
                    pwd,
                    true,
                    I18n.t("copy_password_success"),
                )
            },
            onDismiss = { showHistoryDialog = false },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(I18n.t("confirm_move_to_trash_title")) },
            text = { Text(I18n.t("confirm_move_to_trash_msg", entry.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                ) {
                    Text(I18n.t("confirm_delete_yes"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(I18n.t("confirm_delete_no"))
                }
            },
        )
    }
}

@Composable
private fun DetailFieldCard(
    label: String,
    value: String,
    onCopy: (() -> Unit)?,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (onCopy != null) {
                IconButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = I18n.t("copy_btn"))
                }
            }
        }
    }
}

@Composable
fun PasswordHistoryDialog(
    history: List<PasswordHistoryItem>,
    onCopyPassword: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var revealedIndices by remember { mutableStateOf(emptySet<Int>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(I18n.t("history_title")) },
        text = {
            if (history.isEmpty()) {
                Text(I18n.t("history_empty"))
            } else {
                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(history.withIndex().toList(), key = { it.index }) { (idx, item) ->
                        val revealed = idx in revealedIndices
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.date,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = if (revealed) item.password else "••••••••",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = if (revealed) FontFamily.Monospace else FontFamily.Default,
                                        ),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        revealedIndices = if (revealed) {
                                            revealedIndices - idx
                                        } else {
                                            revealedIndices + idx
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = null,
                                    )
                                }
                                IconButton(onClick = { onCopyPassword(item.password) }) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null)
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(I18n.t("btn_ok"))
            }
        },
    )
}
