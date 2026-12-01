package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.style.TextStyle

/** Flattened inline output tree, consumed by [RtfInlineEmitter]. */
internal sealed interface Out {
    data class Text(val text: String, val style: TextStyle) : Out
    data object LineBreak : Out
    data object PageBreak : Out
    data object ColumnBreak : Out
    data object Tab : Out
    data object SoftHyphen : Out
    data object NoBreakHyphen : Out
    data class Image(val resourceId: String, val alt: String?) : Out
    data class Hyperlink(val target: String?, val anchor: String?, val children: List<Out>) : Out
    data class FieldNode(val instruction: String, val children: List<Out>) : Out
    data class NoteRef(val id: String) : Out
    data class RawText(val text: String) : Out
}
