package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.internal.models.CommentInfo
import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.MetadataInfo
import com.tosin.docprocessor.data.parser.internal.models.NoteInfo
import com.tosin.docprocessor.data.parser.internal.models.NoteKind
import com.tosin.docprocessor.domain.model.DocumentElement
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * Maps DOCX package metadata, hyperlink relationships, footnotes/endnotes and
 * comments into the legacy [DocumentElement] model.
 */
internal class DocxMetadataParser {

    /** Builds a metadata element from core/app/custom property parts, if present. */
    fun parseMetadata(docxPackage: DocxPackage): DocumentElement.Metadata? {
        val core = docxPackage.xml("docProps/core.xml")?.documentElement
        val app = docxPackage.xml("docProps/app.xml")?.documentElement
        val custom = docxPackage.xml("docProps/custom.xml")?.documentElement
        if (core == null && app == null && custom == null) return null

        fun value(root: Element?, name: String): String? = root
            ?.descendants(name)
            ?.firstOrNull()
            ?.textContent
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val attributes = linkedMapOf<String, String>()
        listOf(
            "subject", "creator", "lastModifiedBy", "created", "modified", "keywords", "category", "contentStatus"
        ).forEach { key -> value(core, key)?.let { attributes[key] = it } }
        listOf("Application", "Pages", "Words", "Characters", "Paragraphs", "Company", "Template").forEach { key ->
            value(app, key)?.let { attributes[key] = it }
        }
        custom?.children("property")?.forEach { property ->
            val name = property.attribute("name")?.takeIf { it.isNotBlank() } ?: return@forEach
            property.textContent?.trim()?.takeIf { it.isNotEmpty() }?.let { attributes["custom.$name"] = it }
        }
        return DocumentElement.Metadata(
            info = MetadataInfo(
                kind = "DOCX Metadata",
                title = value(core, "title"),
                summary = value(core, "description") ?: "DOCX document processed via TDoc",
                attributes = attributes,
                source = "docProps"
            )
        )
    }

    /** Resolves a `w:hyperlink` to an external target or an internal anchor. */
    fun resolveHyperlink(
        hyperlink: Element,
        relationships: Map<String, DocxPackage.Relationship>
    ): HyperlinkInfo? {
        val relationship = hyperlink.attribute("id")?.let(relationships::get)
        val anchor = hyperlink.attribute("anchor")?.takeIf { it.isNotBlank() }
        val address = relationship?.target?.takeIf { relationship.isExternal }
        if (address == null && anchor == null) return null
        return HyperlinkInfo(
            address = address,
            anchor = anchor,
            tooltip = hyperlink.attribute("tooltip")?.takeIf { it.isNotBlank() },
            docLocation = hyperlink.attribute("docLocation")?.takeIf { it.isNotBlank() }
        )
    }

    /** Maps footnotes or endnotes from their package part. */
    fun parseNotes(xml: Document?, kind: NoteKind): List<DocumentElement> {
        if (xml == null) return emptyList()
        val elements = mutableListOf<DocumentElement>()
        val tagName = when (kind) {
            NoteKind.FOOTNOTE -> "footnote"
            NoteKind.ENDNOTE -> "endnote"
        }

        xml.documentElement.children(tagName).forEach { note ->
            val id = note.attribute("id") ?: return@forEach
            if (id.toIntOrNull() ?: 0 <= 0) return@forEach

            val text = note.descendants("t").joinToString("") { it.textContent.orEmpty() }
            elements += DocumentElement.Note(
                info = NoteInfo(
                    kind = kind,
                    id = id,
                    text = text
                )
            )
        }
        return elements
    }

    /** Maps comments from `word/comments.xml`. */
    fun parseComments(xml: Document?): List<DocumentElement> {
        if (xml == null) return emptyList()
        val elements = mutableListOf<DocumentElement>()

        xml.documentElement.children("comment").forEach { comment ->
            val id = comment.attribute("id") ?: return@forEach
            val author = comment.attribute("author")
            val text = comment.descendants("t").joinToString("") { it.textContent.orEmpty() }

            elements += DocumentElement.Comment(
                info = CommentInfo(
                    id = id,
                    author = author,
                    text = text
                )
            )
        }
        return elements
    }
}
