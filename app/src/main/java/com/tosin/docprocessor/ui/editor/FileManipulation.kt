package com.tosin.docprocessor.ui.editor

import android.net.Uri
import com.tosin.docprocessor.core.perf.StageTimer
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import com.tosin.docprocessor.domain.document.DocumentDiffPolicy
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.document.MoveDocumentPolicy
import com.tosin.docprocessor.domain.document.MoveResult
import com.tosin.docprocessor.domain.document.RenameDocumentPolicy
import com.tosin.docprocessor.domain.document.RenameResult
import com.tosin.docprocessor.domain.home.StarredDocumentPolicy
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.domain.document.model.SourceFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Renames, moves, copies, exports, and compares documents in place.
 */
class FileManipulation(
    private val session: EditorSession,
    private val homePreferences: HomePreferences
) {
    private val _comparison = MutableStateFlow<DocumentDiffPolicy.ComparisonResult?>(null)
    private val _comparisonName = MutableStateFlow<String?>(null)
    val comparison: StateFlow<DocumentDiffPolicy.ComparisonResult?> = _comparison.asStateFlow()
    val comparisonName: StateFlow<String?> = _comparisonName.asStateFlow()

    /** Loads [uri] and diffs it against the open document's body content. */
    fun compareWithDocument(uri: Uri) {
        session.scope.launch(Dispatchers.IO) {
            try {
                val other = StageTimer.measureSuspend(DiagnosticEvent.Stage.PARSE) {
                    session.documentRepository.readDocumentFromUri(uri)
                }
                val result = DocumentDiffPolicy.compare(session.documentElements, other.content)
                val name = runCatching { session.documentRepository.getFileName(uri) }
                    .getOrNull() ?: uri.lastPathSegment.orEmpty()
                _comparisonName.value = name
                _comparison.value = result
            } catch (e: Exception) {
                session.emit("Compare failed: ${e.localizedMessage}")
            }
        }
    }

    fun clearComparison() {
        _comparison.value = null
        _comparisonName.value = null
    }

    /**
     * Rename the open document through SAF (WF-A21). Recents, the starred set
     * and the editor's own URI all move to the provider-returned URI.
     */
    fun renameCurrentDocument(newName: String) {
        val uri = session.currentUri ?: run {
            session.emit("No document to rename.")
            return
        }
        when (val result = RenameDocumentPolicy.validateFileName(newName)) {
            is RenameResult.Error -> {
                session.emit(result.message)
                return
            }

            is RenameResult.Success -> renameTo(uri, result.name)
        }
    }

    private fun renameTo(uri: Uri, newName: String) {
        session.scope.launch(Dispatchers.IO) {
            try {
                val newUri = session.documentRepository.renameDocument(uri, newName)
                applyUriChange(uri, newUri)
                session.emit("Renamed to ${session.documentRepository.getFileName(newUri)}")
            } catch (e: Exception) {
                session.emit("Rename failed: ${e.localizedMessage}")
            }
        }
    }

    /** Move the open document into a SAF tree picked via OpenDocumentTree (WF-A23). */
    fun moveCurrentDocument(destinationTreeUri: Uri) {
        val uri = session.currentUri ?: run {
            session.emit("No document to move.")
            return
        }
        when (val result = MoveDocumentPolicy.validateMove(uri.toString(), destinationTreeUri.toString())) {
            is MoveResult.Error -> {
                session.emit(result.message)
                return
            }

            MoveResult.Success -> moveTo(uri, destinationTreeUri)
        }
    }

    private fun moveTo(uri: Uri, destinationTreeUri: Uri) {
        session.scope.launch(Dispatchers.IO) {
            try {
                val newUri = session.documentRepository.moveDocument(uri, destinationTreeUri)
                applyUriChange(uri, newUri)
                session.emit("Moved to ${session.documentRepository.getFileName(newUri)}")
            } catch (e: Exception) {
                session.emit("Move failed: ${e.localizedMessage}")
            }
        }
    }

    /**
     * Byte-copy the open document to [destUri] (WF-A22). The editor stays on
     * the original; the copy is added to recents.
     */
    fun copyCurrentDocument(destUri: Uri) {
        val uri = session.currentUri ?: run {
            session.emit("No document to copy.")
            return
        }
        session.scope.launch(Dispatchers.IO) {
            try {
                session.documentRepository.copyDocument(uri, destUri)
                val fileName = session.documentRepository.getFileName(destUri)
                session.recentFileDao.insertFile(
                    RecentFile(
                        uri = destUri.toString(),
                        fileName = fileName,
                        mimeType = session.documentRepository.getMimeType(destUri)
                            ?: MimeTypes.fromExtension(fileName.substringAfterLast('.', "")).orEmpty(),
                        fileSize = session.documentRepository.getFileSize(destUri)
                    )
                )
                session.emit("Copy created: $fileName")
            } catch (e: Exception) {
                session.emit("Copy failed: ${e.localizedMessage}")
            }
        }
    }

    /**
     * Export the open document into a SAF tree (WF-A24). [choice]
     * SAME_FORMAT streams bytes verbatim; explicit targets re-encode through
     * the matching writer. The editor stays on the original document.
     */
    fun exportCurrentDocument(treeUri: Uri, choice: ExportDocumentPolicy.ExportChoice) {
        val uri = session.currentUri ?: run {
            session.emit("No document to export.")
            return
        }
        session.scope.launch(Dispatchers.IO) {
            try {
                val target = choice.toTarget()
                val sourceName = session.documentRepository.getFileName(uri)
                val destName = ExportDocumentPolicy.suggestExportName(sourceName, target)
                val destMime = target?.mimeType
                    ?: session.documentRepository.getMimeType(uri)
                    ?: MimeTypes.fromExtension(sourceName.substringAfterLast('.', ""))
                    ?: MimeTypes.DOCX
                val destUri = session.documentRepository.createDocumentInTree(treeUri, destName, destMime)
                    ?: throw IllegalStateException("Could not create \"$destName\" in the selected folder")
                if (ExportDocumentPolicy.shouldByteCopy(choice)) {
                    session.documentRepository.copyDocument(uri, destUri)
                } else {
                    val exportDocument = session.richDocumentForExport()
                    session.documentRepository.saveDocumentToUri(destUri, exportDocument)
                }
                val fileName = session.documentRepository.getFileName(destUri).ifBlank { destName }
                session.recentFileDao.insertFile(
                    RecentFile(
                        uri = destUri.toString(),
                        fileName = fileName,
                        mimeType = session.documentRepository.getMimeType(destUri) ?: destMime,
                        fileSize = session.documentRepository.getFileSize(destUri)
                    )
                )
                session.emit("Exported: $fileName")
            } catch (e: Exception) {
                session.emit("Export failed: ${e.localizedMessage}")
            }
        }
    }

    /** Shared post-rename/move bookkeeping: editor URI, recents row, star. */
    private suspend fun applyUriChange(oldUri: Uri, newUri: Uri) {
        val fileName = session.documentRepository.getFileName(newUri)
        val mimeType = session.documentRepository.getMimeType(newUri)
            ?: mimeTypeFor(session.parsedDocument.sourceFormat)
        session.recentFileDao.updateFile(
            oldUri.toString(),
            RecentFile(
                uri = newUri.toString(),
                fileName = fileName.ifBlank { oldUri.lastPathSegment.orEmpty() },
                mimeType = mimeType,
                fileSize = session.documentRepository.getFileSize(newUri)
            )
        )
        homePreferences.starredUris = StarredDocumentPolicy.replaceStarredUri(
            homePreferences.starredUris, oldUri.toString(), newUri.toString()
        )
        withContext(Dispatchers.Main) {
            session.currentUri = newUri
            session.currentDocumentUri.value = newUri
            val renamed = (session._currentDocument.value ?: DocumentData())
                .copy(filename = fileName.ifBlank { session._currentDocument.value?.filename.orEmpty() })
            session._currentDocument.value = renamed
            session._uiState.value = session._uiState.value.copy(documentData = renamed)
        }
    }

    private fun mimeTypeFor(sourceFormat: SourceFormat): String = when (sourceFormat) {
        SourceFormat.DOCX -> MimeTypes.DOCX
        SourceFormat.ODT -> MimeTypes.ODT
        SourceFormat.DOC -> MimeTypes.DOC
        SourceFormat.PDF -> MimeTypes.PDF
        SourceFormat.RTF -> MimeTypes.RTF
        SourceFormat.HTML -> MimeTypes.HTML
        SourceFormat.TXT -> MimeTypes.PLAIN_TEXT
        SourceFormat.UNKNOWN -> ""
    }
}
