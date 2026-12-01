package com.tosin.docprocessor.domain.usecase

import com.tosin.docprocessor.data.draft.DraftRepository
import com.tosin.docprocessor.domain.draft.DocumentDraft
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import javax.inject.Inject

/** Persists an autosave draft with recovery metadata (WF-A31). */
class SaveDraftUseCase @Inject constructor(
    private val draftRepository: DraftRepository
) {
    suspend operator fun invoke(
        documentKey: String,
        document: ParsedDocument,
        sourceUri: String? = null,
        fileName: String? = null
    ) {
        val draft = DocumentDraft(
            id = documentKey,
            documentKey = documentKey,
            sourceUri = sourceUri ?: documentKey.takeIf {
                it.startsWith("content://") || it.startsWith("file://")
            },
            fileName = fileName?.ifBlank { null } ?: "draft",
            mimeType = "",
            sourceFormat = document.sourceFormat,
            modifiedAt = System.currentTimeMillis()
        )
        draftRepository.saveDraft(draft, document)
    }
}
