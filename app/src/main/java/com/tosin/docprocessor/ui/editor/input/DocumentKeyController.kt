package com.tosin.docprocessor.ui.editor.input

import android.view.KeyEvent

/**
 * Pure-Kotlin hardware keyboard action mapper for [DocumentEditingView].
 * Translates Android [KeyEvent] keycodes and modifier states into high-level
 * document editing and selection commands.
 */
sealed interface DocumentKeyAction {
    data class MoveCaret(val direction: CaretMoveDirection, val extendSelection: Boolean, val byWord: Boolean = false) : DocumentKeyAction
    data object InsertNewline : DocumentKeyAction
    data object Backspace : DocumentKeyAction
    data object DeleteForward : DocumentKeyAction
    data object TabForward : DocumentKeyAction
    data object TabBackward : DocumentKeyAction
    data object SelectAll : DocumentKeyAction
    data object Copy : DocumentKeyAction
    data object Cut : DocumentKeyAction
    data object Paste : DocumentKeyAction
    data object Undo : DocumentKeyAction
    data object Redo : DocumentKeyAction
    data object ToggleBold : DocumentKeyAction
    data object ToggleItalic : DocumentKeyAction
    data object ToggleUnderline : DocumentKeyAction
}

enum class CaretMoveDirection {
    LEFT, RIGHT, UP, DOWN, LINE_START, LINE_END, PAGE_UP, PAGE_DOWN, DOC_START, DOC_END
}

object DocumentKeyController {

    fun mapKeyDown(
        keyCode: Int,
        isShiftPressed: Boolean = false,
        isCtrlPressed: Boolean = false,
        isMetaPressed: Boolean = false
    ): DocumentKeyAction? {
        val primaryShortcut = isCtrlPressed || isMetaPressed
        if (primaryShortcut) {
            return when (keyCode) {
                KeyEvent.KEYCODE_A -> DocumentKeyAction.SelectAll
                KeyEvent.KEYCODE_C -> DocumentKeyAction.Copy
                KeyEvent.KEYCODE_X -> DocumentKeyAction.Cut
                KeyEvent.KEYCODE_V -> DocumentKeyAction.Paste
                KeyEvent.KEYCODE_Z -> if (isShiftPressed) DocumentKeyAction.Redo else DocumentKeyAction.Undo
                KeyEvent.KEYCODE_Y -> DocumentKeyAction.Redo
                KeyEvent.KEYCODE_B -> DocumentKeyAction.ToggleBold
                KeyEvent.KEYCODE_I -> DocumentKeyAction.ToggleItalic
                KeyEvent.KEYCODE_U -> DocumentKeyAction.ToggleUnderline
                KeyEvent.KEYCODE_DPAD_LEFT -> DocumentKeyAction.MoveCaret(CaretMoveDirection.LEFT, isShiftPressed, byWord = true)
                KeyEvent.KEYCODE_DPAD_RIGHT -> DocumentKeyAction.MoveCaret(CaretMoveDirection.RIGHT, isShiftPressed, byWord = true)
                KeyEvent.KEYCODE_MOVE_HOME -> DocumentKeyAction.MoveCaret(CaretMoveDirection.DOC_START, isShiftPressed)
                KeyEvent.KEYCODE_MOVE_END -> DocumentKeyAction.MoveCaret(CaretMoveDirection.DOC_END, isShiftPressed)
                else -> null
            }
        }

        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> DocumentKeyAction.MoveCaret(CaretMoveDirection.LEFT, isShiftPressed)
            KeyEvent.KEYCODE_DPAD_RIGHT -> DocumentKeyAction.MoveCaret(CaretMoveDirection.RIGHT, isShiftPressed)
            KeyEvent.KEYCODE_DPAD_UP -> DocumentKeyAction.MoveCaret(CaretMoveDirection.UP, isShiftPressed)
            KeyEvent.KEYCODE_DPAD_DOWN -> DocumentKeyAction.MoveCaret(CaretMoveDirection.DOWN, isShiftPressed)
            KeyEvent.KEYCODE_MOVE_HOME -> DocumentKeyAction.MoveCaret(CaretMoveDirection.LINE_START, isShiftPressed)
            KeyEvent.KEYCODE_MOVE_END -> DocumentKeyAction.MoveCaret(CaretMoveDirection.LINE_END, isShiftPressed)
            KeyEvent.KEYCODE_PAGE_UP -> DocumentKeyAction.MoveCaret(CaretMoveDirection.PAGE_UP, isShiftPressed)
            KeyEvent.KEYCODE_PAGE_DOWN -> DocumentKeyAction.MoveCaret(CaretMoveDirection.PAGE_DOWN, isShiftPressed)
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> DocumentKeyAction.InsertNewline
            KeyEvent.KEYCODE_DEL -> DocumentKeyAction.Backspace
            KeyEvent.KEYCODE_FORWARD_DEL -> DocumentKeyAction.DeleteForward
            KeyEvent.KEYCODE_TAB -> if (isShiftPressed) DocumentKeyAction.TabBackward else DocumentKeyAction.TabForward
            else -> null
        }
    }
}
