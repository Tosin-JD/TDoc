package com.tosin.docprocessor.domain.formatting

import com.tosin.docprocessor.core.color.DocumentTextColorResolver

/**
 * Shared colour normalization for character formatting (WF-D9).
 *
 * Renderers may contrast-correct a colour for display, but the stored model
 * value remains the authored value. This policy only canonicalizes input.
 */
object CharacterColorPolicy {

    fun normalize(source: String?): String? {
        val raw = source?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (raw.equals("auto", true) || raw.equals("transparent", true)) return null
        return DocumentTextColorResolver.normalizeToHex(raw) ?: raw
    }

    fun isAutomatic(source: String?): Boolean = source.isNullOrBlank() ||
            source.trim().equals("auto", true) || source.trim().equals("transparent", true)

    fun normalizeThemeReference(theme: String?, tint: String?, shade: String?): Triple<String?, String?, String?> =
        Triple(
            theme?.trim()?.takeIf { it.isNotEmpty() },
            tint?.trim()?.takeIf { it.isNotEmpty() },
            shade?.trim()?.takeIf { it.isNotEmpty() }
        )
}
