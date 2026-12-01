package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.domain.document.model.NoteKind

/**
 * Per-adapter session state shared by the legacy projectors. One instance lives
 * for the lifetime of the owning adapter, exactly as the old private fields did.
 */
internal class LegacyProjectionContext {

    /**
     * Display numbers for note references, keyed by (domain kind, referenceId),
     * assigned in first-appearance order per note kind (WF-L13/L14). Recomputed
     * by every public entry point.
     */
    var noteDisplayNumbers: Map<Pair<NoteKind, String>, String> = emptyMap()

    /**
     * When true, fields project their instruction text instead of the cached
     * result (WF-L4 "show field codes"). Only `adapt(...)` writes this flag;
     * it deliberately persists into later `adaptBlocks(...)`/`storySpans(...)`
     * calls.
     */
    var showFieldCodes: Boolean = false
}
