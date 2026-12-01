package com.tosin.docprocessor.domain.editor

/** How pasted content adopts (or ignores) source formatting (WF-C16/C17/C18). */
enum class PasteMode {
    /** Keep source character formatting (TDoc-native / HTML styles). */
    KEEP_SOURCE,

    /** Keep basic emphasis; adopt destination character props for the rest. */
    MERGE_FORMATTING,

    /** Insert unstyled text only (WF-C17). */
    PLAIN_TEXT
}
