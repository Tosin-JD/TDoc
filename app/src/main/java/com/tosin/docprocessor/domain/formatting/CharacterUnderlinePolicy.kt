package com.tosin.docprocessor.domain.formatting

import com.tosin.docprocessor.domain.document.model.style.UnderlineKind

/**
 * Normalizes underline metadata for renderers and writers (WF-D3/D4).
 *
 * The model keeps the authored [UnderlineKind]; render targets may only be
 * able to approximate it. This policy is the single place that decides what
 * is "present" and how each kind maps to a concrete output vocabulary.
 */
object CharacterUnderlinePolicy {

    fun effective(kind: UnderlineKind?, legacyUnderline: Boolean): UnderlineKind =
        kind ?: if (legacyUnderline) UnderlineKind.SINGLE else UnderlineKind.NONE

    fun isPresent(kind: UnderlineKind?, legacyUnderline: Boolean): Boolean =
        effective(kind, legacyUnderline) != UnderlineKind.NONE

    /** OOXML `w:u/@w:val` values; null means no underline element should be emitted. */
    fun toDocxValue(kind: UnderlineKind): String? = when (kind) {
        UnderlineKind.NONE -> "none"
        UnderlineKind.SINGLE -> "single"
        UnderlineKind.DOUBLE -> "double"
        UnderlineKind.DOTTED -> "dotted"
        UnderlineKind.DASHED -> "dash"
        UnderlineKind.WAVE -> "wave"
        UnderlineKind.WAVY_DOUBLE -> "wavyDouble"
    }

    /** ODF `style:text-underline-style` approximation. */
    fun toOdfStyle(kind: UnderlineKind): String? = when (kind) {
        UnderlineKind.NONE -> "none"
        UnderlineKind.SINGLE -> "solid"
        UnderlineKind.DOUBLE -> "double"
        UnderlineKind.DOTTED -> "dotted"
        UnderlineKind.DASHED -> "dash"
        UnderlineKind.WAVE -> "wave"
        // ODF has no double-wave; approximate with the double rule.
        UnderlineKind.WAVY_DOUBLE -> "double"
    }

    /** RTF control word for the style portion of underline. */
    fun toRtfControl(kind: UnderlineKind): String? = when (kind) {
        UnderlineKind.NONE -> "\\ulnone"
        UnderlineKind.SINGLE -> "\\ul"
        UnderlineKind.DOUBLE -> "\\uldb"
        UnderlineKind.DOTTED -> "\\uldot"
        UnderlineKind.DASHED -> "\\uldash"
        UnderlineKind.WAVE -> "\\ulwave"
        // RTF has no double-wave; approximate with the wave rule.
        UnderlineKind.WAVY_DOUBLE -> "\\ulwave"
    }

    /** CSS `text-decoration-style` approximation. */
    fun toCssStyle(kind: UnderlineKind): String? = when (kind) {
        UnderlineKind.NONE -> null
        UnderlineKind.SINGLE -> "solid"
        UnderlineKind.DOUBLE -> "double"
        UnderlineKind.DOTTED -> "dotted"
        UnderlineKind.DASHED -> "dashed"
        UnderlineKind.WAVE -> "wavy"
        // CSS cannot express a double wave; keep the wave style.
        UnderlineKind.WAVY_DOUBLE -> "wavy"
    }
}
