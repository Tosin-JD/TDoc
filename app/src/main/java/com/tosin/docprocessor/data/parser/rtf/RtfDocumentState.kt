package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.ResourceCollector
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import java.nio.charset.Charset

/**
 * Mutable state that lives for one [RtfParser] run: text tables, story
 * collections, encoding state and counters. Extracted from the parser so the
 * token loop, destination installer and word handlers share one owner instead
 * of a wide field surface.
 */
internal class RtfDocumentState(
    val diagnostics: DiagnosticsCollector
) {
    // Text/property tables.
    val fonts = linkedMapOf<Int, String>()
    val colors = mutableListOf<Int?>()
    val styleDefs = mutableListOf<RtfStyleDef>()
    var defaultFontIndex = 0

    // Encoding.
    var charset: Charset = RtfTextDecoder.DEFAULT_CHARSET
    var ucCount = 1
    var pendingSkipChars = 0

    // Document metadata and stories.
    val infoFields = linkedMapOf<String, String>()
    val resources = ResourceCollector()
    val headerFooterStories = mutableListOf<HeaderFooterStory>()
    val notes = linkedMapOf<String, BlockNode>()
    val comments = linkedMapOf<String, CommentDefinition>()
    val sections = mutableListOf<SectionStyle>()

    // Counters.
    var imageCount = 0
    var footnoteCount = 0
    var commentCount = 0
    var skippedBinary = 0
    var strayGroupEnds = 0
    var ignoredDestCount = 0

    // Diagnostics de-duplication.
    val warnedWords = mutableSetOf<String>()
    val warnedOnce = mutableSetOf<String>()

    val listMarkers = RtfListMarkerFactory(diagnostics)

    /** Body story; headers, footers, notes and comments get their own flows. */
    val bodyFlow: RtfFlowBuilder = newFlow()

    fun resolver(): RtfStyleResolver = RtfStyleResolver(
        fonts = fonts,
        colors = colors,
        defaultFontIndex = defaultFontIndex
    )

    fun newFlow(): RtfFlowBuilder = RtfFlowBuilder(
        resolverProvider = { resolver() },
        charsetProvider = { charset },
        diagnostics = diagnostics,
        markerFor = { props -> listMarkers.markerFor(props) }
    )

    fun warnOnce(key: String, message: String) {
        if (warnedOnce.add(key)) diagnostics.warning("Rtf", message)
    }

    /** `\ansicpgN`; unsupported code pages fall back to windows-1252 once. */
    fun applyCodepage(codepage: Int) {
        charset = RtfTextDecoder.charsetForCodepage(codepage)
            ?: run {
                warnOnce("cp$codepage", "Unsupported RTF codepage $codepage; using windows-1252.")
                RtfTextDecoder.DEFAULT_CHARSET
            }
    }
}
