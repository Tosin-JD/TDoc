package com.tosin.docprocessor.data.writer

import com.tosin.docprocessor.data.writer.common.DocumentTemplateFactory
import com.tosin.docprocessor.data.writer.docx.DocxDocumentWriter
import com.tosin.docprocessor.data.writer.odt.OdtDocumentWriter
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * One-shot generator for the bundled template assets in
 * `app/src/main/assets/templates/`. Run once, then delete — the generated
 * binaries are committed; this exists so templates can be regenerated after
 * model/writer changes. Headers/footers are injected afterwards by
 * `scripts/add_template_headers.py` (the package builders don't emit them).
 */
class TemplateAssetGeneratorTest {

    private val outputDir = File("src/main/assets/templates").apply { mkdirs() }

    @Test
    fun generateTemplates() = runTest {
        // Opt-in only: regenerating overwrites the committed assets and drops
        // the injected headers until add_template_headers.py is re-run.
        assumeTrue(System.getenv("GENERATE_TEMPLATES") == "true")
        assertTrue(outputDir.isDirectory)
        templates().forEach { (id, document) ->
            DocxDocumentWriter().write(document, File(outputDir, "$id.docx").outputStream())
            OdtDocumentWriter().write(document, File(outputDir, "$id.odt").outputStream())
        }
    }

    private fun templates(): Map<String, ParsedDocument> = mapOf(
        "letter" to letter(),
        "resume" to resume(),
        "meeting-notes" to meetingNotes()
    )

    private fun base(format: SourceFormat, title: String, blocks: List<BlockNode>) =
        ParsedDocument(
            blocks = blocks,
            metadata = DocumentMetadata(title = title, creator = "TDoc Templates"),
            styles = DocumentTemplateFactory.defaultStyles(),
            sections = listOf(DocumentTemplateFactory.defaultSection()),
            sourceFormat = format
        )

    private fun text(value: String, style: TextStyle = TextStyle()) =
        InlineNode.Text(value, style)

    private fun para(vararg inlines: InlineNode) =
        BlockNode.Paragraph(inlines.toList())

    private fun heading(level: Int, value: String) =
        BlockNode.Heading(listOf(text(value)), level)

    private fun letter() = base(
            SourceFormat.DOCX, "Business letter",
        listOf(
            para(text("Your Name", TextStyle(bold = true, fontSizePoints = 16.0))),
            para(text("123 Example Street")),
            para(text("Springfield, ST 12345")),
            para(),
            para(text("November 8, 2026")),
            para(),
            para(text("Recipient Name")),
            para(text("Company or Organization")),
            para(text("456 Another Street")),
            para(text("Shelbyville, ST 67890")),
            para(),
            para(text("Dear Recipient Name,")),
            para(),
            para(text("Replace this paragraph with the body of your letter. State your purpose clearly in the first sentence, " +
                "then provide the supporting details the recipient needs.")),
            para(text("Use additional paragraphs as needed. Keep the tone professional and courteous throughout.")),
            para(),
            para(),
            para(text("Sincerely,")),
            para(),
            para(text("Your Name"))
        )
    )

    private fun resume() = base(
            SourceFormat.DOCX, "Resume",
        listOf(
            heading(1, "Alex Morgan"),
            para(text("Senior Product Designer  •  alex.morgan@example.com  •  (555) 010-2030")),
            para(),
            heading(2, "Summary"),
            para(text("Product designer with 8 years of experience shipping consumer and enterprise software. " +
                "Focused on clear information architecture, accessible interfaces, and measurable outcomes.")),
            para(),
            heading(2, "Experience"),
            heading(3, "Senior Product Designer — Nova Labs (2021 – Present)"),
            BlockNode.ListBlock(
                ListKind.UNORDERED,
                items = listOf(
                    BlockNode.ListItem(listOf(para(text("Led redesign of the onboarding flow, lifting activation by 18%.")))),
                    BlockNode.ListItem(listOf(para(text("Built and maintained the design system used by 4 product teams.")))),
                    BlockNode.ListItem(listOf(para(text("Partnered with research to run 20+ usability studies per year."))))
                )
            ),
            para(),
            heading(3, "Product Designer — Brightline Studio (2017 – 2021)"),
            BlockNode.ListBlock(
                ListKind.UNORDERED,
                items = listOf(
                    BlockNode.ListItem(listOf(para(text("Designed mobile and web experiences for fintech clients.")))),
                    BlockNode.ListItem(listOf(para(text("Introduced prototyping standards that cut design-dev handoff time in half."))))
                )
            ),
            para(),
            heading(2, "Education"),
            para(text("B.F.A. Graphic Design — State University, 2017")),
            para(),
            heading(2, "Skills"),
            para(text("Figma, Design systems, Accessibility, User research, Prototyping"))
        )
    )

    private fun meetingNotes() = base(
            SourceFormat.DOCX, "Meeting notes",
        listOf(
            heading(1, "Weekly Team Sync — Meeting Notes"),
            para(text("Date: ____________________    Attendees: ____________________")),
            para(),
            heading(2, "Agenda"),
            BlockNode.ListBlock(
                ListKind.ORDERED,
                items = listOf(
                    BlockNode.ListItem(listOf(para(text("Review last week's action items")))),
                    BlockNode.ListItem(listOf(para(text("Project status updates")))),
                    BlockNode.ListItem(listOf(para(text("Blockers and risks")))),
                    BlockNode.ListItem(listOf(para(text("Open questions"))))
                )
            ),
            para(),
            heading(2, "Notes"),
            para(text("Record discussion points here. Capture decisions explicitly so they are easy to find later.")),
            para(),
            heading(2, "Action items"),
            BlockNode.ListBlock(
                ListKind.UNORDERED,
                items = listOf(
                    BlockNode.ListItem(listOf(para(text("Action item — owner — due date")))),
                    BlockNode.ListItem(listOf(para(text("Action item — owner — due date"))))
                )
            )
        )
    )
}
