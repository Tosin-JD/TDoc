package com.tosin.docprocessor.domain.editor

/**
 * Hardware keyboard shortcut mapping for the editor (WF-B30). Pure decision
 * layer: Compose key events are translated into [ShortcutAction]s here so the
 * policy is JVM-testable; the ViewModel decides what each action does.
 */
object EditorShortcutPolicy {

    enum class ShortcutAction {
        SAVE,
        SAVE_AS,
        UNDO,
        REDO,
        TOGGLE_EDIT_MODE,
        EXIT_EDIT_MODE,
        VIEW_MOBILE,
        VIEW_PRINT,
        NONE
    }

    /**
     * Maps a key event to an action. [ctrl] covers Ctrl on Android keyboards
     * and Cmd on iPad keyboards; [meta] covers the platform meta key.
     * [shift] is required for redo (Ctrl+Shift+Z / Ctrl+Y).
     */
    fun resolve(
        keyCode: Int,
        ctrl: Boolean,
        meta: Boolean,
        shift: Boolean
    ): ShortcutAction {
        // Escape exits edit mode without a modifier.
        if (keyCode == KEY_ESCAPE) return ShortcutAction.EXIT_EDIT_MODE
        if (!ctrl && !meta) return ShortcutAction.NONE
        return when (keyCode) {
            KEY_S -> if (shift) ShortcutAction.SAVE_AS else ShortcutAction.SAVE
            KEY_Z -> if (shift) ShortcutAction.REDO else ShortcutAction.UNDO
            KEY_Y -> ShortcutAction.REDO
            KEY_B, KEY_I, KEY_U -> ShortcutAction.NONE // formatting not yet implemented
            KEY_F -> ShortcutAction.NONE // find not yet implemented
            KEY_M -> ShortcutAction.VIEW_MOBILE
            KEY_P -> ShortcutAction.VIEW_PRINT
            KEY_E -> if (shift) ShortcutAction.TOGGLE_EDIT_MODE else ShortcutAction.NONE
            else -> ShortcutAction.NONE
        }
    }

    // android.view.KeyEvent constants duplicated as plain ints to keep this
    // object usable from JVM unit tests without android.jar stubs.
    const val KEY_S = 47
    const val KEY_Z = 54
    const val KEY_Y = 57
    const val KEY_B = 5
    const val KEY_I = 37
    const val KEY_U = 52
    const val KEY_F = 34
    const val KEY_M = 40
    const val KEY_P = 46
    const val KEY_ESCAPE = 111
    const val KEY_E = 33
}
