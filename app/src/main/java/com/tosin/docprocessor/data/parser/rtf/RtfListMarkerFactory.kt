package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.domain.document.model.ListMarker

/**
 * Document-scoped list numbering state. RTF list numbering is approximated with
 * literal markers, so this factory owns the per-level counters and the
 * one-time diagnostic.
 */
internal class RtfListMarkerFactory(
    private val diagnostics: DiagnosticsCollector
) {
    private var infoEmitted = false
    private val counters = mutableMapOf<Int, Int>()
    private val startPending = mutableMapOf<Int, Int>()

    /** `\pnstartN` for the current level, consumed by the next ordered marker. */
    fun onStartPending(level: Int, value: Int?) {
        if (value != null) startPending[level] = value
    }

    fun markerFor(props: RtfParaProps): ListMarker? {
        val isList = props.listBullet || props.listLevel != null || props.listFormat != null
        if (!isList) return null
        if (!infoEmitted) {
            infoEmitted = true
            diagnostics.info(
                "Rtf",
                "RTF list numbering is approximated with literal markers."
            )
        }
        val level = (props.listLevel ?: 0).coerceIn(0, 8)
        val bullet = props.listBullet || props.listFormat == 0
        val text = if (bullet) {
            "•"
        } else {
            val next = startPending.remove(level)
                ?: ((counters[level] ?: 0) + 1)
            counters[level] = next
            counters.keys.filter { it > level }.forEach { counters.remove(it) }
            "$next."
        }
        return ListMarker(text = text, level = level, ordered = !bullet)
    }
}
