package com.tosin.docprocessor.data.parser.odt.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.domain.document.FieldInstructionParser
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.w3c.dom.Element

/** Maps ODF text fields to the shared [InlineNode.Field] shape used by DOCX. */
internal class OdfFieldMapper {

    /** True when [element] is a supported `text:*` field element. */
    internal fun isTextField(element: Element): Boolean =
        element.namespaceURI == Ns.TEXT && FIELD_KINDS.containsKey(element.localName)

    /**
     * ODF text fields (`text:page-number`, `text:ref`, `text:sequence`, …)
     * become [InlineNode.Field] nodes with the cached display text as `result`
     * — the same shape DOCX fields take, so header/footer stories keep their
     * page numbers instead of silently losing them.
     */
    internal fun map(element: Element, style: TextStyle, anchor: SourceAnchor): InlineNode {
        val local = element.localName.orEmpty()
        val reference = element.attrNs(Ns.TEXT, "ref-name") ?: element.attrNs(Ns.TEXT, "name")
        val cached = element.textContent?.trim().orEmpty()
        val instruction = listOfNotNull("text:$local", reference).joinToString(separator = " ")
        return InlineNode.Field(
            kind = FIELD_KINDS[local] ?: local.uppercase(),
            instruction = instruction,
            result = listOfNotNull(
                cached.takeIf { it.isNotEmpty() }?.let { InlineNode.Text(it, style, anchor) }
            ),
            isSimple = true,
            arguments = buildMap {
                put("element", local)
                reference?.let { put("refName", it) }
                FieldInstructionParser.parse(instruction).arguments
                    .takeIf { it.isNotEmpty() }?.let(::putAll)
            },
            anchor = anchor
        )
    }

    companion object {
        /** ODF field element local name → field kind (aligned with DOCX names). */
        val FIELD_KINDS = mapOf(
            "page-number" to "PAGE",
            "page-count" to "NUMPAGES",
            "file-name" to "FILENAME",
            "file-extension" to "FILEEXT",
            "template-name" to "TEMPLATE",
            "sheet-name" to "SHEETNAME",
            "chapter" to "CHAPTER",
            "sequence" to "SEQUENCE",
            "sequence-set" to "SEQUENCE",
            "ref" to "REF",
            "date" to "DATE",
            "time" to "TIME",
            "title" to "TITLE",
            "subject" to "SUBJECT",
            "description" to "DESCRIPTION",
            "keywords" to "KEYWORDS",
            "initial-creator" to "AUTHOR",
            "creator" to "LASTMODIFIEDBY",
            "editing-cycles" to "REVISION",
            "printing-name" to "PRINTING"
        )
    }
}
