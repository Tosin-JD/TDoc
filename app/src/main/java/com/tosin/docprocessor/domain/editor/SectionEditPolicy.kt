package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.EdgeInsets
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Pure page-setup editing helpers (WF-J7/J9/J10/J15/J17/J18).
 *
 * All mutations target [DocumentElement.Section] entries by
 * [SectionProperties.sectionIndex]. Values are stored in twips to match
 * parser output; UI converts from mm/pt before calling.
 */
object SectionEditPolicy {

    /** Snapshot of the effective page setup (first section or defaults). */
    fun currentProperties(elements: List<DocumentElement>): SectionProperties? =
        elements.filterIsInstance<DocumentElement.Section>()
            .minByOrNull { it.properties.sectionIndex }?.properties

    /** All section indices present in the document, ascending. */
    fun sectionIndices(elements: List<DocumentElement>): List<Int> =
        elements.filterIsInstance<DocumentElement.Section>()
            .map { it.properties.sectionIndex }.distinct().sorted()

    /**
     * Applies [transform] to every section (document-default page setup).
     * When the document has no sections, inserts one at the top carrying the
     * transformed defaults. Returns the same list on no-op.
     */
    fun updateAll(
        elements: List<DocumentElement>,
        transform: (SectionProperties) -> SectionProperties
    ): List<DocumentElement> {
        val sections = elements.filterIsInstance<DocumentElement.Section>()
        if (sections.isEmpty()) {
            val created = DocumentElement.Section(
                properties = transform(defaultProperties())
            )
            return listOf(created) + elements
        }
        var changed = false
        val updated = elements.map { element ->
            val section = element as? DocumentElement.Section ?: return@map element
            val next = transform(section.properties)
            if (next == section.properties) return@map element
            changed = true
            section.copy(properties = next)
        }
        return if (changed) updated else elements
    }

    /** Applies [transform] to the section with [sectionIndex] only. */
    fun updateSection(
        elements: List<DocumentElement>,
        sectionIndex: Int,
        transform: (SectionProperties) -> SectionProperties
    ): List<DocumentElement> {
        var changed = false
        val updated = elements.map { element ->
            val section = element as? DocumentElement.Section ?: return@map element
            if (section.properties.sectionIndex != sectionIndex) return@map element
            val next = transform(section.properties)
            if (next == section.properties) return@map element
            changed = true
            section.copy(properties = next)
        }
        return if (changed) updated else elements
    }

    /** Sensible defaults matching [com.tosin.docprocessor.domain.model.layout.PageDimensions.Default]. */
    fun defaultProperties(source: String = "editor"): SectionProperties = SectionProperties(
        sectionIndex = 1,
        source = source,
        type = "nextPage",
        pageWidth = 11906,   // A4 width  210mm in twips
        pageHeight = 16838,  // A4 height 297mm in twips
        margins = EdgeInsets(top = 1440, right = 1440, bottom = 1440, left = 1440),
        headerEdge = 720,
        footerEdge = 720
    )

    // --- Convenience transforms -------------------------------------------------

    /** Paper presets in twips (width × height, portrait). */
    enum class PaperPreset(val widthTwips: Int, val heightTwips: Int, val label: String) {
        A4(11906, 16838, "A4"),
        LETTER(12240, 15840, "Letter"),
        LEGAL(12240, 20160, "Legal"),
        EXECUTIVE(10800, 14400, "Executive")
    }

    fun withPaperSize(
        preset: PaperPreset?, customWidthTwips: Int?, customHeightTwips: Int?,
        landscape: Boolean
    ): (SectionProperties) -> SectionProperties = { p ->
        val (w, h) = when {
            preset != null -> preset.widthTwips to preset.heightTwips
            customWidthTwips != null && customHeightTwips != null ->
                customWidthTwips to customHeightTwips

            else -> (p.pageWidth ?: PaperPreset.A4.widthTwips) to
                    (p.pageHeight ?: PaperPreset.A4.heightTwips)
        }
        p.copy(
            pageWidth = if (landscape) maxOf(w, h) else minOf(w, h),
            pageHeight = if (landscape) minOf(w, h) else maxOf(w, h),
            orientation = if (landscape) "landscape" else "portrait"
        )
    }

    fun withOrientation(landscape: Boolean): (SectionProperties) -> SectionProperties = { p ->
        val w = p.pageWidth ?: PaperPreset.A4.widthTwips
        val h = p.pageHeight ?: PaperPreset.A4.heightTwips
        p.copy(
            pageWidth = if (landscape) maxOf(w, h) else minOf(w, h),
            pageHeight = if (landscape) minOf(w, h) else maxOf(w, h),
            orientation = if (landscape) "landscape" else "portrait"
        )
    }

    fun withMargins(
        top: Int?, right: Int?, bottom: Int?, left: Int?,
        gutter: Int? = null, header: Int? = null, footer: Int? = null
    ): (SectionProperties) -> SectionProperties = { p ->
        p.copy(
            margins = EdgeInsets(
                top = top ?: p.margins.top,
                right = right ?: p.margins.right,
                bottom = bottom ?: p.margins.bottom,
                left = left ?: p.margins.left
            ),
            gutter = gutter ?: p.gutter,
            headerEdge = header ?: p.headerEdge,
            footerEdge = footer ?: p.footerEdge
        )
    }

    fun withColumns(count: Int?, spacingTwips: Int? = null): (SectionProperties) -> SectionProperties = { p ->
        p.copy(
            columnCount = count?.takeIf { it > 1 },
            columnSpacing = spacingTwips ?: p.columnSpacing
        )
    }

    fun withVerticalAlign(value: String?): (SectionProperties) -> SectionProperties = { p ->
        p.copy(verticalAlign = value?.takeIf { it.isNotBlank() })
    }

    fun withSectionFlags(firstPage: Boolean?, oddEven: Boolean?): (SectionProperties) -> SectionProperties = { p ->
        p.copy(
            hasDifferentFirstPage = firstPage ?: p.hasDifferentFirstPage,
            hasDifferentEvenOdd = oddEven ?: p.hasDifferentEvenOdd
        )
    }

    fun withPageNumberStart(start: Int?): (SectionProperties) -> SectionProperties = { p ->
        p.copy(pageNumberStart = start?.takeIf { it > 0 })
    }

    fun withLineNumbering(
        countBy: Int?, start: Int?, distanceTwips: Int?, restart: String?
    ): (SectionProperties) -> SectionProperties = { p ->
        p.copy(
            lineNumberingCountBy = countBy?.takeIf { it > 0 } ?: p.lineNumberingCountBy,
            lineNumberingStart = start ?: p.lineNumberingStart,
            lineNumberingDistance = distanceTwips ?: p.lineNumberingDistance,
            lineNumberingRestart = restart ?: p.lineNumberingRestart
        )
    }

    fun withPageBorders(borders: CellBorders?, offset: String? = null): (SectionProperties) -> SectionProperties =
        { p ->
            p.copy(pageBorders = borders, pageBorderOffset = offset ?: p.pageBorderOffset)
        }

    /** mm → twips (1mm = 56.6929 twips). */
    fun mmToTwips(mm: Double): Int = (mm * 1440.0 / 25.4).toInt()

    /** twips → mm rounded to 0.1 for display. */
    fun twipsToMm(twips: Int?): Double? =
        twips?.let { kotlin.math.round(it * 25.4 / 1440.0 * 10.0) / 10.0 }
}
