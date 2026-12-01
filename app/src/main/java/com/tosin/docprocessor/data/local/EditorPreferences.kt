package com.tosin.docprocessor.data.local

import android.content.SharedPreferences

/**
 * SharedPreferences-backed editor preferences (WF-C18). Mirrors
 * [HomePreferences]: plain Java interface so JVM unit tests can fake it.
 */
class EditorPreferences(private val preferences: SharedPreferences) {

    /** Persisted [com.tosin.docprocessor.domain.editor.PasteMode.name], or null. */
    var preferredPasteMode: String?
        get() = preferences.getString(KEY_PASTE_MODE, null)
        set(value) {
            preferences.edit().putString(KEY_PASTE_MODE, value).apply()
        }

    /** When true the paste-options sheet is shown even for rich clipboards with a remembered mode. */
    var pasteAlwaysAsk: Boolean
        get() = preferences.getBoolean(KEY_PASTE_ALWAYS_ASK, false)
        set(value) {
            preferences.edit().putBoolean(KEY_PASTE_ALWAYS_ASK, value).apply()
        }

    /** Reveal hidden text (`w:vanish`) in editor and print layout (WF-D16). */
    var showHiddenText: Boolean
        get() = preferences.getBoolean(KEY_SHOW_HIDDEN_TEXT, false)
        set(value) {
            preferences.edit().putBoolean(KEY_SHOW_HIDDEN_TEXT, value).apply()
        }

    companion object {
        const val PREFS_NAME = "tdoc_editor"
        const val KEY_PASTE_MODE = "preferred_paste_mode"
        const val KEY_PASTE_ALWAYS_ASK = "paste_always_ask"
        const val KEY_SHOW_HIDDEN_TEXT = "show_hidden_text"
    }
}
