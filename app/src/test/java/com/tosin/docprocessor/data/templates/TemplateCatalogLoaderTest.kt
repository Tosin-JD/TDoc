package com.tosin.docprocessor.data.templates

import com.tosin.docprocessor.domain.model.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateCatalogLoaderTest {

    private fun loader(
        manifest: String?,
        existingAssets: Set<String> = setOf("templates/a.docx", "templates/b.odt")
    ) = TemplateCatalogLoader(
        readManifest = { manifest },
        assetExists = { it in existingAssets }
    )

    @Test
    fun `parses manifest entries into templates`() {
        val manifest = """
            {"templates": [
              {"id": "a", "name": "Letter", "description": "Formal letter",
               "category": "Documents", "file": "templates/a.docx",
               "mimeType": "${MimeTypes.DOCX}", "suggestedFileName": "Letter.docx"},
              {"id": "b", "name": "Notes", "file": "templates/b.odt",
               "mimeType": "${MimeTypes.ODT}"}
            ]}
        """.trimIndent()

        val templates = loader(manifest).load()

        assertEquals(2, templates.size)
        assertEquals("a", templates[0].id)
        assertEquals("Letter", templates[0].name)
        assertEquals("Formal letter", templates[0].description)
        assertEquals("Documents", templates[0].category)
        assertEquals(MimeTypes.DOCX, templates[0].mimeType)
        assertEquals("templates/a.docx", templates[0].assetPath)
        assertEquals("Letter.docx", templates[0].suggestedFileName)
        // suggestedFileName falls back to "<name>.<ext>" when absent.
        assertEquals("Notes.odt", templates[1].suggestedFileName)
    }

    @Test
    fun `missing manifest yields empty list`() {
        assertTrue(loader(null).load().isEmpty())
    }

    @Test
    fun `corrupt manifest yields empty list`() {
        assertTrue(loader("not json {").load().isEmpty())
        assertTrue(loader("""{"templates": "nope"}""").load().isEmpty())
    }

    @Test
    fun `entries with missing fields or bad mime are skipped`() {
        val manifest = """
            {"templates": [
              {"id": "", "name": "No id", "file": "templates/a.docx", "mimeType": "${MimeTypes.DOCX}"},
              {"id": "x", "name": "", "file": "templates/a.docx", "mimeType": "${MimeTypes.DOCX}"},
              {"id": "y", "name": "Bad mime", "file": "templates/a.docx", "mimeType": "application/pdf"},
              {"id": "z", "name": "No file", "mimeType": "${MimeTypes.DOCX}"}
            ]}
        """.trimIndent()
        assertTrue(loader(manifest).load().isEmpty())
    }

    @Test
    fun `duplicate ids keep only the first entry`() {
        val manifest = """
            {"templates": [
              {"id": "a", "name": "First", "file": "templates/a.docx", "mimeType": "${MimeTypes.DOCX}"},
              {"id": "a", "name": "Second", "file": "templates/b.odt", "mimeType": "${MimeTypes.ODT}"}
            ]}
        """.trimIndent()
        val templates = loader(manifest).load()
        assertEquals(1, templates.size)
        assertEquals("First", templates[0].name)
    }

    @Test
    fun `thumbnail field is parsed only when the asset exists`() {
        val manifest = """
            {"templates": [
              {"id": "a", "name": "Letter", "file": "templates/a.docx",
               "mimeType": "${MimeTypes.DOCX}", "thumbnail": "templates/previews/a.png"},
              {"id": "b", "name": "Notes", "file": "templates/b.odt",
               "mimeType": "${MimeTypes.ODT}", "thumbnail": "templates/previews/missing.png"},
              {"id": "c", "name": "Plain", "file": "templates/a.docx",
               "mimeType": "${MimeTypes.DOCX}"}
            ]}
        """.trimIndent()
        val existing = setOf("templates/a.docx", "templates/b.odt", "templates/previews/a.png")
        val templates = loader(manifest, existing).load()

        assertEquals("templates/previews/a.png", templates[0].thumbnailAssetPath)
        // Missing thumbnail asset → null, template still loads.
        assertEquals(null, templates[1].thumbnailAssetPath)
        assertEquals(null, templates[2].thumbnailAssetPath)
    }

    @Test
    fun `entries whose asset is missing are filtered out`() {
        val manifest = """
            {"templates": [
              {"id": "a", "name": "Present", "file": "templates/a.docx", "mimeType": "${MimeTypes.DOCX}"},
              {"id": "c", "name": "Gone", "file": "templates/c.docx", "mimeType": "${MimeTypes.DOCX}"}
            ]}
        """.trimIndent()
        val templates = loader(manifest).load()
        assertEquals(1, templates.size)
        assertEquals("a", templates[0].id)
    }
}
