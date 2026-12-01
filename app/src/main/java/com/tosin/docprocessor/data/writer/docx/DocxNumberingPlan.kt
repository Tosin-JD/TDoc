package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import java.util.IdentityHashMap

internal data class DocxListSignature(
    val format: String,
    val levelText: String?,
    val start: Int,
    val bulletFont: String?,
    val bulletSize: Int?,
    val isLegal: Boolean,
    val suffix: String
)

internal data class DocxListLevel(
    val ilvl: Int,
    val format: String,
    val levelText: String,
    val start: Int,
    val bulletFont: String?,
    val bulletSize: Int?,
    val isLegal: Boolean,
    val suffix: String
)

internal data class DocxLevelOverride(
    val ilvl: Int,
    val startOverride: Int? = null,
    val level: DocxListLevel? = null
)

internal data class DocxAbstractNum(val id: Int, val levels: List<DocxListLevel>)

internal data class DocxNum(
    val id: String,
    val abstractId: Int,
    val overrides: List<DocxLevelOverride>
)

internal data class DocxRawMarker(val marker: ListMarker, val identity: String)

internal class DocxNumberingPlan {
    /** Markers synthesised for legacy [BlockNode.ListBlock]s without explicit markers. */
    val synthesized = IdentityHashMap<BlockNode.ListItem, ListMarker>()

    /** Marker instance → authored (or deterministic fallback) `w:numId`. */
    val numIdsByMarker = IdentityHashMap<ListMarker, String>()
    val abstracts = mutableListOf<DocxAbstractNum>()
    val nums = mutableListOf<DocxNum>()
}
