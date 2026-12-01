package com.tosin.docprocessor.domain.export.pdf

import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.print.MarginMode
import com.tosin.docprocessor.domain.print.PaperSize
import com.tosin.docprocessor.domain.print.PrintMarginValues
import com.tosin.docprocessor.domain.print.PrintOrientation

/** Raster quality applied to embedded images during PDF export (WF-S11). */
enum class PdfImageQuality(val maxDimensionPx: Int, val label: String) {
    /** Images embedded at native resolution. */
    ORIGINAL(Int.MAX_VALUE, "Original"),

    /** Downscaled to at most 2048px on the long edge (~300dpi on A4). */
    HIGH(2048, "High"),
    MEDIUM(1280, "Medium"),
    LOW(800, "Low");

    companion object {
        fun fromLabel(label: String?): PdfImageQuality =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: ORIGINAL
    }
}

/**
 * Archival intent for PDF output (WF-S12).
 *
 * [BEST_EFFORT_ARCHIVAL] applies every archival-friendly practice the current
 * `android.graphics.pdf.PdfDocument` renderer can actually deliver (stable
 * pagination, sRGB-safe colours, no transparency/active content). It does
 * **not** claim PDF/A conformance: formal PDF/A requires XMP metadata,
 * OutputIntent/ICC profiles and guaranteed font embedding, none of which
 * `PdfDocument` exposes. UI must label this mode honestly.
 */
enum class PdfArchivalMode(val label: String, val description: String) {
    NONE("Off", "Standard PDF output."),
    BEST_EFFORT_ARCHIVAL(
        "Archival-friendly (best effort)",
        "Applies archival-friendly settings. This is not certified PDF/A — " +
                "full conformance is not supported by the built-in PDF writer."
    )
}

/**
 * Options for PDF export (WF-S11). `null` geometry fields mean "use the
 * document's own page setup". [pageRange] uses
 * [com.tosin.docprocessor.domain.export.PageRangeParser] syntax.
 */
data class PdfExportOptions(
    val paperSize: PaperSize? = null,
    val orientation: PrintOrientation? = null,
    val marginMode: MarginMode = MarginMode.DOCUMENT_DEFAULTS,
    val customMargins: PrintMarginValues = PrintMarginValues(),
    val includeHeadersFooters: Boolean = true,
    val imageQuality: PdfImageQuality = PdfImageQuality.ORIGINAL,
    val pageRange: String = "all",
    val archivalMode: PdfArchivalMode = PdfArchivalMode.NONE,
    /** Optional document title; used for best-effort archival metadata. */
    val documentTitle: String? = null
)

object PdfExportOptionsResolver {

    /** Mirrors [com.tosin.docprocessor.domain.print.PrintSettingsResolver.MAX_MARGIN_PT]. */
    const val MAX_MARGIN_PT = 720f

    /**
     * Effective [PageDimensions] for re-pagination. Geometry overrides mirror
     * print settings so PDF and print stay consistent (WF-S10/S11 parity).
     */
    fun effectiveDimensions(options: PdfExportOptions, base: PageDimensions): PageDimensions {
        // No explicit paper size → keep the document's own sheet dimensions.
        val paper = options.paperSize
        var width = paper?.widthPt ?: base.width
        var height = paper?.heightPt ?: base.height
        if (options.orientation == PrintOrientation.LANDSCAPE && height > width) {
            val tmp = width
            width = height
            height = tmp
        } else if (options.orientation == PrintOrientation.PORTRAIT && width > height) {
            val tmp = width
            width = height
            height = tmp
        }

        val margins = when (options.marginMode) {
            MarginMode.DOCUMENT_DEFAULTS -> PrintMarginValues(
                topPt = base.marginTop, rightPt = base.marginRight,
                bottomPt = base.marginBottom, leftPt = base.marginLeft
            )

            MarginMode.NONE -> PrintMarginValues(0f, 0f, 0f, 0f)
            MarginMode.CUSTOM -> options.customMargins.coerceInBounds(MAX_MARGIN_PT)
        }

        return base.copy(
            width = width,
            height = height,
            marginTop = margins.topPt,
            marginRight = margins.rightPt,
            marginBottom = margins.bottomPt,
            marginLeft = margins.leftPt,
            headerEdgePt = margins.topPt.coerceAtMost(base.headerEdgePt),
            footerEdgePt = margins.bottomPt.coerceAtMost(base.footerEdgePt)
        )
    }

    /** True when [options] change pagination vs. the document's own geometry. */
    fun requiresRepagination(options: PdfExportOptions, base: PageDimensions): Boolean {
        if (options.paperSize == null && options.orientation == null &&
            options.marginMode == MarginMode.DOCUMENT_DEFAULTS
        ) return false
        val effective = effectiveDimensions(options, base)
        return effective.width != base.width || effective.height != base.height ||
                effective.marginTop != base.marginTop ||
                effective.marginRight != base.marginRight ||
                effective.marginBottom != base.marginBottom ||
                effective.marginLeft != base.marginLeft
    }

    /** Human-readable validation problems; empty means the options are usable. */
    fun validate(options: PdfExportOptions): List<String> {
        val problems = mutableListOf<String>()
        val m = options.customMargins
        listOf("top" to m.topPt, "right" to m.rightPt, "bottom" to m.bottomPt, "left" to m.leftPt)
            .forEach { (side, value) ->
                if (value < 0f) problems += "The $side margin cannot be negative."
                if (value > MAX_MARGIN_PT) problems += "The $side margin is too large."
            }
        return problems
    }
}
