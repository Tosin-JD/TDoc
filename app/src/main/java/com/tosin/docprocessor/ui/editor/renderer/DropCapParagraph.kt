package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.BreakIterator
import kotlin.math.roundToInt

/**
 * Mobile drop cap support.
 *
 * Read mode lays the paragraph out in two regions: the enlarged cap glyph in a
 * left column and the body text wrapped at the reduced width for the first
 * [DropCapRange.lines] lines, then at full width below. Edit mode cannot split
 * a single [com.tosin.docprocessor.ui.editor.renderer.ThumbTextField], so the
 * first grapheme is instead enlarged in place with a span — a documented
 * degradation (the glyph is enlarged but the line is not shortened).
 */
internal data class DropCapRange(
    val range: IntRange,
    val glyph: String,
    val lines: Int,
    val distancePoints: Double?
)

/** Locates the leading grapheme cluster that a drop cap should enlarge. */
internal fun AnnotatedString.dropCapRange(lines: Int, distancePoints: Double?): DropCapRange? {
    val raw = text
    var start = 0
    while (start < raw.length && raw[start].isWhitespace()) start++
    if (start >= raw.length) return null
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(raw)
    val end = iterator.following(start)
        .let { if (it == BreakIterator.DONE) raw.length else it }
        .coerceIn(start + 1, raw.length)
    return DropCapRange(start until end, raw.substring(start, end), lines.coerceAtLeast(1), distancePoints)
}

/** Text without the cap glyph, keeping every surrounding style range. */
internal fun AnnotatedString.withoutDropCap(range: IntRange): AnnotatedString =
    buildAnnotatedString {
        append(subSequence(0, range.first))
        append(subSequence(range.last + 1, length))
    }

/** Degraded edit-mode cap: enlarge the glyph in the same text flow. */
internal fun AnnotatedString.withEnlargedDropCap(range: IntRange, fontSizeSp: Float): AnnotatedString =
    AnnotatedString.Builder(this).apply {
        if (range.first >= 0 && range.last < length) {
            addStyle(SpanStyle(fontSize = fontSizeSp.sp), range.first, range.last + 1)
        }
    }.toAnnotatedString()

/** Cap font size derived from the resolved line height and spanned lines. */
internal fun dropCapFontSizeSp(style: TextStyle, lines: Int): Float {
    val lineHeight = style.lineHeight.takeIf { it.isSp }?.value ?: style.fontSize.value
    val base = if (lineHeight.isFinite() && lineHeight > 0f) lineHeight else 16f
    return (base * lines.coerceAtLeast(1) / CAP_HEIGHT_RATIO).coerceIn(base, MAX_CAP_SP)
}

private const val CAP_HEIGHT_RATIO = 0.72f
private const val MAX_CAP_SP = 340f

/**
 * Read-only two-region drop-cap paragraph. The first chunk is measured at the
 * reduced width to discover its line break, then rendered above the remainder
 * so the cap only shortens the lines it spans.
 */
@Composable
internal fun DropCapParagraphReadOnly(
    text: AnnotatedString,
    cap: DropCapRange,
    style: TextStyle,
    textAlign: TextAlign,
    modifier: Modifier = Modifier
) {
    val body = text.withoutDropCap(cap.range)
    val capStyle = style.copy(
        fontSize = dropCapFontSizeSp(style, cap.lines).sp,
        textIndent = TextIndent.None,
        textAlign = TextAlign.Start
    )
    val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        ((cap.distancePoints ?: 0.0) * 160.0 / 72.0).dp.toPx().coerceAtLeast(0f)
    }
    val measurer = rememberTextMeasurer()

    SubcomposeLayout(modifier = modifier) { constraints ->
        val fullWidth = constraints.maxWidth.coerceAtLeast(1)
        val capPlaceable = subcompose("cap") {
            BasicText(text = cap.glyph, style = capStyle)
        }.first().measure(Constraints(maxWidth = fullWidth))
        val reducedWidth = (fullWidth - capPlaceable.width - gapPx.roundToInt()).coerceAtLeast(1)
        val firstLayout = measurer.measure(
            text = body,
            style = style.copy(textIndent = TextIndent.None),
            maxLines = cap.lines,
            constraints = Constraints(maxWidth = reducedWidth)
        )
        val measuredLines = firstLayout.lineCount.coerceAtMost(cap.lines)
        val split = if (measuredLines <= 0) 0 else firstLayout.getLineEnd(measuredLines - 1)
        val firstText = body.subSequence(0, split)
        val restText = body.subSequence(split, body.length)
        val restIndent = style.textIndent?.restLine ?: 0.sp
        val restStyle = style.copy(
            textIndent = TextIndent(firstLine = restIndent, restLine = restIndent)
        )
        val firstPlaceable = subcompose("first") {
            BasicText(
                text = firstText,
                style = style.copy(textIndent = TextIndent.None, textAlign = textAlign)
            )
        }.first().measure(Constraints(maxWidth = reducedWidth))
        val restPlaceable = if (restText.isNotEmpty()) {
            subcompose("rest") {
                BasicText(text = restText, style = restStyle.copy(textAlign = textAlign))
            }.first().measure(Constraints(maxWidth = fullWidth))
        } else null
        val topHeight = maxOf(capPlaceable.height, firstPlaceable.height)
        val totalHeight = topHeight + (restPlaceable?.height ?: 0)
        layout(fullWidth, totalHeight) {
            capPlaceable.place(0, 0)
            firstPlaceable.place(capPlaceable.width + gapPx.roundToInt(), 0)
            restPlaceable?.place(0, topHeight)
        }
    }
}
