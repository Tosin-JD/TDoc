package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.SectionStyle

// ---------------------------------------------------------------------------------------------
// Sink interface
// ---------------------------------------------------------------------------------------------

/**
 * Destination for parsed content. All methods default to no-ops so ignorable
 * destinations and specialised collectors only override what they need.
 */
internal interface RtfSink {
    fun text(str: String, props: RtfCharProps) {}
    fun byte(value: Int, props: RtfCharProps) {}
    fun symbol(char: String, props: RtfCharProps) {}
    fun binary(bytes: ByteArray) {}

    /** Returns true when the word was consumed by this sink. */
    fun controlWord(name: String, arg: Int?): Boolean = false
    fun inline(node: InlineNode) {}
    fun inlines(nodes: List<InlineNode>) {
        nodes.forEach(::inline)
    }

    fun endParagraph(props: RtfParaProps) {}
    fun lineBreak() {}
    fun tab() {}
    fun beginRow() {}
    fun cellPosition(twips: Int) {}
    fun endCell() {}
    fun endRow() {}
    fun sectionBreak(style: SectionStyle) {}
}

internal object IgnoreSink : RtfSink {
    override fun controlWord(name: String, arg: Int?): Boolean = true
}
