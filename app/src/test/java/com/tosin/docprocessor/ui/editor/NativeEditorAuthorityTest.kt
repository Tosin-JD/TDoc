package com.tosin.docprocessor.ui.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeEditorAuthorityTest {

    @Test
    fun `mobile edit mode uses native document host`() {
        val source = sourceFile(
            "app/src/main/java/com/tosin/docprocessor/ui/editor/layouts/MobileLayout.kt"
        ).readText()

        assertTrue(source.contains("NativeDocumentEditHost"))
        assertTrue(source.contains("commitNativeTextChange"))
        assertTrue(source.contains("isEditable = false"))
    }

    @Test
    fun `print edit mode uses shared paragraph editor and canvas host is removed`() {
        val printSource = sourceFile(
            "app/src/main/java/com/tosin/docprocessor/ui/editor/layouts/print/PrintLayout.kt"
        ).readText()
        val canvasSource = sourceFile(
            "app/src/main/java/com/tosin/docprocessor/ui/editor/layouts/print/CanvasPageView.kt"
        ).readText()

        assertTrue(printSource.contains("ActivePrintElementEditor"))
        assertFalse(printSource.contains("NativeDocumentEditHost"))
        assertFalse(canvasSource.contains("PageActiveEditorHost"))
    }

    @Test
    fun `native input connection exposes composition and hardware keys`() {
        val source = sourceFile(
            "app/src/main/java/com/tosin/docprocessor/ui/editor/input/DocumentEditingView.kt"
        ).readText()

        assertTrue(source.contains("setComposingText"))
        assertTrue(source.contains("setComposingRegion"))
        assertTrue(source.contains("deleteSurroundingText"))
        assertTrue(source.contains("KEYCODE_ENTER"))
        assertTrue(source.contains("KEYCODE_DPAD_LEFT"))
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
