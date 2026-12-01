package com.tosin.docprocessor.domain.document.model

/**
 * Stable identity and provenance for a single tracked change. Attached to
 * [InlineNode.Revision] and [BlockNode.RevisionBlock]; the node's own
 * kind/author/date fields remain the primary source for compatibility.
 */
data class RevisionDetails(
    /** Format-native change id (`w:id`, ODT `text:id`, RTF revision mark). */
    val changeId: String? = null,
    /** WordprocessingML revision session id (`w:rsid*`). */
    val rsid: String? = null,
    val kind: RevisionKind? = null,
    val author: String? = null,
    val date: String? = null,
    /** Serialized snapshot of the pre-change properties (`w:pPrChange`/`w:rPrChange` child). */
    val oldProperties: OpaqueNode? = null,
    /** Pre-change plain value for ODT `text:format-change`/`dc:description`. */
    val oldValue: String? = null,
    /** Id pairing a move-from with its move-to (ODT `text:change-id` pairs). */
    val movePairId: String? = null
)
