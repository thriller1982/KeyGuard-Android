package com.thriller1982.keyguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.thriller1982.keyguard.core.i18n.I18n
import com.thriller1982.keyguard.core.model.VaultPreferences

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: VaultPreferences,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSaveSettings: (autoLockMinutes: Int, language: String) -> Unit,
    onChangeMasterPassword: (
        oldPass: String,
        newPass: String,
        confirmPass: String,
        onResult: (Boolean, String?) -> Unit,
    ) -> Unit,
) {
    var selectedAutoLock by remember(preferences) { mutableStateOf(preferences.autoLockMinutes) }
    var selectedLanguage by remember(preferences) { mutableStateOf(preferences.language) }
    var autoLockExpanded by remember { mutableStateOf(false) }
    var langExpanded by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }

    val autoLockOptions = listOf(
        0 to I18n.t("auto_lock_never"),
        1 to I18n.t("auto_lock_1min"),
        5 to I18n.t("auto_lock_5min"),
        15 to I18n.t("auto_lock_15min"),
        30 to I18n.t("auto_lock_30min"),
    )
    val languageOptions = listOf(
        "en" to "English",
        "zh" to "简体中文",
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(I18n.t("settings_title")) },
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ExposedDropdownMenuBox(
                expanded = autoLockExpanded,
                onExpandedChange = { autoLockExpanded = it },
            ) {
                OutlinedTextField(
                    value = autoLockOptions.firstOrNull { it.first == selectedAutoLock }?.second
                        ?: I18n.t("auto_lock_never"),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(I18n.t("settings_auto_lock")) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = autoLockExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = autoLockExpanded,
                    onDismissRequest = { autoLockExpanded = false },
                ) {
                    autoLockOptions.forEach { (minutes, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                selectedAutoLock = minutes
                                autoLockExpanded = false
                            },
                        )
                    }
                }
            }

            ExposedDropdownMenuBox(
                expanded = langExpanded,
                onExpandedChange = { langExpanded = it },
            ) {
                OutlinedTextField(
                    value = languageOptions.firstOrNull { it.first == selectedLanguage }?.second ?: "简体中文",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(I18n.t("settings_language")) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = langExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = langExpanded,
                    onDismissRequest = { langExpanded = false },
                ) {
                    languageOptions.forEach { (code, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                selectedLanguage = code
                                langExpanded = false
                            },
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { showChangePasswordDialog = true },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(I18n.t("change_master_pass_btn"))
            }

            Spacer(modifier = Modifier.weight(1f))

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
                    onClick = { onSaveSettings(selectedAutoLock, selectedLanguage) },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(I18n.t("entry_save"))
                }
            }
        }
    }

    if (showChangePasswordDialog) {
        ChangeMasterPasswordDialog(
            isBusy = isBusy,
            onDismiss = { showChangePasswordDialog = false },
            onSubmit = { oldPass, newPass, confirmPass, onError ->
                onChangeMasterPassword(oldPass, newPass, confirmPass) { ok, err ->
                    if (ok) {
                        showChangePasswordDialog = false
                    } else if (err != null) {
                        onError(err)
                    }
                }
            },
        )
    }
}

@Composable
private fun ChangeMasterPasswordDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        oldPass: String,
        newPass: String,
        confirmPass: String,
        onError: (String) -> Unit,
    ) -> Unit,
) {
    var oldPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text(I18n.t("change_pass_title")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = oldPass,
                    onValueChange = {
                        oldPass = it
                        errorMsg = null
                    },
                    label = { Text(I18n.t("old_pass_label")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = newPass,
                    onValueChange = {
                        newPass = it
                        errorMsg = null
                    },
                    label = { Text(I18n.t("new_pass_label")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = {
                        confirmPass = it
                        errorMsg = null
                    },
                    label = { Text(I18n.t("confirm_new_pass_label")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isBusy,
                onClick = {
                    onSubmit(oldPass, newPass, confirmPass) { msg ->
                        errorMsg = msg
                    }
                },
            ) {
                Text(I18n.t("entry_save"))
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isBusy,
                onClick = onDismiss,
            ) {
                Text(I18n.t("entry_cancel"))
            }
        },
    )
}
