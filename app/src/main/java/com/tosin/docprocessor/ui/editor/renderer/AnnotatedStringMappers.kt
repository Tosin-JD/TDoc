package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.editor.CaretStylePolicy
import com.tosin.docprocessor.domain.editor.SpanSplicer
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.editor.VisibleSpanOffsets
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.FontFamilyResolver
import com.tosin.docprocessor.domain.typography.FontSizePolicy
import com.tosin.docprocessor.domain.typography.MobileTypographyPolicy
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.theme.toComposeFontFamily

object AnnotatedStringMappers {
    private val fontResolver = FontFamilyResolver()

    fun DocumentElement.Paragraph.toAnnotatedString(): AnnotatedString = buildAnnotatedString {
        listLabel?.let {
            append(it)
            append(" ")
        }
        spans.forEach { span ->
            withStyle(span.toComposeStyle()) { append(span.text) }
        }
    }

    /**
     * Builds an [AnnotatedString] from raw document spans. Used by rich content
     * surfaces (tables, headers) that are not a [DocumentElement.Paragraph].
     */
    fun spansToAnnotatedString(spans: List<TextSpan>): AnnotatedString =
        spansToAnnotatedString(spans, DocumentColorTokens.Light, isDarkMode = false)

    /**
     * Theme-aware variant: run colours/highlights are contrast-resolved against
     * [backgroundArgb] (the effective local background — e.g. a table cell fill)
     * so authored colours stay readable in both light and dark mode.
     */
    fun spansToAnnotatedString(
        spans: List<TextSpan>,
        tokens: DocumentColorTokens,
        isDarkMode: Boolean,
        backgroundArgb: Int = tokens.pageBackground,
        mode: TypographyMode = TypographyMode.PRINT,
        scale: Float = 1f
    ): AnnotatedString = buildAnnotatedString {
        spans.forEach { span ->
            withStyle(span.toComposeStyle(tokens, isDarkMode, backgroundArgb, mode, scale)) {
                append(span.text)
            }
        }
    }

    /**
     * Rebuilds the span list after an editable-field commit (TODO6).
     *
     * The [AnnotatedString] is treated as an input event, not a style source:
     * its `spanStyles` are resolved/theme-baked display values and are never
     * read back. Instead the plain-text diff between the field content and
     * the visible projection of [originalSpans] locates the edited range;
     * untouched spans are preserved verbatim and the inserted text inherits
     * the caret run's document style ([CaretStylePolicy.typingSpan]) plus any
     * pending toolbar format.
     *
     * @param caretOffset caret/selection end in field coordinates (including
     *   any list-label prefix); used only to disambiguate repeated characters.
     * @param pendingPatch/pendingClearFormatting armed collapsed-caret format.
     * @param showHiddenText must match the visibility the field was rendered
     *   with, so hidden runs stay aligned between field text and model spans.
     */
    fun toTextSpans(
        annotatedString: AnnotatedString,
        originalSpans: List<TextSpan>,
        listLabel: String? = null,
        caretOffset: Int? = null,
        pendingPatch: CharacterFormat? = null,
        pendingClearFormatting: Boolean = false,
        showHiddenText: Boolean = true
    ): List<TextSpan> {
        val labelPrefix = listLabel?.let { "$it " }
        val startOffset = if (
            labelPrefix != null && annotatedString.text.startsWith(labelPrefix)
        ) {
            labelPrefix.length
        } else {
            0
        }
        val newText = annotatedString.text.substring(startOffset)
        val visibleSpans = VisibleSpanOffsets.visibleSpans(originalSpans, showHiddenText)
        val oldText = TextSpanPolicy.text(visibleSpans)
        if (newText == oldText) return originalSpans

        val edit = CaretStylePolicy.editRange(oldText, newText)
            ?.let {
                CaretStylePolicy.refineCaret(
                    it, oldText, newText, caretOffset?.minus(startOffset)
                )
            }
            ?: return originalSpans

        val insertedText = newText.substring(edit.newStart, edit.newEnd)
        val typed = CaretStylePolicy.typingSpan(
            spans = visibleSpans,
            offset = edit.oldStart,
            patch = pendingPatch,
            clearFirst = pendingClearFormatting
        ).copy(text = insertedText)

        val offsets = VisibleSpanOffsets.offsetMap(originalSpans, showHiddenText)
        val removed = if (edit.oldStart == edit.oldEnd) {
            originalSpans
        } else {
            TextSpanPolicy.removeRange(
                originalSpans,
                offsets.startBoundary(edit.oldStart),
                offsets.endBoundaryBefore(edit.oldEnd)
            )
        }
        if (insertedText.isEmpty()) return removed
        return SpanSplicer.splice(
            removed,
            offsets.endBoundaryBefore(edit.oldStart),
            listOf(typed)
        )
    }

