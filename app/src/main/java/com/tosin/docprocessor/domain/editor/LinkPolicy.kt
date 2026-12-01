package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/**
 * Safety policy for hyperlinks rendered in the web view (WF-B19). Only
 * http(s) URLs may be opened, always through an explicit user action; other
 * schemes (file:, content:, javascript:) are never dispatched.
 */
object LinkPolicy {

    fun isOpenableHttpUrl(url: String?): Boolean {
        val trimmed = url?.trim().orEmpty()
        return trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
    }

    /** First openable external hyperlink target in a span list, if any. */
    fun firstOpenableUrl(spans: List<TextSpan>): String? =
        spans.firstNotNullOfOrNull { span -> openableTarget(span.hyperlink) }

    fun openableTarget(link: HyperlinkInfo?): String? =
        link?.address?.takeIf { isOpenableHttpUrl(it) }
}
