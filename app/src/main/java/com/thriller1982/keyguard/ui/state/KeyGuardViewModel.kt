package com.thriller1982.keyguard.ui.state

import android.app.Application
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thriller1982.keyguard.core.crypto.AndroidArgon2Deriver
import com.thriller1982.keyguard.core.crypto.Argon2Deriver
import com.thriller1982.keyguard.core.crypto.CryptoUtils
import com.thriller1982.keyguard.core.crypto.KdfSpec
import com.thriller1982.keyguard.core.i18n.I18n
import com.thriller1982.keyguard.core.importexport.DataFormat
import com.thriller1982.keyguard.core.importexport.ImportExport
import com.thriller1982.keyguard.core.model.PasswordEntry
import com.thriller1982.keyguard.core.model.PasswordHistoryItem
import com.thriller1982.keyguard.core.model.TrashEntry
import com.thriller1982.keyguard.core.model.VaultPreferences
import com.thriller1982.keyguard.core.storage.VaultErrorReason
import com.thriller1982.keyguard.core.storage.VaultException
import com.thriller1982.keyguard.core.storage.VaultStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest

enum class AppScreen {
    VAULT_PICKER,
    SETUP_VAULT,
    UNLOCK_VAULT,
    HOME,
    ENTRY_DETAIL,
    ENTRY_EDIT,
    TRASH,
    GENERATOR,
    TOTP,
    SETTINGS,
}

data class KeyGuardUiState(
    val screen: AppScreen = AppScreen.VAULT_PICKER,
    val language: String = I18n.currentLang,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val vaultUri: Uri? = null,
    val vaultDisplayName: String = VaultStorage.DEFAULT_VAULT_FILENAME,
    val entries: List<PasswordEntry> = emptyList(),
    val trash: List<TrashEntry> = emptyList(),
    val preferences: VaultPreferences = VaultPreferences.DEFAULT,
    val searchQuery: String = "",
    val categoryFilter: String = "all",
    val selectedEntryId: String? = null,
    val editingEntryId: String? = null,
    val isMultiSelectMode: Boolean = false,
    val selectedEntryIds: Set<String> = emptySet(),
    val isSessionLocked: Boolean = false,
    val lastTotpSecret: String = "",
    val pendingImportFormat: DataFormat? = null,
    val pendingExportFormat: DataFormat? = null,
)

class KeyGuardViewModel(application: Application) : AndroidViewModel(application) {
    private val deriver: Argon2Deriver = AndroidArgon2Deriver()
    private val prefsStore = application.getSharedPreferences("keyguard_prefs", Context.MODE_PRIVATE)
    private val clipboardManager = application.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private val _uiState = MutableStateFlow(KeyGuardUiState())
    val uiState: StateFlow<KeyGuardUiState> = _uiState.asStateFlow()

    private var masterKey: ByteArray? = null
    private var masterSalt: ByteArray? = null
    private var kdfSpec: KdfSpec? = null

    private var lastActivityMs: Long = System.currentTimeMillis()
    private var clipboardClearJob: Job? = null
    private var autoLockTickerJob: Job? = null

    init {
        I18n.setLanguage(I18n.detectSystemLanguage())
        _uiState.update { it.copy(language = I18n.currentLang) }
        initializeFromSavedUri()
        startAutoLockTicker()
    }

