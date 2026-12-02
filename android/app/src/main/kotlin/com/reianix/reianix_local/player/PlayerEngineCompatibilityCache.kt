package com.reianix.reianix_local.player

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.security.MessageDigest

/** Local, bounded hints only; the canonical library and playback progress are untouched. */
internal object PlayerEngineCompatibilityCache {
    private const val PREFS = "player_engine_compatibility_v1"
    private const val KEY = "mpv_files"
    private const val MAX_ENTRIES = 256

    // Run on the playback I/O worker. Changed source size/mtime invalidates the hint.
    fun keyFor(context: Context, uri: Uri): String? = runCatching {
        val (size, modified) = when (uri.scheme) {
            "file" -> {
                val file = File(uri.path ?: return null)
                file.length() to file.lastModified()
            }
            "content" -> {
                val modifiedColumn = if (DocumentsContract.isDocumentUri(context, uri)) {
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                } else MediaStore.MediaColumns.DATE_MODIFIED
                context.contentResolver.query(
                    uri, arrayOf(OpenableColumns.SIZE, modifiedColumn), null, null, null,
                )?.use { cursor ->
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    val modifiedIndex = cursor.getColumnIndex(modifiedColumn)
                    if (!cursor.moveToFirst() || sizeIndex < 0 || modifiedIndex < 0 ||
                        cursor.isNull(sizeIndex) || cursor.isNull(modifiedIndex)) return null
                    cursor.getLong(sizeIndex) to cursor.getLong(modifiedIndex)
                } ?: return null
            }
            else -> return null
        }
        if (size <= 0L || modified <= 0L) return null
        val bytes = MessageDigest.getInstance("SHA-256").digest(
            (uri.toString() + "\\n" + size + "\\n" + modified).toByteArray(Charsets.UTF_8),
        )
        android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }.getOrNull()

    @Synchronized
    fun prefersMpv(context: Context, key: String): Boolean = key in entries(context)

    @Synchronized
    fun remember(context: Context, key: String) {
        val next = (listOf(key) + entries(context).filterNot { it == key }).take(MAX_ENTRIES)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, next.joinToString(",")).apply()
    }

    @Synchronized
    fun forget(context: Context, key: String) {
        val next = entries(context).filterNot { it == key }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, next.joinToString(",")).apply()
    }

    private fun entries(context: Context): List<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "").orEmpty().split(',').filter { it.isNotBlank() }
}
