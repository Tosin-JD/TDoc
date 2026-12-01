package com.tosin.docprocessor.ui.editor.screen

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.document.model.style.SectionBreakType
import com.tosin.docprocessor.domain.editor.DocumentBreakPolicy
import com.tosin.docprocessor.domain.model.ThemeMode
import com.tosin.docprocessor.domain.model.ViewMode
import com.tosin.docprocessor.ui.editor.ReferenceSheetKind

internal class EditorScreenState {
    var showMoreMenu by mutableStateOf(false)
    var showFontSheet by mutableStateOf(false)
    var showListSheet by mutableStateOf(false)
    var showParagraphSheet by mutableStateOf(false)
    var showDiagnostics by mutableStateOf(false)
    var showRenameDialog by mutableStateOf(false)
    var showInsertTableDialog by mutableStateOf(false)
    var showSaveAsSheet by mutableStateOf(false)
    var showExportSheet by mutableStateOf(false)
    var showNavigationPane by mutableStateOf(false)
    var showCompareSheet by mutableStateOf(false)
    var showHeadersFootersSheet by mutableStateOf(false)
    var showPageSetupSheet by mutableStateOf(false)
    var showPrintSheet by mutableStateOf(false)
    var showPdfSheet by mutableStateOf(false)
    var showInsertSheet by mutableStateOf(false)

    var pendingSaveAsTarget by mutableStateOf<DocumentOutputTarget?>(null)
    var pendingExportChoice by mutableStateOf<ExportDocumentPolicy.ExportChoice?>(null)
    var pendingMoveTreeUri by mutableStateOf<Uri?>(null)
    var pendingReplaceImageId by mutableStateOf<String?>(null)
}

@Composable
internal fun rememberEditorScreenState(): EditorScreenState = remember { EditorScreenState() }

internal data class EditorMenuActions(
    val onViewModeChange: (ViewMode) -> Unit,
    val onToggleSuggestChanges: () -> Unit,
    val onSetThemeMode: (ThemeMode) -> Unit,
    val onToggleStarred: () -> Unit,
    val onSaveClick: () -> Unit,
    val onSaveAsClick: () -> Unit,
    val onRenameClick: () -> Unit,
    val onMakeCopyClick: () -> Unit,
    val onMoveClick: () -> Unit,
    val onExportClick: () -> Unit,
    val onToggleFocusMode: () -> Unit,
    val onToggleFormattingMarks: () -> Unit,
    val onToggleGridlines: () -> Unit,
    val onToggleObjectHandles: () -> Unit,
    val onToggleRuler: () -> Unit,
    val onToggleNavigationPane: () -> Unit,
    val onInsertBreak: (DocumentBreakPolicy.BreakKind) -> Unit,
    val onHorizontalLineClick: () -> Unit,
    val onInsertSectionBreak: (SectionBreakType) -> Unit,
    val canInsertColumnBreak: Boolean,
    val onCompareClick: () -> Unit,
    val onCopySelectionClick: () -> Unit,
    val onCutSelectionClick: () -> Unit,
    val onHeadersFootersClick: () -> Unit,
    val onPageSetupClick: () -> Unit,
    val onPrintClick: () -> Unit,
    val onExportPdfClick: () -> Unit,
    val onUpdateAllFields: () -> Unit,
    val onOpenReferencesSheet: (ReferenceSheetKind) -> Unit,
    val onToggleFieldCodes: () -> Unit
)
