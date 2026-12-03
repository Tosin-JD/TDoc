package com.tosin.docprocessor.domain.model.layout

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.StableNodeId

/**
 * Stable, derived identity of one laid-out page (P4-T12).
 *
 * Unlike [PageModel.stableKey] (a content hash used for compose keys) and
 * [PageModel.index] (presentation order), this identifies the page by the
 * document revision, section, model positions it starts/ends at, and the
 * header/footer variant it was laid out for. Page indices remain navigation
 * state; layout fragments carry model positions instead.
 *
 * All fields except [documentRevision] and [variantKey] are best-effort:
 * they are null when the paginator did not expose the underlying block
 * identity (e.g. empty pages or non-body fragments).
 */
data class LayoutPageId(
    val documentRevision: DocumentRevision,
    /** Stable id of the section-break block owning this page, when known. */
    val sectionId: StableNodeId?,
    /** Zero-based section index mirroring [PageModel.sectionIndex]. */
    val sectionIndex: Int,
    /** Model position of the first body fragment on the page. */
    val startPosition: DocumentPosition?,
    /** Model position just past the last body fragment on the page. */
    val endPosition: DocumentPosition?,
    /** Header/footer variant key (`body`, `first`, `even`, …). */
    val variantKey: String
)
