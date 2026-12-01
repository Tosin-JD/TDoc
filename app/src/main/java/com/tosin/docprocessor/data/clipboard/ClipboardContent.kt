package com.tosin.docprocessor.data.clipboard

/** Raw clipboard contents relevant to paste (WF-C16/C18). */
data class ClipboardContent(
    val plainText: String?,
    val html: String?,
    /** TDoc-native payload JSON ([com.tosin.docprocessor.domain.editor.SpanCodec.CLIP_MIME]). */
    val tdocPayload: String?
) {
    val hasRichContent: Boolean
        get() = !tdocPayload.isNullOrBlank() || !html.isNullOrBlank()
}
