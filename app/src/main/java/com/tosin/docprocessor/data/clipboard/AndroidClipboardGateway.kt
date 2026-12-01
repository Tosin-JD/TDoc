package com.tosin.docprocessor.data.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.tosin.docprocessor.domain.editor.SelectionSerializer
import com.tosin.docprocessor.domain.editor.SpanCodec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [ClipboardGateway] backed by the framework [ClipboardManager] (WF-C14/C16).
 *
 * Rich copies use [ClipData.newHtmlText], which stores the styled HTML in the
 * clip's `text/html` representation while [ClipData.getText] still returns the
 * plain-text fallback — so plain-text targets keep working. The TDoc-native
 * JSON payload ([SpanCodec]) rides in the clip description extras under
 * [SpanCodec.CLIP_MIME] so copy→paste inside TDoc is lossless.
 */
@Singleton
class AndroidClipboardGateway @Inject constructor(
    private val context: Context
) : ClipboardGateway {

    private val clipboard: ClipboardManager?
        get() = context.getSystemService(ClipboardManager::class.java)

    override fun setSelection(payload: SelectionSerializer.ClipboardPayload) {
        val manager = clipboard ?: return
        // newHtmlText stores text/plain + text/html; the TDoc-native JSON
        // payload rides as a second clip item so copy→paste inside TDoc is
        // lossless while other apps keep seeing a normal rich-text clip.
        val clip = ClipData.newHtmlText("TDoc selection", payload.plainText, payload.html)
        runCatching { SpanCodec.encode(payload) }.getOrNull()
            ?.let { clip.addItem(ClipData.Item(it)) }
        manager.setPrimaryClip(clip)
    }

    override fun read(): ClipboardContent? {
        val clip = clipboard?.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        val item = clip.getItemAt(0)
        // Item 1 (when present) is the TDoc-native payload written by
        // setSelection; ignore it for plain/html reads.
        val tdoc = if (clip.itemCount > 1) {
            clip.getItemAt(1).coerceToText(context)?.toString()
        } else {
            null
        }
        return ClipboardContent(
            plainText = item.coerceToText(context)?.toString(),
            html = item.htmlText?.takeIf { it.isNotBlank() },
            tdocPayload = tdoc
        )
    }

    override fun plainText(): String? =
        clipboard?.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(context)?.toString()

    override fun htmlText(): String? {
        val clip = clipboard?.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        // ClipData.Item.htmlText (API 16+) reads EXTRA_HTML_TEXT.
        return clip.getItemAt(0).htmlText?.takeIf { it.isNotBlank() }
    }
}
