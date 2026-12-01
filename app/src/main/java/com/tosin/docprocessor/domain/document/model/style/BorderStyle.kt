package com.tosin.docprocessor.domain.document.model.style

/** Line styles supported by picture/shape borders (WF-I14). */
enum class BorderLineStyle {
    NONE, SINGLE, DASHED, DOTTED, DOUBLE, INSET, OUTSET, GROOVE, RIDGE;

    companion object {
        fun fromName(value: String?): BorderLineStyle =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: SINGLE
    }
}

/**
 * A picture/shape border. All values are document-authored and kept pure so
 * the model is shared by JVM unit tests, renderers and writers.
 */
data class BorderStyle(
    val widthPoints: Double = 1.0,
    val color: String? = null,
    val style: BorderLineStyle = BorderLineStyle.SINGLE
) {
    init {
        require(widthPoints >= 0.0) { "Border width must be >= 0" }
    }

    companion object {
        val DEFAULT = BorderStyle()
    }
}
