package com.tosin.docprocessor.ui.home

import android.net.Uri
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.domain.document.CopyDocumentPolicy
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.document.MoveDocumentPolicy
import com.tosin.docprocessor.domain.document.MoveResult
import com.tosin.docprocessor.domain.document.RenameDocumentPolicy
import com.tosin.docprocessor.domain.document.RenameResult
import com.tosin.docprocessor.domain.home.StarredDocumentPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Home's recents file commands, extracted from [HomeViewModel].
 *
 * The ViewModel keeps the state flows and exposes one-line forwarders; every
 * SAF operation and its user-facing message lives here. [resolvedDocuments]
 * is read lazily so validation sees the current recents snapshot.
 */
class HomeFileCommands(
    private val recentFileDao: RecentFileDao,
    private val homePreferences: HomePreferences,
    private val documentRepository: DocumentRepository,
    private val scope: CoroutineScope,
    private val emit: suspend (String) -> Unit,
    private val resolvedDocuments: () -> List<HomeDocumentItem>
) {
    /** Toggles a recent's starred flag in preferences. */
    fun toggleStarred(uri: String) {
        homePreferences.starredUris = StarredDocumentPolicy.toggleStarredUri(
            homePreferences.starredUris, uri
        )
    }

    /**
     * Removes the recent METADATA only — the document file is never touched.
     * The starred flag is cleared explicitly (the pruning observer would catch
     * it too, but only after the DAO emits).
     */
    fun removeRecentFile(uri: String) {
        scope.launch {
            runCatching { recentFileDao.deleteFile(uri) }
                .onSuccess {
                    homePreferences.starredUris = StarredDocumentPolicy.removeStarredUri(
                        homePreferences.starredUris, uri
                    )
                    emit("Removed from recents")
                }
                .onFailure {
                    emit("Couldn't remove from recents. Try again.")
                }
        }
    }

    /**
     * Rename a recent through SAF (WF-A21). The recents row and starred flag
     * are re-keyed to the provider-returned URI.
     */
    fun renameRecentFile(oldUri: Uri, newName: String) {
        when (val result = RenameDocumentPolicy.validateFileName(newName)) {
            is RenameResult.Error -> {
                scope.launch { emit(result.message) }
                return
            }
            is RenameResult.Success -> {
                scope.launch {
                    runCatching {
                        val item = resolvedDocuments().firstOrNull { it.uri == oldUri.toString() }
                        val newUri = documentRepository.renameDocument(oldUri, result.name)
                        val fileName = documentRepository.getFileName(newUri).ifBlank { result.name }
                        recentFileDao.updateFile(
                            oldUri.toString(),
                            RecentFile(
                                uri = newUri.toString(),
                                fileName = fileName,
                                mimeType = item?.mimeType?.takeIf { it.isNotBlank() }
                                    ?: documentRepository.getMimeType(newUri).orEmpty(),
                                fileSize = item?.sizeBytes?.takeIf { it > 0 }
                                    ?: documentRepository.getFileSize(newUri),
                                lastAccessed = item?.lastOpened ?: System.currentTimeMillis()
                            )
                        )
                        homePreferences.starredUris = StarredDocumentPolicy.replaceStarredUri(
                            homePreferences.starredUris, oldUri.toString(), newUri.toString()
                        )
                        "Renamed to $fileName"
                    }.onSuccess { emit(it) }
                        .onFailure { emit("Rename failed: ${it.localizedMessage}") }
                }
            }
        }
    }

    /**
     * Byte-copy a recent to a `CreateDocument`-picked URI (WF-A22). The copy is
     * added to recents; the original row is untouched.
     */
    fun copyRecentFile(sourceUri: Uri, sourceName: String, sourceMimeType: String, destUri: Uri) {
        scope.launch {
            runCatching {
                documentRepository.copyDocument(sourceUri, destUri)
                val fileName = documentRepository.getFileName(destUri)
                recentFileDao.insertFile(
                    RecentFile(
                        uri = destUri.toString(),
                        fileName = fileName.ifBlank { CopyDocumentPolicy.suggestCopyName(sourceName) },
                        mimeType = documentRepository.getMimeType(destUri)
                            ?: CopyDocumentPolicy.resolveCopyMime(sourceMimeType, sourceName),
                        fileSize = documentRepository.getFileSize(destUri)
                    )
                )
                "Copy created"
            }.onSuccess { emit(it) }
                .onFailure { emit("Copy failed: ${it.localizedMessage}") }
        }
    }

    /**
     * Move a recent into a SAF tree picked via OpenDocumentTree (WF-A23).
     * Providers without move support surface their error — no silent
     * copy+delete fallback.
     */
    fun moveRecentFile(oldUri: Uri, destinationTreeUri: Uri) {
        when (val result = MoveDocumentPolicy.validateMove(oldUri.toString(), destinationTreeUri.toString())) {
            is MoveResult.Error -> {
                scope.launch { emit(result.message) }
                return
            }
            MoveResult.Success -> Unit
        }
        scope.launch {
            runCatching {
                val item = resolvedDocuments().firstOrNull { it.uri == oldUri.toString() }
                val newUri = documentRepository.moveDocument(oldUri, destinationTreeUri)
                val fileName = documentRepository.getFileName(newUri)
                recentFileDao.updateFile(
                    oldUri.toString(),
                    RecentFile(
                        uri = newUri.toString(),
                        fileName = fileName.ifBlank { item?.name.orEmpty() },
                        mimeType = item?.mimeType?.takeIf { it.isNotBlank() }
                            ?: documentRepository.getMimeType(newUri).orEmpty(),
                        fileSize = item?.sizeBytes?.takeIf { it > 0 }
                            ?: documentRepository.getFileSize(newUri),
                        lastAccessed = item?.lastOpened ?: System.currentTimeMillis()
                    )
                )
                homePreferences.starredUris = StarredDocumentPolicy.replaceStarredUri(
                    homePreferences.starredUris, oldUri.toString(), newUri.toString()
                )
                "Moved to $fileName"
            }.onSuccess { emit(it) }
                .onFailure { emit("Move failed: ${it.localizedMessage}") }
        }
    }

    /**
     * Export a recent into a SAF tree (WF-A24). SAME_FORMAT streams bytes
     * verbatim; explicit targets re-encode through the matching writer. The
     * export is added to recents.
     */
    fun exportRecentFile(
        sourceUri: Uri,
        sourceName: String,
        sourceMimeType: String,
        treeUri: Uri,
        choice: ExportDocumentPolicy.ExportChoice
    ) {
        scope.launch {
            runCatching {
                val target = choice.toTarget()
                val destName = ExportDocumentPolicy.suggestExportName(sourceName, target)
                val destMime = target?.mimeType
                    ?: CopyDocumentPolicy.resolveCopyMime(sourceMimeType, sourceName)
                val destUri = documentRepository.createDocumentInTree(treeUri, destName, destMime)
                    ?: throw IllegalStateException("Could not create \"$destName\" in the selected folder")
                if (ExportDocumentPolicy.shouldByteCopy(choice)) {
                    documentRepository.copyDocument(sourceUri, destUri)
                } else {
                    val parsed = documentRepository.readDocumentFromUri(sourceUri).document
                    documentRepository.saveDocumentToUri(destUri, parsed)
                }
                val fileName = documentRepository.getFileName(destUri).ifBlank { destName }
                recentFileDao.insertFile(
                    RecentFile(
                        uri = destUri.toString(),
                        fileName = fileName,
                        mimeType = documentRepository.getMimeType(destUri) ?: destMime,
                        fileSize = documentRepository.getFileSize(destUri)
                    )
                )
                "Exported: $fileName"
            }.onSuccess { emit(it) }
                .onFailure { emit("Export failed: ${it.localizedMessage}") }
        }
    }
}
