package com.tosin.docprocessor.domain.pagination

import android.text.StaticLayout
import com.tosin.docprocessor.domain.model.DocumentBlock
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.ElementIndentation
import com.tosin.docprocessor.domain.model.layout.LayoutCacheKey

/**
 * Measures an immutable [DocumentBlock] into the `StaticLayout` consumed by the
 * canvas renderer (TODO2 Phase 2). Measurement results are cached under the
 * `elementId + styleHash + viewportWidth` key so edits invalidate only the
 * edited block.
 */
class BlockTextMeasurer(
    private val textMeasurer: TextMeasurer,
    private val cache: BlockLayoutCache = BlockLayoutCache()
) {
    val layoutCache: BlockLayoutCache get() = cache

    fun measureBlock(
        block: DocumentBlock,
        widthPt: Float,
        isDarkMode: Boolean = false
    ): StaticLayout? {
        val key = LayoutCacheKey(
            elementId = block.id,
            styleHash = 31 * block.hashCode() + isDarkMode.hashCode(),
            viewportWidthPt = widthPt
        )
        cache.get(key)?.let { return it }
        val layout = buildLayout(block, widthPt, isDarkMode) ?: return null
        cache.put(key, layout)
        return layout
    }

    private fun buildLayout(
        block: DocumentBlock,
        widthPt: Float,
        isDarkMode: Boolean
    ): StaticLayout? = when (block) {
        is DocumentElement.Paragraph -> textMeasurer.buildParagraphLayout(
            spans = block.spans,
            style = block.style,
            widthPt = widthPt,
            indentation = ElementIndentation(),
            isDarkMode = isDarkMode
        )

        is DocumentElement.SectionHeader -> textMeasurer.buildParagraphLayout(
            spans = block.renderSpans(),
            style = block.style,
            widthPt = widthPt,
            indentation = ElementIndentation(),
            isDarkMode = isDarkMode
        )

        else -> null
    }

    fun clearCache() = cache.clear()
}
