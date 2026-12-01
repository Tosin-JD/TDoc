package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.ListMarker
import java.nio.charset.Charset

/** Annotation flow: a [RtfFlowBuilder] that also carries comment author/id. */
internal class AnnotationSink(
    resolverProvider: () -> RtfStyleResolver,
    charsetProvider: () -> Charset,
    diagnostics: DiagnosticsCollector,
    markerFor: (RtfParaProps) -> ListMarker?
) : RtfFlowBuilder(resolverProvider, charsetProvider, diagnostics, markerFor) {
    var author: String? = null
    var annotationId: String? = null
}

/** `\atnauthor`/`\atnid` attribute text inside `\annotation`. */
internal class AttrTextSink(
    private val decodeByte: (Int) -> String,
    private val onCommit: (String) -> Unit
) : RtfSink {
    private val buf = StringBuilder()

    override fun text(str: String, props: RtfCharProps) {
        buf.append(str)
    }

    override fun byte(value: Int, props: RtfCharProps) {
        buf.append(decodeByte(value))
    }

    override fun symbol(char: String, props: RtfCharProps) {
        buf.append(char)
    }

    override fun controlWord(name: String, arg: Int?): Boolean = true

    fun commit() {
        onCommit(buf.toString())
        buf.setLength(0)
    }
}
