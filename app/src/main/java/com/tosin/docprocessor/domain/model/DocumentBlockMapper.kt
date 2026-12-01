package com.tosin.docprocessor.domain.model

/**
 * Adapters between the parser/writer-facing [DocumentElement] hierarchy and the
 * immutable [DocumentBlock] contract consumed by pagination and rendering.
 *
 * The hierarchies share the same immutable data classes today, so conversion is
 * lossless and O(1); keeping the adapter explicit prevents layout/render code
 * from depending on parser implementation details.
 */
object DocumentBlockMapper {

    fun DocumentElement.toBlock(): DocumentBlock = this

    fun List<DocumentElement>.toBlocks(): List<DocumentBlock> = this

    fun DocumentBlock.asElement(): DocumentElement =
        this as? DocumentElement
            ?: error("DocumentBlock implementation ${this::class} is not a DocumentElement")

    fun textStyleOf(block: DocumentBlock): TextStyleModel? = when (block) {
        is DocumentElement.Paragraph -> TextStyleModel.from(block.style, block.spans)
        is DocumentElement.SectionHeader -> TextStyleModel.from(
            block.style,
            block.contentSpans()
        )

        else -> null
    }

    fun tableRowsOf(block: DocumentBlock): List<TableRowModel> = when (block) {
        is DocumentElement.Table -> block.rows.indices.map { TableRowModel.from(block, it) }
        else -> emptyList()
    }
}
