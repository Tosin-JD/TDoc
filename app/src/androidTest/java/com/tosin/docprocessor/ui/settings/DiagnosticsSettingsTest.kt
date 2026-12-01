package com.tosin.docprocessor.ui.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.diagnostics.ReportDestination
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** WF-U14 settings coverage: list, explicit share consent and clear. */
class DiagnosticsSettingsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun reportsRenderShareRequiresConsentAndClearRemovesThem() {
        val shared = mutableListOf<String>()
        val reporter = FakeCrashReporter(
            listOf(report("PARSE_FAILED"), report("EXPORT_FAILED"))
        )
        var backCalls = 0

        composeTestRule.setContent {
            DiagnosticsSettingsScreen(
                onBack = { backCalls++ },
                onShareReport = { shared += it },
                viewModel = DiagnosticsSettingsViewModel(reporter)
            )
        }

        composeTestRule.onAllNodesWithTag("diagnostics.report.code").assertCountEquals(2)
        composeTestRule.onNodeWithText("Stored reports: 2").assertIsDisplayed()

        composeTestRule.onNodeWithTag("diagnostics.share").performClick()
        composeTestRule.onNodeWithText("Share diagnostics?").assertIsDisplayed()
        assertEquals("No share without explicit consent", 0, shared.size)

        composeTestRule.onNodeWithTag("diagnostics.share.confirm").performClick()
        assertEquals(1, shared.size)
        assertTrue(shared.single().contains("PARSE_FAILED"))

        composeTestRule.onNodeWithTag("diagnostics.clear").performClick()
        composeTestRule.onNodeWithTag("diagnostics.clear.confirm").performClick()
        composeTestRule.onNodeWithTag("diagnostics.report.code").assertDoesNotExist()
        composeTestRule.onNodeWithText("Stored reports: 0").assertIsDisplayed()

        composeTestRule.onNodeWithTag("diagnostics.back").performClick()
        assertEquals(1, backCalls)
    }

    private fun report(code: String) = DiagnosticEvent(
        kind = DiagnosticEvent.Kind.NON_FATAL,
        code = code,
        stage = DiagnosticEvent.Stage.PARSE,
        messageKey = "parse.failed",
        stackTrace = "at Parser.kt:42",
        timestamp = 1L,
        appVersion = "1.0"
    )

    private class FakeCrashReporter(initial: List<DiagnosticEvent>) : CrashReporter {
        private val events = initial.toMutableList()

        override fun initialize(appVersion: String) = Unit
        override fun recordNonFatal(event: DiagnosticEvent) {
            events += event
        }

        override fun recordFatal(event: DiagnosticEvent) {
            events += event
        }

        override fun reports(): List<DiagnosticEvent> = events.toList()
        override fun clear() {
            events.clear()
        }

        override fun exportReport(destination: ReportDestination): Boolean {
            events.forEach { destination.writeLine("""{"code":"${it.code}"}""") }
            return true
        }
    }
}
