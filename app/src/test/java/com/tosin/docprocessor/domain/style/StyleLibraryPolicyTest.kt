package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleLibraryPolicyTest {

    private val catalogue = StyleCatalogue(
        paragraphStyles = mapOf(
            "Normal" to ParagraphStyle(styleId = "Normal", styleName = "Normal"),
            "Heading1" to ParagraphStyle(
                styleId = "Heading1",
                styleName = "Heading 1",
                outlineLevel = 0,
                uiPriority = 9,
                qFormat = true,
                alignment = TextAlignment.CENTER,
                defaultRunStyle = TextStyle(fontSizePoints = 18.0, bold = true)
            ),
            "Callout" to ParagraphStyle(
                styleId = "Callout",
                styleName = "Callout",
                basedOn = "Normal",
                defaultRunStyle = TextStyle(fontSizePoints = 12.0, italic = true, color = "#FF0000")
            )
        ),
        textStyles = mapOf(
            "Emphasis" to TextStyle(
                characterStyleId = "Emphasis",
                characterStyleName = "Emphasis",
                italic = true
            ),
            "Strong" to TextStyle(
                characterStyleId = "Strong",
                characterStyleName = "Strong",
                bold = true
            )
        )
    )

    @Test
    fun `paragraph entries expose name preview and priority`() {
        val entries = StyleLibraryPolicy.paragraphEntries(catalogue)

        val heading = entries.first { it.id == "Heading1" }
        assertEquals("Heading 1", heading.name)
        assertEquals(9, heading.uiPriority)
        assertTrue(heading.isQuickStyle)
        assertEquals("18 pt · Bold · Centered", heading.preview.summary())
    }

    @Test
    fun `entries order Normal first then headings then custom styles`() {
        val ids = StyleLibraryPolicy.paragraphEntries(catalogue).map { it.id }

        assertEquals(listOf("Normal", "Heading1", "Callout"), ids)
    }

    @Test
    fun `character entries use authored style names`() {
        val entries = StyleLibraryPolicy.characterEntries(catalogue)

        assertEquals(listOf("Emphasis", "Strong"), entries.map { it.name })
        assertEquals("Bold", entries.first { it.id == "Strong" }.preview.summary())
    }

    @Test
    fun `built in styles are protected but custom styles are deletable`() {
        val heading = StyleLibraryPolicy.entries(catalogue, StyleLibraryPolicy.Kind.PARAGRAPH)
            .first { it.id == "Heading1" }
        val callout = StyleLibraryPolicy.entries(catalogue, StyleLibraryPolicy.Kind.PARAGRAPH)
            .first { it.id == "Callout" }

        assertTrue(heading.isBuiltIn)
        assertFalse(heading.isDeletable)
        assertFalse(callout.isBuiltIn)
        assertTrue(callout.isDeletable)
    }

    @Test
    fun `validateName rejects blank duplicate and overlong names`() {
        assertNotNull(
            StyleLibraryPolicy.validateName(
                catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, "   "
            )
        )
        assertNotNull(
            StyleLibraryPolicy.validateName(
                catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, "callout"
            )
        )
        assertNotNull(
            StyleLibraryPolicy.validateName(
                catalogue,
                StyleLibraryPolicy.Kind.PARAGRAPH,
                "a".repeat(StyleLibraryPolicy.MAX_NAME_LENGTH + 1)
            )
        )
        assertNull(
            StyleLibraryPolicy.validateName(
                catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, "Sidebar"
            )
        )
    }

    @Test
    fun `validateName lets a rename keep its own name`() {
        assertNotNull(
            StyleLibraryPolicy.validateName(
                catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, "Callout"
            )
        )
        assertNull(
            StyleLibraryPolicy.validateName(
                catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, "Callout", excludingId = "Callout"
            )
        )
    }

    @Test
    fun `validateDelete blocks built ins and unknown styles`() {
        assertNotNull(
            StyleLibraryPolicy.validateDelete(
                catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, "Normal"
            )
        )
        assertNotNull(
            StyleLibraryPolicy.validateDelete(
                catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, "Missing"
            )
        )
        assertNull(
            StyleLibraryPolicy.validateDelete(
                catalogue, StyleLibraryPolicy.Kind.PARAGRAPH, "Callout"
            )
        )
    }

    @Test
    fun `catalogueKey maps authored ids back to map keys`() {
        val odfLike = StyleCatalogue(
            paragraphStyles = mapOf(
                "P1" to ParagraphStyle(styleId = "Heading_20_1", styleName = "Heading 1")
            ),
            textStyles = mapOf(
                "T1" to TextStyle(characterStyleId = "Emphasis", characterStyleName = "Emphasis")
            )
        )

        assertEquals(
            "P1",
            StyleLibraryPolicy.catalogueKey(
                odfLike, StyleLibraryPolicy.Kind.PARAGRAPH, "Heading_20_1"
            )
        )
        assertEquals(
            "T1",
            StyleLibraryPolicy.catalogueKey(
                odfLike, StyleLibraryPolicy.Kind.CHARACTER, "Emphasis"
            )
        )
        assertNull(
            StyleLibraryPolicy.catalogueKey(
                odfLike, StyleLibraryPolicy.Kind.PARAGRAPH, "NotThere"
            )
        )
    }

    @Test
    fun `default entries include styled previews for built-in headings`() {
        val entries = StyleLibraryPolicy.defaultParagraphEntries()

        assertEquals(
            listOf("Normal", "Title", "Subtitle", "Quote", "Heading1", "Heading2", "Heading3"),
            entries.map { it.id }
        )
        assertEquals("18 pt · Bold", entries.first { it.id == "Heading1" }.preview.summary())
        assertEquals(0, entries.first { it.id == "Heading1" }.preview.outlineLevel)
    }

    @Test
    fun `hasStyles reflects the catalogue contents`() {
        assertTrue(StyleLibraryPolicy.hasStyles(catalogue, StyleLibraryPolicy.Kind.CHARACTER))
        assertFalse(StyleLibraryPolicy.hasStyles(StyleCatalogue(), StyleLibraryPolicy.Kind.CHARACTER))
    }
}
