package com.tosin.docprocessor.ui.editor

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class EditorSaveActionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun saveButtonInvokesSaveWhenDocumentHasUri() {
        var clicks = 0
        composeTestRule.setContent {
            MaterialTheme {
                PreviewSaveAction(
                    isSaving = false,
                    isReadOnly = false,
                    hasDocumentUri = true,
                    onClick = { clicks++ }
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Save").assertIsEnabled().performClick()
        composeTestRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun saveButtonReadsSaveAsWhenDocumentHasNoUri() {
        composeTestRule.setContent {
            MaterialTheme {
                PreviewSaveAction(
                    isSaving = false,
                    isReadOnly = false,
                    hasDocumentUri = false,
                    onClick = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Save As").assertIsEnabled()
    }

    @Test
    fun saveButtonIsDisabledWhileSaving() {
        composeTestRule.setContent {
            MaterialTheme {
                PreviewSaveAction(
                    isSaving = true,
                    isReadOnly = false,
                    hasDocumentUri = true,
                    onClick = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Save").assertIsNotEnabled()
    }

    @Test
    fun saveButtonIsDisabledForReadOnlyDocument() {
        composeTestRule.setContent {
            MaterialTheme {
                PreviewSaveAction(
                    isSaving = false,
                    isReadOnly = true,
                    hasDocumentUri = true,
                    onClick = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Save").assertIsNotEnabled()
    }
}
