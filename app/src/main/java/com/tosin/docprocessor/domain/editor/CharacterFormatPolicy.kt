package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.StrikeKind
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.formatting.CharacterValue
import com.tosin.docprocessor.domain.typography.FontSizePolicy
import com.tosin.docprocessor.domain.typography.LetterSpacingPolicy

/**
 * Applies [CharacterFormat] patches to span lists (WF-D21–D31).
 *
 * All offsets are UTF-16 indices into the concatenated span text. Range
 * application splits spans at the boundaries, patches every fragment, then
 * re-merges adjacent identical styles via [TextSpanPolicy.concat]. Collapsed
 * selections produce a "pending" style for the next inserted text via
 * [CaretStylePolicy.typingSpan].
 */
object CharacterFormatPolicy {

    /** Applies [patch] to spans overlapping [start, end). */
    fun apply(
        spans: List<TextSpan>,
        start: Int,
        end: Int,
        patch: CharacterFormat
    ): List<TextSpan> {
        if (patch.isEmpty) return spans
        val from = start.coerceIn(0, TextSpanPolicy.length(spans))
        val to = end.coerceIn(from, TextSpanPolicy.length(spans))
        if (from == to) return spans
        val result = mutableListOf<TextSpan>()
        var offset = 0
        spans.forEach { span ->
            val spanStart = offset
            val spanEnd = offset + span.text.length
            offset = spanEnd
            if (spanEnd <= from || spanStart >= to || span.text.isEmpty()) {
                result += span
                return@forEach
            }
            val keepStart = (from - spanStart).coerceIn(0, span.text.length)
            val keepEnd = (to - spanStart).coerceIn(0, span.text.length)
            if (keepStart > 0) result += span.copy(text = span.text.substring(0, keepStart))
            if (keepEnd > keepStart) {
                result += applyToSpan(
                    span.copy(text = span.text.substring(keepStart, keepEnd)),
                    patch
                )
            }
            if (keepEnd < span.text.length) result += span.copy(text = span.text.substring(keepEnd))
        }
        return TextSpanPolicy.concat(result)
    }

