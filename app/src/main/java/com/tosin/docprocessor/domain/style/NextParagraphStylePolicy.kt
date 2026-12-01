package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.editor.ParagraphStyleGalleryPolicy
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Resolves the style for the paragraph created after an Enter/split (WF-G12).
 *
 * If the current paragraph's named style defines `next`, the new paragraph uses
 * that style. Otherwise the current paragraph style is retained.
 */
object NextParagraphStylePolicy {

    data class ResolvedNext(
        val style: ParagraphStyle,
        /**
         * True when the next style is a normal/body style (not a heading outline),
         * so a [DocumentElement.SectionHeader] split must produce a
         * [DocumentElement.Paragraph] for the following block.
         */
        val producesBodyParagraph: Boolean
    )

    /**
     * Resolves the next style for [currentParagraph].
     *
     * @param followCurrentWhenNoNext when true, a style with no explicit `next`
     * keeps the current paragraph style (used for SectionHeader/heading splits
     * so headings do not self-propagate unless authored). For ordinary body
     * paragraphs the current style is also retained by default.
     */
    fun resolveAfterParagraph(
        currentParagraph: DocumentElement.Paragraph,
        catalogue: StyleCatalogue,
        followCurrentWhenNoNext: Boolean = true
    ): ResolvedNext? {
        val currentStyleId = currentParagraph.style.styleId ?: return null
        val rich = catalogue.paragraphStyles[currentStyleId] ?: return null
        val nextId = rich.next
        if (nextId.isNullOrBlank()) {
            return if (followCurrentWhenNoNext) {
                ResolvedNext(currentParagraph.style, producesBodyParagraph = false)
            } else {
                null
            }
        }
        return resolveStyleId(nextId, catalogue, fallback = currentParagraph.style)
    }

    fun resolveAfterSectionHeader(
        header: DocumentElement.SectionHeader,
        catalogue: StyleCatalogue
    ): ResolvedNext? {
        val currentStyleId = header.style.styleId ?: "Heading${header.level}"
        val rich = catalogue.paragraphStyles[currentStyleId]
        val nextId = rich?.next
        // Heading split with no explicit next: transition to Normal body text by
        // default to avoid spawning repeated headings on Enter.
        val targetId = if (nextId.isNullOrBlank()) "Normal" else nextId
        return resolveStyleId(targetId, catalogue, fallback = null)
    }

    private fun resolveStyleId(
        styleId: String,
        catalogue: StyleCatalogue,
        fallback: ParagraphStyle?
    ): ResolvedNext? {
        val rich = catalogue.paragraphStyles[styleId]
        if (rich != null) {
            val internal = ParagraphStyleGalleryPolicy.toInternal(rich)
            val outline = rich.outlineLevel
            val isHeading = outline != null && outline >= 0
            return ResolvedNext(
                style = internal.copy(
                    styleId = rich.styleId ?: styleId,
                    styleName = rich.styleName ?: styleId,
                    isHeading = isHeading,
                    headingLevel = if (isHeading) outline!! + 1 else null
                ),
                producesBodyParagraph = !isHeading
            )
        }
        if (styleId.equals("Normal", ignoreCase = true)) {
            val normal = catalogue.paragraphStyles["Normal"]
            if (normal != null) return resolveStyleId("Normal", catalogue, fallback)
            return ResolvedNext(
                style = (fallback ?: ParagraphStyle(
                    styleId = "Normal",
                    styleName = "Normal",
                    alignment = ParagraphAlignment.START
                )).copy(
                    styleId = "Normal",
                    styleName = "Normal",
                    isHeading = false,
                    headingLevel = null,
                    outlineLevel = null
                ),
                producesBodyParagraph = true
            )
        }
        return fallback?.let { ResolvedNext(it, producesBodyParagraph = false) }
    }
}
