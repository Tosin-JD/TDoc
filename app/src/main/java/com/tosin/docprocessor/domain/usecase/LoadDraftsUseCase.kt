package com.tosin.docprocessor.domain.usecase

import com.tosin.docprocessor.data.draft.DraftRepository
import com.tosin.docprocessor.domain.draft.DraftRecoveryPolicy
import com.tosin.docprocessor.domain.draft.DocumentDraft
import javax.inject.Inject

/**
 * Lists recoverable drafts on app start (WF-A31). Expired drafts are removed
 * as a side effect of listing.
 */
class LoadDraftsUseCase @Inject constructor(
    private val draftRepository: DraftRepository
) {
    suspend operator fun invoke(): List<DocumentDraft> {
        draftRepository.cleanupOldDrafts(DraftRecoveryPolicy.MAX_DRAFT_AGE_MS)
        return draftRepository.listDrafts()
            .filter(DraftRecoveryPolicy::isDraftRecoverable)
    }
}
