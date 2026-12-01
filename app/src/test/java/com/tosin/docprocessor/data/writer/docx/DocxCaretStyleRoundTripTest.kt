package com.tosin.docprocessor.data.writer.docx

import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.renderer.AnnotatedStringMappers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * TODO6 verification item 11: text typed through the caret-style path must
 * export with the surrounding run's authored formatting intact.
 */
class DocxCaretStyleRoundTripTest {

    @Test
    fun `typed text inherits run style through docx export`() = runBlocking {
        val source = listOf(
            TextSpan("Hello "),
            TextSpan(
                "World", isBold = true, fontFamily = "Times New Roman",
                fontSize = 12f, color = "C00000"
            )
        )
        // Simulate typing "!" inside "World" via the production edit path.
        val edited = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("Hello Wor!ld"), source
        )

        val parsed = LegacyDocumentExportAdapter().adapt(
            listOf(DocumentElement.Paragraph(spans = edited))
        )
        val output = ByteArrayOutputStream()
        DocxDocumentWriter().write(parsed, output)
        val entries = unzip(output.toByteArray())
        val xml = entries.getValue("word/document.xml").toString(Charsets.UTF_8)

        // The typed character merged into the styled run: one <w:t> carries
        // the full "Wor!ld" text with the authored rPr.
        assertTrue(xml.contains("Wor!ld"))
        assertTrue(xml.contains("<w:b/>"))
        assertTrue(xml.contains("<w:sz w:val=\"24\"/>"))
        assertTrue(xml.contains("<w:color w:val=\"C00000\"/>"))
        assertTrue(xml.contains("w:ascii=\"Times New Roman\""))
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
            }
        }
        return entries
    }
}
