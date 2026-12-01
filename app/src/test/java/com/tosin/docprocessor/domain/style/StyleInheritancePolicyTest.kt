package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleInheritancePolicyTest {

    private fun catalogue(vararg styles: ParagraphStyle): StyleCatalogue =
        StyleCatalogue(
            paragraphStyles = styles.associateBy { it.styleId ?: error("styleId required") }
        )

    @Test
    fun `wouldCreateCycle detects direct and indirect cycles`() {
        val cat = catalogue(
            ParagraphStyle(styleId = "Base"),
            ParagraphStyle(styleId = "Child", basedOn = "Base"),
            ParagraphStyle(styleId = "Grand", basedOn = "Child")
        )

        assertTrue(StyleInheritancePolicy.wouldCreateCycle(cat, "Base", "Base"))
        assertTrue(StyleInheritancePolicy.wouldCreateCycle(cat, "Base", "Grand"))
        assertTrue(StyleInheritancePolicy.wouldCreateCycle(cat, "Child", "Grand"))
        assertFalse(StyleInheritancePolicy.wouldCreateCycle(cat, "Grand", "Base"))
        assertFalse(StyleInheritancePolicy.wouldCreateCycle(cat, "Grand", null))
    }

    @Test
    fun `validBasedOnCandidates excludes cycle creating parents`() {
        val cat = catalogue(
            ParagraphStyle(styleId = "Base"),
            ParagraphStyle(styleId = "Child", basedOn = "Base"),
            ParagraphStyle(styleId = "Other")
        )

        assertEquals(
            listOf("Base", "Other"),
            StyleInheritancePolicy.validBasedOnCandidates(cat, "Child")
        )
        assertEquals(
            listOf("Other"),
            StyleInheritancePolicy.validBasedOnCandidates(cat, "Base")
        )
    }

    @Test
    fun `inheritanceChain returns base to derived and is cycle safe`() {
        val base = ParagraphStyle(styleId = "Base")
        val child = ParagraphStyle(styleId = "Child", basedOn = "Base")
        val grand = ParagraphStyle(styleId = "Grand", basedOn = "Child")
        val cat = catalogue(base, child, grand)

        assertEquals(listOf(base, child, grand), StyleInheritancePolicy.inheritanceChain("Grand", cat))

        val cyclic = catalogue(
            ParagraphStyle(styleId = "A", basedOn = "B"),
            ParagraphStyle(styleId = "B", basedOn = "A")
        )
        val chain = StyleInheritancePolicy.inheritanceChain("A", cyclic)
        assertEquals(2, chain.size)
    }
}
