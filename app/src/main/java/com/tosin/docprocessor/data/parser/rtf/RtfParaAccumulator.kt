package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker

// ---------------------------------------------------------------------------------------------
// Paragraph accumulator
// ---------------------------------------------------------------------------------------------

internal class ParaAcc {
    private val inlines = mutableListOf<InlineNode>()
    private val buf = StringBuilder()
    private var bufProps: RtfCharProps? = null

    fun text(str: String, props: RtfCharProps, resolver: RtfStyleResolver) {
        if (bufProps != props) flush(resolver)
        bufProps = props
        buf.append(str)
    }

    fun flush(resolver: RtfStyleResolver) {
        if (buf.isNotEmpty() && bufProps != null) {
            inlines += InlineNode.Text(
                text = buf.toString(),
                style = resolver.textStyle(bufProps!!)
            )
        }
        buf.setLength(0)
        bufProps = null
    }

    fun inline(node: InlineNode, resolver: RtfStyleResolver) {
        flush(resolver)
        inlines += node
    }

    fun isEmpty(): Boolean = inlines.isEmpty() && buf.isEmpty()

    /** All accumulated inlines, flushing pending text. */
    fun nodes(resolver: RtfStyleResolver): List<InlineNode> {
        flush(resolver)
        return inlines.toList()
    }

    fun finish(
        props: RtfParaProps,
        resolver: RtfStyleResolver,
        marker: ListMarker?
    ): BlockNode.Paragraph {
        flush(resolver)
        return BlockNode.Paragraph(
            inlines = inlines.toList(),
            style = resolver.paragraphStyle(props),
            listMarker = marker
        )
    }
}