    fun splitSpans(
        spans: List<TextSpan>,
        splitCharPosition: Int
    ): Pair<List<TextSpan>, List<TextSpan>> {
        val spans1 = mutableListOf<TextSpan>()
        val spans2 = mutableListOf<TextSpan>()

        var charCount = 0
        for (span in spans) {
            val spanEnd = charCount + span.text.length

            when {
                spanEnd <= splitCharPosition -> spans1.add(span)
                charCount >= splitCharPosition -> spans2.add(span)
                else -> {
                    val splitInSpan = splitCharPosition - charCount
                    spans1.add(span.copy(text = span.text.substring(0, splitInSpan)))
                    spans2.add(span.copy(text = span.text.substring(splitInSpan)))
                }
            }

            charCount = spanEnd
        }

        return Pair(spans1, spans2)
    }

    private fun TextSpan.toComposeStyle(): SpanStyle =
        toComposeStyle(DocumentColorTokens.Light, isDarkMode = false)

    private fun TextSpan.toComposeStyle(
        tokens: DocumentColorTokens,
        isDarkMode: Boolean,
        backgroundArgb: Int = tokens.pageBackground,
        mode: TypographyMode = TypographyMode.PRINT,
        scale: Float = 1f
    ): SpanStyle {
        val highlightArgb = highlightColor?.let {
            DocumentTextColorResolver.resolveHighlightColor(it, tokens, isDarkMode, backgroundArgb)
        }
        val shadingArgb = shading?.fill?.let {
            DocumentTextColorResolver.resolveBackgroundColor(it, tokens, isDarkMode, backgroundArgb)
        }
        val runBackground = highlightArgb ?: shadingArgb
        val effectiveBackground = runBackground ?: backgroundArgb
        val resolvedColor = if (hyperlink != null && color == null) {
            tokens.linkColor
        } else {
            DocumentTextColorResolver.resolveTextColor(color, tokens, isDarkMode, effectiveBackground)
        }
        // WF-C30: pending revisions render Word-style — insertions underlined,
        // deletions struck through — on top of the authored run decoration.
        val revisionDecoration = when (revision?.kind) {
            com.tosin.docprocessor.data.parser.internal.models.TextRevision.Kind.INSERTION ->
                TextDecoration.Underline

            com.tosin.docprocessor.data.parser.internal.models.TextRevision.Kind.DELETION,
            com.tosin.docprocessor.data.parser.internal.models.TextRevision.Kind.MOVE_FROM ->
                TextDecoration.LineThrough

            null -> null
            else -> null
        }
        val decorations = listOfNotNull(
            TextDecoration.Underline.takeIf { isUnderline || hyperlink != null || revisionDecoration == TextDecoration.Underline },
            TextDecoration.LineThrough.takeIf { isStrikethrough || revisionDecoration == TextDecoration.LineThrough }
        )
        return SpanStyle(
            color = Color(resolvedColor),
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (isItalic) FontStyle.Italic else FontStyle.Normal,
            fontFamily = fontResolver.resolve(
                fontFamily ?: fontHAnsi ?: fontEastAsia ?: fontComplexScript
            ).toComposeFontFamily(),
            fontSize = fontSize?.let { points ->
                val sp = if (mode == TypographyMode.MOBILE_REFLOW) {
                    MobileTypographyPolicy.toComposeSpValue(points, scale)
                } else {
                    FontSizePolicy.toComposeSpValue(points, scale)
                }
                sp.sp
            } ?: TextUnit.Unspecified,
            textDecoration = when {
                decorations.isEmpty() -> null
                decorations.size == 1 -> decorations.single()
                else -> TextDecoration.combine(decorations)
            },
            background = runBackground?.let { Color(it) } ?: Color.Unspecified,
            letterSpacing = com.tosin.docprocessor.domain.typography.LetterSpacingPolicy
                .emFromTwips(characterSpacing, fontSize ?: 0f)
                ?.let { it.em }
                ?: TextUnit.Unspecified,
            baselineShift = when {
                isSuperscript -> BaselineShift.Superscript
                isSubscript -> BaselineShift.Subscript
                positionPoints != null -> BaselineShift(
                    -(positionPoints!! / (fontSize ?: 11f)).toFloat()
                )

                else -> null
            }
        )
    }
}
