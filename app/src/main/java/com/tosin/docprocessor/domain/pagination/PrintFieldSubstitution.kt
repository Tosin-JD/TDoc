package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterContent
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.HeaderFooterFieldsPolicy
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode

/** Pure field rewriting for the post-layout print pass (WF-K3/K8/WF-L2). */
internal object PrintFieldSubstitution {

    /**
     * Rewrites only spans whose text still equals the field's cached display
     * text; field-code view and already-split fragments stay untouched.
     */
    fun bodySpans(
        spans: List<TextSpan>,
        evaluate: (InlineNode.Field) -> List<InlineNode>
    ): Pair<List<TextSpan>, Boolean>? {
        if (spans.none { it.richInline is InlineNode.Field }) return null
        var changed = false
        val rewritten = spans.map { span ->
            val field = span.richInline as? InlineNode.Field ?: return@map span
            val cached = HeaderFooterFieldsPolicy.inlineText(field.result)
                .ifEmpty { field.fieldCode }
            if (span.text != cached) return@map span
            val text = HeaderFooterFieldsPolicy.inlineText(evaluate(field))
            if (text == span.text) span else span.copy(text = text).also { changed = true }
        }
        return rewritten to changed
    }

    fun storyContent(
        content: HeaderFooterContent,
        evaluateBlocks: (List<BlockNode>) -> List<BlockNode>
    ): HeaderFooterContent? {
        if (content.blocks.isEmpty() || content.fieldOccurrences.isEmpty()) return null
        val evaluated = evaluateBlocks(content.blocks)
        val spans = LegacyElementAdapter().storySpans(evaluated)
        if (spans.isEmpty()) return null
        return content.copy(
            text = HeaderFooterFieldsPolicy.storyText(evaluated),
            spans = spans
        )
    }
}
