package com.thriller1982.keyguard.core.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.io.FileNotFoundException
import java.io.FileOutputStream

class SafVaultRepository(context: Context) {
    private val appContext = context.applicationContext
    private val contentResolver: ContentResolver = appContext.contentResolver
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLastVaultUri(): Uri? {
        val raw = prefs.getString(KEY_LAST_VAULT_URI, null)
        if (raw.isNullOrBlank()) return null
        return Uri.parse(raw)
    }

    fun saveLastVaultUri(uri: Uri) {
        prefs.edit().putString(KEY_LAST_VAULT_URI, uri.toString()).apply()
    }

    fun clearLastVaultUri() {
        prefs.edit().remove(KEY_LAST_VAULT_URI).apply()
    }

    fun takePersistablePermission(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            contentResolver.takePersistableUriPermission(uri, flags)
        }
    }

    fun queryDisplayName(uri: Uri): String {
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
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

    fun readBytes(uri: Uri): ByteArray {
        return try {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw VaultException(VaultErrorReason.MISSING_FILE, "Cannot open input stream")
        } catch (e: VaultException) {
            throw e
        } catch (e: FileNotFoundException) {
            throw VaultException(VaultErrorReason.MISSING_FILE, e.message ?: "File not found", e)
        } catch (e: SecurityException) {
            throw VaultException(VaultErrorReason.MISSING_FILE, e.message ?: "Permission denied", e)
        } catch (e: Exception) {
            throw VaultException(VaultErrorReason.READ_FAILED, e.message ?: "Read failed", e)
        }
    }

    fun writeBytes(uri: Uri, verifiedBytes: ByteArray) {
        try {
            val pfd = try {
                contentResolver.openFileDescriptor(uri, "wt")
            } catch (_: Exception) {
                null
            }
            if (pfd != null) {
                pfd.use { descriptor ->
                    FileOutputStream(descriptor.fileDescriptor).use { fos ->
                        fos.channel.truncate(0)
                        fos.write(verifiedBytes)
                        fos.flush()
                        runCatching { descriptor.fileDescriptor.sync() }
                    }
                }
                return
            }

            val stream = try {
                contentResolver.openOutputStream(uri, "wt")
            } catch (_: Exception) {
                contentResolver.openOutputStream(uri, "w")
            } ?: throw VaultException(VaultErrorReason.WRITE_FAILED, "Cannot open output stream")

            stream.use { out ->
                out.write(verifiedBytes)
                out.flush()
            }
        } catch (e: VaultException) {
            throw e
        } catch (e: Exception) {
            throw VaultException(VaultErrorReason.WRITE_FAILED, e.message ?: "Write failed", e)
        }
    }

    companion object {
        private const val PREFS_NAME = "keyguard_prefs"
        private const val KEY_LAST_VAULT_URI = "last_vault_uri"
    }
}
