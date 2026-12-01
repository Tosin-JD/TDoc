package com.tosin.docprocessor.domain.typography

/**
 * Ordered font fallback chains per script (WF-D33).
 *
 * The primary document font always comes first; these chains append the
 * generic buckets Android/Compose resolve through their per-glyph fallback.
 * Bundled metric-compatible keys ([FontFamilyKey.CARLITO] etc.) are included
 * where they provide better Latin metrics, but script coverage itself is
 * delegated to the platform — no manual glyph substitution ever occurs.
 */
object FontFallbackPolicy {

    fun chainFor(script: ScriptClassifier.Script): List<FontFamilyKey> = when (script) {
        ScriptClassifier.Script.CJK -> listOf(
            FontFamilyKey.SERIF, FontFamilyKey.SANS_SERIF, FontFamilyKey.DEFAULT
        )

        ScriptClassifier.Script.HIRAGANA_KATAKANA -> listOf(
            FontFamilyKey.SANS_SERIF, FontFamilyKey.DEFAULT
        )

        ScriptClassifier.Script.HANGUL -> listOf(
            FontFamilyKey.SANS_SERIF, FontFamilyKey.DEFAULT
        )

        ScriptClassifier.Script.ARABIC, ScriptClassifier.Script.HEBREW -> listOf(
            FontFamilyKey.SANS_SERIF, FontFamilyKey.SERIF, FontFamilyKey.DEFAULT
        )

        ScriptClassifier.Script.DEVANAGARI, ScriptClassifier.Script.THAI -> listOf(
            FontFamilyKey.SANS_SERIF, FontFamilyKey.DEFAULT
        )

        ScriptClassifier.Script.EMOJI -> listOf(FontFamilyKey.DEFAULT)
        ScriptClassifier.Script.SYMBOL -> listOf(
            FontFamilyKey.SANS_SERIF, FontFamilyKey.SYMBOL_FALLBACK
        )

        ScriptClassifier.Script.CYRILLIC, ScriptClassifier.Script.GREEK,
        ScriptClassifier.Script.LATIN -> listOf(
            FontFamilyKey.SANS_SERIF, FontFamilyKey.SERIF, FontFamilyKey.DEFAULT
        )

        ScriptClassifier.Script.OTHER -> listOf(FontFamilyKey.DEFAULT)
    }

    /** Primary key + script fallbacks for a document font name and sample text. */
    fun resolveChain(
        resolver: FontFamilyResolver,
        fontName: String?,
        sampleText: String? = null
    ): List<FontFamilyKey> {
        val primary = resolver.resolve(fontName)
        val script = sampleText?.let(ScriptClassifier::dominantScript)
            ?: ScriptClassifier.Script.LATIN
        return (listOf(primary) + chainFor(script)).distinct()
    }
}
