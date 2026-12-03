package com.tosin.docprocessor.ui.editor.input

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tosin.docprocessor.domain.editor.DocumentAccessibilityPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * P5-T08 instrumentation coverage for the native editing surface.
 *
 * Verifies the accessibility node exposed to TalkBack is an editable text node
 * carrying the paragraph text, selection and movement/selection actions. The
 * device TalkBack walk-through itself remains a manual release gate; this test
 * fails fast if the node contract regresses.
 */
@RunWith(AndroidJUnit4::class)
class DocumentEditingViewAccessibilityTest {

    private val context: android.content.Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * `DocumentEditingView` builds a `GestureDetector`, which needs a Looper.
     * Views in production are always created on the main thread, so the tests
     * must do the same.
     */
    private fun <T> onMainThread(block: () -> T): T {
        var result: T? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun editingView(): DocumentEditingView = onMainThread { DocumentEditingView(context) }

    @Test
    fun editingSurfaceExposesEditableTextNodeWithSelection() {
        val view = editingView()
        view.displayText = "Hello world"
        view.selectionStart = 5
        view.selectionEnd = 8

        val info = view.createAccessibilityNodeInfo()
        assertNotNull(info)
        assertEquals(android.widget.EditText::class.java.name, info.className)
        assertEquals("Hello world", info.text.toString())
        assertTrue(info.isEditable)
        assertTrue(info.isFocusable)
        assertEquals(5, info.textSelectionStart)
        assertEquals(8, info.textSelectionEnd)
        assertEquals(
            DocumentAccessibilityPolicy.surfaceDescription("Hello world", 5, 8),
            info.contentDescription.toString()
        )
    }

    @Test
    fun editingSurfaceAdvertisesSelectionAndMovementActions() {
        val view = editingView()
        view.displayText = "abc"

        val actionIds = view.createAccessibilityNodeInfo().actionList.map { it.id }.toSet()

        assertTrue(actionIds.contains(AccessibilityNodeInfoCompat.ACTION_CLICK))
        assertTrue(actionIds.contains(AccessibilityNodeInfoCompat.ACTION_FOCUS))
        assertTrue(
            actionIds.contains(
                AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SET_SELECTION.id
            )
        )
        assertTrue(
            actionIds.contains(
                AccessibilityNodeInfoCompat.AccessibilityActionCompat
                    .ACTION_NEXT_AT_MOVEMENT_GRANULARITY.id
            )
        )
        assertTrue(
            actionIds.contains(
                AccessibilityNodeInfoCompat.AccessibilityActionCompat
                    .ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY.id
            )
        )
    }

    @Test
    fun setSelectionAccessibilityActionRoutesThroughHost() {
        val view = editingView()
        view.displayText = "Hello world"
        var hostStart = -1
        var hostEnd = -1
        view.host = object : DocumentEditingView.Host {
            override fun textBeforeCaret(limit: Int): CharSequence = ""
            override fun textAfterCaret(limit: Int): CharSequence = ""
            override fun selectedText(): CharSequence = ""
            override fun commitText(text: CharSequence, newCursor: Int) = Unit
            override fun setComposingText(text: CharSequence, newCursor: Int) = Unit
            override fun setComposingRegion(start: Int, end: Int) = Unit
            override fun deleteBeforeCaret(length: Int) = Unit
            override fun deleteAfterCaret(length: Int) = Unit
            override fun enterKey() = Unit
            override fun moveSelectionRelative(dx: Int, dy: Int) = Unit
            override fun finishComposition() = Unit
            override fun setSelection(start: Int, end: Int) {
                hostStart = start
                hostEnd = end
            }
        }

        val args = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 2)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, 7)
        }
        val handled = view.performAccessibilityAction(
            AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SET_SELECTION.id,
            args
        )

        assertTrue(handled)
        assertEquals(2, hostStart)
        assertEquals(7, hostEnd)
        assertEquals(2, view.selectionStart)
        assertEquals(7, view.selectionEnd)
    }
}
