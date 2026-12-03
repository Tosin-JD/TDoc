package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.StableNodeId

data class MobileLayoutKey(
    val documentRevision: DocumentRevision,
    val widthPx: Int,
    val fontScaleKey: Int,
    val themeKey: Int,
    val styleRevision: Int = 0
)

data class MobileTextLine(
    val startOffset: Int,
    val endOffset: Int,
    val bounds: SelectionRect
)

data class MobileBlockRecord(
    val blockId: String,
    val blockIndex: Int,
    val kind: String,
    val bounds: SelectionRect,
    val textStartUtf16: Int = 0,
    val textEndUtf16: Int = 0,
    val renderedText: String = "",
    val listLabelUtf16Length: Int = 0,
    val lines: List<MobileTextLine> = emptyList()
) {
    fun hitTestUtf16(x: Float, y: Float): Int? {
        if (!bounds.contains(x, y)) return null
        val line = lines.filter { y >= it.bounds.top && y <= it.bounds.bottom }
            .minByOrNull { kotlin.math.abs(((it.bounds.top + it.bounds.bottom) / 2f) - y) }
            ?: if (lines.isNotEmpty()) {
                lines.minByOrNull { kotlin.math.abs(y - (it.bounds.top + it.bounds.bottom) / 2f) }
            } else null
        if (line != null) {
            val fraction = ((x - line.bounds.left) /
                (line.bounds.right - line.bounds.left).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val count = (line.endOffset - line.startOffset).coerceAtLeast(0)
            val renderedOffset = line.startOffset + (fraction * count).toInt().coerceIn(0, count)
            return modelOffsetForRenderedOffset(renderedOffset)
        }
        if (!bounds.contains(x, y)) return null
        val fraction = ((x - bounds.left) / (bounds.right - bounds.left).coerceAtLeast(1f))
            .coerceIn(0f, 1f)
        val count = (textEndUtf16 - textStartUtf16).coerceAtLeast(0)
        return textStartUtf16 + (fraction * count).toInt().coerceIn(textStartUtf16, textEndUtf16)
    }

    fun modelOffsetForRenderedOffset(renderedOffset: Int): Int {
        val offsetInsideBody = (renderedOffset - listLabelUtf16Length).coerceAtLeast(0)
        return textStartUtf16 + offsetInsideBody.coerceAtMost(textEndUtf16 - textStartUtf16)
    }
}

private fun SelectionRect.contains(x: Float, y: Float): Boolean =
    x in left..right && y in top..bottom

data class MobileLayoutSnapshot(
    val key: MobileLayoutKey,
    val records: List<MobileBlockRecord>,
    val contentHeightPx: Float
) {
    val hitTestRecords: List<MobileBlockRecord> get() = records

    fun hitTest(x: Float, y: Float): DocumentPosition? =
        records.firstNotNullOfOrNull { record ->
            record.hitTestUtf16(x, y)?.let { offset ->
                DocumentPosition(StableNodeId(record.blockId), utf16Offset = offset)
            }
        }

    fun recordFor(blockId: String): MobileBlockRecord? =
        records.firstOrNull { it.blockId == blockId }
}

class MobileLayoutRevisionCache {
    private val dirtyBlockIds = mutableSetOf<String>()
    private var snapshot: MobileLayoutSnapshot? = null

    fun current(key: MobileLayoutKey): MobileLayoutSnapshot? =
        snapshot?.takeIf { it.key == key && dirtyBlockIds.isEmpty() }

    fun publish(snapshot: MobileLayoutSnapshot) {
        this.snapshot = snapshot
        dirtyBlockIds.clear()
    }

    fun invalidate(blockIds: Set<String>) {
        dirtyBlockIds += blockIds
    }

    fun invalidateWidthOrTypography() {
        snapshot = null
        dirtyBlockIds.clear()
    }
}
