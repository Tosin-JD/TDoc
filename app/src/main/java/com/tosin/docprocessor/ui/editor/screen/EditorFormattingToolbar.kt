package com.tosin.docprocessor.ui.editor.screen

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.editor.FormatTriState
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.formatting.CharacterValue
import com.tosin.docprocessor.domain.formatting.ListFormatKind
import com.tosin.docprocessor.domain.formatting.ParagraphFormat
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.ui.components.EditorToolbar
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.EditorViewModel

@Composable
internal fun EditorFormattingToolbar(
    uiState: EditorUiState,
    state: EditorScreenState,
    viewModel: EditorViewModel
) {
    if (uiState.editorMode == EditorMode.EDIT && !uiState.isFocusMode) {
        EditorToolbar(
            onBoldClick = {
                val f = uiState.characterFormat
                viewModel.applyCharacterFormat(
                    CharacterFormat(
                        bold = when (f?.bold) {
                            FormatTriState.ON -> false
                            else -> true
                        }
                    )
                )
            },
            onItalicClick = {
                val f = uiState.characterFormat
                viewModel.applyCharacterFormat(
                    CharacterFormat(
                        italic = when (f?.italic) {
                            FormatTriState.ON -> false
                            else -> true
                        }
                    )
                )
            },
            onUnderlineClick = {
                val f = uiState.characterFormat
                viewModel.applyCharacterFormat(
                    CharacterFormat(
                        underlineKind = when (f?.underline) {
                            FormatTriState.ON -> UnderlineKind.NONE
                            else -> UnderlineKind.SINGLE
                        }
                    )
                )
            },
            onStrikethroughClick = {
                val f = uiState.characterFormat
                viewModel.applyCharacterFormat(
                    CharacterFormat(
                        isStrikethrough = when (f?.strikethrough) {
                            FormatTriState.ON -> false
                            else -> true
                        }
                    )
                )
            },
            onFormatPainterClick = {
                if (uiState.formatPainterActive) viewModel.applyFormatPainter()
                else viewModel.activateFormatPainter()
            },
            onBulletListClick = {
                viewModel.createList(ListFormatKind.BULLET)
            },
            onNumberedListClick = {
                viewModel.createList(ListFormatKind.NUMBERED)
            },
            onListOptionsClick = { state.showListSheet = true },
            onParagraphFormatClick = { state.showParagraphSheet = true },
            onPictureFormatClick = { state.showInsertSheet = true },
            onIncreaseIndentClick = { viewModel.increaseIndent() },
            onDecreaseIndentClick = { viewModel.decreaseIndent() },
            canDecreaseIndent = uiState.paragraphFormat?.canIndentOut != false,
            onAlignmentClick = { alignment ->
                val mapped = when (alignment) {
                    "Left" -> ParagraphAlignment.START
                    "Center" -> ParagraphAlignment.CENTER
                    "Right" -> ParagraphAlignment.END
                    "Justify" -> ParagraphAlignment.JUSTIFIED
                    else -> ParagraphAlignment.START
                }
                viewModel.applyParagraphFormat(
                    ParagraphFormat(alignment = CharacterValue.Set(mapped))
                )
            },
            onFontFeaturesClick = { state.showFontSheet = true },
            boldActive = uiState.characterFormat?.bold == FormatTriState.ON,
            italicActive = uiState.characterFormat?.italic == FormatTriState.ON,
            underlineActive = uiState.characterFormat?.underline == FormatTriState.ON,
            strikethroughActive = uiState.characterFormat?.strikethrough == FormatTriState.ON,
            painterActive = uiState.formatPainterActive,
            bulletListActive = uiState.listFormat?.kind == ListFormatKind.BULLET,
            numberedListActive = uiState.listFormat?.kind == ListFormatKind.NUMBERED,
            // Single bottom inset: the keyboard when it is visible, the
            // navigation bar / cutout when it is not. Never both, so the
            // toolbar sits flush on the keyboard with no gap beneath it.
            modifier = Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
            )
        )
    }
}
