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
 *   Compose text field;
 * - TODO10 restored architecture: document-level selection lives in
 *   `ui/editor/selection/` (registry + controller + platform adapters) and
 *   is geometry-only — it must never mutate document state.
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
     * TODO1 deleted the first custom selection layer; TODO10 restored
     * document-level selection properly in `ui/editor/selection/`. The old
     * TODO1-era tokens must never return — the restored system uses
     * `SelectionSurfaceRegistry`/`PrintSurfaceRegistry`/
     * `DocumentSelectionController` instead.
     */
    @Test
    fun `legacy selection implementation tokens stay deleted`() {
        val forbiddenTokens = listOf(
            "SelectionDragController",
            "LocalSelectionDragController",
            "SelectionHandleOverlay",
            "SelectionHighlightOverlay",
            "crossSelectionDrag",
            "DocumentEditingView",
            "DocumentGestureController",
            "NativeSelectionOverlay"
        )
        val offenders = productionFiles()
            .filter { file -> forbiddenTokens.any(file.readText()::contains) }
            .map { it.relativePath() }
        assertTrue(
            "legacy selection implementation reintroduced: $offenders",
            offenders.isEmpty()
        )
    }

    /**
     * TODO10 F.2: selection geometry is read-only. Files under
     * `ui/editor/selection/` and the print selection engine/overlay must not
     * assign `documentElements` or invoke flat mutation helpers — all
     * document mutation funnels through `EditorViewModel` commands.
     */
    @Test
    fun `selection geometry code never mutates document state`() {
        val selectionRoots = listOf(
            File(root, "com/tosin/docprocessor/ui/editor/selection"),
            File(root, "com/tosin/docprocessor/ui/editor/layouts/print/PrintSelectionEngine.kt"),
            File(root, "com/tosin/docprocessor/ui/editor/layouts/print/PageSelectionOverlay.kt"),
            File(root, "com/tosin/docprocessor/ui/editor/layouts/print/PrintSurfaceProjector.kt")
        )
        val offenders = selectionRoots.flatMap { path ->
            when {
                path.isDirectory -> path.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
                path.isFile -> listOf(path)
                else -> emptyList()
            }
        }.filter { file ->
            file.readLines().any { line ->
                val trimmed = line.trimStart()
                !trimmed.startsWith("//") && !trimmed.startsWith("*") &&
                        (Regex("""\bdocumentElements\s*=""").containsMatchIn(line) ||
                                line.contains("applyMutation("))
            }
        }.map { it.relativePath() }
        assertTrue(
            "selection geometry mutated document state: $offenders",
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
            "com/tosin/docprocessor/ui/editor/renderer/TableCellTextEditor.kt",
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
