package com.tosin.docprocessor.domain.usecase

import com.tosin.docprocessor.data.draft.DraftRepository
import javax.inject.Inject

/** Deletes a draft after explicit discard or successful save (WF-A31). */
class DiscardDraftUseCase @Inject constructor(
    private val draftRepository: DraftRepository
) {
    suspend operator fun invoke(documentKey: String) {
        draftRepository.deleteDraft(documentKey)
    }
}
