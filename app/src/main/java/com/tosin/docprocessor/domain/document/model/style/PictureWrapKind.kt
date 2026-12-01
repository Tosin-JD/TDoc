package com.tosin.docprocessor.domain.document.model.style

/**
 * Text-wrap modes for pictures (WF-I10).
 *
 * The parser keeps the raw document string in [FrameStyle.wrapStyle]; this
 * typed enum is the canonical representation used by the editor, policies,
 * renderers and writers. [fromString] is deliberately tolerant because DOCX
 * (`none`, `square`, `tight`, `through`, `topAndBottom`) and ODF (`none`,
 * `square`, `parallel`, `topAndBottom`, `through`) use slightly different
 * vocabularies.
 */
enum class PictureWrapKind {
    INLINE,
    SQUARE,
    TIGHT,
    THROUGH,
    TOP_AND_BOTTOM;

    /** The canonical string persisted into [FrameStyle.wrapStyle]. */
    fun asString(): String = when (this) {
        INLINE -> "inline"
        SQUARE -> "square"
        TIGHT -> "tight"
        THROUGH -> "through"
        TOP_AND_BOTTOM -> "topAndBottom"
    }

    /** True when the picture floats (is not part of the text flow). */
    val isFloating: Boolean get() = this != INLINE

    companion object {
        /** Maps any parser/legacy value onto a valid mode; unknown → [INLINE]. */
        fun fromString(value: String?): PictureWrapKind = when (value?.trim()?.lowercase()) {
            "square", "parallel" -> SQUARE
            "tight" -> TIGHT
            "through" -> THROUGH
            "topandbottom", "top_and_bottom", "top-bottom", "top bottom" -> TOP_AND_BOTTOM
            else -> INLINE
        }

        val DEFAULT = INLINE
    }
}
