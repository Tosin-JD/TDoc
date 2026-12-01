package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/**
 * Plain-text paste normalization (WF-C17).
 *
 * Rules (shared with WF-C16's plain fallback):
 *  - Line endings normalize to `\n` (CRLF and lone CR).
 *  - A blank line (`\n\n`+) is a paragraph boundary → separate [PastePolicy.PasteBlock]s.
 *  - A single `\n` inside a block stays in span text as a soft break (WF-C8).
 *  - Tabs are preserved as `\t`: the model already carries tab characters
 *    (`LegacyElementAdapter` maps `InlineNode.Tab` → `TextSpan("\t")`) and
 *    writers round-trip them; there are no tab stops in the editable model.
 *  - Whitespace-only input produces no blocks.
 */
object PlainTextPastePolicy {

    fun normalize(text: String): String =
        text.replace("\r\n", "\n").replace('\r', '\n')

    /** Splits normalized text into paste blocks on blank lines. */
    fun toBlocks(text: String): List<PastePolicy.PasteBlock> {
        val normalized = normalize(text)
        if (normalized.isBlank()) return emptyList()
        return normalized.split(Regex("\n\\s*\n"))
            .map { it.trim('\n') }
            .filter { it.isNotEmpty() }
            .map { PastePolicy.PasteBlock(spans = listOf(TextSpan(it))) }
    }

    /** Convenience: normalized single-block span insertion text. */
    fun toSpans(text: String): List<TextSpan> =
        listOf(TextSpan(normalize(text)))
}
