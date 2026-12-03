package com.tosin.docprocessor.domain.document.model

/**
 * Format-neutral identity of one rich document node.
 *
 * Imported nodes use source anchors as preferred identities. Nodes which have
 * no source anchor receive a deterministic path identity derived from their
 * document traversal.
 */
@JvmInline
value class StableNodeId(val value: String)

@JvmInline
value class StableInlineId(val value: String)

@JvmInline
value class DocumentRevision(val value: Long)

data class DocumentPosition(
    val blockId: StableNodeId,
    val inlineId: StableInlineId? = null,
    val utf16Offset: Int,
    val affinity: PositionAffinity = PositionAffinity.AFTER
)

enum class PositionAffinity { BEFORE, AFTER }

data class DocumentRange(
    val anchor: DocumentPosition,
    val focus: DocumentPosition
) {
    fun normalized(): DocumentRange {
        val start = if (compare(anchor, focus) <= 0) anchor else focus
        val end = if (compare(anchor, focus) <= 0) focus else anchor
        return copy(anchor = start, focus = end)
    }

    companion object {
        fun compare(left: DocumentPosition, right: DocumentPosition): Int {
            val block = left.blockId.value.compareTo(right.blockId.value)
            if (block != 0) return block
            val inlineLeft = left.inlineId?.value.orEmpty()
            val inlineRight = right.inlineId?.value.orEmpty()
            val inline = inlineLeft.compareTo(inlineRight)
            if (inline != 0) return inline
            return left.utf16Offset.compareTo(right.utf16Offset)
        }
    }
}

object DocumentIdentity {
    fun blockId(anchor: SourceAnchor?, path: String): StableNodeId =
        StableNodeId(
            anchor?.nativeId?.takeIf { it.isNotBlank() }
            // elementPath is a tag name ("w:p"), not a unique path, so it
            // must be scoped by the traversal path to stay unique.
                ?: anchor?.let {
                    "${it.part}/${it.elementPath ?: "node"}@$path"
                }
                ?: "block:$path"
        )

    fun inlineId(blockId: StableNodeId, inlineIndex: Int, anchor: SourceAnchor?): StableInlineId =
        StableInlineId(
            anchor?.nativeId?.takeIf { it.isNotBlank() }
                ?.let { "${blockId.value}/$it" }
                ?: "${blockId.value}/inline:$inlineIndex"
        )
}
