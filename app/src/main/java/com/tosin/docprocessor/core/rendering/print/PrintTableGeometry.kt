package com.tosin.docprocessor.core.rendering.print

/**
 * Pure numeric seam for table column geometry. No Android or Compose types so
 * the width algorithm can be unit-tested on the JVM.
 */
internal object PrintTableGeometry {

    /** Verbatim from the original column-width decision: grid widths when
     * usable, otherwise the per-column maximum cell width. */
    fun rawColumnWidthsPx(
        gridWidthsPt: List<Float>,
        columnCount: Int,
        uncoveredWidthsPtByColumn: List<List<Float>>,
        cellPaddingPt: Float,
        ptToPx: (Float) -> Float
    ): List<Float> {
        val widths = if (gridWidthsPt.size == columnCount && gridWidthsPt.sum() > 0f) {
            gridWidthsPt.map { ptToPx(it).coerceAtLeast(0.5f) }
        } else {
            uncoveredWidthsPtByColumn.map { column ->
                column.maxOfOrNull(ptToPx)
                    ?: ptToPx(cellPaddingPt * 4f)
            }
        }
        return widths
    }

    /** Verbatim scale to laid-out width; absorb drift in the last column. */
    fun scaleToWidth(widthsPx: List<Float>, widthPx: Float): List<Float> {
        val total = widthsPx.sum()
        val scaled = (if (total > 0f) {
            widthsPx.map { it * (widthPx / total) }
        } else {
            List(widthsPx.size) { widthPx / widthsPx.size }
        }).toMutableList()
        scaled[scaled.lastIndex] += widthPx - scaled.sum()
        return scaled.map { it.coerceAtLeast(0f) }
    }
}
