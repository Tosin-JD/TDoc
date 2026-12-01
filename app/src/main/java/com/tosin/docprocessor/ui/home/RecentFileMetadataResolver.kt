package com.tosin.docprocessor.ui.home

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Per-row provider metadata lookups for recents (WF-A13). Extracted behind an
 * interface so [HomeViewModel] unit tests can run without a ContentResolver.
 * All methods are cheap single-column queries; callers are responsible for
 * doing this off the main thread.
 */
interface RecentFileMetadataResolver {
    fun displayName(uri: String): String
    fun mimeType(uri: String): String?
    fun lastModified(uri: String): Long?
    fun size(uri: String): Long?
    fun isAvailable(uri: String): Boolean
}

class ContentResolverRecentFileMetadataResolver @Inject constructor(
    @ApplicationContext private val context: Context
) : RecentFileMetadataResolver {

    private val resolver get() = context.contentResolver

    override fun displayName(uri: String): String =
        querySingleString(Uri.parse(uri), OpenableColumns.DISPLAY_NAME)

    override fun mimeType(uri: String): String? {
        val parsed = Uri.parse(uri)
        return runCatching { resolver.getType(parsed) }.getOrNull()
            ?: querySingleStringOrNull(parsed, DocumentsContract.Document.COLUMN_MIME_TYPE)
    }

    override fun lastModified(uri: String): Long? =
        querySingleLong(Uri.parse(uri), DocumentsContract.Document.COLUMN_LAST_MODIFIED)

    override fun size(uri: String): Long? =
        querySingleLong(Uri.parse(uri), OpenableColumns.SIZE)

    /**
     * Existence probe run on tap, not at render time: cloud providers may hit
     * the network for `openAssetFileDescriptor`.
     */
    override fun isAvailable(uri: String): Boolean = runCatching {
        resolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false
    }.getOrDefault(false)

    private fun querySingleString(uri: Uri, column: String): String =
        querySingleStringOrNull(uri, column).orEmpty()

    private fun querySingleStringOrNull(uri: Uri, column: String): String? {
        return runCatching {
            resolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(column)
                if (index != -1 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        }.getOrNull()
    }

    private fun querySingleLong(uri: Uri, column: String): Long? {
        return runCatching {
            resolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(column)
                if (index != -1 && cursor.moveToFirst() && !cursor.isNull(index)) {
                    cursor.getLong(index)
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
