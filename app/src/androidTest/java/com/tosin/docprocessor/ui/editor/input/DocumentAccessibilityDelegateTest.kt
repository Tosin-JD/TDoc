package com.tosin.docprocessor.ui.editor.input

import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tosin.docprocessor.domain.editor.DocumentAccessibilityModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * P5-T08 instrumentation coverage for the virtual document hierarchy.
 *
 * Canvas-painted pages have no per-block view, so the hierarchy is published as
 * Android virtual views. These tests assert the provider contract TalkBack
 * depends on: a root node listing blocks, table nodes exposing their cells, and
 * actions that route to the host.
 */
@RunWith(AndroidJUnit4::class)
class DocumentAccessibilityDelegateTest {

    private val context: android.content.Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private class RecordingActions(
        private val blocks: List<DocumentAccessibilityModel.BlockDescriptor>
    ) : DocumentAccessibilityDelegate.Actions {
        val movedBlocks = mutableListOf<Int>()
        val movedCells = mutableListOf<Triple<Int, Int, Int>>()
        var copied = 0
        var pasteCount = 0
        var pageDelta = 0

        override fun blocks() = blocks
        override fun moveToBlock(blockIndex: Int): Boolean {
            movedBlocks += blockIndex
            return true
        }

        override fun moveToCell(blockIndex: Int, row: Int, column: Int): Boolean {
            movedCells += Triple(blockIndex, row, column)
            return true
        }

        override fun copySelection(): Boolean {
            copied++
            return true
        }

        override fun cutSelection(): Boolean = true
        override fun paste(): Boolean {
            pasteCount++
            return true
        }

        override fun selectAll(): Boolean = true
        override fun scrollPages(delta: Int): Boolean {
            pageDelta += delta
            return true
        }

        override fun scrollToDocumentEdge(last: Boolean): Boolean = true
    }

    private fun fixture(blocks: List<DocumentAccessibilityModel.BlockDescriptor>): Pair<View, RecordingActions> {
        val view = onMainThread { View(context) }
        val actions = RecordingActions(blocks)
        view.accessibilityDelegate = DocumentAccessibilityDelegate(view).apply { this.actions = actions }
        return view to actions
    }

    @Test
    fun rootNodeListsEveryBlock() {
        val (view, _) = fixture(
            listOf(
                DocumentAccessibilityModel.BlockDescriptor("First"),
                DocumentAccessibilityModel.BlockDescriptor("Second")
            )
        )
        val provider = view.accessibilityNodeProvider
        assertNotNull(provider)
        val root = provider!!.createAccessibilityNodeInfo(DocumentAccessibilityModel.ROOT_ID)
        assertNotNull(root)
        assertEquals(2, root!!.childCount)
        // Child ids are the block ids in document order.
        val block = provider.createAccessibilityNodeInfo(DocumentAccessibilityModel.FIRST_BLOCK_ID)
        assertNotNull(block)
        assertEquals("First", block!!.contentDescription.toString())
    }

    @Test
    fun blockNodeCarriesDescriptionAndEditableFlag() {
        val (view, _) = fixture(listOf(DocumentAccessibilityModel.BlockDescriptor("Hello world")))
        val block = view.accessibilityNodeProvider!!
            .createAccessibilityNodeInfo(DocumentAccessibilityModel.FIRST_BLOCK_ID)
        assertNotNull(block)
        assertEquals("Hello world", block!!.contentDescription.toString())
        assertTrue(block.isEditable)
        assertTrue(block.isClickable)
    }

    @Test
    fun tableNodeExposesCellsAsVirtualChildren() {
        val cells = listOf("A1", "B1", "A2", "B2").map {
            DocumentAccessibilityModel.CellDescriptor(it)
        }
        val (view, _) = fixture(
            listOf(
                DocumentAccessibilityModel.BlockDescriptor(
                    description = "Table",
                    cells = cells,
                    columnCount = 2
                )
            )
        )
        val provider = view.accessibilityNodeProvider!!
        val table = provider.createAccessibilityNodeInfo(DocumentAccessibilityModel.FIRST_BLOCK_ID)
        assertNotNull(table)
        assertEquals(4, table!!.childCount)
        // Cell ids follow the model's table-expansion scheme.
        val firstCell = provider.createAccessibilityNodeInfo(
            1000 + DocumentAccessibilityModel.FIRST_BLOCK_ID * 100
        )
        assertNotNull(firstCell)
        assertTrue(firstCell!!.contentDescription.toString().contains("A1"))
    }

