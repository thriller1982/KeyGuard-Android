package com.thriller1982.keyguard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thriller1982.keyguard.core.i18n.I18n
import com.thriller1982.keyguard.core.importexport.DataFormat
import com.thriller1982.keyguard.core.storage.VaultStorage
import com.thriller1982.keyguard.ui.screens.EntryDetailScreen
import com.thriller1982.keyguard.ui.screens.EntryEditScreen
import com.thriller1982.keyguard.ui.screens.FormatChooserDialog
import com.thriller1982.keyguard.ui.screens.GeneratorScreen
import com.thriller1982.keyguard.ui.screens.SettingsScreen
import com.thriller1982.keyguard.ui.screens.SetupVaultScreen
import com.thriller1982.keyguard.ui.screens.TotpScreen
import com.thriller1982.keyguard.ui.screens.TrashScreen
import com.thriller1982.keyguard.ui.screens.UnlockVaultScreen
import com.thriller1982.keyguard.ui.screens.VaultHomeScreen
import com.thriller1982.keyguard.ui.screens.VaultPickerScreen
import com.thriller1982.keyguard.ui.state.AppScreen
import com.thriller1982.keyguard.ui.state.KeyGuardViewModel
import com.thriller1982.keyguard.ui.theme.KeyGuardTheme