    private fun initializeFromSavedUri() {
        val savedUriStr = prefsStore.getString(KEY_LAST_VAULT_URI, null)
        if (savedUriStr.isNullOrBlank()) {
            _uiState.update { it.copy(screen = AppScreen.VAULT_PICKER) }
            return
        }
        val uri = Uri.parse(savedUriStr)
        viewModelScope.launch {
            val check = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = VaultStorage.readBytesFromUri(getApplication<Application>().contentResolver, uri)
                    if (!VaultStorage.isVaultBytes(bytes)) {
                        throw VaultException(VaultErrorReason.UNSUPPORTED_FORMAT)
                    }
                    queryDisplayName(uri)
                }
            }
            check.onSuccess { displayName ->
                _uiState.update {
                    it.copy(
                        screen = AppScreen.UNLOCK_VAULT,
                        vaultUri = uri,
                        vaultDisplayName = displayName,
                        isSessionLocked = false,
                    )
                }
            }.onFailure { err ->
                clearSavedUri()
                val msg = when ((err as? VaultException)?.reason) {
                    VaultErrorReason.UNSUPPORTED_FORMAT -> I18n.t("vault_format_unsupported")
                    else -> I18n.t("vault_missing_file")
                }
                _uiState.update {
                    it.copy(
                        screen = AppScreen.VAULT_PICKER,
                        vaultUri = null,
                        snackbarMessage = msg,
                    )
                }
            }
        }
    }

    private fun startAutoLockTicker() {
        autoLockTickerJob?.cancel()
        autoLockTickerJob = viewModelScope.launch {
            while (true) {
                delay(5_000L)
                checkAutoLock()
            }
        }
    }

    fun touchActivity() {
        if (!_uiState.value.isSessionLocked) {
            lastActivityMs = System.currentTimeMillis()
        }
    }

    fun onAppForegrounded() {
        checkAutoLock()
    }

    fun checkAutoLock() {
        val state = _uiState.value
        val hasUnlockedVault = masterKey != null && !state.isSessionLocked &&
            state.screen != AppScreen.VAULT_PICKER &&
            state.screen != AppScreen.SETUP_VAULT &&
            state.screen != AppScreen.UNLOCK_VAULT
        if (!hasUnlockedVault) return

        val minutes = state.preferences.autoLockMinutes
        if (minutes <= 0) return

        val elapsed = System.currentTimeMillis() - lastActivityMs
        if (elapsed >= minutes * 60_000L) {
            lockSession()
        }
    }

    private fun lockSession() {
        clearClipboardInternal(showMessage = false)
        _uiState.update {
            it.copy(
                isSessionLocked = true,
                errorMessage = null,
            )
        }
    }

    fun unlockSession(password: String) {
        val salt = masterSalt ?: return
        val spec = kdfSpec ?: return
        val key = masterKey ?: return
        if (password.isEmpty()) {
            _uiState.update { it.copy(errorMessage = I18n.t("error_empty_pass")) }
            return
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val matches = withContext(Dispatchers.Default) {
                runCatching {
                    val derived = CryptoUtils.deriveKeyForKdf(password, salt, spec, deriver)
                    MessageDigest.isEqual(derived, key)
                }.getOrDefault(false)
            }
            if (matches) {
                lastActivityMs = System.currentTimeMillis()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        isSessionLocked = false,
                        errorMessage = null,
                        snackbarMessage = I18n.t("unlock_btn"),
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = I18n.t("decrypt_error"),
                    )
                }
            }
        }
    }

    fun onUriSelectedForOpen(uri: Uri) {
        takePersistablePermission(uri)
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = VaultStorage.readBytesFromUri(getApplication<Application>().contentResolver, uri)
                    if (!VaultStorage.isVaultBytes(bytes)) {
                        throw VaultException(VaultErrorReason.UNSUPPORTED_FORMAT)
                    }
                    queryDisplayName(uri)
                }
            }
            result.onSuccess { name ->
                masterKey = null
                masterSalt = null
                kdfSpec = null
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        screen = AppScreen.UNLOCK_VAULT,
                        vaultUri = uri,
                        vaultDisplayName = name,
                        isSessionLocked = false,
                        errorMessage = null,
                    )
                }
            }.onFailure { err ->
                val msg = when ((err as? VaultException)?.reason) {
                    VaultErrorReason.UNSUPPORTED_FORMAT -> I18n.t("vault_format_unsupported")
                    VaultErrorReason.MISSING_FILE -> I18n.t("vault_missing_file")
                    else -> I18n.t("vault_load_failed")
                }
                _uiState.update { it.copy(isBusy = false, snackbarMessage = msg) }
            }
        }
    }

    fun onUriSelectedForCreate(uri: Uri) {
        takePersistablePermission(uri)
        val name = queryDisplayName(uri)
        _uiState.update {
            it.copy(
                screen = AppScreen.SETUP_VAULT,
                vaultUri = uri,
                vaultDisplayName = name,
                isSessionLocked = false,
                errorMessage = null,
            )
        }
    }

    fun createVaultWithPassword(password: String, confirmPassword: String) {
        val uri = _uiState.value.vaultUri ?: return
        if (password.isEmpty()) {
            _uiState.update { it.copy(errorMessage = I18n.t("error_empty_pass")) }
            return
        }
        if (password != confirmPassword) {
            _uiState.update { it.copy(errorMessage = I18n.t("error_new_pass_match")) }
            return
        }
        if (!CryptoUtils.isMasterPasswordAcceptable(password)) {
            _uiState.update { it.copy(errorMessage = I18n.t("password_too_weak")) }
            return
        }

        val currentPrefs = _uiState.value.preferences.copy(language = I18n.currentLang)
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val (vaultData, bytes) = VaultStorage.createNewVaultBytes(password, deriver, currentPrefs)
                    withContext(Dispatchers.IO) {
                        VaultStorage.writeVerifiedBytesToUri(
                            getApplication<Application>().contentResolver,
                            uri,
                            bytes,
                        )
                    }
                    vaultData
                }
            }
            result.onSuccess { data ->
                masterKey = data.masterKey
                masterSalt = data.masterSalt
                kdfSpec = data.kdfSpec
                saveLastUri(uri)
                lastActivityMs = System.currentTimeMillis()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        screen = AppScreen.HOME,
                        entries = emptyList(),
                        trash = emptyList(),
                        preferences = data.preferences,
                        searchQuery = "",
                        categoryFilter = "all",
                        isMultiSelectMode = false,
                        selectedEntryIds = emptySet(),
                        lastTotpSecret = "",
                        snackbarMessage = I18n.t("vault_created"),
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = I18n.t("vault_save_failed"),
                    )
                }
            }
        }
    }

    fun unlockStartupVault(password: String) {
        val uri = _uiState.value.vaultUri ?: return
        if (password.isEmpty()) {
            _uiState.update { it.copy(errorMessage = I18n.t("error_empty_pass")) }
            return
        }
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = VaultStorage.readBytesFromUri(getApplication<Application>().contentResolver, uri)
                    withContext(Dispatchers.Default) {
                        val loaded = VaultStorage.loadVault(bytes, password, deriver)
                        val (fixedEntries, changedEntries) = VaultStorage.ensureEntryIds(loaded.entries)
                        val (fixedTrash, changedTrash) = VaultStorage.ensureTrashIds(loaded.trash)
                        if (changedEntries || changedTrash) {
                            val updatedBytes = VaultStorage.serializeVaultVerified(
                                entries = fixedEntries,
                                preferences = loaded.preferences,
                                key = loaded.masterKey,
                                salt = loaded.masterSalt,
                                kdfSpec = loaded.kdfSpec,
                                trash = fixedTrash,
                            )
                            runCatching {
                                VaultStorage.writeVerifiedBytesToUri(
                                    getApplication<Application>().contentResolver,
                                    uri,
                                    updatedBytes,
                                )
                            }
                        }
                        loaded.copy(entries = fixedEntries, trash = fixedTrash)
                    }
                }
            }
            result.onSuccess { loaded ->
                masterKey = loaded.masterKey
                masterSalt = loaded.masterSalt
                kdfSpec = loaded.kdfSpec
                saveLastUri(uri)
                I18n.setLanguage(loaded.preferences.language)
                lastActivityMs = System.currentTimeMillis()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        screen = AppScreen.HOME,
                        language = I18n.currentLang,
                        entries = loaded.entries,
                        trash = loaded.trash,
                        preferences = loaded.preferences,
                        searchQuery = "",
                        categoryFilter = "all",
                        isMultiSelectMode = false,
                        selectedEntryIds = emptySet(),
                        lastTotpSecret = "",
                        errorMessage = null,
                        snackbarMessage = I18n.t("vault_opened"),
                    )
                }
            }.onFailure { err ->
                val reason = (err as? VaultException)?.reason
                when (reason) {
                    VaultErrorReason.WRONG_PASSWORD -> {
                        _uiState.update { it.copy(isBusy = false, errorMessage = I18n.t("decrypt_error")) }
                    }
                    VaultErrorReason.UNSUPPORTED_VERSION -> {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                screen = AppScreen.VAULT_PICKER,
                                snackbarMessage = I18n.t("vault_unsupported_version"),
                            )
                        }
                    }
                    VaultErrorReason.UNSUPPORTED_FORMAT -> {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                screen = AppScreen.VAULT_PICKER,
                                snackbarMessage = I18n.t("vault_format_unsupported"),
                            )
                        }
                    }
                    VaultErrorReason.MISSING_FILE -> {
                        clearSavedUri()
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                screen = AppScreen.VAULT_PICKER,
                                vaultUri = null,
                                snackbarMessage = I18n.t("vault_missing_file"),
                            )
                        }
                    }
                    else -> {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                screen = AppScreen.VAULT_PICKER,
                                snackbarMessage = I18n.t("vault_load_failed"),
                            )
                        }
                    }
                }
            }
        }
    }

    fun chooseAnotherVault() {
        _uiState.update {
            it.copy(
                screen = AppScreen.VAULT_PICKER,
                errorMessage = null,
            )
        }
    }

    fun cancelSetupToHomeOrPicker() {
        if (masterKey != null && _uiState.value.vaultUri != null) {
            _uiState.update { it.copy(screen = AppScreen.HOME, errorMessage = null) }
        } else {
            _uiState.update { it.copy(screen = AppScreen.VAULT_PICKER, errorMessage = null) }
        }
    }

    fun navigateTo(screen: AppScreen) {
        touchActivity()
        _uiState.update {
            it.copy(
                screen = screen,
                errorMessage = null,
                isMultiSelectMode = false,
                selectedEntryIds = emptySet(),
            )
        }
    }

    fun openEntryDetail(entryId: String) {
        touchActivity()
        _uiState.update {
            it.copy(
                screen = AppScreen.ENTRY_DETAIL,
                selectedEntryId = entryId,
                isMultiSelectMode = false,
                selectedEntryIds = emptySet(),
            )
        }
    }

    fun openEntryAdd() {
        touchActivity()
        _uiState.update {
            it.copy(
                screen = AppScreen.ENTRY_EDIT,
                editingEntryId = null,
                isMultiSelectMode = false,
                selectedEntryIds = emptySet(),
            )
        }
    }

    fun openEntryEdit(entryId: String) {
        touchActivity()
        _uiState.update {
            it.copy(
                screen = AppScreen.ENTRY_EDIT,
                editingEntryId = entryId,
            )
        }
    }

    fun updateSearchQuery(query: String) {
        touchActivity()
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateCategoryFilter(category: String) {
        touchActivity()
        _uiState.update { it.copy(categoryFilter = category) }
    }

    fun enterMultiSelect(initialEntryId: String) {
        touchActivity()
        _uiState.update {
            it.copy(
                isMultiSelectMode = true,
                selectedEntryIds = setOf(initialEntryId),
            )
        }
    }

    fun toggleMultiSelect(entryId: String) {
        touchActivity()
        _uiState.update { state ->
            val next = if (entryId in state.selectedEntryIds) {
                state.selectedEntryIds - entryId
            } else {
                state.selectedEntryIds + entryId
            }
            state.copy(
                isMultiSelectMode = next.isNotEmpty(),
                selectedEntryIds = next,
            )
        }
    }

    fun selectAllFiltered(filteredIds: List<String>) {
        touchActivity()
        _uiState.update { state ->
            val filteredSet = filteredIds.toSet()
            val next = if (filteredSet.isNotEmpty() && filteredSet.all { it in state.selectedEntryIds }) {
                emptySet()
            } else {
                filteredSet
            }
            state.copy(
                isMultiSelectMode = next.isNotEmpty(),
                selectedEntryIds = next,
            )
        }
    }

    fun exitMultiSelect() {
        touchActivity()
        _uiState.update { it.copy(isMultiSelectMode = false, selectedEntryIds = emptySet()) }
    }

    fun saveEntry(
        editingId: String?,
        name: String,
        url: String,
        username: String,
        password: String,
        category: String,
        notes: String,
    ) {
        touchActivity()
        val now = VaultStorage.nowTimestamp()
        val currentEntries = _uiState.value.entries.toMutableList()

        if (editingId == null) {
            val newEntry = PasswordEntry(
                id = VaultStorage.newEntryId(),
                name = name,
                url = url,
                username = username,
                password = password,
                notes = notes,
                category = category,
                passwordHistory = emptyList(),
                createdAt = now,
                updatedAt = now,
            )
            currentEntries.add(newEntry)
            persistVaultChange(
                newEntries = currentEntries,
                newTrash = _uiState.value.trash,
                newPrefs = _uiState.value.preferences,
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            entries = currentEntries,
                            screen = AppScreen.HOME,
                            editingEntryId = null,
                        )
                    }
                },
            )
        } else {
            val idx = currentEntries.indexOfFirst { it.id == editingId }
            if (idx < 0) return
            val existing = currentEntries[idx]
            val oldPassword = existing.password
            val updatedHistory = when {
                oldPassword.isNotEmpty() && password != oldPassword -> {
                    (listOf(PasswordHistoryItem(oldPassword, now)) + existing.passwordHistory)
                        .take(VaultStorage.PASSWORD_HISTORY_LIMIT)
                }
                else -> existing.passwordHistory
            }
            val createdAt = existing.createdAt.ifEmpty {
                existing.updatedAt.ifEmpty { now }
            }
            val updatedEntry = existing.copy(
                name = name,
                url = url,
                username = username,
                password = password,
                notes = notes,
                category = category,
                passwordHistory = updatedHistory,
                createdAt = createdAt,
                updatedAt = now,
            )
            currentEntries[idx] = updatedEntry
            persistVaultChange(
                newEntries = currentEntries,
                newTrash = _uiState.value.trash,
                newPrefs = _uiState.value.preferences,
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            entries = currentEntries,
                            selectedEntryId = editingId,
                            screen = AppScreen.ENTRY_DETAIL,
                            editingEntryId = null,
                        )
                    }
                },
            )
        }
    }

    fun moveEntriesToTrash(entryIds: Set<String>, navigateHomeAfter: Boolean = false) {
        touchActivity()
        if (entryIds.isEmpty()) return
        val now = VaultStorage.nowTimestamp()
        val remaining = mutableListOf<PasswordEntry>()
        val moved = mutableListOf<TrashEntry>()
        for (entry in _uiState.value.entries) {
            if (entry.id in entryIds) {
                moved.add(TrashEntry.fromPasswordEntry(entry, now))
            } else {
                remaining.add(entry)
            }
        }
        val newTrash = moved.reversed() + _uiState.value.trash
        persistVaultChange(
            newEntries = remaining,
            newTrash = newTrash,
            newPrefs = _uiState.value.preferences,
            onSuccess = {
                _uiState.update { state ->
                    state.copy(
                        entries = remaining,
                        trash = newTrash,
                        isMultiSelectMode = false,
                        selectedEntryIds = emptySet(),
                        selectedEntryId = if (navigateHomeAfter) null else state.selectedEntryId,
                        screen = if (navigateHomeAfter) AppScreen.HOME else state.screen,
                        snackbarMessage = I18n.t("moved_to_trash_success"),
                    )
                }
            },
        )
    }

    fun restoreFromTrash(trashIds: Set<String>) {
        touchActivity()
        if (trashIds.isEmpty()) return
        val restored = mutableListOf<PasswordEntry>()
        val remainingTrash = mutableListOf<TrashEntry>()
        for (item in _uiState.value.trash) {
            if (item.id in trashIds) {
                restored.add(item.toPasswordEntry())
            } else {
                remainingTrash.add(item)
            }
        }
        val newEntries = _uiState.value.entries + restored
        persistVaultChange(
            newEntries = newEntries,
            newTrash = remainingTrash,
            newPrefs = _uiState.value.preferences,
            onSuccess = {
                _uiState.update {
                    it.copy(
                        entries = newEntries,
                        trash = remainingTrash,
                        snackbarMessage = I18n.t("restore_success", restored.size),
                    )
                }
            },
        )
    }

    fun deletePermanentlyFromTrash(trashIds: Set<String>) {
        touchActivity()
        if (trashIds.isEmpty()) return
        val remainingTrash = _uiState.value.trash.filterNot { it.id in trashIds }
        val deletedCount = _uiState.value.trash.size - remainingTrash.size
        persistVaultChange(
            newEntries = _uiState.value.entries,
            newTrash = remainingTrash,
            newPrefs = _uiState.value.preferences,
            onSuccess = {
                _uiState.update {
                    it.copy(
                        trash = remainingTrash,
                        snackbarMessage = I18n.t("perm_delete_success", deletedCount),
                    )
                }
            },
        )
    }

    fun emptyTrash() {
        touchActivity()
        if (_uiState.value.trash.isEmpty()) return
        persistVaultChange(
            newEntries = _uiState.value.entries,
            newTrash = emptyList(),
            newPrefs = _uiState.value.preferences,
            onSuccess = {
                _uiState.update {
                    it.copy(
                        trash = emptyList(),
                        snackbarMessage = I18n.t("trash_cleared_success"),
                    )
                }
            },
        )
    }

    fun saveSettings(autoLockMinutes: Int, language: String) {
        touchActivity()
        val oldLang = _uiState.value.preferences.language
        val updatedPrefs = _uiState.value.preferences.copy(
            autoLockMinutes = autoLockMinutes,
            language = language,
        )
        persistVaultChange(
            newEntries = _uiState.value.entries,
            newTrash = _uiState.value.trash,
            newPrefs = updatedPrefs,
            onSuccess = {
                if (language != oldLang) {
                    I18n.setLanguage(language)
                }
                _uiState.update {
                    it.copy(
                        preferences = updatedPrefs,
                        language = I18n.currentLang,
                        screen = AppScreen.HOME,
                    )
                }
            },
        )
    }

    fun changeMasterPassword(
        oldPassword: String,
        newPassword: String,
        confirmPassword: String,
        onFinished: (Boolean, String?) -> Unit,
    ) {
        touchActivity()
        val uri = _uiState.value.vaultUri ?: return
        val currentKey = masterKey ?: return
        val currentSalt = masterSalt ?: return
        val currentSpec = kdfSpec ?: return

        if (newPassword.isEmpty()) {
            onFinished(false, I18n.t("error_empty_pass"))
            return
        }
        if (newPassword != confirmPassword) {
            onFinished(false, I18n.t("error_new_pass_match"))
            return
        }
        if (!CryptoUtils.isMasterPasswordAcceptable(newPassword)) {
            onFinished(false, I18n.t("password_too_weak"))
            return
        }

        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val state = _uiState.value
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val derivedOld = CryptoUtils.deriveKeyForKdf(oldPassword, currentSalt, currentSpec, deriver)
                    if (!MessageDigest.isEqual(derivedOld, currentKey)) {
                        throw IllegalArgumentException("OLD_PASS")
                    }
                    val newSalt = CryptoUtils.generateSalt()
                    val newSpec = KdfSpec(
                        algorithm = "argon2id",
                        saltHex = VaultStorage.bytesToHex(newSalt),
                        params = CryptoUtils.DEFAULT_ARGON2_PARAMS,
                    )
                    val newKey = CryptoUtils.deriveKeyForKdf(newPassword, newSalt, newSpec, deriver)
                    val verifiedBytes = VaultStorage.serializeVaultVerified(
                        entries = state.entries,
                        preferences = state.preferences,
                        key = newKey,
                        salt = newSalt,
                        kdfSpec = newSpec,
                        trash = state.trash,
                    )
                    withContext(Dispatchers.IO) {
                        VaultStorage.writeVerifiedBytesToUri(
                            getApplication<Application>().contentResolver,
                            uri,
                            verifiedBytes,
                        )
                    }
                    Triple(newKey, newSalt, newSpec)
                }
            }
            result.onSuccess { (newKey, newSalt, newSpec) ->
                masterKey = newKey
                masterSalt = newSalt
                kdfSpec = newSpec
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snackbarMessage = I18n.t("change_pass_success"),
                    )
                }
                onFinished(true, null)
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false) }
                val msg = if (err is IllegalArgumentException && err.message == "OLD_PASS") {
                    I18n.t("error_old_pass")
                } else {
                    I18n.t("vault_save_failed")
                }
                onFinished(false, msg)
            }
        }
    }

    fun setPendingImportFormat(format: DataFormat?) {
        _uiState.update { it.copy(pendingImportFormat = format) }
    }

    fun setPendingExportFormat(format: DataFormat?) {
        _uiState.update { it.copy(pendingExportFormat = format) }
    }

    fun importFromUri(uri: Uri, format: DataFormat) {
        touchActivity()
        _uiState.update { it.copy(isBusy = true, pendingImportFormat = null) }
        viewModelScope.launch {
            val parsedResult = withContext(Dispatchers.IO) {
                runCatching {
                    val text = getApplication<Application>().contentResolver
                        .openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: throw IllegalStateException("Cannot read file")
                    when (format) {
                        DataFormat.MARKDOWN -> ImportExport.importMarkdown(text)
                        DataFormat.CSV -> ImportExport.importCsv(text)
                        DataFormat.JSON -> ImportExport.importJson(text)
                    }
                }
            }
            parsedResult.onSuccess { imported ->
                if (imported.isEmpty()) {
                    _uiState.update { it.copy(isBusy = false, snackbarMessage = I18n.t("import_fail")) }
                    return@onSuccess
                }
                val newEntries = _uiState.value.entries + imported
                persistVaultChange(
                    newEntries = newEntries,
                    newTrash = _uiState.value.trash,
                    newPrefs = _uiState.value.preferences,
                    onSuccess = {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                entries = newEntries,
                                snackbarMessage = I18n.t("import_success", imported.size),
                            )
                        }
                    },
                    onFailure = {
                        _uiState.update { it.copy(isBusy = false) }
                    },
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snackbarMessage = I18n.t("error_import", err.message ?: "error"),
                    )
                }
            }
        }
    }

    fun exportToUri(uri: Uri, format: DataFormat) {
        touchActivity()
        val entries = _uiState.value.entries
        _uiState.update { it.copy(isBusy = true, pendingExportFormat = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val content = when (format) {
                        DataFormat.MARKDOWN -> ImportExport.exportMarkdown(entries)
                        DataFormat.CSV -> ImportExport.exportCsv(entries)
                        DataFormat.JSON -> ImportExport.exportJson(entries)
                    }
                    VaultStorage.writeVerifiedBytesToUri(
                        getApplication<Application>().contentResolver,
                        uri,
                        content.toByteArray(Charsets.UTF_8),
                    )
                }
            }
            result.onSuccess {
                _uiState.update { it.copy(isBusy = false, snackbarMessage = I18n.t("export_success")) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snackbarMessage = I18n.t("error_export", err.message ?: "error"),
                    )
                }
            }
        }
    }

    fun updateLastTotpSecret(secret: String) {
        touchActivity()
        _uiState.update { it.copy(lastTotpSecret = secret) }
    }

    fun copyToClipboard(label: String, text: String, isSensitive: Boolean, feedbackMessage: String) {
        touchActivity()
        val clip = ClipData.newPlainText(label, text)
        if (isSensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboardManager.setPrimaryClip(clip)
        if (isSensitive) {
            clipboardClearJob?.cancel()
            clipboardClearJob = viewModelScope.launch {
                delay(CLIPBOARD_CLEAR_MS)
                clearClipboardInternal(showMessage = true)
            }
        }
        _uiState.update { it.copy(snackbarMessage = feedbackMessage) }
    }

    private fun clearClipboardInternal(showMessage: Boolean) {
        clipboardClearJob?.cancel()
        clipboardClearJob = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboardManager.clearPrimaryClip()
            } else {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
        if (showMessage) {
            _uiState.update { it.copy(snackbarMessage = I18n.t("clipboard_cleared")) }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun persistVaultChange(
        newEntries: List<PasswordEntry>,
        newTrash: List<TrashEntry>,
        newPrefs: VaultPreferences,
        onSuccess: () -> Unit,
        onFailure: (() -> Unit)? = null,
    ) {
        val uri = _uiState.value.vaultUri ?: return
        val key = masterKey ?: return
        val salt = masterSalt ?: return
        val spec = kdfSpec ?: return

        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = VaultStorage.serializeVaultVerified(
                        entries = newEntries,
                        preferences = newPrefs,
                        key = key,
                        salt = salt,
                        kdfSpec = spec,
                        trash = newTrash,
                    )
                    withContext(Dispatchers.IO) {
                        VaultStorage.writeVerifiedBytesToUri(
                            getApplication<Application>().contentResolver,
                            uri,
                            bytes,
                        )
                    }
                }
            }
            result.onSuccess {
                _uiState.update { it.copy(isBusy = false) }
                onSuccess()
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snackbarMessage = I18n.t("storage_save_failed"),
                    )
                }
                onFailure?.invoke()
            }
        }
    }

    private fun takePersistablePermission(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(uri, flags)
        }
    }

    private fun saveLastUri(uri: Uri) {
        prefsStore.edit().putString(KEY_LAST_VAULT_URI, uri.toString()).apply()
    }

    private fun clearSavedUri() {
        prefsStore.edit().remove(KEY_LAST_VAULT_URI).apply()
    }

    private fun queryDisplayName(uri: Uri): String {
        val cr = getApplication<Application>().contentResolver
        runCatching {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: VaultStorage.DEFAULT_VAULT_FILENAME
    }

    companion object {
        private const val KEY_LAST_VAULT_URI = "last_vault_uri"
        private const val CLIPBOARD_CLEAR_MS = 300_000L
    }
}
