package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.BlockNode

/** Emits `text:p` / `text:h` elements with their generated paragraph styles. */
internal class OdtParagraphSerializer(
    private val context: OdtSerializationContext,
    private val inline: OdtInlineSerializer,
    private val support: OdtXmlSupport
) {

    fun paragraph(
        node: BlockNode.Paragraph,
        emitter: OdtFlowEmitter,
        imagePaths: Map<String, String>,
        plan: OdtListPlan
    ): String {
        val styleName = context.paragraphStyleName(node.style)
        val styleAttribute = styleName?.let { """ text:style-name="$it"""" }.orEmpty()
        return "<text:p$styleAttribute>${node.inlines.joinToString("") { inline.inline(it, emitter, imagePaths, plan) }}</text:p>"
    }

    fun heading(
        node: BlockNode.Heading,
        emitter: OdtFlowEmitter,
        imagePaths: Map<String, String>,
        plan: OdtListPlan
    ): String {
        val styleName = context.paragraphStyleName(node.style)
        val styleAttribute = styleName?.let { """ text:style-name="$it"""" }.orEmpty()
        return """<text:h text:outline-level="${
            node.level.coerceIn(1, 10)
        }"$styleAttribute>${node.inlines.joinToString("") { inline.inline(it, emitter, imagePaths, plan) }}</text:h>"""
    }
}
