package com.thriller1982.keyguard.ui.state

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ClipboardAutoClearHelper(
    context: Context,
    private val scope: CoroutineScope,
    private val onAutoCleared: () -> Unit,
) {
    private val clipboardManager =
        context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private var clearJob: Job? = null

    fun copy(label: String, text: String, isSensitive: Boolean) {
        val clip = ClipData.newPlainText(label, text)
        if (isSensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboardManager.setPrimaryClip(clip)
        if (isSensitive) {
            clearJob?.cancel()
            clearJob = scope.launch {
                delay(CLIPBOARD_CLEAR_MS)
                clearNow(notify = true)
            }
        }
    }

    fun clearNow(notify: Boolean = false) {
        clearJob?.cancel()
        clearJob = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboardManager.clearPrimaryClip()
            } else {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
        if (notify) {
            onAutoCleared()
        }
    }

    companion object {
        private const val CLIPBOARD_CLEAR_MS = 300_000L
    }
}