class MainActivity : ComponentActivity() {
    private val viewModel: KeyGuardViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            KeyGuardTheme {
                KeyGuardRoot(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppForegrounded()
    }
}

@Composable
fun KeyGuardRoot(viewModel: KeyGuardViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showImportChooser by remember { mutableStateOf(false) }
    var showExportChooser by remember { mutableStateOf(false) }
    var pendingPlaintextExportFormat by remember { mutableStateOf<DataFormat?>(null) }

    val createVaultLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            viewModel.onUriSelectedForCreate(uri)
        }
    }

    val openVaultLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.onUriSelectedForOpen(uri)
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val fmt = state.pendingImportFormat
        if (uri != null && fmt != null) {
            viewModel.importFromUri(uri, fmt)
        } else {
            viewModel.setPendingImportFormat(null)
        }
    }

    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            state.pendingExportFormat?.mimeType ?: "text/plain",
        ),
    ) { uri ->
        val fmt = state.pendingExportFormat
        if (uri != null && fmt != null) {
            viewModel.exportToUri(uri, fmt)
        } else {
            viewModel.setPendingExportFormat(null)
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    BackHandler(
        enabled = !state.isSessionLocked && (
            state.isMultiSelectMode ||
                state.screen == AppScreen.ENTRY_DETAIL ||
                state.screen == AppScreen.ENTRY_EDIT ||
                state.screen == AppScreen.TRASH ||
                state.screen == AppScreen.GENERATOR ||
                state.screen == AppScreen.TOTP ||
                state.screen == AppScreen.SETTINGS ||
                state.screen == AppScreen.SETUP_VAULT
            ),
    ) {
        when {
            state.isMultiSelectMode -> viewModel.exitMultiSelect()
            state.screen == AppScreen.ENTRY_EDIT -> {
                if (state.editingEntryId != null) {
                    viewModel.navigateTo(AppScreen.ENTRY_DETAIL)
                } else {
                    viewModel.navigateTo(AppScreen.HOME)
                }
            }
            state.screen == AppScreen.SETUP_VAULT -> viewModel.cancelSetupToHomeOrPicker()
            else -> viewModel.navigateTo(AppScreen.HOME)
        }
    }

    key(state.language) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .imePadding(),
                )
            },
        ) { _ ->
            Box(
                modifier = Modifier.fillMaxSize(),
            ) {
                if (state.isSessionLocked) {
                    UnlockVaultScreen(
                        title = I18n.t("lock_screen_title"),
                        message = I18n.t("lock_screen_msg"),
                        vaultName = null,
                        submitLabel = I18n.t("unlock_btn"),
                        isBusy = state.isBusy,
                        errorMessage = state.errorMessage,
                        showSwitchFile = false,
                        onUnlock = { viewModel.unlockSession(it) },
                        onSwitchFile = {},
                        onClearError = { viewModel.clearError() },
                    )
                } else {
                    when (state.screen) {
                        AppScreen.VAULT_PICKER -> {
                            VaultPickerScreen(
                                isBusy = state.isBusy,
                                onCreateNewVault = {
                                    createVaultLauncher.launch(VaultStorage.DEFAULT_VAULT_FILENAME)
                                },
                                onOpenExistingVault = {
                                    openVaultLauncher.launch(arrayOf("*/*"))
                                },
                            )
                        }

                        AppScreen.SETUP_VAULT -> {
                            SetupVaultScreen(
                                vaultName = state.vaultDisplayName,
                                isBusy = state.isBusy,
                                errorMessage = state.errorMessage,
                                onCreate = { p1, p2 -> viewModel.createVaultWithPassword(p1, p2) },
                                onCancel = { viewModel.cancelSetupToHomeOrPicker() },
                                onClearError = { viewModel.clearError() },
                            )
                        }

                        AppScreen.UNLOCK_VAULT -> {
                            UnlockVaultScreen(
                                title = I18n.t("login_title"),
                                message = I18n.t("login_msg"),
                                vaultName = state.vaultDisplayName,
                                submitLabel = I18n.t("auth_login_btn"),
                                isBusy = state.isBusy,
                                errorMessage = state.errorMessage,
                                showSwitchFile = true,
                                onUnlock = { viewModel.unlockStartupVault(it) },
                                onSwitchFile = { viewModel.chooseAnotherVault() },
                                onClearError = { viewModel.clearError() },
                            )
                        }

                        AppScreen.HOME -> {
                            VaultHomeScreen(
                                vaultName = state.vaultDisplayName,
                                entries = state.entries,
                                trashCount = state.trash.size,
                                searchQuery = state.searchQuery,
                                categoryFilter = state.categoryFilter,
                                isMultiSelectMode = state.isMultiSelectMode,
                                selectedEntryIds = state.selectedEntryIds,
                                onSearchChange = { viewModel.updateSearchQuery(it) },
                                onCategoryChange = { viewModel.updateCategoryFilter(it) },
                                onEntryClick = { id ->
                                    if (state.isMultiSelectMode) {
                                        viewModel.toggleMultiSelect(id)
                                    } else {
                                        viewModel.openEntryDetail(id)
                                    }
                                },
                                onEntryLongClick = { id ->
                                    if (!state.isMultiSelectMode) {
                                        viewModel.enterMultiSelect(id)
                                    } else {
                                        viewModel.toggleMultiSelect(id)
                                    }
                                },
                                onSelectAll = { ids -> viewModel.selectAllFiltered(ids) },
                                onExitMultiSelect = { viewModel.exitMultiSelect() },
                                onBatchDelete = { ids -> viewModel.moveEntriesToTrash(ids) },
                                onAddClick = { viewModel.openEntryAdd() },
                                onNavigate = { viewModel.navigateTo(it) },
                                onRequestNewVault = {
                                    createVaultLauncher.launch(VaultStorage.DEFAULT_VAULT_FILENAME)
                                },
                                onRequestOpenVault = {
                                    openVaultLauncher.launch(arrayOf("*/*"))
                                },
                                onRequestImport = { showImportChooser = true },
                                onRequestExport = { showExportChooser = true },
                            )
                        }

                        AppScreen.ENTRY_DETAIL -> {
                            val entry = state.entries.firstOrNull { it.id == state.selectedEntryId }
                            if (entry == null) {
                                LaunchedEffect(Unit) { viewModel.navigateTo(AppScreen.HOME) }
                            } else {
                                EntryDetailScreen(
                                    entry = entry,
                                    onBack = { viewModel.navigateTo(AppScreen.HOME) },
                                    onEdit = { viewModel.openEntryEdit(entry.id) },
                                    onDelete = {
                                        viewModel.moveEntriesToTrash(
                                            setOf(entry.id),
                                            navigateHomeAfter = true,
                                        )
                                    },
                                    onCopy = { label, text, sensitive, msg ->
                                        viewModel.copyToClipboard(label, text, sensitive, msg)
                                    },
                                )
                            }
                        }

                        AppScreen.ENTRY_EDIT -> {
                            val existing = state.editingEntryId?.let { id ->
                                state.entries.firstOrNull { it.id == id }
                            }
                            EntryEditScreen(
                                existingEntry = existing,
                                isBusy = state.isBusy,
                                onBack = {
                                    if (existing != null) {
                                        viewModel.navigateTo(AppScreen.ENTRY_DETAIL)
                                    } else {
                                        viewModel.navigateTo(AppScreen.HOME)
                                    }
                                },
                                onSave = { name, url, username, password, category, notes ->
                                    viewModel.saveEntry(
                                        editingId = existing?.id,
                                        name = name,
                                        url = url,
                                        username = username,
                                        password = password,
                                        category = category,
                                        notes = notes,
                                    )
                                },
                            )
                        }

                        AppScreen.TRASH -> {
                            TrashScreen(
                                trash = state.trash,
                                onBack = { viewModel.navigateTo(AppScreen.HOME) },
                                onRestore = { ids -> viewModel.restoreFromTrash(ids) },
                                onDeletePermanently = { ids -> viewModel.deletePermanentlyFromTrash(ids) },
                                onEmptyTrash = { viewModel.emptyTrash() },
                            )
                        }

                        AppScreen.GENERATOR -> {
                            GeneratorScreen(
                                onBack = { viewModel.navigateTo(AppScreen.HOME) },
                                onCopyPassword = { pwd ->
                                    viewModel.copyToClipboard(
                                        label = I18n.t("gen_result"),
                                        text = pwd,
                                        isSensitive = true,
                                        feedbackMessage = I18n.t("copy_password_success"),
                                    )
                                },
                            )
                        }

                        AppScreen.TOTP -> {
                            TotpScreen(
                                initialSecret = state.lastTotpSecret,
                                onSecretChanged = { viewModel.updateLastTotpSecret(it) },
                                onBack = { viewModel.navigateTo(AppScreen.HOME) },
                                onCopyCode = { code ->
                                    viewModel.copyToClipboard(
                                        label = I18n.t("totp_title"),
                                        text = code,
                                        isSensitive = true,
                                        feedbackMessage = I18n.t("copy_success"),
                                    )
                                },
                            )
                        }

                        AppScreen.SETTINGS -> {
                            SettingsScreen(
                                preferences = state.preferences,
                                isBusy = state.isBusy,
                                onBack = { viewModel.navigateTo(AppScreen.HOME) },
                                onSaveSettings = { autoLock, lang ->
                                    viewModel.saveSettings(autoLock, lang)
                                },
                                onChangeMasterPassword = { oldP, newP, confP, cb ->
                                    viewModel.changeMasterPassword(oldP, newP, confP, cb)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showImportChooser) {
        FormatChooserDialog(
            title = I18n.t("import_format"),
            confirmText = I18n.t("import_btn"),
            onDismiss = { showImportChooser = false },
            onSelected = { fmt ->
                showImportChooser = false
                viewModel.setPendingImportFormat(fmt)
                importFileLauncher.launch(arrayOf("*/*"))
            },
        )
    }

    if (showExportChooser) {
        FormatChooserDialog(
            title = I18n.t("export_format"),
            confirmText = I18n.t("export_btn"),
            onDismiss = { showExportChooser = false },
            onSelected = { fmt ->
                showExportChooser = false
                pendingPlaintextExportFormat = fmt
            },
        )
    }

    val exportWarningFormat = pendingPlaintextExportFormat
    if (exportWarningFormat != null) {
        AlertDialog(
            onDismissRequest = { pendingPlaintextExportFormat = null },
            title = { Text(I18n.t("export_format")) },
            text = { Text(I18n.t("export_plaintext_warning")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingPlaintextExportFormat = null
                        viewModel.setPendingExportFormat(exportWarningFormat)
                        exportFileLauncher.launch(exportWarningFormat.defaultFileName)
                    },
                ) {
                    Text(I18n.t("btn_ok"))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPlaintextExportFormat = null }) {
                    Text(I18n.t("entry_cancel"))
                }
            },
        )
    }
}
