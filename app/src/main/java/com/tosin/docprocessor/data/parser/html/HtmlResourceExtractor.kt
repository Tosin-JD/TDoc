package com.tosin.docprocessor.data.parser.html

import java.util.Base64

/**
 * Decodes `data:` URIs embedded in HTML (`<img src="data:…">`, CSS-free
 * attributes). Only self-contained payloads are supported: remote `http(s)`
 * and relative URLs can never resolve from a `content://` document, so the
 * mapper turns them into placeholders instead — the parser performs no
 * network access.
 */
object HtmlResourceExtractor {

    data class EmbeddedImage(
        val mimeType: String,
        val bytes: ByteArray
    )

    /**
     * Parses `data:[<mediatype>][;base64],<data>` into bytes. Returns null for
     * non-data URIs, malformed payloads, and non-image media types.
     */
    fun parseImageDataUri(src: String): EmbeddedImage? {
        if (!src.startsWith("data:", ignoreCase = true)) return null
        val comma = src.indexOf(',')
        if (comma < 0) return null
        val meta = src.substring(5, comma)
        val payload = src.substring(comma + 1)
        if (payload.isEmpty()) return null

        val params = meta.split(';').map { it.trim() }
        val isBase64 = params.any { it.equals("base64", ignoreCase = true) }
        val mimeType = params.firstOrNull { it.contains('/') }
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
            ?: return null
        if (!mimeType.startsWith("image/")) return null

        val bytes = runCatching {
            if (isBase64) {
                Base64.getMimeDecoder().decode(payload)
            } else {
                percentDecode(payload).toByteArray(Charsets.UTF_8)
            }
        }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        return EmbeddedImage(mimeType, bytes)
    }

    /** Percent-decodes a data-URI payload. '+' is literal here (not a space). */
    private fun percentDecode(payload: String): String {
        val out = StringBuilder(payload.length)
        var i = 0
        while (i < payload.length) {
            val c = payload[i]
            if (c == '%' && i + 2 < payload.length) {
                val hex = payload.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) {
                    out.append(hex.toChar())
                    i += 3
                    continue
                }
            }
            out.append(c)
            i++
        }
        return out.toString()
    }
}
