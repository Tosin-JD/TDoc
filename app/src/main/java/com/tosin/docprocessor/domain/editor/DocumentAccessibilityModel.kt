package com.tosin.docprocessor.domain.editor

/**
 * P5-T08: the accessibility *document model* behind the native editing surface.
 *
 * A document-wide editing surface is one Android view, but TalkBack must be
 * able to walk the paragraphs and table cells as if each were its own node.
 * This pure-Kotlin model supplies that hierarchy so it can be unit-tested
 * without a device; the Android view only maps it onto
 * `AccessibilityNodeProvider` virtual views.
 *
 * Node ids are index-based and derived from the same ordered block list the
 * surface renders, so a node id stays meaningful for the lifetime of one
 * document revision.
 */
object DocumentAccessibilityModel {

    /** Kind of a virtual accessibility node. */
    enum class NodeKind { ROOT, BLOCK, TABLE, TABLE_CELL }

    /**
     * One node of the virtual hierarchy.
     *
     * @param id stable-within-revision virtual view id.
     * @param parentId owning node, null for the root.
     * @param children ordered child ids.
     * @param contentDescription spoken label (already formatted).
     * @param editable whether the node accepts text actions.
     * @param rowIndex/columnIndex set for [NodeKind.TABLE_CELL].
     */
    data class Node(
        val id: Int,
        val kind: NodeKind,
        val parentId: Int?,
        val children: List<Int>,
        val contentDescription: String,
        val editable: Boolean = false,
        val rowIndex: Int = -1,
        val columnIndex: Int = -1
    )

    /** Root id for a document surface. */
    const val ROOT_ID = 0

    /** Id of the first block node. */
    const val FIRST_BLOCK_ID = 1

    /**
     * Builds the hierarchy for [blocks].
     *
     * @param blocks ordered descriptors of the rendered surfaces.
     */
    fun build(blocks: List<BlockDescriptor>): List<Node> {
        val nodes = ArrayList<Node>(blocks.size + 4)
        nodes += Node(
            id = ROOT_ID,
            kind = NodeKind.ROOT,
            parentId = null,
            children = blocks.mapIndexed { index, _ -> FIRST_BLOCK_ID + index },
            contentDescription = DocumentAccessibilityPolicy.documentDescription(blocks.size)
        )
        blocks.forEachIndexed { index, block ->
            val id = FIRST_BLOCK_ID + index
            nodes += Node(
                id = id,
                kind = if (block.isTable) NodeKind.TABLE else NodeKind.BLOCK,
                parentId = ROOT_ID,
                children = emptyList(),
                contentDescription = block.description,
                editable = block.editable
            )
        }
        return nodes
    }

    /**
     * Expands a table node into one child per visible cell.
     *
     * Called lazily by the provider when TalkBack descends into a table, so a
     * large document never materialises every cell up front.
     *
     * @param tableNodeId id returned by [build] for the table.
     * @param firstCellId id to assign to the first cell.
     */
    fun tableCells(
        tableNodeId: Int,
        firstCellId: Int,
        rows: List<List<CellDescriptor>>
    ): List<Node> = buildList {
        rows.forEachIndexed { rowIndex, cells ->
            cells.forEachIndexed { columnIndex, cell ->
                add(
                    Node(
                        id = firstCellId + rowIndex * cells.size + columnIndex,
                        kind = NodeKind.TABLE_CELL,
                        parentId = tableNodeId,
                        children = emptyList(),
                        contentDescription = DocumentAccessibilityPolicy.tableCellDescription(
                            row = rowIndex,
                            column = columnIndex,
                            text = cell.text,
                            rowSpan = cell.rowSpan,
                            columnSpan = cell.columnSpan
                        ),
                        editable = cell.editable,
                        rowIndex = rowIndex,
                        columnIndex = columnIndex
                    )
                )
            }
        }
    }

    /** Describes one rendered surface the editing view owns. */
    data class BlockDescriptor(
        val description: String,
        val editable: Boolean = true,
        /** Row-major cells for a table block, empty for a plain block. */
        val cells: List<CellDescriptor> = emptyList(),
        /** Grid width used to chunk [cells] into rows; 0 infers a single row. */
        val columnCount: Int = 0
    ) {
        val isTable: Boolean get() = cells.isNotEmpty()

        /** [cells] grouped into visual rows for cell expansion. */
        fun rows(): List<List<CellDescriptor>> {
            if (cells.isEmpty()) return emptyList()
            val width = columnCount.coerceAtLeast(1)
            return cells.chunked(width)
        }
    }

    /** Describes one table cell. */
    data class CellDescriptor(
        val text: String,
        val rowSpan: Int = 1,
        val columnSpan: Int = 1,
        val editable: Boolean = true
    )
}
