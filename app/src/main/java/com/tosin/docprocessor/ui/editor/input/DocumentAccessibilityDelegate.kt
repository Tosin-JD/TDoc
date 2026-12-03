package com.tosin.docprocessor.ui.editor.input

import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import com.tosin.docprocessor.domain.editor.DocumentAccessibilityModel
import com.tosin.docprocessor.domain.editor.DocumentAccessibilityPolicy

/**
 * P5-T08: virtual accessibility hierarchy for one document editing surface.
 *
 * A document is rendered as one native [DocumentEditingView] (one IME target),
 * but TalkBack must still walk each block and table cell. This delegate
 * publishes [DocumentAccessibilityModel] as Android virtual views, so the
 * hierarchy is rich without adding one heavyweight Android view per paragraph.
 *
 * The delegate never mutates the document: text, selection, copy/paste and page
 * navigation are routed to the [Actions] callback implemented by the host, which
 * owns every model change.
 */
class DocumentAccessibilityDelegate(
    private val view: View
) : View.AccessibilityDelegate() {

    /** Drops the cached hierarchy so the next query rebuilds from [Actions]. */
    fun invalidateHierarchy() {
        synchronized(this) {
            nodes = emptyList()
            cellsByTable.clear()
            lastBlockCount = -1
            lastSignature = 0
        }
    }

    /** Announces the document summary when accessibility services connect. */
    fun announceDocument() {
        if (!view.isAttachedToWindow) return
        announceBlocks()
    }

    /**
     * Host capabilities the virtual hierarchy exposes to TalkBack.
     *
     * Returning false from [moveToBlock] tells the delegate the request cannot
     * be honoured, so TalkBack keeps its current focus instead of silently
     * landing nowhere.
     */
    interface Actions {
        /** Ordered block descriptors currently rendered by the surface. */
        fun blocks(): List<DocumentAccessibilityModel.BlockDescriptor>

        /** Focus the editable surface for block [blockIndex]. */
        fun moveToBlock(blockIndex: Int): Boolean

        /** Focus table cell ([row], [column]) of the table at [blockIndex]. */
        fun moveToCell(blockIndex: Int, row: Int, column: Int): Boolean

        fun copySelection(): Boolean
        fun cutSelection(): Boolean
        fun paste(): Boolean
        fun selectAll(): Boolean

        /** Positive [delta] = later pages. */
        fun scrollPages(delta: Int): Boolean

        /** Jump to the first/last page of the document. */
        fun scrollToDocumentEdge(last: Boolean): Boolean
    }

    var actions: Actions? = null

    /** Spoken summary of the surface (page count/current page), if any. */
    var surfaceLabel: String? = null

    private var nodes: List<DocumentAccessibilityModel.Node> = emptyList()
    private val cellsByTable = HashMap<Int, List<DocumentAccessibilityModel.Node>>()
    private var lastBlockCount = 0
    /** Description fingerprint, so an in-place edit refreshes the labels. */
    private var lastSignature = 0

    private val provider: AccessibilityNodeProvider = object : AccessibilityNodeProvider() {
        override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfo? {
            refresh()
            val node = nodeById(virtualViewId) ?: return null
            val info = AccessibilityNodeInfo.obtain()
            info.setSource(view, node.id)
            info.packageName = view.context.packageName
            info.className = when (node.kind) {
                DocumentAccessibilityModel.NodeKind.ROOT -> View::class.java.name
                DocumentAccessibilityModel.NodeKind.TABLE_CELL -> android.widget.EditText::class.java.name
                else -> android.widget.TextView::class.java.name
            }
            info.contentDescription = node.contentDescription
            info.text = if (node.kind == DocumentAccessibilityModel.NodeKind.TABLE_CELL) null
            else node.contentDescription
            info.isEnabled = true
            info.isVisibleToUser = true
            info.isFocusable = node.kind != DocumentAccessibilityModel.NodeKind.ROOT
            info.isClickable = node.editable
            info.isEditable = node.editable
            node.parentId?.let { info.setParent(view, it) }
            node.children.forEach { info.addChild(view, it) }
            info.isScrollable = node.kind == DocumentAccessibilityModel.NodeKind.ROOT

            when (node.kind) {
                DocumentAccessibilityModel.NodeKind.ROOT -> {
                    info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
                    info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
                }

                DocumentAccessibilityModel.NodeKind.TABLE -> {
                    // Cells are virtual children, expanded on demand so a large
                    // table does not materialise every cell up front.
                    cellsByTable.getOrPut(node.id) { expandTable(node) }
                        .forEach { info.addChild(view, it.id) }
                    info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
                    info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_FOCUS)
                }

                DocumentAccessibilityModel.NodeKind.TABLE_CELL -> {
                    info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
                    info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_FOCUS)
                }

                else -> {
                    if (node.editable) {
                        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
                        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_FOCUS)
                        info.addAction(
                            AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_SELECTION
                        )
                        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_COPY)
                        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CUT)
                        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_PASTE)
                    }
                }
            }
            return info
        }

        @Suppress("DEPRECATION")
        override fun findAccessibilityNodeInfosByText(
            text: String,
            virtualViewId: Int
        ): List<AccessibilityNodeInfo> {
            refresh()
            val needle = text.lowercase()
            val scope = if (virtualViewId == View.NO_ID || virtualViewId == DocumentAccessibilityModel.ROOT_ID) {
                nodes
            } else {
                val table = nodes.firstOrNull { it.id == virtualViewId } ?: return emptyList()
                cellsByTable.getOrPut(table.id) { expandTable(table) }
            }
            return scope.filter { it.contentDescription.lowercase().contains(needle) }
                .mapNotNull { createAccessibilityNodeInfo(it.id) }
        }

        @Suppress("DEPRECATION")
        override fun performAction(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
            refresh()
            val node = nodeById(virtualViewId) ?: return false
            val handler = actions ?: return false
            return when (action) {
                AccessibilityNodeInfo.ACTION_CLICK,
                AccessibilityNodeInfo.ACTION_FOCUS -> when (node.kind) {
                    // A cell's parent is its table *node*; hosts address blocks
                    // by document index, so convert the virtual id back.
                    DocumentAccessibilityModel.NodeKind.TABLE_CELL -> {
                        val tableId = node.parentId ?: return false
                        handler.moveToCell(
                            tableId - DocumentAccessibilityModel.FIRST_BLOCK_ID,
                            node.rowIndex,
                            node.columnIndex
                        )
                    }
                    else -> handler.moveToBlock(node.id - DocumentAccessibilityModel.FIRST_BLOCK_ID)
                }

                AccessibilityNodeInfo.ACTION_COPY -> handler.copySelection()
                AccessibilityNodeInfo.ACTION_CUT -> handler.cutSelection()
                AccessibilityNodeInfo.ACTION_PASTE -> handler.paste()
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> handler.scrollPages(1)
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> handler.scrollPages(-1)
                else -> false
            }
        }
    }

    override fun getAccessibilityNodeProvider(host: View): AccessibilityNodeProvider? = provider

    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(host, info)
        refresh()
        info.className = View::class.java.name
        info.contentDescription = surfaceLabel
            ?: DocumentAccessibilityPolicy.documentDescription(lastBlockCount)
        info.isFocusable = true
        info.isScrollable = true
        // Expose the virtual root; the real view hosts it.
        info.addChild(host, DocumentAccessibilityModel.ROOT_ID)
    }

    override fun sendAccessibilityEvent(host: View, eventType: Int) {
        super.sendAccessibilityEvent(host, eventType)
        if (eventType == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) {
            announceBlocks()
        }
    }

    /** Rebuilds the hierarchy when the document block list changed. */
    @Synchronized
    private fun refresh() {
        val blocks = actions?.blocks().orEmpty()
        val signature = blocks.fold(blocks.size) { acc, block ->
            31 * acc + block.description.hashCode() + block.cells.size * 17
        }
        if (signature == lastSignature && nodes.isNotEmpty()) return
        lastSignature = signature
        lastBlockCount = blocks.size
        nodes = DocumentAccessibilityModel.build(blocks)
        cellsByTable.clear()
    }

    private fun nodeById(id: Int): DocumentAccessibilityModel.Node? {
        nodes.firstOrNull { it.id == id }?.let { return it }
        cellsByTable[id]?.firstOrNull { it.id == id }?.let { return it }
        // A table cell may be requested before its table was expanded: expand
        // every table lazily so deep links resolve.
        nodes.filter { it.kind == DocumentAccessibilityModel.NodeKind.TABLE }.forEach { table ->
            val expanded = cellsByTable.getOrPut(table.id) { expandTable(table) }
            expanded.firstOrNull { it.id == id }?.let { return it }
        }
        return null
    }

    private fun expandTable(table: DocumentAccessibilityModel.Node): List<DocumentAccessibilityModel.Node> {
        val handler = actions ?: return emptyList()
        val blockIndex = table.id - DocumentAccessibilityModel.FIRST_BLOCK_ID
        val descriptor = handler.blocks().getOrNull(blockIndex) ?: return emptyList()
        return DocumentAccessibilityModel.tableCells(
            tableNodeId = table.id,
            firstCellId = 1000 + table.id * 100,
            rows = descriptor.rows()
        )
    }

    /** Announces the visible block range after focus lands on the surface. */
    private fun announceBlocks() {
        refresh()
        if (nodes.isEmpty()) return
        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_ANNOUNCEMENT)
        event.text.add(
            DocumentAccessibilityPolicy.documentDescription(lastBlockCount)
        )
        event.className = View::class.java.name
        event.packageName = view.context.packageName
        view.parent?.requestSendAccessibilityEvent(view, event) ?: event.recycle()
    }
}
