package com.tosin.docprocessor.ui.editor.input

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentKeyControllerTest {

    @Test
    fun `maps arrow keys and shift selection`() {
        assertEquals(
            DocumentKeyAction.MoveCaret(CaretMoveDirection.LEFT, extendSelection = false),
            DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_DPAD_LEFT)
        )
        assertEquals(
            DocumentKeyAction.MoveCaret(CaretMoveDirection.RIGHT, extendSelection = true),
            DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT, isShiftPressed = true)
        )
        assertEquals(
            DocumentKeyAction.MoveCaret(CaretMoveDirection.UP, extendSelection = false),
            DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_DPAD_UP)
        )
        assertEquals(
            DocumentKeyAction.MoveCaret(CaretMoveDirection.DOWN, extendSelection = true),
            DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_DPAD_DOWN, isShiftPressed = true)
        )
    }

    @Test
    fun `maps ctrl shortcuts and word navigation`() {
        assertEquals(DocumentKeyAction.SelectAll, DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_A, isCtrlPressed = true))
        assertEquals(DocumentKeyAction.Undo, DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_Z, isCtrlPressed = true))
        assertEquals(DocumentKeyAction.Redo, DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_Z, isShiftPressed = true, isCtrlPressed = true))
        assertEquals(DocumentKeyAction.ToggleBold, DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_B, isCtrlPressed = true))
        assertEquals(
            DocumentKeyAction.MoveCaret(CaretMoveDirection.RIGHT, extendSelection = true, byWord = true),
            DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT, isShiftPressed = true, isCtrlPressed = true)
        )
    }

    @Test
    fun `maps editing and tab keys`() {
        assertEquals(DocumentKeyAction.InsertNewline, DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_ENTER))
        assertEquals(DocumentKeyAction.Backspace, DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_DEL))
        assertEquals(DocumentKeyAction.DeleteForward, DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_FORWARD_DEL))
        assertEquals(DocumentKeyAction.TabForward, DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_TAB))
        assertEquals(DocumentKeyAction.TabBackward, DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_TAB, isShiftPressed = true))
        assertNull(DocumentKeyController.mapKeyDown(KeyEvent.KEYCODE_VOLUME_UP))
    }
}
