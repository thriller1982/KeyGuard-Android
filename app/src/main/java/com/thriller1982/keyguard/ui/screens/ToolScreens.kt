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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thriller1982.keyguard.core.crypto.CryptoUtils
import com.thriller1982.keyguard.core.crypto.TotpStatus
import com.thriller1982.keyguard.core.i18n.I18n
import com.thriller1982.keyguard.core.importexport.DataFormat
import com.thriller1982.keyguard.core.model.TrashEntry
import com.thriller1982.keyguard.core.model.VaultPreferences
import kotlinx.coroutines.delay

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeneratorScreen(
    onBack: () -> Unit,
    onCopyPassword: (String) -> Unit,
) {
    var lengthText by remember { mutableStateOf("16") }
    var useUpper by remember { mutableStateOf(true) }
    var useLower by remember { mutableStateOf(true) }
    var useDigits by remember { mutableStateOf(true) }
    var useSymbols by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val strengthResult = remember(result) {
        if (result.isEmpty()) null else CryptoUtils.evaluatePasswordStrength(result)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(I18n.t("gen_title")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = I18n.t("btn_ok"))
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = lengthText,
                onValueChange = {
                    lengthText = it
                    errorMsg = null
                },
                label = { Text(I18n.t("gen_length")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            CheckOptionRow(I18n.t("gen_uppercase"), useUpper) { useUpper = it }
            CheckOptionRow(I18n.t("gen_lowercase"), useLower) { useLower = it }
            CheckOptionRow(I18n.t("gen_digits"), useDigits) { useDigits = it }
            CheckOptionRow(I18n.t("gen_symbols"), useSymbols) { useSymbols = it }

            OutlinedTextField(
                value = result,
                onValueChange = {},
                readOnly = true,
                label = { Text(I18n.t("gen_result")) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth(),
            )

            if (strengthResult != null) {
                Text(
                    text = I18n.t("strength_score", strengthResult.score),
                    style = MaterialTheme.typography.bodyMedium,
                    color = strengthColor(strengthResult.strength),
                )
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = errorMsg!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = {
                        val len = lengthText.trim().toIntOrNull()
                        if (len == null || len < 1 || len > 128) {
                            errorMsg = I18n.t("gen_invalid_len")
                            return@Button
                        }
                        if (!useUpper && !useLower && !useDigits && !useSymbols) {
                            errorMsg = I18n.t("gen_no_charset")
                            return@Button
                        }
                        errorMsg = null
                        result = CryptoUtils.generateRandomPassword(
                            length = len,
                            includeUppercase = useUpper,
                            includeLowercase = useLower,
                            includeDigits = useDigits,
                            includeSymbols = useSymbols,
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(I18n.t("gen_btn"))
                }
                OutlinedButton(
                    onClick = { if (result.isNotEmpty()) onCopyPassword(result) },
                    enabled = result.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(I18n.t("gen_copy"))
                }
            }
        }
    }
}

@Composable
private fun CheckOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TotpScreen(
    initialSecret: String,
    onSecretChanged: (String) -> Unit,
    onBack: () -> Unit,
    onCopyCode: (String) -> Unit,
) {
    var secret by remember { mutableStateOf(initialSecret) }
    var tick by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }
    var copiedBanner by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            tick = System.currentTimeMillis() / 1000L
            delay(1000L)
        }
    }

    LaunchedEffect(copiedBanner) {
        if (copiedBanner) {
            delay(1500L)
            copiedBanner = false
        }
    }

    val totpResult = remember(secret, tick) {
        CryptoUtils.generateTotp(secret, forTimeSeconds = tick.toDouble())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(I18n.t("totp_title")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = I18n.t("btn_ok"))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = secret,
                onValueChange = {
                    secret = it
                    onSecretChanged(it.trim())
                },
                label = { Text(I18n.t("totp_secret_label")) },
                placeholder = { Text(I18n.t("totp_secret_placeholder")) },
                trailingIcon = {
                    if (secret.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                secret = ""
                                onSecretChanged("")
                            },
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val formattedCode = if (totpResult.status == TotpStatus.OK && totpResult.code.length == 6) {
                        "${totpResult.code.substring(0, 3)} ${totpResult.code.substring(3)}"
                    } else {
                        "------"
                    }
                    Text(
                        text = formattedCode,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    val barColor = if (totpResult.remainingSeconds <= 5) {
                        Color(0xFFE74C3C)
                    } else {
                        Color(0xFF3498DB)
                    }
                    LinearProgressIndicator(
                        progress = { totpResult.remainingSeconds / 30f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = barColor,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val statusText = when (totpResult.status) {
                        TotpStatus.OK -> I18n.tNamed("totp_countdown", "sec" to totpResult.remainingSeconds)
                        TotpStatus.INVALID -> I18n.t("totp_invalid_secret")
                        TotpStatus.EMPTY -> I18n.t("totp_empty_hint")
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (totpResult.status == TotpStatus.INVALID) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Button(
                onClick = {
                    if (totpResult.status == TotpStatus.OK) {
                        onCopyCode(totpResult.code)
                        copiedBanner = true
                    }
                },
                enabled = totpResult.status == TotpStatus.OK,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(I18n.t(if (copiedBanner) "totp_copied" else "totp_copy_btn"))
            }
        }
    }
}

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

@Composable
fun FormatChooserDialog(
    title: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onSelected: (DataFormat) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DataFormat.entries.forEach { fmt ->
                    val label = when (fmt) {
                        DataFormat.MARKDOWN -> I18n.t("format_markdown")
                        DataFormat.CSV -> I18n.t("format_csv")
                        DataFormat.JSON -> I18n.t("format_json")
                    }
                    OutlinedButton(
                        onClick = { onSelected(fmt) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("$confirmText · $label")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(I18n.t("entry_cancel"))
            }
        },
    )
}
