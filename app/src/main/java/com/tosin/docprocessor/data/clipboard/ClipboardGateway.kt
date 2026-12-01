package com.tosin.docprocessor.data.clipboard

import com.tosin.docprocessor.domain.editor.SelectionSerializer

/**
 * Clipboard access for rich selections (WF-C14). Abstracted so the editor
 * layer never touches [android.content.ClipboardManager] directly and unit
 * tests can substitute a fake.
 */
interface ClipboardGateway {

    /**
     * Writes [payload] to the clipboard: plain text plus an HTML
     * representation (`text/html` clip item) and a TDoc-native payload when
     * the platform supports it.
     */
    fun setSelection(payload: SelectionSerializer.ClipboardPayload)

    /** Reads the current clipboard contents relevant to paste (WF-C16). */
    fun read(): ClipboardContent?

    /** Plain text currently on the clipboard, or null. */
    fun plainText(): String?

    /** HTML currently on the clipboard (`text/html` / EXTRA_HTML_TEXT), or null. */
    fun htmlText(): String?
}
