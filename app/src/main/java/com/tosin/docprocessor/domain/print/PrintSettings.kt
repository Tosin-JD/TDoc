package com.tosin.docprocessor.domain.print

import com.tosin.docprocessor.domain.model.layout.PageDimensions

/**
 * Shared paper-size presets for print (WF-S10) and PDF export (WF-S11).
 * Dimensions are in PDF points (1/72").
 */
data class PaperSize(
    val id: String,
    val label: String,
    val widthPt: Float,
    val heightPt: Float
)

object PaperSizePresets {
    val A4 = PaperSize("a4", "A4", 595.27f, 841.89f)
    val LETTER = PaperSize("letter", "Letter", 612f, 792f)
    val LEGAL = PaperSize("legal", "Legal", 612f, 1008f)
    val EXECUTIVE = PaperSize("executive", "Executive", 540f, 720f)

    val ALL: List<PaperSize> = listOf(A4, LETTER, LEGAL, EXECUTIVE)

    /** Document's own size expressed as a preset-like entry (matched by dims). */
    fun forDimensions(dimensions: PageDimensions): PaperSize =
        ALL.firstOrNull {
            kotlin.math.abs(it.widthPt - dimensions.width) < 1f &&
                    kotlin.math.abs(it.heightPt - dimensions.height) < 1f
        } ?: PaperSize(
            id = "custom",
            label = "Custom (${dimensions.width.toInt()}×${dimensions.height.toInt()} pt)",
            widthPt = dimensions.width,
            heightPt = dimensions.height
        )
}

enum class PrintOrientation { PORTRAIT, LANDSCAPE }

/** How page margins are chosen for print/PDF output. */
enum class MarginMode {
    /** Keep the document's own margins (default). */
    DOCUMENT_DEFAULTS,

    /** No margins — content may reach the paper edge. */
    NONE,

    /** User-supplied margins in points. */
    CUSTOM
}

/** User-supplied margins in points ([MarginMode.CUSTOM]). */
data class PrintMarginValues(
    val topPt: Float = 72f,
    val rightPt: Float = 72f,
    val bottomPt: Float = 72f,
    val leftPt: Float = 72f
) {
    fun coerceInBounds(maxPt: Float): PrintMarginValues = copy(
        topPt = topPt.coerceIn(0f, maxPt),
        rightPt = rightPt.coerceIn(0f, maxPt),
        bottomPt = bottomPt.coerceIn(0f, maxPt),
        leftPt = leftPt.coerceIn(0f, maxPt)
    )
}

/**
 * User overrides layered on top of the document's own page geometry
 * (WF-S10). [pageRange] uses
 * [com.tosin.docprocessor.domain.export.PageRangeParser] syntax
 * (`all`, `current`, `1,3-5`).
 *
 * [copies] and [duplex] are advisory: Android's print framework does not
 * expose per-job copy counts or duplex mode to apps — the system print dialog
 * owns those choices. They are recorded so the UI can show honest,
 * system-managed values rather than pretending to control them.
 */
data class PrintSettings(
    val paperSize: PaperSize = PaperSizePresets.A4,
    /** null = keep the preset's natural (portrait) orientation. */
    val orientation: PrintOrientation? = null,
    val marginMode: MarginMode = MarginMode.DOCUMENT_DEFAULTS,
    val customMargins: PrintMarginValues = PrintMarginValues(),
    /** null = 100%. */
    val scalePercent: Int? = null,
    val pageRange: String = "all",
    val copies: Int = 1,
    val duplex: DuplexPreference = DuplexPreference.SYSTEM_DEFAULT
) {
    enum class DuplexPreference { SYSTEM_DEFAULT, ON, OFF }
}

object PrintSettingsResolver {

    /** Bounds for custom margin overrides, in points. */
    const val MAX_MARGIN_PT = 720f

    /**
     * Produces the [PageDimensions] the layout engine should paginate with for
     * this print job. Document header/footer edge distances are preserved but
     * clamped inside the effective margins so stories never overlap the body.
     */
    fun effectiveDimensions(
        settings: PrintSettings,
        base: PageDimensions
    ): PageDimensions {
        var width = settings.paperSize.widthPt
        var height = settings.paperSize.heightPt
        if (settings.orientation == PrintOrientation.LANDSCAPE && height > width) {
            val tmp = width
            width = height
            height = tmp
        } else if (settings.orientation == PrintOrientation.PORTRAIT && width > height) {
            val tmp = width
            width = height
            height = tmp
        }

        val margins = when (settings.marginMode) {
            MarginMode.DOCUMENT_DEFAULTS -> PrintMarginValues(
                topPt = base.marginTop, rightPt = base.marginRight,
                bottomPt = base.marginBottom, leftPt = base.marginLeft
            )

            MarginMode.NONE -> PrintMarginValues(0f, 0f, 0f, 0f)
            MarginMode.CUSTOM -> settings.customMargins.coerceInBounds(MAX_MARGIN_PT)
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

    /** True when [settings] change pagination vs. the document's own geometry. */
    fun requiresRepagination(settings: PrintSettings, base: PageDimensions): Boolean {
        val effective = effectiveDimensions(settings, base)
        return effective.width != base.width || effective.height != base.height ||
                effective.marginTop != base.marginTop ||
                effective.marginRight != base.marginRight ||
                effective.marginBottom != base.marginBottom ||
                effective.marginLeft != base.marginLeft
    }

    /** Validates user input; returns human-readable problems (empty = valid). */
    fun validate(settings: PrintSettings): List<String> {
        val problems = mutableListOf<String>()
        val m = settings.customMargins
        listOf("top" to m.topPt, "right" to m.rightPt, "bottom" to m.bottomPt, "left" to m.leftPt)
            .forEach { (side, value) ->
                if (value < 0f) problems += "The $side margin cannot be negative."
                if (value > MAX_MARGIN_PT) problems += "The $side margin is too large."
            }
        if (settings.paperSize.widthPt <= 0f || settings.paperSize.heightPt <= 0f) {
            problems += "The paper size is invalid."
        }
        settings.scalePercent?.let {
            if (it !in 10..400) problems += "Print scale must be between 10% and 400%."
        }
        if (settings.copies !in 1..99) problems += "Copies must be between 1 and 99."
        return problems
    }
}
