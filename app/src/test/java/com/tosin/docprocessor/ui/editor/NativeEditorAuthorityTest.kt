package com.tosin.docprocessor.ui.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeEditorAuthorityTest {

    @Test
    fun `edit surfaces use ThumbTextField with default selection`() {
        val mobileSource = sourceFile(
            "app/src/main/java/com/tosin/docprocessor/ui/editor/layouts/MobileCanvasLayout.kt"
        ).readText()
        val cellSource = sourceFile(
            "app/src/main/java/com/tosin/docprocessor/ui/editor/renderer/TableCellTextEditor.kt"
        ).readText()

        assertTrue(mobileSource.contains("ThumbTextField"))
        assertTrue(cellSource.contains("ThumbTextField"))
        // No custom selection overlays or gesture controllers may return.
        assertFalse(mobileSource.contains("SelectionHandleOverlay"))
        assertFalse(mobileSource.contains("SelectionDragController"))
        assertFalse(cellSource.contains("DocumentEditingView"))
    }

    @Test
    fun `print edit mode uses shared paragraph editor`() {
        val printSource = sourceFile(
            "app/src/main/java/com/tosin/docprocessor/ui/editor/layouts/print/PrintLayout.kt"
        ).readText()
        val canvasSource = sourceFile(
            "app/src/main/java/com/tosin/docprocessor/ui/editor/layouts/print/CanvasPageView.kt"
        ).readText()

        assertTrue(printSource.contains("ActivePrintElementEditor"))
        assertFalse(printSource.contains("SelectionDragController"))
        assertFalse(canvasSource.contains("PageActiveEditorHost"))
    }

    @Test
    fun `production save and export no longer use legacy adapter`() {
        val productionFiles = listOf(
            "app/src/main/java/com/tosin/docprocessor/ui/editor/DocumentLifecycle.kt",
            "app/src/main/java/com/tosin/docprocessor/ui/editor/DocumentSaveAs.kt",
            "app/src/main/java/com/tosin/docprocessor/ui/editor/FileManipulation.kt",
            "app/src/main/java/com/tosin/docprocessor/ui/editor/SessionAutosave.kt"
        )

        productionFiles.forEach { path ->
            val source = sourceFile(path).readText()
            assertTrue("$path should prefer richDocumentForExport", source.contains("richDocumentForExport()"))
            assertFalse(
                "$path should not adapt legacy content for save/export",
                source.contains("exportAdapter.adapt(session.documentElements") ||
                        source.contains("exportAdapter.adapt(content")
            )
        }
    }

    private fun sourceFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("..", relativePath),
            File(System.getProperty("user.dir"), relativePath)
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Cannot locate $relativePath")
    }
}
