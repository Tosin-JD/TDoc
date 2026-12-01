package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import java.util.IdentityHashMap

internal data class ListSignature(
    val format: String,
    val levelText: String?,
    val start: Int,
    val bulletFont: String?,
    val bulletSizePoints: Float?,
    val isLegal: Boolean,
    val suffix: String
)

internal data class ListLevelDef(
    val level: Int,
    val ordered: Boolean,
    val numFormat: String,
    val bulletChar: String?,
    val prefix: String,
    val suffix: String,
    val start: Int,
    val bulletFont: String?,
    val bulletSizePoints: Float?
)

internal data class ListStyleDef(val name: String, val levels: List<ListLevelDef>)

internal data class RawMarker(val marker: ListMarker, val identity: String)

/** Derived list metadata shared by body emission and ODT automatic styles. */
internal class OdtListPlan {
    val styles = linkedMapOf<ListSignature, ListStyleDef>()
    val identityStyle = linkedMapOf<String, String>()
    val identityByMarker = IdentityHashMap<ListMarker, String>()
    val synthesized = IdentityHashMap<BlockNode.ListItem, ListMarker>()

    fun identityOf(marker: ListMarker): String = identityByMarker[marker] ?: marker.numId.orEmpty()

    fun styleOf(marker: ListMarker): String = identityStyle[identityOf(marker)] ?: "L1"

    companion object {
        val EMPTY = OdtListPlan()
    }
}
