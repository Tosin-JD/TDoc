package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.diagnostics.NoopCrashReporter
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Layout debounce, renderer diagnostics and visible-page window ownership. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelLayoutTest : EditorViewModelTestSupport() {

    // --- Layout phase ownership / page window (WF-U4/U5/U7) ---

    @Test
    fun `layout requests are debounced after the first pass`() = runBlocking {
        val engine = CountingLayoutEngine()
        val viewModel = createViewModel(injectedLayoutEngine = engine)
        viewModel.layoutDebounceMs = 30

        viewModel.requestLayout(force = true)
        // Wait until the first pass is fully published: `updates` is incremented
        // inside update(), while `layoutInput` is assigned only after the
        // withContext result returns to the main dispatcher.
        awaitCondition { engine.updates == 1 && viewModel.layoutPages.value.isNotEmpty() }

        viewModel.requestLayout()
        viewModel.requestLayout()
        viewModel.requestLayout()
        awaitCondition { engine.updates == 2 }

        assertEquals(2, engine.updates)
    }

    @Test
    fun `image decode diagnostics are surfaced without document mutation`() = runBlocking {
        val viewModel = createViewModel()
        val before = viewModel.uiState.value.hasUnsavedChanges

        viewModel.recordRendererDiagnostic(
            ParseDiagnostic(
                severity = ParseDiagnostic.Severity.INFO,
                message = "downscaled",
                construct = "image-decode-downscale",
                recoverable = true
            )
        )

        assertEquals(1, viewModel.diagnostics.value.size)
        assertEquals(1, viewModel.uiState.value.diagnostics.infoCount)
        assertEquals(0, viewModel.uiState.value.diagnostics.warningCount)
        assertFalse(viewModel.uiState.value.diagnostics.hasIssues)
        assertEquals(before, viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun `error renderer diagnostics are recorded as non-fatal reports`() = runBlocking {
        val reports = mutableListOf<DiagnosticEvent>()
        val crashReporter = object : CrashReporter by NoopCrashReporter {
            override fun recordNonFatal(event: DiagnosticEvent) {
                reports += event
            }
        }
        val viewModel = createViewModel(crashReporter = crashReporter)

        viewModel.recordRendererDiagnostic(
            ParseDiagnostic(
                severity = ParseDiagnostic.Severity.ERROR,
                message = "decode failed",
                construct = "image-decode-failure",
                code = com.tosin.docprocessor.domain.document.DiagnosticCode.OTHER,
                recoverable = false
            )
        )

        assertEquals(1, reports.size)
        assertEquals(DiagnosticEvent.Kind.NON_FATAL, reports.first().kind)
        assertEquals(DiagnosticEvent.Stage.RENDER, reports.first().stage)
        assertEquals("OTHER", reports.first().code)
        assertEquals("", reports.first().stackTrace)
        assertFalse(reports.first().extra.containsKey("message"))
    }

    @Test
    fun `visible page range retains only the prefetch window`() = runBlocking {
        val engine = CountingLayoutEngine(pageCount = 250)
        val viewModel = createViewModel(injectedLayoutEngine = engine)

        viewModel.requestLayout(force = true)
        awaitCondition { viewModel.layoutPages.value.size == 250 }

        viewModel.onVisiblePagesChanged(100, 102)
        val retained = viewModel.layoutPages.value

        assertEquals((98..104).toList(), retained.map { it.index })
        assertEquals(250, viewModel.uiState.value.pageLayout.pageCount)
    }
}
