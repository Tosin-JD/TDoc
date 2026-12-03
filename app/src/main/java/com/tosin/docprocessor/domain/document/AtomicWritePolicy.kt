package com.tosin.docprocessor.domain.document

/**
 * Decides how a save should reach a document provider (WF-A27).
 *
 * "Atomic" means the user never observes a half-written file: the new bytes are
 * staged beside the target and swapped in only after they are fully written.
 *
 * - [SiblingStageAndSwap] is the strong path used when the provider supports
 *   `DocumentsContract.createDocument`/`renameDocument`/`deleteDocument` in the
 *   document's parent folder.
 * - [TruncateInPlace] is the fallback for providers that cannot create
 *   siblings (some cloud/third-party providers). Bytes are still generated and
 *   validated in memory first, so a writer failure never truncates the
 *   original; only the final write is non-atomic.
 * - [Reject] refuses when the caller cannot even open a writable stream.
 */
object AtomicWritePolicy {

    enum class Strategy { SIBLING_STAGE_AND_SWAP, TRUNCATE_IN_PLACE, REJECT }

    /**
     * @param siblingStagingSupported whether a staged sibling could be created
     * @param hasWritableStream whether the target itself can be opened for write
     */
    fun chooseStrategy(
        siblingStagingSupported: Boolean,
        hasWritableStream: Boolean
    ): Strategy = when {
        siblingStagingSupported -> Strategy.SIBLING_STAGE_AND_SWAP
        hasWritableStream -> Strategy.TRUNCATE_IN_PLACE
        else -> Strategy.REJECT
    }

    /** True when the chosen strategy can only be described as best-effort. */
    fun isBestEffort(strategy: Strategy): Boolean = strategy == Strategy.TRUNCATE_IN_PLACE

    /** Warning surfaced when a save had to fall back (null when strong). */
    fun warningFor(strategy: Strategy): String? = when (strategy) {
        Strategy.SIBLING_STAGE_AND_SWAP -> null
        Strategy.TRUNCATE_IN_PLACE ->
            "This location cannot replace files atomically; the document was written directly."
        Strategy.REJECT -> "This location cannot be written to."
    }

    /** Outcome of one save, so callers can tell the user about a fallback. */
    data class Report(val strategy: Strategy) {
        val wasAtomic: Boolean get() = strategy == Strategy.SIBLING_STAGE_AND_SWAP
        val warning: String? get() = warningFor(strategy)
    }
}
