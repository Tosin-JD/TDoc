package com.tosin.docprocessor.data.local.dao

import android.content.Context
import com.tosin.docprocessor.data.local.entities.RecentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject

class SharedPrefsRecentFileDao @Inject constructor(
    @param:ApplicationContext private val context: Context
) : RecentFileDao {

    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val entries = MutableStateFlow(loadEntries())

    // All stored rows are emitted: MAX_STORED_FILES already bounds the list,
    // so a separate (smaller) visible cap would hide recents with no UI to
    // reach them (WF-A13).
    override fun getRecentFiles(): Flow<List<RecentFile>> = entries

    override suspend fun insertFile(file: RecentFile) {
        val updatedEntries = entries.value
            .filterNot { it.uri == file.uri }
            .plus(file.copy(lastAccessed = System.currentTimeMillis()))
            .sortedByDescending { it.lastAccessed }
            .take(MAX_STORED_FILES)

        persist(updatedEntries)
    }

    override suspend fun updateFile(oldUri: String, file: RecentFile) {
        val updatedEntries = entries.value
            .filterNot { it.uri == oldUri || it.uri == file.uri }
            .plus(file)
            .sortedByDescending { it.lastAccessed }
            .take(MAX_STORED_FILES)
        persist(updatedEntries)
    }

    override suspend fun deleteFile(uri: String) {
        val updatedEntries = entries.value.filterNot { it.uri == uri }
        persist(updatedEntries)
    }


    override suspend fun pruneOldFiles(): Int {
        val currentEntries = entries.value
        val trimmedEntries = currentEntries
            .sortedByDescending { it.lastAccessed }
            .take(MAX_STORED_FILES)
        persist(trimmedEntries)
        return currentEntries.size - trimmedEntries.size
    }

    private fun persist(updatedEntries: List<RecentFile>) {
        entries.value = updatedEntries
        preferences.edit().putString(KEY_RECENT_FILES, recentFilesToJson(updatedEntries)).apply()
    }

    private fun loadEntries(): List<RecentFile> =
        recentFilesFromJson(preferences.getString(KEY_RECENT_FILES, null))

    private companion object {
        const val PREFS_NAME = "tdoc_recent_files"
        const val KEY_RECENT_FILES = "recent_files"
        const val MAX_STORED_FILES = 20
    }
}

/**
 * JSON (de)serialization for the recents store, kept Android-free so JVM unit
 * tests can exercise it without Robolectric.
 */
internal fun recentFilesToJson(files: List<RecentFile>): String {
    val jsonArray = org.json.JSONArray()
    files.forEach { file ->
        jsonArray.put(
            org.json.JSONObject()
                .put("uri", file.uri)
                .put("fileName", file.fileName)
                .put("mimeType", file.mimeType)
                .put("fileSize", file.fileSize)
                .put("lastAccessed", file.lastAccessed)
        )
    }
    return jsonArray.toString()
}

internal fun recentFilesFromJson(rawJson: String?): List<RecentFile> = runCatching {
    val json = rawJson ?: return emptyList()
    val jsonArray = org.json.JSONArray(json)
    buildList {
        for (index in 0 until jsonArray.length()) {
            val item = jsonArray.optJSONObject(index) ?: continue
            add(
                RecentFile(
                    uri = item.optString("uri"),
                    fileName = item.optString("fileName"),
                    mimeType = item.optString("mimeType"),
                    fileSize = item.optLong("fileSize"),
                    lastAccessed = item.optLong("lastAccessed")
                )
            )
        }
    }.sortedByDescending { it.lastAccessed }
}.getOrDefault(emptyList())
