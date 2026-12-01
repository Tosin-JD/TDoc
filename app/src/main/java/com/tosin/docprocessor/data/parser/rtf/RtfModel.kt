package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.Resource
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import com.tosin.docprocessor.domain.document.model.style.SectionStyle

/**
 * Intermediate result of the RTF parse, before it is wrapped in a
 * [com.tosin.docprocessor.domain.document.model.ParsedDocument]. Keeps the
 * parser output format-neutral and easy to inspect in tests.
 */
data class RtfModel(
    val blocks: List<BlockNode> = emptyList(),
    val metadata: DocumentMetadata = DocumentMetadata(),
    val resources: Map<String, Resource> = emptyMap(),
    val sections: List<SectionStyle> = emptyList(),
    val headerFooters: List<HeaderFooterStory> = emptyList(),
    val comments: Map<String, CommentDefinition> = emptyMap(),
    val notes: Map<String, BlockNode> = emptyMap(),
    val styles: StyleCatalogue = StyleCatalogue()
)
