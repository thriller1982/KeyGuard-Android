package com.thriller1982.keyguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.thriller1982.keyguard.core.crypto.CryptoUtils
import com.thriller1982.keyguard.core.i18n.I18n
import com.thriller1982.keyguard.core.model.EntryCategory
import com.thriller1982.keyguard.core.model.PasswordEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditScreen(
    existingEntry: PasswordEntry?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSave: (
        name: String,
        url: String,
        username: String,
        password: String,
        category: String,
        notes: String,
    ) -> Unit,
) {
    var name by remember(existingEntry?.id) { mutableStateOf(existingEntry?.name.orEmpty()) }
    var url by remember(existingEntry?.id) { mutableStateOf(existingEntry?.url.orEmpty()) }
    var username by remember(existingEntry?.id) { mutableStateOf(existingEntry?.username.orEmpty()) }
    var password by remember(existingEntry?.id) { mutableStateOf(existingEntry?.password.orEmpty()) }
    var category by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.category ?: EntryCategory.WEBSITE)
    }
    var notes by remember(existingEntry?.id) { mutableStateOf(existingEntry?.notes.orEmpty()) }
    var showPassword by remember { mutableStateOf(false) }
    var categoryDropdownExpanded by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf<String?>(null) }

    val strengthResult = remember(password) {
        if (password.isEmpty()) null else CryptoUtils.evaluatePasswordStrength(password)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        I18n.t(if (existingEntry == null) "entry_add_title" else "entry_edit_title"),
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !isBusy) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = I18n.t("entry_cancel"))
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
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = null
                },
                label = { Text(I18n.t("entry_site")) },
                isError = nameError != null,
                supportingText = nameError?.let { msg -> { Text(msg) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text(I18n.t("entry_url")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(I18n.t("entry_user")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(I18n.t("entry_pass")) },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = I18n.t(if (showPassword) "hide_password" else "show_password"),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (strengthResult != null) {
                val barColor = strengthColor(strengthResult.strength)
                LinearProgressIndicator(
                    progress = { strengthResult.score / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = barColor,
                )
                Text(
                    text = "${I18n.t("strength_${strengthResult.strength}")} (${strengthResult.score}/100)",
                    style = MaterialTheme.typography.bodySmall,
                    color = barColor,
                )
            }

            ExposedDropdownMenuBox(
                expanded = categoryDropdownExpanded,
                onExpandedChange = { categoryDropdownExpanded = it },
            ) {
                OutlinedTextField(
                    value = categoryDisplayName(category),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(I18n.t("entry_category")) },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = categoryDropdownExpanded,
                    onDismissRequest = { categoryDropdownExpanded = false },
                ) {
                    EntryCategory.ALL.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(categoryDisplayName(cat)) },
                            onClick = {
                                category = cat
                                categoryDropdownExpanded = false
                            },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(I18n.t("entry_notes")) },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )

            if (existingEntry != null && existingEntry.updatedAt.isNotEmpty()) {
                Text(
                    text = I18n.t("entry_modified_at", existingEntry.updatedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onBack,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(I18n.t("entry_cancel"))
                }
                Button(
                    onClick = {
                        if (name.trim().isEmpty()) {
                            nameError = I18n.t("error_empty_name")
                            return@Button
                        }
                        onSave(name, url, username, password, category, notes)
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(I18n.t("entry_save"))
                }
            }
        }
    }
}
