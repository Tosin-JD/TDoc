package com.tosin.docprocessor.domain.document.model

/**
 * Named SmartArt/diagram layout presets offered by the insert sheet (WF-O11).
 * Unknown layout names are preserved verbatim and degrade to a generic
 * node-list rendering rather than failing.
 */
object SmartArtLayoutPresets {
    val ALL: List<String> = listOf(
        "list",
        "process",
        "cycle",
        "hierarchy",
        "matrix",
        "pyramid",
        "venn",
        "timeline",
        "radial"
    )

    /** True when [layout] is empty or a known preset; unknown values still render. */
    fun isKnown(layout: String?): Boolean =
        layout.isNullOrBlank() || layout.trim().lowercase() in ALL
}
