package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.OpaqueFragmentCapture
import org.w3c.dom.Element

/**
 * Shared handling for WordprocessingML track-change property markers
 * (`w:pPrChange`, `w:rPrChange`, `w:tblPrChange`, `w:tcPrChange`,
 * `w:trPrChange`, `w:sectPrChange`, `w:numberingChange`, …).
 */
internal object DocxChangeMarkers {

    /** Change elements already mapped to revision nodes by the caller. */
    private val HANDLED = setOf("pPrChange", "rPrChange")

    /**
     * Warns about `*Change` children of a property element that are not
     * individually mapped. Current formatting is retained; the marker itself
     * is preserved inside the property element on export.
     */
    fun warnUnhandled(pr: Element?, diagnostics: DiagnosticsCollector, elementPath: String) {
        pr ?: return
        val nodes = pr.childNodes
        for (i in 0 until nodes.length) {
            val child = nodes.item(i) as? Element ?: continue
            val local = child.localName ?: child.nodeName.substringAfter(':', child.nodeName)
            if (local.endsWith("Change") && local !in HANDLED) {
                diagnostics.warning(
                    "w:$local",
                    "Tracked property change ($local) detected; current properties retained",
                    elementPath
                )
            }
        }
    }

    /**
     * Serializes the pre-change property snapshot carried inside a `*Change`
     * element (its first element child, e.g. the old `w:pPr`/`w:rPr`).
     */
    fun oldPropertiesSnapshot(change: Element, part: String, elementPath: String) =
        change.childNodes.let { nodes ->
            (0 until nodes.length)
                .map { nodes.item(it) as? Element }
                .firstOrNull { it != null }
                ?.let {
                    OpaqueFragmentCapture.capture(
                        it,
                        com.tosin.docprocessor.domain.document.model.SourceAnchor(part, elementPath),
                        "pre-change property snapshot"
                    )
                }
        }
}
