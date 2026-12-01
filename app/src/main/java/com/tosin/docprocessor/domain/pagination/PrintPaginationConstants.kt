package com.tosin.docprocessor.domain.pagination

/** Shared constants for the full print pagination pipeline. */
internal object PrintPaginationConstants {
    const val TABLE_CELL_PADDING_PT = 4f
    const val MIN_TABLE_COLUMN_WIDTH_PT = 48f
    const val MAX_TABLE_COLUMN_WEIGHT = 8f
    const val MIN_TABLE_ROW_HEIGHT_PT = 24f

    /** Framed objects never claim more than this fraction of the body height. */
    const val FRAMED_OBJECT_MAX_HEIGHT_FRACTION = 0.6f
    const val OBJECT_LABEL_FONT_SIZE_PT = 10f
    const val OBJECT_LABEL_INSET_PT = 4f
    const val MIN_FRAMED_OBJECT_HEIGHT_PT = 24f
}