    /** Applies every specified patch field to one span. */
    fun applyToSpan(span: TextSpan, patch: CharacterFormat): TextSpan {
        var out = span.normalized()

        patch.bold?.let { out = out.copy(isBold = it) }
        patch.italic?.let { out = out.copy(isItalic = it) }
        patch.isStrikethrough?.let { out = out.copy(isStrikethrough = it) }
        patch.isSmallCaps?.let { out = out.copy(isSmallCaps = it) }
        patch.isAllCaps?.let { out = out.copy(isAllCaps = it) }
        patch.isHidden?.let { out = out.copy(isHidden = it) }

        // Vertical alignment: the two flags are mutually exclusive.
        when {
            patch.isSuperscript == true -> out = out.copy(isSuperscript = true, isSubscript = false)
            patch.isSubscript == true -> out = out.copy(isSubscript = true, isSuperscript = false)
            patch.isSuperscript == false && patch.isSubscript == false ->
                out = out.copy(isSuperscript = false, isSubscript = false)
        }

        patch.underlineKind?.let { kind ->
            out = out.copy(
                isUnderline = kind != UnderlineKind.NONE,
                underlineKind = kind.takeIf { it != UnderlineKind.NONE }
            )
        }
        when (val v = patch.underlineColor) {
            is CharacterValue.Set -> out = out.copy(underlineColor = v.value)
            is CharacterValue.Reset -> out = out.copy(underlineColor = null)
            CharacterValue.Keep -> Unit
        }
        patch.strikeKind?.let { kind ->
            out = out.copy(isStrikethrough = true, strikeKind = kind)
        }
        when (val v = patch.strikeColor) {
            is CharacterValue.Set -> out = out.copy(strikeColor = v.value)
            is CharacterValue.Reset -> out = out.copy(strikeColor = null)
            CharacterValue.Keep -> Unit
        }

        when (val v = patch.color) {
            is CharacterValue.Set -> out = out.copy(
                color = com.tosin.docprocessor.domain.formatting.CharacterColorPolicy.normalize(v.value)
            )

            is CharacterValue.Reset -> out =
                out.copy(color = null, colorTheme = null, colorThemeTint = null, colorThemeShade = null)

            CharacterValue.Keep -> Unit
        }
        when (val v = patch.highlightColor) {
            is CharacterValue.Set -> out = out.copy(
                highlightColor = com.tosin.docprocessor.domain.formatting.CharacterColorPolicy.normalize(v.value)
            )

            is CharacterValue.Reset -> out = out.copy(highlightColor = null)
            CharacterValue.Keep -> Unit
        }
        when (val v = patch.shading) {
            is CharacterValue.Set -> out = out.copy(shading = v.value)
            is CharacterValue.Reset -> out = out.copy(shading = null)
            CharacterValue.Keep -> Unit
        }

        when (val v = patch.fontFamily) {
            is CharacterValue.Set -> out = out.copy(
                fontFamily = v.value,
                fontHAnsi = v.value,
                fontEastAsia = v.value,
                fontComplexScript = v.value
            )

            is CharacterValue.Reset -> out = out.copy(
                fontFamily = null, fontHAnsi = null, fontEastAsia = null, fontComplexScript = null
            )

            CharacterValue.Keep -> Unit
        }
        when (val v = patch.fontSizePoints) {
            is CharacterValue.Set -> out = out.copy(fontSize = FontSizePolicy.sanitizePoints(v.value))
            is CharacterValue.Reset -> out = out.copy(fontSize = null)
            CharacterValue.Keep -> Unit
        }
        when (val v = patch.letterSpacingPoints) {
            is CharacterValue.Set -> out = out.copy(
                characterSpacing = LetterSpacingPolicy.twipsFromPoints(v.value)
            )

            is CharacterValue.Reset -> out = out.copy(characterSpacing = null)
            CharacterValue.Keep -> Unit
        }
        when (val v = patch.kerningPoints) {
            is CharacterValue.Set -> out =
                out.copy(kerningPoints = com.tosin.docprocessor.domain.formatting.KerningPolicy.sanitizePoints(v.value))

            is CharacterValue.Reset -> out = out.copy(kerningPoints = null)
            CharacterValue.Keep -> Unit
        }
        when (val v = patch.positionPoints) {
            is CharacterValue.Set -> out = out.copy(positionPoints = v.value)
            is CharacterValue.Reset -> out = out.copy(positionPoints = null)
            CharacterValue.Keep -> Unit
        }
        when (val v = patch.language) {
            is CharacterValue.Set -> out = out.copy(
                language = com.tosin.docprocessor.domain.formatting.LanguageTagPolicy.normalize(v.value)
            )

            is CharacterValue.Reset -> out = out.copy(language = null)
            CharacterValue.Keep -> Unit
        }
        patch.characterStyleId?.let { id ->
            out = out.copy(characterStyleId = id, characterStyleName = patch.characterStyleName)
        }

        return out.normalized()
    }

    /** Fields cleared by [com.tosin.docprocessor.domain.editor.ClearFormattingPolicy]. */
    fun clearedSpan(span: TextSpan): TextSpan = span.copy(
        isBold = false,
        isItalic = false,
        isUnderline = false,
        underlineKind = null,
        underlineColor = null,
        isStrikethrough = false,
        strikeKind = null,
        strikeColor = null,
        isSuperscript = false,
        isSubscript = false,
        isHidden = false,
        fontFamily = null,
        fontHAnsi = null,
        fontEastAsia = null,
        fontComplexScript = null,
        fontSize = null,
        color = null,
        colorTheme = null,
        colorThemeTint = null,
        colorThemeShade = null,
        highlightColor = null,
        shading = null,
        characterSpacing = null,
        kerningPoints = null,
        positionPoints = null,
        isSmallCaps = false,
        isAllCaps = false,
        language = null,
        hasShadow = false,
        hasOutline = false,
        isEmbossed = false,
        isEngraved = false,
        characterStyleId = null,
        characterStyleName = null
    ).normalized()
}
