package com.tosin.docprocessor.domain.formatting

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.StrikeKind
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind

/**
 * Tri-state patch value (WF-D21+): [Keep] leaves the field untouched,
 * [Reset] restores the inherited/automatic value, [Set] applies [value].
 * Needed wherever "clear" differs from "no change" (colours, shading,
 * spacing) — plain booleans use `Boolean?` instead.
 */
sealed interface CharacterValue<out T> {
    data object Keep : CharacterValue<Nothing>
    data object Reset : CharacterValue<Nothing>
    data class Set<T>(val value: T) : CharacterValue<T>
}

/**
 * Character-format patch applied to a span range or collapsed caret
 * (WF-D21–D31). `null`/`Keep` means "leave unchanged"; booleans use
 * true/false directly because false IS the reset for on/off properties.
 *
 * All fields are optional; an empty patch is a no-op.
 */
data class CharacterFormat(
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val isStrikethrough: Boolean? = null,
    val isSuperscript: Boolean? = null,
    val isSubscript: Boolean? = null,
    /** [UnderlineKind.NONE] clears underline; null keeps. */
    val underlineKind: UnderlineKind? = null,
    val underlineColor: CharacterValue<String> = CharacterValue.Keep,
    val strikeKind: StrikeKind? = null,
    val strikeColor: CharacterValue<String> = CharacterValue.Keep,
    val color: CharacterValue<String> = CharacterValue.Keep,
    val highlightColor: CharacterValue<String> = CharacterValue.Keep,
    /** Run shading (`w:shd`); [CharacterValue.Reset] clears it. */
    val shading: CharacterValue<Shading> = CharacterValue.Keep,
    /** Primary font family; applied to all four script slots' primary. */
    val fontFamily: CharacterValue<String> = CharacterValue.Keep,
    /** Font size in points. */
    val fontSizePoints: CharacterValue<Float> = CharacterValue.Keep,
    /** Letter spacing in points (converted to twips for storage). */
    val letterSpacingPoints: CharacterValue<Float> = CharacterValue.Keep,
    /** Kerning threshold in points. */
    val kerningPoints: CharacterValue<Float> = CharacterValue.Keep,
    /** Baseline position offset in points (not super/subscript). */
    val positionPoints: CharacterValue<Float> = CharacterValue.Keep,
    val isSmallCaps: Boolean? = null,
    val isAllCaps: Boolean? = null,
    val isHidden: Boolean? = null,
    val language: CharacterValue<String> = CharacterValue.Keep,
    /** Named character style to attach (WF-D30); null = keep existing. */
    val characterStyleId: String? = null,
    val characterStyleName: String? = null
) {
    val isEmpty: Boolean
        get() = bold == null && italic == null && isStrikethrough == null &&
                isSuperscript == null && isSubscript == null && underlineKind == null &&
                underlineColor is CharacterValue.Keep && strikeKind == null &&
                strikeColor is CharacterValue.Keep && color is CharacterValue.Keep &&
                highlightColor is CharacterValue.Keep && shading is CharacterValue.Keep &&
                fontFamily is CharacterValue.Keep && fontSizePoints is CharacterValue.Keep &&
                letterSpacingPoints is CharacterValue.Keep && kerningPoints is CharacterValue.Keep &&
                positionPoints is CharacterValue.Keep && isSmallCaps == null &&
                isAllCaps == null && isHidden == null && language is CharacterValue.Keep

    companion object {
        val EMPTY = CharacterFormat()

        /** Toggle-style patch for on/off run properties (toolbar buttons). */
        fun toggle(
            bold: Boolean? = null,
            italic: Boolean? = null,
            underline: Boolean? = null,
            strikethrough: Boolean? = null
        ): CharacterFormat = CharacterFormat(
            bold = bold,
            italic = italic,
            // Underline toggles through SINGLE/NONE via the caller; here we
            // only signal intent — the policy resolves the effective kind.
            underlineKind = null,
            isStrikethrough = strikethrough
        ).let { base ->
            if (underline == null) base else base.copy(
                underlineKind = if (underline) UnderlineKind.SINGLE else UnderlineKind.NONE
            )
        }
    }
}
