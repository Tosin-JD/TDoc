package com.tosin.docprocessor.domain.model

/**
 * Immutable block consumed by pagination and rendering (TODO2 Phase 1).
 *
 * [DocumentElement] is the parser/writer-facing sealed hierarchy; every
 * element implements this interface, so layout and canvas rendering can depend
 * on the stable block contract without knowing about parser-specific details.
 * All implementations are immutable (`val` properties only).
 */
sealed interface DocumentBlock {
    val id: String
}