    @Test
    fun activatingABlockRoutesToTheHost() {
        val (view, actions) = fixture(listOf(DocumentAccessibilityModel.BlockDescriptor("Only")))
        val provider = view.accessibilityNodeProvider!!
        val performed = provider.performAction(
            DocumentAccessibilityModel.FIRST_BLOCK_ID,
            AccessibilityNodeInfo.ACTION_CLICK,
            null
        )
        assertTrue(performed)
        assertEquals(listOf(0), actions.movedBlocks)
    }

    @Test
    fun activatingATableCellRoutesRowAndColumn() {
        val cells = List(4) { DocumentAccessibilityModel.CellDescriptor("c$it") }
        val (view, actions) = fixture(
            listOf(
                DocumentAccessibilityModel.BlockDescriptor("Table", cells = cells, columnCount = 2)
            )
        )
        val provider = view.accessibilityNodeProvider!!
        val table = provider.createAccessibilityNodeInfo(DocumentAccessibilityModel.FIRST_BLOCK_ID)!!
        provider.performAction(
            1000 + DocumentAccessibilityModel.FIRST_BLOCK_ID * 100 + 3,
            AccessibilityNodeInfo.ACTION_CLICK,
            null
        )
        assertEquals(1, actions.movedCells.size)
        // Cell id 3 in a 2-column table is the second row, second column.
        val (blockIndex, row, column) = actions.movedCells.single()
        assertEquals(0, blockIndex)
        assertEquals(1, row)
        assertEquals(1, column)
    }

    @Test
    fun copyAndPasteActionsRouteToTheHost() {
        val (view, actions) = fixture(listOf(DocumentAccessibilityModel.BlockDescriptor("x")))
        val provider = view.accessibilityNodeProvider!!
        provider.performAction(DocumentAccessibilityModel.FIRST_BLOCK_ID, AccessibilityNodeInfo.ACTION_COPY, null)
        provider.performAction(DocumentAccessibilityModel.FIRST_BLOCK_ID, AccessibilityNodeInfo.ACTION_PASTE, null)
        assertEquals(1, actions.copied)
        assertEquals(1, actions.pasteCount)
    }

    @Test
    fun scrollActionsMovePages() {
        val (view, actions) = fixture(listOf(DocumentAccessibilityModel.BlockDescriptor("x")))
        val provider = view.accessibilityNodeProvider!!
        provider.performAction(DocumentAccessibilityModel.ROOT_ID, AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null)
        assertEquals(1, actions.pageDelta)
    }

    @Test
    fun editedDescriptionRefreshesTheHierarchy() {
        val blocks = mutableListOf(DocumentAccessibilityModel.BlockDescriptor("Before"))
        val actions = object : DocumentAccessibilityDelegate.Actions by RecordingActions(blocks) {
            override fun blocks() = blocks.toList()
        }
        val view = onMainThread { View(context) }
        view.accessibilityDelegate = DocumentAccessibilityDelegate(view).apply { this.actions = actions }
        val provider = view.accessibilityNodeProvider!!

        assertEquals(
            "Before",
            provider.createAccessibilityNodeInfo(DocumentAccessibilityModel.FIRST_BLOCK_ID)!!
                .contentDescription.toString()
        )
        blocks[0] = DocumentAccessibilityModel.BlockDescriptor("After")
        assertEquals(
            "After",
            provider.createAccessibilityNodeInfo(DocumentAccessibilityModel.FIRST_BLOCK_ID)!!
                .contentDescription.toString()
        )
    }

    private fun <T> onMainThread(block: () -> T): T {
        var result: T? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    @Test
    fun unknownVirtualIdReturnsNull() {
        val (view, _) = fixture(listOf(DocumentAccessibilityModel.BlockDescriptor("x")))
        assertEquals(null, view.accessibilityNodeProvider!!.createAccessibilityNodeInfo(9999))
    }
}
