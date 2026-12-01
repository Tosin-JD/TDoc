package com.tosin.docprocessor.domain.formatting

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.editor.CharacterFormatPolicy
import com.tosin.docprocessor.domain.editor.ClearFormattingPolicy
import com.tosin.docprocessor.domain.editor.TextSpanPolicy
import com.tosin.docprocessor.domain.typography.LetterSpacingPolicy
import com.tosin.docprocessor.domain.typography.ScriptClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterFormattingPolicyTest {

    // WF-D11 shading precedence
    @Test
    fun shadingPrecedenceHighlightWins() {
        val kind = CharacterShadingPolicy.kind(
            hasHighlight = true, hasRunShading = true, hasParagraphShading = true
        )
        assertEquals(CharacterHighlightPolicy.BackgroundKind.HIGHLIGHT, kind)
    }

    @Test
    fun shadingPatternPreservedButFillRenders() {
        val shading = Shading(fill = "FFFF00", color = "000000", pattern = "pct50")
        assertTrue(CharacterShadingPolicy.isPatterned(shading))
        assertEquals("FFFF00", CharacterShadingPolicy.renderFill(shading))
    }

    // WF-D12/D13 caps
    @Test
    fun allCapsDisplayPreservesLength() {
        val text = "Straße ß i"
        val out = CharacterCapsPolicy.displayText(text, isAllCaps = true)
        assertEquals(text.length, out.length)
        assertEquals("STRAßE ß I", out)
    }

    @Test
    fun smallCapsUsesFontFeatureNotMutation() {
        assertEquals("smcp", CharacterCapsPolicy.fontFeatureSettings(isSmallCaps = true))
        assertNull(CharacterCapsPolicy.fontFeatureSettings(isSmallCaps = false))
        assertEquals("hello", CharacterCapsPolicy.displayText("hello", isAllCaps = false, isSmallCaps = true))
    }

    // WF-D14 letter spacing
    @Test
    fun letterSpacingTwipsToEm() {
        // 20 twips = 1pt; at 10pt font → 0.1em
        assertEquals(0.1f, LetterSpacingPolicy.emFromTwips(20, 10f)!!, 0.001f)
        assertEquals(-0.05f, LetterSpacingPolicy.emFromTwips(-10, 10f)!!, 0.001f)
        assertNull(LetterSpacingPolicy.emFromTwips(0, 10f))
        assertNull(LetterSpacingPolicy.emFromTwips(null, 10f))
    }

    // WF-D16 hidden text
    @Test
    fun hiddenTextExcludedUnlessRevealed() {
        assertEquals(HiddenTextPolicy.RenderMode.EXCLUDED, HiddenTextPolicy.renderMode(true, false))
        assertEquals(HiddenTextPolicy.RenderMode.MARKED, HiddenTextPolicy.renderMode(true, true))
        assertTrue(!HiddenTextPolicy.occupiesLayout(true, false))
        assertTrue(HiddenTextPolicy.occupiesLayout(true, true))
    }

    // WF-D17 language tags
    @Test
    fun languageTagNormalization() {
        assertEquals("en-US", LanguageTagPolicy.normalize("en_US"))
        assertEquals("en-US", LanguageTagPolicy.normalize("en-US ar-SA"))
        assertNull(LanguageTagPolicy.normalize("!!!"))
        assertEquals("en-US", LanguageTagPolicy.toLocale("en_US")?.toLanguageTag())
    }

    // WF-D18 bidi
    @Test
    fun bidiInference() {
        assertEquals(BidiPolicy.TextDirection.RTL, BidiPolicy.infer("שלום עולם"))
        assertEquals(BidiPolicy.TextDirection.RTL, BidiPolicy.infer("مرحبا"))
        assertEquals(BidiPolicy.TextDirection.LTR, BidiPolicy.infer("hello שלום"))
        assertEquals(BidiPolicy.TextDirection.LTR, BidiPolicy.resolve(null, "abc"))
        assertEquals(BidiPolicy.TextDirection.RTL, BidiPolicy.resolve(BidiPolicy.TextDirection.RTL, "abc"))
    }

    // WF-D21 format patch
    @Test
    fun formatPatchAppliesAcrossBoundary() {
        val spans = listOf(TextSpan("Hello "), TextSpan("world", isBold = true))
        val out = CharacterFormatPolicy.apply(spans, 3, 8, CharacterFormat(italic = true))
        val text = TextSpanPolicy.text(out)
        assertEquals("Hello world", text)
        assertTrue(out.drop(1).take(2).all { it.isItalic })
        assertTrue(out.last().isBold)
    }

    @Test
    fun clearFormattingPreservesTextAndLink() {
        val link = com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo(address = "https://x")
        val spans = listOf(
            TextSpan("link", isBold = true, isItalic = true, color = "FF0000", hyperlink = link)
        )
        val out = ClearFormattingPolicy.apply(spans, 0, 4)
        assertEquals("link", TextSpanPolicy.text(out))
        assertTrue(!out.first().isBold && !out.first().isItalic && out.first().color == null)
        assertEquals(link, out.first().hyperlink)
    }

    // WF-D29 case transforms
    @Test
    fun caseTransforms() {
        assertEquals("HELLO", CaseTransformPolicy.transform("Hello", CaseTransformPolicy.CaseTransform.UPPERCASE))
        assertEquals("hello", CaseTransformPolicy.transform("HeLLo", CaseTransformPolicy.CaseTransform.LOWERCASE))
        assertEquals(
            "Hello World",
            CaseTransformPolicy.transform("hello world", CaseTransformPolicy.CaseTransform.TITLE_CASE)
        )
        assertEquals(
            "Hello world. Bye.",
            CaseTransformPolicy.transform("hello world. bye.", CaseTransformPolicy.CaseTransform.SENTENCE_CASE)
        )
        assertEquals("hELLO", CaseTransformPolicy.transform("Hello", CaseTransformPolicy.CaseTransform.TOGGLE_CASE))
    }

    // WF-D33 script classification
    @Test
    fun scriptClassification() {
        assertEquals(ScriptClassifier.Script.CJK, ScriptClassifier.scriptOf('世'.code))
        assertEquals(ScriptClassifier.Script.HIRAGANA_KATAKANA, ScriptClassifier.scriptOf('あ'.code))
        assertEquals(ScriptClassifier.Script.HANGUL, ScriptClassifier.scriptOf('한'.code))
        assertEquals(ScriptClassifier.Script.ARABIC, ScriptClassifier.scriptOf('م'.code))
        assertEquals(ScriptClassifier.Script.HEBREW, ScriptClassifier.scriptOf('ש'.code))
        assertEquals(ScriptClassifier.Script.EMOJI, ScriptClassifier.scriptOf(0x1F600))
        assertEquals(ScriptClassifier.Script.LATIN, ScriptClassifier.scriptOf('a'.code))
    }
}
