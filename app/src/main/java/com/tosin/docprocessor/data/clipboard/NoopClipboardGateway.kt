package com.tosin.docprocessor.data.clipboard

import com.tosin.docprocessor.domain.editor.SelectionSerializer

/** Default [ClipboardGateway] for tests and contexts without a clipboard. */
object NoopClipboardGateway : ClipboardGateway {
    override fun setSelection(payload: SelectionSerializer.ClipboardPayload) = Unit
    override fun read(): ClipboardContent? = null
    override fun plainText(): String? = null
    override fun htmlText(): String? = null
}
