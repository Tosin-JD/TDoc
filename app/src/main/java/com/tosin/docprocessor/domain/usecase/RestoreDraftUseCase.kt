package com.tosin.docprocessor.domain.usecase

import com.tosin.docprocessor.data.draft.DraftRepository
import com.tosin.docprocessor.domain.document.ParseResult
import javax.inject.Inject

/** Loads a draft payload for restore into the editor (WF-A31). */
class RestoreDraftUseCase @Inject constructor(
    private val draftRepository: DraftRepository
) {
    suspend operator fun invoke(documentKey: String): ParseResult? =
        draftRepository.loadDraftResult(documentKey)
}
