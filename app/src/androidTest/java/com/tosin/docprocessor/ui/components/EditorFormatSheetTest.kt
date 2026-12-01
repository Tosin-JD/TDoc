package com.tosin.docprocessor.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** WF-U12: Save As / Export format pickers expose every supported format. */
class EditorFormatSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun saveAsSheetReportsTheSelectedOutputTarget() {
        var selected: DocumentOutputTarget? = null
        composeTestRule.setContent {
            MaterialTheme {
                SaveAsFormatSheet(
                    onSelect = { selected = it },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Save as type").assertIsDisplayed()
        composeTestRule.onNodeWithText("Word document (.docx)").performClick()
        composeTestRule.runOnIdle { assertEquals(DocumentOutputTarget.DOCX, selected) }
        composeTestRule.onNodeWithText("For PDF output use “Export as PDF” in the document menu.").assertIsDisplayed()
    }

    @Test
    fun exportSheetReportsTheSelectedExportChoice() {
        var selected: ExportDocumentPolicy.ExportChoice? = null
        composeTestRule.setContent {
            MaterialTheme {
                ExportFormatSheet(
                    onSelect = { selected = it },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Export as").assertIsDisplayed()
        composeTestRule.onNodeWithText("Web page (.html)").performClick()
        composeTestRule.runOnIdle {
            assertEquals(ExportDocumentPolicy.ExportChoice.HTML, selected)
        }
    }
}
