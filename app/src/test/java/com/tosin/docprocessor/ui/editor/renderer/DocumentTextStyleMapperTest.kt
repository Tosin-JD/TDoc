package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import com.tosin.docprocessor.data.parser.internal.models.LineSpacingRule
import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.data.parser.internal.models.ParagraphSpacing
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.FontSizePolicy
import com.tosin.docprocessor.domain.typography.MobileTypographyPolicy
import com.tosin.docprocessor.domain.typography.TextFlowResolver
import com.tosin.docprocessor.domain.typography.TypographyMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentTextStyleMapperTest {

    private val mapper = DocumentTextStyleMapper()
    private val baseStyle = TextStyle(fontSize = 16.sp)

    private fun paragraph(
        alignment: ParagraphAlignment = ParagraphAlignment.START,
        spans: List<TextSpan> = listOf(TextSpan("hello")),
        listLabel: String? = null,
        listInfo: ListInfo? = null,
        indentation: ParagraphIndentation = ParagraphIndentation(),
        spacing: ParagraphSpacing = ParagraphSpacing()
    ) = DocumentElement.Paragraph(
        spans = spans,
        listLabel = listLabel,
        listInfo = listInfo,
        style = ParagraphStyle(alignment = alignment, indentation = indentation, spacing = spacing)
    )

    @Test
    fun `justified alignment maps to TextAlign Justify`() {
        val model = mapper.map(paragraph(ParagraphAlignment.JUSTIFIED), baseStyle, isDarkMode = false)
        assertEquals(TextAlign.Justify, model.textAlign)
    }

    @Test
    fun `center alignment maps to TextAlign Center`() {
        val model = mapper.map(paragraph(ParagraphAlignment.CENTER), baseStyle, isDarkMode = false)
        assertEquals(TextAlign.Center, model.textAlign)
    }

    @Test
    fun `indentation and spacing convert from twips to dp`() {
        val model = mapper.map(
            paragraph(
                indentation = ParagraphIndentation(left = 720, right = 360),
                spacing = ParagraphSpacing(before = 240, after = 120)
            ),
            baseStyle,
            isDarkMode = false
        )
        // 720 twips = 36 pt; 1 pt = 160/72 dp.
        assertEquals(80f, model.indentStart.value, 0.01f)
        assertEquals(40f, model.indentEnd.value, 0.01f)
        assertEquals(240f / 20f * (160f / 72f), model.spaceBefore.value, 0.01f)
        assertEquals(120f / 20f * (160f / 72f), model.spaceAfter.value, 0.01f)
    }

    @Test
    fun `line height exceeds the rendered span font size`() {
        // 11 pt span + AUTO line spacing 276/240 = 1.15x: the line box must be
        // taller than the glyphs or lines visually overlap.
        val model = mapper.map(
            paragraph(
                spans = listOf(TextSpan("body", fontSize = 11f)),
                spacing = ParagraphSpacing(line = 276, lineRule = LineSpacingRule.AUTO)
            ),
            baseStyle,
            isDarkMode = false
        )
        val fontSizeSp = FontSizePolicy.toComposeSpValue(11f, 1f)
        // The authored multiplier is 11 × 1.2 × 1.15 pt, but the shared
        // anti-clipping floor (MIN_LINE_RATIO) raises it to 11 × 1.4 pt.
        val authoredPt = 11f * TextFlowResolver.NATURAL_RATIO * 1.15f
        val effectivePt = maxOf(authoredPt, 11f * TextFlowResolver.MIN_LINE_RATIO)
        val expectedLineHeightSp = effectivePt * FontSizePolicy.POINTS_TO_SP
        assertEquals(expectedLineHeightSp, model.textStyle.lineHeight.value, 0.01f)
        assertTrue(model.textStyle.lineHeight.value > fontSizeSp)
    }

    @Test
    fun `line height is raised so the tallest run is never clipped`() {
        val model = mapper.map(
            paragraph(spans = listOf(TextSpan("big", fontSize = 32f))),
            baseStyle,
            isDarkMode = false
        )
        assertTrue(model.textStyle.lineHeight.value >= 32f * TextFlowResolver.MIN_LINE_RATIO * FontSizePolicy.POINTS_TO_SP)
    }

    @Test
    fun `list label and runs are concatenated in order`() {
        val model = mapper.map(
            paragraph(
                spans = listOf(TextSpan("Bold", isBold = true), TextSpan(" lead-in")),
                listLabel = "1."
            ),
            baseStyle,
            isDarkMode = false
        )
        assertEquals("1. Bold lead-in", model.text.text)
        assertTrue(model.text.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
    }

    @Test
    fun `WF-F7 authored bullet font and size style the rendered marker`() {
        val model = mapper.map(
            paragraph(
                spans = listOf(TextSpan("body")),
                listLabel = "•",
                listInfo = ListInfo(bulletFont = "Arial", bulletSizePoints = 14f)
            ),
            baseStyle,
            isDarkMode = false,
            scale = 1f
        )
        val labelStyle = model.text.spanStyles.first().item
        assertEquals(FontSizePolicy.toComposeSpValue(14f, 1f).sp, labelStyle.fontSize)
        assertTrue(labelStyle.fontFamily != null)
    }

    @Test
    fun `light authored span becomes readable on the light page`() {
        val model = mapper.map(
            paragraph(spans = listOf(TextSpan("invisible", color = "FFFFFF"))),
            baseStyle,
            isDarkMode = false
        )

        val resolved = model.text.spanStyles.first().item.color
        assertNotEquals(Color.White, resolved)
        assertEquals(
            Color(DocumentTextColorResolver.resolveTextColor("FFFFFF", DocumentColorTokens.Light, false)),
            resolved
        )
    }

    @Test
    fun `toTextSpans inherits document run style and ignores resolved span styles`() {
        // TODO6: spanStyles are display-resolved values and are never read
        // back; edited text inherits the document model's run style instead.
        val source = listOf(TextSpan("hello", fontSize = 11f, fontFamily = "Times New Roman"))
        val edited = buildAnnotatedString {
            withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold)) {
                append("world")
            }
        }

        val spans = AnnotatedStringMappers.toTextSpans(edited, source)

        assertEquals(1, spans.size)
        assertEquals("world", spans.single().text)
        assertEquals(11f, spans.single().fontSize ?: 0f, 0.01f)
        assertEquals("Times New Roman", spans.single().fontFamily)
        org.junit.Assert.assertFalse(spans.single().isBold)
    }

    @Test
    fun `auto 240 line spacing is floored to at least 1_4x font size`() {
        val model = mapper.map(
            paragraph(
                spans = listOf(TextSpan("body", fontSize = 16f)),
                spacing = ParagraphSpacing(line = 240, lineRule = LineSpacingRule.AUTO)
            ),
            baseStyle,
            isDarkMode = false
        )
        assertTrue(model.textStyle.lineHeight.value >= 16f * 1.4f * FontSizePolicy.POINTS_TO_SP)
    }

    @Test
    fun `catalogue base style line spacing cascades to direct paragraph`() {
        val catalogue = com.tosin.docprocessor.domain.document.model.StyleCatalogue(
            paragraphStyles = mapOf(
                "Base" to com.tosin.docprocessor.domain.document.model.style.ParagraphStyle(
                    lineSpacing = 1.5,
                    lineSpacingRule = "auto"
                )
            )
        )
        val withCatalogue = mapper.map(
            paragraph().copy(style = ParagraphStyle(styleId = "Base")),
            baseStyle,
            isDarkMode = false,
            catalogue = catalogue
        )
        val withoutCatalogue = mapper.map(
            paragraph(),
            baseStyle,
            isDarkMode = false
        )
        assertTrue(withCatalogue.textStyle.lineHeight.value > withoutCatalogue.textStyle.lineHeight.value)
    }

    @Test
    fun `large inline run drives the line height floor`() {
        val model = mapper.map(
            paragraph(spans = listOf(TextSpan("big", fontSize = 28f))),
            baseStyle,
            isDarkMode = false
        )
        assertTrue(model.textStyle.lineHeight.value >= 28f * 1.4f * FontSizePolicy.POINTS_TO_SP)
    }

    @Test
    fun `read and edit share the same mapped text style`() {
        val element = paragraph(
            spans = listOf(TextSpan("styled", fontSize = 14f, isBold = true)),
            spacing = ParagraphSpacing(line = 276, lineRule = LineSpacingRule.AUTO)
        )
        val first = mapper.map(element, baseStyle, isDarkMode = false)
        val second = mapper.map(element, baseStyle, isDarkMode = false)
        assertEquals(first.textStyle, second.textStyle)
        assertEquals(first.text, second.text)
    }

    @Test
    fun `mobile reflow uses the compact font size curve`() {
        val model = mapper.map(
            paragraph(spans = listOf(TextSpan("body", fontSize = 12f))),
            baseStyle,
            isDarkMode = false,
            mode = TypographyMode.MOBILE_REFLOW
        )
        val runSize = model.text.spanStyles.single().item.fontSize!!.value
        assertEquals(MobileTypographyPolicy.toComposeSpValue(12f), runSize, 0.01f)
        assertTrue(runSize < FontSizePolicy.toComposeSpValue(12f))
    }

    @Test
    fun `mobile hanging indent never clips the first line`() {
        val model = mapper.map(
            paragraph(indentation = ParagraphIndentation(left = 0, hanging = 720)),
            baseStyle,
            isDarkMode = false,
            mode = TypographyMode.MOBILE_REFLOW
        )
        assertEquals(0f, model.indentStart.value, 0.01f)
        assertEquals(0f, model.textStyle.textIndent!!.firstLine.value, 0.01f)
        assertEquals(36f, model.textStyle.textIndent!!.restLine.value, 0.01f)
    }

    @Test
    fun `mobile paragraph spacing uses the readable conversion`() {
        val model = mapper.map(
            paragraph(spacing = ParagraphSpacing(before = 240, after = 120)),
            baseStyle,
            isDarkMode = false,
            mode = TypographyMode.MOBILE_REFLOW
        )
        // 12 pt / 6 pt through the mobile 1.25x body curve.
        assertEquals(15f, model.spaceBefore.value, 0.01f)
        assertEquals(7.5f, model.spaceAfter.value, 0.01f)
    }

    @Test
    fun `style catalogue cascade reaches mobile reflow runs`() {
        val catalogue = com.tosin.docprocessor.domain.document.model.StyleCatalogue(
            defaultTextStyle = com.tosin.docprocessor.domain.document.model.style.TextStyle(
                fontSizePoints = 12.0
            )
        )
        val model = mapper.map(
            paragraph(),
            baseStyle,
            isDarkMode = false,
            catalogue = catalogue,
            mode = TypographyMode.MOBILE_REFLOW
        )
        assertEquals(15f, model.text.spanStyles.single().item.fontSize!!.value, 0.01f)
    }

    @Test
    fun `mobile line height stays taller than the fallback font size`() {
        val model = mapper.map(
            paragraph(),
            baseStyle,
            isDarkMode = false,
            mode = TypographyMode.MOBILE_REFLOW
        )
        assertTrue(model.textStyle.lineHeight.value > baseStyle.fontSize.value)
    }
}
