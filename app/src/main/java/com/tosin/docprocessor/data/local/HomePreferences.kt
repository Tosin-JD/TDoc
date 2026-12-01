package com.tosin.docprocessor.data.local

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * SharedPreferences-backed store for Home screen UI state (WF-A16, WF-A15).
 * Enum values are persisted by [Enum.name]; callers map them back with
 * `runCatching { enumValueOf(...) }` so renamed/removed values degrade to
 * defaults instead of crashing.
 *
 * Takes [SharedPreferences] directly so JVM unit tests can supply a fake —
 * the interface is plain Java and needs no Robolectric.
 *
 * [starredUrisFlow] mirrors [starredUris] so every injected singleton instance
 * observes the same set — `HomeViewModel` and `EditorViewModel` stay in sync
 * without polling SharedPreferences.
 */
class HomePreferences(private val preferences: SharedPreferences) {

    private val _starredUrisFlow = MutableStateFlow(starredUris)

    /** Emits the persisted starred-URI set whenever [starredUris] is written. */
    val starredUrisFlow: StateFlow<Set<String>> = _starredUrisFlow.asStateFlow()

    var starredUris: Set<String>
        get() = preferences.getStringSet(KEY_STARRED_URIS, emptySet()).orEmpty()
        set(value) {
            // Skip identical writes: SharedPreferences offers no change
            // listener here, and redundant writes would re-emit the flow.
            if (value == starredUris) return
            // Store a copy: SharedPreferences keeps the set by reference.
            preferences.edit().putStringSet(KEY_STARRED_URIS, value.toMutableSet()).apply()
            _starredUrisFlow.value = value
        }

    /** Persisted `DocumentLayoutMode.name`, or null when never set. */
    var layoutMode: String?
        get() = preferences.getString(KEY_LAYOUT_MODE, null)
        set(value) {
            preferences.edit().putString(KEY_LAYOUT_MODE, value).apply()
        }

    /** Persisted `DocumentSortOption.name`, or null when never set. */
    var sortOption: String?
        get() = preferences.getString(KEY_SORT_OPTION, null)
        set(value) {
            preferences.edit().putString(KEY_SORT_OPTION, value).apply()
        }

    /** Persisted `SortDirection.name`, or null when never set. */
    var sortDirection: String?
        get() = preferences.getString(KEY_SORT_DIRECTION, null)
        set(value) {
            preferences.edit().putString(KEY_SORT_DIRECTION, value).apply()
        }

    /** Print-preview scale percent persisted per document URI (WF-J16). */
    fun printScalePercent(uri: String): Int? =
        preferences.getInt("$KEY_PRINT_SCALE$uri", -1).takeIf { it > 0 }

    fun setPrintScalePercent(uri: String, percent: Int?) {
        val editor = preferences.edit()
        if (percent == null || percent <= 0) editor.remove("$KEY_PRINT_SCALE$uri")
        else editor.putInt("$KEY_PRINT_SCALE$uri", percent)
        editor.apply()
    }

    companion object {
        const val PREFS_NAME = "tdoc_home"
        const val KEY_STARRED_URIS = "starred_uris"
        const val KEY_LAYOUT_MODE = "layout_mode"
        const val KEY_SORT_OPTION = "sort_option"
        const val KEY_SORT_DIRECTION = "sort_direction"
        const val KEY_PRINT_SCALE = "print_scale:"
    }
}
