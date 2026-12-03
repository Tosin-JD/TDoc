package com.tosin.docprocessor.architecture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Static authority audit for P5-T05 / P5-T10.
 *
 * Guards the invariants that keep the rich `ParsedDocument` authoritative:
 * - flat `documentElements` is a derived projection with no production writer;
 * - no production save/autosave/export path round-trips through
 *   [com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter];
 * - editable text surfaces keep using `ThumbTextField` rather than a raw
 *   Compose text field.
 */
class FlatAuthorityAuditTest {

    private val root: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory }
            ?: error("Cannot locate production sources from ${File(".").absolutePath}")
    }

    private fun productionFiles(): List<File> =
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun File.relativePath(): String = relativeTo(root).invariantSeparatorsPath

    @Test
    fun `documentElements has no production writer outside the projection`() {
        val assignment = Regex("""\bdocumentElements\s*=\s*""")
        val writers = productionFiles().filter { file ->
            file.readLines().any { line ->
                assignment.containsMatchIn(line) &&
                    !line.trimStart().startsWith("//") &&
                    !line.trimStart().startsWith("*")
            }
        }.map { it.relativePath() }

        assertTrue(
            "documentElements must stay derived; unexpected writers: $writers",
            writers.isEmpty()
        )
    }

    @Test
    fun `legacy export adapter stays behind the migration gateway`() {
        val allowed = setOf(
            "com/tosin/docprocessor/ui/editor/EditorSession.kt",
            "com/tosin/docprocessor/ui/editor/EditorViewModel.kt",
            "com/tosin/docprocessor/data/writer/common/LegacyDocumentExportAdapter.kt"
        )
        val offenders = productionFiles().filter { file ->
            file.relativePath() !in allowed && file.readText().contains("LegacyDocumentExportAdapter")
        }.map { it.relativePath() }

        assertTrue(
            "LegacyDocumentExportAdapter escaped the migration gateway: $offenders",
            offenders.isEmpty()
        )
    }

    @Test
    fun `save autosave and export paths use the rich document`() {
        val savePaths = listOf(
            "com/tosin/docprocessor/ui/editor/DocumentLifecycle.kt",
            "com/tosin/docprocessor/ui/editor/DocumentSaveAs.kt",
            "com/tosin/docprocessor/ui/editor/SessionAutosave.kt",
            "com/tosin/docprocessor/data/repository/DocumentRepositoryFlowOps.kt"
        )
        savePaths.forEach { path ->
            val file = File(root, path)
            assertTrue("missing save path $path", file.isFile)
            val source = file.readText()
            assertFalse(
                "$path must save from the rich document, not exportAdapter.adapt",
                source.contains("exportAdapter.adapt")
            )
        }
    }

    @Test
    fun `no production flat mutation helper is invoked`() {
        val offenders = productionFiles()
            .filter { it.readText().contains("applyMutation(") }
            .map { it.relativePath() }
        assertTrue("flat mutation helper still referenced: $offenders", offenders.isEmpty())
    }

    @Test
    fun `raw text fields stay inside ThumbTextField`() {
        val editorRoot = File(root, "com/tosin/docprocessor/ui/editor")
        assertTrue("editor source tree missing", editorRoot.isDirectory)
        val offenders = editorRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                file.name != "ThumbTextField.kt" &&
                    Regex("""\bBasicTextField\s*\(""").containsMatchIn(file.readText())
            }
            .map { it.relativePath() }
            .toList()
        assertTrue("raw BasicTextField outside ThumbTextField: $offenders", offenders.isEmpty())
    }

    /**
     * P5-T04 / P5-T09: document *editing* surfaces must not own a Compose text
     * field. The remaining `ThumbTextField` call sites are sheets and object
     * surfaces; table cells and the mobile/print document bodies are native.
     *
     * Adding a call site fails this test so the inventory cannot silently grow.
     */
    @Test
    fun `document body and table cells never own a compose text field`() {
        val forbidden = setOf(
            "com/tosin/docprocessor/ui/components/TableCellText.kt",
            "com/tosin/docprocessor/ui/editor/renderer/ParagraphElementEditor.kt",
            "com/tosin/docprocessor/ui/editor/renderer/SectionHeaderElementEditor.kt",
            "com/tosin/docprocessor/ui/editor/layouts/MobileLayout.kt",
            "com/tosin/docprocessor/ui/editor/layouts/print/PrintLayout.kt"
        )
        val callSite = Regex("""\bThumbTextField\s*\(""")
        val offenders = productionFiles()
            .filter { it.relativePath() in forbidden }
            .filter { callSite.containsMatchIn(it.readText()) }
            .map { it.relativePath() }
        assertTrue(
            "document editing surface still uses ThumbTextField: $offenders",
            offenders.isEmpty()
        )
    }

    /** Keeps an explicit inventory of editable text surfaces using the shared wrapper. */
    @Test
    fun `thumb text field call sites match the approved inventory`() {
        val approved = setOf(
            "com/tosin/docprocessor/ui/components/EquationEditorSheet.kt",
            "com/tosin/docprocessor/ui/components/HeadersFootersSheet.kt",
            "com/tosin/docprocessor/ui/components/ObjectWidget.kt",
            "com/tosin/docprocessor/ui/editor/layouts/MobileCanvasLayout.kt",
            "com/tosin/docprocessor/ui/editor/layouts/print/ActiveHeaderEditor.kt",
            "com/tosin/docprocessor/ui/editor/layouts/print/ActiveParagraphEditor.kt",
            "com/tosin/docprocessor/ui/editor/renderer/ThumbTextField.kt"
        )
        val callSites = productionFiles()
            .filter { Regex("""\bThumbTextField\s*\(""").containsMatchIn(it.readText()) }
            .map { it.relativePath() }
            .toSet()
        // ThumbTextField.kt declares the composable; the declaration matches the
        // call regex, so normalise it in.
        assertEquals(
            "ThumbTextField call-site inventory drifted. Actual: ${callSites.sorted()}",
            approved,
            callSites
        )
    }
}
