package com.tosin.docprocessor.data.parser.internal.models

import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.StrikeKind
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign

data class TextSpan(
    val text: String,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    /** Rich underline style retained for WF-D3/D4; null means legacy/default. */
    val underlineKind: UnderlineKind? = null,
    val underlineColor: String? = null,
    val isStrikethrough: Boolean = false,
    /** `DOUBLE`/`WAVE` preserve non-single strikes where the source has them. */
    val strikeKind: StrikeKind? = null,
    val strikeColor: String? = null,
    val isSuperscript: Boolean = false,
    val isSubscript: Boolean = false,
    val isHidden: Boolean = false,
    /** Primary Latin font slot; East Asian/complex-script slots follow. */
    val fontFamily: String? = null,
    val fontHAnsi: String? = null,
    val fontEastAsia: String? = null,
    val fontComplexScript: String? = null,
    /** Document font size in points (not sp/dp). */
    val fontSize: Float? = null,
    /**
     * Authored run colour (hex `#RRGGBB`/`RRGGBB`, `rgb()`, or a known colour
     * name). `null` means automatic/inherited — renderers substitute the
     * theme-aware document text colour, so auto text follows light/dark mode
     * while authored colours are preserved and only contrast-corrected.
     */
    val color: String? = null,
    /** Theme colour reference retained alongside resolved [color]. */
    val colorTheme: String? = null,
    val colorThemeTint: String? = null,
    val colorThemeShade: String? = null,
    val highlightColor: String? = null,
    /** Run-level shading (`w:shd`/`fo:background-color` on the run). */
    val shading: Shading? = null,
    /** Letter spacing in twips (20 = 1pt); see [LetterSpacingPolicy]. */
    val characterSpacing: Int? = null,
    /** Kerning threshold in points (`w:kern`); null = inherit/none. */
    val kerningPoints: Float? = null,
    /** Baseline position offset in points (`w:position`); distinct from super/sub. */
    val positionPoints: Float? = null,
    val language: String? = null,
    /** Run-level RTL marker (`w:rtl`/ODF direction); paragraph direction lives on [ParagraphStyle]. */
    val isRtl: Boolean = false,
    val hasShadow: Boolean = false,
    val hasOutline: Boolean = false,
    val isEmbossed: Boolean = false,
    val isEngraved: Boolean = false,
    val isSmallCaps: Boolean = false,
    val isAllCaps: Boolean = false,
    /** Link data is kept on the exact inline range, never inferred from colour. */
    val hyperlink: HyperlinkInfo? = null,
    /** Named character style identity (WF-D30); exports as `w:rStyle` when set. */
    val characterStyleId: String? = null,
    val characterStyleName: String? = null,
    /**
     * Track-changes marker (WF-C30). When set the span renders as a pending
     * insertion/deletion and exports as `InlineNode.Revision` markup instead
     * of plain text. `null` = normal text.
     */
    val revision: TextRevision? = null,
    /**
     * Rich inline payload (field, cross-reference, note reference, citation,
     * mail-merge field) carried through the flat projection so it survives the
     * legacy-element round trip (WF-L3–L17). Renderers ignore it; the export
     * adapter re-emits the node verbatim.
     */
    val richInline: InlineNode? = null
) {
    constructor(
        text: String?,
        isBold: Boolean?,
        isItalic: Boolean?,
        color: String?
    ) : this(
        text = text ?: "",
        isBold = isBold ?: false,
        isItalic = isItalic ?: false,
        color = color
    )

    /** Effective underline kind; legacy [isUnderline] maps to [UnderlineKind.SINGLE]. */
    fun effectiveUnderlineKind(): UnderlineKind = when {
        underlineKind != null -> underlineKind
        isUnderline -> UnderlineKind.SINGLE
        else -> UnderlineKind.NONE
    }

    fun hasAuthoredUnderline(): Boolean = effectiveUnderlineKind() != UnderlineKind.NONE

    /** Malformed imports/edits can set both flags; superscript wins deterministically. */
    fun normalizedVerticalAlignment(): VerticalAlign? = when {
        isSuperscript -> VerticalAlign.SUPERSCRIPT
        isSubscript -> VerticalAlign.SUBSCRIPT
        else -> null
    }

    /** Returns a copy with mutually exclusive/derived fields made consistent. */
    fun normalized(): TextSpan {
        val vertical = normalizedVerticalAlignment()
        val underline = effectiveUnderlineKind()
        return copy(
            isUnderline = underline != UnderlineKind.NONE,
            underlineKind = underline.takeIf { it != UnderlineKind.NONE },
            isSuperscript = vertical == VerticalAlign.SUPERSCRIPT,
            isSubscript = vertical == VerticalAlign.SUBSCRIPT
        )
    }

    companion object {
        /** Trims whitespace across span boundaries while preserving per-run styles. */
        fun trimEdgeWhitespace(spans: List<TextSpan>): List<TextSpan> {
            val joined = spans.joinToString("") { it.text }
            val start = joined.indexOfFirst { !it.isWhitespace() }
                .let { if (it < 0) joined.length else it }
            val end = joined.indexOfLast { !it.isWhitespace() }
                .let { if (it < 0) start else it + 1 }
            if (start == 0 && end == joined.length) return spans
            val result = mutableListOf<TextSpan>()
            var offset = 0
            spans.forEach { span ->
                val spanStart = offset
                offset += span.text.length
                val keepStart = (start - spanStart).coerceIn(0, span.text.length)
                val keepEnd = (end - spanStart).coerceIn(0, span.text.length)
                if (keepEnd > keepStart) {
                    result += span.copy(text = span.text.substring(keepStart, keepEnd))
                }
            }
            return result
        }
    }
}

/** Track-changes metadata carried on a [TextSpan] (WF-C30). */
data class TextRevision(
    val kind: Kind,
    val author: String? = null,
    /** ISO-8601 timestamp of the edit. */
    val date: String? = null,
    /** Stable change identity shared by paired markers (move from/to, format runs). */
    val changeId: String? = null,
    /** Revision session id (`w:rsid`) when the source provides one. */
    val rsid: String? = null,
    /** Full rich revision payload for round-trip fidelity (WF-M3). */
    val details: com.tosin.docprocessor.domain.document.model.RevisionDetails? = null
) {
    enum class Kind { INSERTION, DELETION, MOVE_FROM, MOVE_TO, FORMAT_CHANGE }
}
