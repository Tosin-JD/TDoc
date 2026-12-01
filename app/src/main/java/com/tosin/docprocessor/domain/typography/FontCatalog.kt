package com.tosin.docprocessor.domain.typography

/**
 * Font picker catalog (WF-D22).
 *
 * Lists only fonts the app can actually resolve: every entry maps to a
 * [FontFamilyKey] the renderers already support, so nothing offered can fall
 * back to tofu by accident. CJK/complex-script names are included because the
 * resolver maps them to script-appropriate generic buckets and the platform
 * fallback chain supplies the glyphs.
 */
object FontCatalog {

    data class Entry(
        val displayName: String,
        val fontFamilyKey: FontFamilyKey,
        /** Representative sample rendered in the picker preview. */
        val sample: String = "The quick brown fox 0123456789",
        /** True for metric-compatible Office replacements. */
        val isMetricCompatible: Boolean = false,
        /** True when the font primarily targets a non-Latin script. */
        val isComplexScript: Boolean = false
    )

    const val DEFAULT_ENTRY_NAME = "Document default"

    val entries: List<Entry> = listOf(
        Entry(DEFAULT_ENTRY_NAME, FontFamilyKey.DEFAULT, "The quick brown fox 0123456789"),
        Entry("Calibri", FontFamilyKey.CARLITO, "The quick brown fox 0123456789", isMetricCompatible = true),
        Entry("Arial", FontFamilyKey.LIBERATION_SANS, "The quick brown fox 0123456789", isMetricCompatible = true),
        Entry(
            "Times New Roman",
            FontFamilyKey.LIBERATION_SERIF,
            "The quick brown fox 0123456789",
            isMetricCompatible = true
        ),
        Entry("Courier New", FontFamilyKey.DEJAVU_MONO, "The quick brown fox 0123456789", isMetricCompatible = true),
        Entry("Cambria", FontFamilyKey.SERIF, "The quick brown fox 0123456789"),
        Entry("Georgia", FontFamilyKey.SERIF, "The quick brown fox 0123456789"),
        Entry("Verdana", FontFamilyKey.SANS_SERIF, "The quick brown fox 0123456789"),
        Entry("Trebuchet MS", FontFamilyKey.SANS_SERIF, "The quick brown fox 0123456789"),
        Entry("Consolas", FontFamilyKey.MONOSPACE, "The quick brown fox 0123456789"),
        Entry("Comic Sans MS", FontFamilyKey.CURSIVE, "The quick brown fox 0123456789"),
        Entry("Microsoft YaHei", FontFamilyKey.SANS_SERIF, "你好世界 The quick brown fox", isComplexScript = true),
        Entry("SimSun", FontFamilyKey.SERIF, "你好世界 The quick brown fox", isComplexScript = true),
        Entry("Meiryo", FontFamilyKey.SANS_SERIF, "こんにちは The quick brown fox", isComplexScript = true),
        Entry("Malgun Gothic", FontFamilyKey.SANS_SERIF, "안녕하세요 The quick brown fox", isComplexScript = true),
        Entry("Noto Sans CJK", FontFamilyKey.SANS_SERIF, "你好世界 The quick brown fox", isComplexScript = true)
    )

    /** The document-font name to store for an entry (null = reset/default). */
    fun storedName(entry: Entry): String? =
        entry.fontFamilyKey.takeIf { it != FontFamilyKey.DEFAULT }?.let {
            when (it) {
                FontFamilyKey.CARLITO -> "Calibri"
                FontFamilyKey.LIBERATION_SANS -> "Arial"
                FontFamilyKey.LIBERATION_SERIF -> "Times New Roman"
                FontFamilyKey.DEJAVU_MONO -> "Courier New"
                else -> entry.displayName
            }
        }

    fun sortedEntries(): List<Entry> =
        entries.sortedWith(compareBy({ it.displayName == DEFAULT_ENTRY_NAME }, { it.displayName }))

    /** Matches a stored span font name back to a catalog entry, if any. */
    fun match(storedName: String?): Entry? {
        if (storedName.isNullOrBlank()) return entries.firstOrNull { it.fontFamilyKey == FontFamilyKey.DEFAULT }
        val resolver = FontFamilyResolver()
        val key = resolver.resolve(storedName)
        return entries.firstOrNull { it.fontFamilyKey == key && it.displayName != DEFAULT_ENTRY_NAME }
            ?: entries.firstOrNull { it.fontFamilyKey == FontFamilyKey.DEFAULT }
    }
}
