package com.tosin.docprocessor.domain.model

import com.tosin.docprocessor.domain.document.model.style.FrameStyle

/**
 * Frame geometry shared by every framed document object (WF-I10–I24).
 *
 * Single source of truth for "which elements carry a [FrameStyle]" so the
 * paginator, print renderer, editor policies and widgets don't each keep a
 * hand-maintained `when` that can drift.
 */
val DocumentElement.framedStyle: FrameStyle?
    get() = when (this) {
        is DocumentElement.Image -> frameStyle
        is DocumentElement.Drawing -> info.frameStyle
        is DocumentElement.Shape -> frameStyle
        is DocumentElement.TextBox -> frameStyle
        is DocumentElement.WordArt -> frameStyle
        is DocumentElement.Chart -> frameStyle
        is DocumentElement.SmartArt -> frameStyle
        is DocumentElement.Icon -> frameStyle
        is DocumentElement.Equation -> frameStyle
        is DocumentElement.Media -> frameStyle
        is DocumentElement.EmbeddedObject -> frameStyle
        else -> null
    }

/** Human-readable kind label used by placeholders and accessibility. */
fun DocumentElement.objectKindLabel(): String? = when (this) {
    is DocumentElement.Shape -> "Shape"
    is DocumentElement.TextBox -> "Text box"
    is DocumentElement.WordArt -> "WordArt"
    is DocumentElement.Chart -> "Chart"
    is DocumentElement.SmartArt -> "SmartArt"
    is DocumentElement.Icon -> "Icon"
    is DocumentElement.Equation -> "Equation"
    is DocumentElement.Media -> "Media"
    is DocumentElement.EmbeddedObject -> "Embedded object"
    else -> null
}

/** Plain-text payload used for labels, drafts and accessibility summaries. */
fun DocumentElement.objectPlainText(): String = when (this) {
    is DocumentElement.Shape -> text.orEmpty()
    is DocumentElement.TextBox -> spans.joinToString("") { it.text }
    is DocumentElement.WordArt -> text
    is DocumentElement.Chart -> title.orEmpty()
    is DocumentElement.SmartArt -> nodes.joinToString(" → ") { it.text }
    is DocumentElement.Icon -> iconName
    is DocumentElement.Equation -> linear ?: latex ?: omml?.let(::stripMarkup).orEmpty()
    is DocumentElement.Media -> caption ?: sourceUri
    is DocumentElement.EmbeddedObject -> info.description ?: info.kind
    else -> ""
}

/** Removes XML/OMML tags so equation markup degrades to readable text. */
internal fun stripMarkup(xml: String): String =
    xml.replace(Regex("<[^>]+>"), "").replace(Regex("\\s+"), " ").trim()
