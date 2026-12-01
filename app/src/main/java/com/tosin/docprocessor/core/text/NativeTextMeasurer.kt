package com.tosin.docprocessor.core.text

import android.content.Context
import android.text.Layout
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.WorkerThread
import com.tosin.docprocessor.domain.pagination.UnitConverter

/**
 * Native Paint-based text measurer with bounded, keyed layout reuse.
 *
 * The measurer is the single source of truth for native text measurement and
 * layout building. All layout-affecting inputs are part of [LayoutKey], so a
 * cached layout can only be reused for byte-for-byte equivalent requests.
 */
class NativeTextMeasurer(
    private val context: Context,
    private val unitConverter: UnitConverter,
    private val typefaceResolver: TypefaceResolver = TypefaceResolver(context),
    maxLayoutEntries: Int = DEFAULT_MAX_LAYOUT_ENTRIES
) {
    private val paintCache = TextPaintCache(typefaceResolver)
    private val layoutCache = BoundedLruCache<LayoutKey, StaticLayout>(maxLayoutEntries)

    data class LayoutKey(
        val text: String,
        val paintKey: TextPaintKey,
        val widthPx: Int,
        val alignment: Int,
        val lineSpacingPx: Float,
        val lineSpacingMultiplier: Float,
        val justificationMode: Int,
        val firstLineIndentPx: Int,
        val restLineIndentPx: Int
    )

    @WorkerThread
    fun measureWidth(text: String, paintKey: TextPaintKey): Float =
        paintCache.getPaint(paintKey).measureText(text)

    @WorkerThread
    fun measureText(text: String, paintKey: TextPaintKey): Float = measureWidth(text, paintKey)

    @WorkerThread
    fun getTextBounds(text: String, paintKey: TextPaintKey): android.graphics.Rect {
        val bounds = android.graphics.Rect()
        paintCache.getPaint(paintKey).getTextBounds(text, 0, text.length, bounds)
        return bounds
    }

    /** Builds (or reuses) a StaticLayout for the fully specified request. */
    @WorkerThread
    fun buildStaticLayout(
        text: CharSequence,
        paintKey: TextPaintKey,
        widthPt: Float,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
        lineSpacingPx: Float = 0f,
        lineSpacingMultiplier: Float = 1f,
        justificationMode: Int = Layout.JUSTIFICATION_MODE_NONE,
        firstLineIndentPx: Int = 0,
        restLineIndentPx: Int = 0
    ): StaticLayout {
        val paint = paintCache.getPaint(paintKey)
        val widthPx = unitConverter.ptToPx(widthPt).toInt().coerceAtLeast(1)
        // Span styles cannot be safely flattened into a value key: custom
        // MetricAffectingSpan subclasses have no stable textual identity. Build
        // styled layouts fresh instead of risking a wrong-style cache hit.
        if (text is Spanned && text.getSpans(0, text.length, Any::class.java).isNotEmpty()) {
            return createLayout(
                text, paint, widthPx, alignment, lineSpacingPx, lineSpacingMultiplier,
                justificationMode, firstLineIndentPx, restLineIndentPx
            )
        }

        val key = LayoutKey(
            text = text.toString(),
            paintKey = paintKey,
            widthPx = widthPx,
            alignment = alignment.toKey(),
            lineSpacingPx = lineSpacingPx,
            lineSpacingMultiplier = lineSpacingMultiplier,
            justificationMode = justificationMode,
            firstLineIndentPx = firstLineIndentPx,
            restLineIndentPx = restLineIndentPx
        )

        return layoutCache.getOrPut(key) {
            createLayout(
                text, paint, widthPx, alignment, lineSpacingPx, lineSpacingMultiplier,
                justificationMode, firstLineIndentPx, restLineIndentPx
            )
        }
    }

    private fun createLayout(
        text: CharSequence,
        paint: TextPaint,
        widthPx: Int,
        alignment: Layout.Alignment,
        lineSpacingPx: Float,
        lineSpacingMultiplier: Float,
        justificationMode: Int,
        firstLineIndentPx: Int,
        restLineIndentPx: Int
    ): StaticLayout {
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx)
            .setAlignment(alignment)
            .setLineSpacing(lineSpacingPx, lineSpacingMultiplier)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NORMAL)
            .setIncludePad(false)

        if (justificationMode != Layout.JUSTIFICATION_MODE_NONE) {
            builder.setJustificationMode(justificationMode)
        }
        if (firstLineIndentPx != 0 || restLineIndentPx != 0) {
            val indents = IntArray(text.length + 1)
            if (text.isNotEmpty()) indents[0] = firstLineIndentPx.coerceAtLeast(0)
            for (i in 1..text.length) indents[i] = restLineIndentPx.coerceAtLeast(0)
            builder.setIndents(indents, null)
        }
        return builder.build()
    }

    /** Number of layouts currently retained; useful for cache/invalidation tests. */
    fun layoutCacheSize(): Int = layoutCache.size()

    /** Stable typeface substitution reasons seen since the last cache clear. */
    fun fontFallbackEvents(): List<Pair<TypefaceResolver.TypefaceKey, TypefaceFallbackReason>> =
        typefaceResolver.fallbackEvents()

    fun clearCache() {
        paintCache.clear()
        layoutCache.clear()
        typefaceResolver.clearCache()
    }

    private fun Layout.Alignment.toKey(): Int = when (this) {
        Layout.Alignment.ALIGN_NORMAL -> ALIGNMENT_NORMAL
        Layout.Alignment.ALIGN_OPPOSITE -> ALIGNMENT_OPPOSITE
        Layout.Alignment.ALIGN_CENTER -> ALIGNMENT_CENTER
    }

    companion object {
        const val DEFAULT_MAX_LAYOUT_ENTRIES = 256
        const val ALIGNMENT_NORMAL = 0
        const val ALIGNMENT_OPPOSITE = 1
        const val ALIGNMENT_CENTER = 2
    }
}
