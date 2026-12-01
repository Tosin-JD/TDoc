package com.tosin.docprocessor.ui.home

import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateGalleryFilterTest {

    private fun template(
        id: String,
        name: String,
        description: String = "",
        category: String = ""
    ) = DocumentTemplate(
        id = id,
        name = name,
        description = description,
        category = category,
        mimeType = MimeTypes.DOCX,
        assetPath = "templates/$id.docx"
    )

    private val templates = listOf(
        template("a", "Business letter", "Formal letter", "Documents"),
        template("b", "Resume", "One-page resume", "Resumes"),
        template("c", "Meeting notes", "Agenda and action items", "Documents"),
        template("d", "Blank", "", "")
    )

    @Test
    fun `empty query and All category returns everything in order`() {
        val result = filterTemplates(templates, "", ALL_CATEGORIES)
        assertEquals(templates, result)
    }

    @Test
    fun `query matches name case-insensitively`() {
        val result = filterTemplates(templates, "RESUME", ALL_CATEGORIES)
        assertEquals(listOf("b"), result.map { it.id })
    }

    @Test
    fun `query matches description`() {
        val result = filterTemplates(templates, "agenda", ALL_CATEGORIES)
        assertEquals(listOf("c"), result.map { it.id })
    }

    @Test
    fun `partial query matches`() {
        val result = filterTemplates(templates, "meet", ALL_CATEGORIES)
        assertEquals(listOf("c"), result.map { it.id })
    }

    @Test
    fun `query with no match yields empty`() {
        assertTrue(filterTemplates(templates, "zzz", ALL_CATEGORIES).isEmpty())
    }

    @Test
    fun `category filter restricts results`() {
        val result = filterTemplates(templates, "", "Documents")
        assertEquals(listOf("a", "c"), result.map { it.id })
    }

    @Test
    fun `category and query combine`() {
        val result = filterTemplates(templates, "letter", "Documents")
        assertEquals(listOf("a"), result.map { it.id })
        assertTrue(filterTemplates(templates, "letter", "Resumes").isEmpty())
    }

    @Test
    fun `blank category templates only appear under All`() {
        assertEquals(listOf("d"), filterTemplates(templates, "", "").map { it.id })
        assertTrue(filterTemplates(templates, "", "Documents").none { it.id == "d" })
    }

    @Test
    fun `categories are All first then sorted distinct non-blank`() {
        val categories = templateCategories(templates)
        assertEquals(listOf(ALL_CATEGORIES, "Documents", "Resumes"), categories)
    }

    @Test
    fun `empty catalog yields only All category`() {
        assertEquals(listOf(ALL_CATEGORIES), templateCategories(emptyList()))
    }

    @Test
    fun `templates with blank names do not crash filtering`() {
        val odd = listOf(template("x", "  ", "desc", "Cat"))
        assertEquals(1, filterTemplates(odd, "", ALL_CATEGORIES).size)
        assertTrue(filterTemplates(odd, "desc", ALL_CATEGORIES).isNotEmpty())
    }
}
