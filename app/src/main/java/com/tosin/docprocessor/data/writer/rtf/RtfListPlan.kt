package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import java.util.IdentityHashMap

/** Per-list counter state; levels keep their authored insertion order. */
internal class RtfListCounterState {
    val values = linkedMapOf<Int, Int>()
    val seen = linkedSetOf<Int>()
}

/**
 * Marker → literal text and list item → synthesized marker, both keyed by
 * identity so equal markers from different lists stay distinct.
 */
internal class RtfListPlan {
    val synthesized = IdentityHashMap<BlockNode.ListItem, ListMarker>()
    val literals = IdentityHashMap<ListMarker, String>()
}
