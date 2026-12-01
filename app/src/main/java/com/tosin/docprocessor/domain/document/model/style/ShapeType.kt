package com.tosin.docprocessor.domain.document.model.style

/** Preset shapes supported by the editor and import/export mappers (WF-I15). */
enum class ShapeType {
    RECTANGLE,
    ROUNDED_RECTANGLE,
    ELLIPSE,
    LINE,
    ARROW,
    DIAMOND,
    TRIANGLE,
    FREEFORM;

    /** DrawingML `prstGeom@prst` value used on DOCX export. */
    fun ooxmlPreset(): String = when (this) {
        RECTANGLE -> "rect"
        ROUNDED_RECTANGLE -> "roundRect"
        ELLIPSE -> "ellipse"
        LINE -> "line"
        ARROW -> "rightArrow"
        DIAMOND -> "diamond"
        TRIANGLE -> "triangle"
        FREEFORM -> "freeform"
    }

    /** ODF draw element name used on ODT export. */
    fun odfElement(): String = when (this) {
        RECTANGLE, ROUNDED_RECTANGLE -> "rect"
        ELLIPSE -> "ellipse"
        LINE -> "line"
        ARROW -> "custom-shape"
        DIAMOND -> "custom-shape"
        TRIANGLE -> "custom-shape"
        FREEFORM -> "custom-shape"
    }

    companion object {
        fun fromOoxmlPreset(value: String?): ShapeType = when (value?.lowercase()) {
            "rect", "rectangle" -> RECTANGLE
            "roundrect" -> ROUNDED_RECTANGLE
            "ellipse" -> ELLIPSE
            "line" -> LINE
            "rightarrow", "leftarrow", "uparrow", "downarrow" -> ARROW
            "diamond" -> DIAMOND
            "triangle" -> TRIANGLE
            "freeform" -> FREEFORM
            else -> RECTANGLE
        }

        fun fromOdfElement(value: String?): ShapeType = when (value?.lowercase()) {
            "ellipse", "circle" -> ELLIPSE
            "line" -> LINE
            "custom-shape" -> FREEFORM
            else -> RECTANGLE
        }
    }
}
