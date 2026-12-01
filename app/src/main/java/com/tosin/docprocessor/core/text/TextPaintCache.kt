package com.tosin.docprocessor.core.text

import android.graphics.Paint
import android.text.TextPaint
import androidx.annotation.WorkerThread
import java.util.Locale

/**
 * Cache key for TextPaint instances.
 *
 * Every field that affects text layout must be represented here; otherwise two
 * differently styled runs could share a cached [StaticLayout].
 */
data class TextPaintKey(
    val typefaceName: String? = null,
    val sizePx: Float = 0f,
    val style: Int = 0,
    val letterSpacing: Float = 0f,
    val skewX: Float = 0f,
    val flags: Int = 0,
    val colorArgb: Int = DEFAULT_COLOR_ARGB,
    val localeTag: String = ""
) {
    companion object {
        const val DEFAULT_COLOR_ARGB: Int = 0xFF000000.toInt()
    }
}

/** Captures every layout-relevant property of [this] paint into a cache key. */
fun TextPaint.toTextPaintKey(
    typefaceName: String? = null,
    localeTag: String = Locale.getDefault().toLanguageTag()
): TextPaintKey = TextPaintKey(
    typefaceName = typefaceName,
    sizePx = textSize,
    style = typeface?.style ?: 0,
    letterSpacing = letterSpacing,
    skewX = textSkewX,
    flags = flags,
    colorArgb = color,
    localeTag = localeTag
)

/**
 * Caches TextPaint instances for efficient reuse. The cache is bounded because
 * a long document can introduce many distinct run styles.
 */
class TextPaintCache(
    private val typefaceResolver: TypefaceResolver,
    maxEntries: Int = DEFAULT_MAX_ENTRIES
) {
    private val cache = BoundedLruCache<TextPaintKey, TextPaint>(maxEntries)

    @WorkerThread
    fun getPaint(key: TextPaintKey): TextPaint = cache.getOrPut(key) { createPaint(key) }

    private fun createPaint(key: TextPaintKey): TextPaint = TextPaint(
        Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG
    ).apply {
        textSize = key.sizePx
        typeface = typefaceResolver.resolve(key.typefaceName, key.style)
        color = key.colorArgb
        letterSpacing = key.letterSpacing
        textSkewX = key.skewX
        flags = key.flags
        if (key.localeTag.isNotBlank()) {
            textLocale = Locale.forLanguageTag(key.localeTag)
        }
    }

    fun clear() = cache.clear()

    fun size(): Int = cache.size()

    companion object {
        const val DEFAULT_MAX_ENTRIES = 64
    }
}
