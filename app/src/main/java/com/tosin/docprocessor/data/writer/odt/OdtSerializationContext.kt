package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.writer.common.PackageIssue
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/**
 * Mutable registries shared by every ODT serializer for one build.
 *
 * `OdtPackageBuilder` calls `content()`, snapshots `issues`, then calls
 * `styles()`; both phases must see the same registries. Extracting the state
 * makes that dependency explicit instead of hiding it in one giant class.
 */
internal class OdtSerializationContext {

    val textStyles = linkedMapOf<TextStyle, String>()
    val paragraphStyles = linkedMapOf<ParagraphStyle, String>()

    /** Automatic table/paragraph/graphic styles collected while emitting XML. */
    val automaticStyleDefs = mutableListOf<String>()
    val automaticStyleNames = linkedMapOf<String, String>()
    val pictureGraphicStyles = linkedMapOf<String, String>()
    val horizontalRuleStyleNames = mutableMapOf<String, String>()

    /** Deliberately not cleared by [reset] — see OdtXmlSerializerContractTest. */
    val sectionBreakStyleNames = mutableMapOf<String, String>()

    val issues = mutableListOf<PackageIssue>()
    var noteBodies: Map<String, BlockNode> = emptyMap()
    var noteNumbers: Map<Pair<NoteKind, String>, String> = emptyMap()

    /** Mirrors the original `content()` preamble exactly, including what it omits. */
    fun reset(document: ParsedDocument) {
        textStyles.clear()
        paragraphStyles.clear()
        automaticStyleDefs.clear()
        horizontalRuleStyleNames.clear()
        automaticStyleNames.clear()
        pictureGraphicStyles.clear()
        issues.clear()
        noteBodies = document.notes
        // sectionBreakStyleNames intentionally NOT cleared (fidelity quirk).
    }

    /** Registers a deduplicated automatic style and returns its generated name. */
    fun automaticStyle(family: String, innerXml: String): String? {
        if (innerXml.isEmpty()) return null
        val key = "$family|$innerXml"
        automaticStyleNames[key]?.let { return it }
        val name =
            "TDoc${family.substringAfterLast('-').replaceFirstChar { it.uppercase() }}${automaticStyleNames.size + 1}"
        automaticStyleNames[key] = name
        automaticStyleDefs +=
            """<style:style style:name="$name" style:family="$family">$innerXml</style:style>"""
        return name
    }

    fun textStyleName(style: TextStyle): String =
        textStyles.getOrPut(style) { "TDocText${textStyles.size + 1}" }

    fun paragraphStyleName(style: ParagraphStyle): String? {
        if (style == ParagraphStyle()) return null
        return paragraphStyles.getOrPut(style) { "TDocParagraph${paragraphStyles.size + 1}" }
    }
}
