package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.ResourceCollector
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.data.parser.common.w
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.docx.opc.OpcPackage
import com.tosin.docprocessor.data.parser.docx.resolve.DocxNumberingResolver
import com.tosin.docprocessor.data.parser.docx.resolve.DocxStyleResolver
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.CommentStatus
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import org.w3c.dom.Document
import org.w3c.dom.Element

/** Maps comments, comment metadata parts, and footnote/endnote bodies. */
internal class DocxCommentMapper(
    private val opc: OpcPackage,
    private val mainPart: String,
    private val styleResolver: DocxStyleResolver,
    private val numbering: DocxNumberingResolver,
    private val resources: ResourceCollector
) {

    /** Parses `word/comments.xml` and enriches definitions from extended parts. */
    fun parseComments(document: Document?, part: String): Map<String, CommentDefinition> {
        val root = document?.documentElement ?: return emptyMap()
        val context = DocxMapContext(part, opc, styleResolver, numbering, resources, DiagnosticsCollector(part))
        val blockMapper = DocxBlockMapper(context).also { it.attach(DocxTableMapper(context, it)) }

        // Optional extended parts enrich ids/status; missing parts leave
        // defaults rather than failing the parse.
        val extendedByParaId = commentExtendedByParaId(
            optionalPart("commentsExtended", "word/commentsExtended.xml", part)?.let(opc::document)
        )
        val idsByParaId = commentIdsByParaId(
            optionalPart("commentsIds", "word/commentsIds.xml", part)?.let(opc::document)
        )
        val editedAtByParaId = commentEditedAtByParaId(
            optionalPart("commentsExtensible", "word/commentsExtensible.xml", part)?.let(opc::document)
        )
        parsePeople(optionalPart("people", "word/people.xml", part)?.let(opc::document))

        val definitions = root.w("comment").mapNotNull { comment ->
            val id = comment.wAttr("id") ?: return@mapNotNull null
            val blocks = blockMapper.parseBlocks(comment)
            val paraId = comment.attrNs(Ns.W14, "paraId")
                ?: comment.firstNs(Ns.W, "p")?.attrNs(Ns.W14, "paraId")
            CommentDefinition(
                id = id,
                author = comment.wAttr("author"),
                initials = comment.wAttr("initials"),
                date = comment.wAttr("date"),
                text = plainText(blocks),
                blocks = blocks,
                paraId = paraId
            ) to paraId
        }
        val idByParaId = definitions.mapNotNull { (definition, paraId) ->
            paraId?.let { it to definition.id }
        }.toMap()

        return definitions.associate { (definition, paraId) ->
            if (paraId == null) {
                definition.id to definition
            } else {
                val extended = extendedByParaId[paraId]
                val ids = idsByParaId[paraId]
                val done = extended?.done == true
                definition.copy(
                    status = if (done) CommentStatus.RESOLVED else CommentStatus.OPEN,
                    resolvedAt = if (done) extended?.dateUtc else null,
                    editedAt = editedAtByParaId[paraId] ?: extended?.dateUtc,
                    parentId = extended?.parentParaId?.let { idByParaId[it] },
                    nativeId = ids?.durableId,
                    mentions = emptyList()
                ).let { it.id to it }
            }
        }
    }

    /** Parses footnotes or endnotes into note bodies keyed by note id. */
    fun parseNotes(document: Document?, kind: NoteKind, part: String): Map<String, BlockNode> {
        val root = document?.documentElement ?: return emptyMap()
        val context = DocxMapContext(part, opc, styleResolver, numbering, resources, DiagnosticsCollector(part))
        val blockMapper = DocxBlockMapper(context).also { it.attach(DocxTableMapper(context, it)) }
        val tag = if (kind == NoteKind.FOOTNOTE) "footnote" else "endnote"
        return root.w(tag).mapNotNull { note ->
            val id = note.wAttr("id") ?: return@mapNotNull null
            if (id.toIntOrNull()?.let { it <= 0 } == true) return@mapNotNull null
            id to BlockNode.NoteBody(
                kind = kind,
                noteId = id,
                blocks = blockMapper.parseBlocks(note),
                anchor = SourceAnchor(part, "w:$tag")
            )
        }.toMap()
    }

    /** Resolves an optional part by relationship type, then conventional path. */
    private fun optionalPart(typeSuffix: String, fallback: String, anchorPart: String): String? {
        opc.partByRelationshipType(mainPart, typeSuffix)?.let { return it }
        opc.partByRelationshipType(anchorPart, typeSuffix)?.let { return it }
        return fallback.takeIf { opc.part(it) != null }
    }

    private data class CommentExtended(
        val parentParaId: String?,
        val done: Boolean,
        val dateUtc: String?
    )

    private data class CommentIds(val durableId: String?)

    private fun commentExtendedByParaId(document: Document?): Map<String, CommentExtended> {
        val root = document?.documentElement ?: return emptyMap()
        return root.descendantsOrSelf { it.matchesNs(Ns.W15, "commentEx") }
            .mapNotNull { ex ->
                val paraId = ex.attrNs(Ns.W15, "paraId") ?: return@mapNotNull null
                paraId to CommentExtended(
                    parentParaId = ex.attrNs(Ns.W15, "parentId"),
                    done = ex.attrNs(Ns.W15, "done")?.let { it == "1" || it.equals("true", true) } == true,
                    dateUtc = ex.attrNs(Ns.W15, "dateUtc")
                )
            }
            .toMap()
    }

    private fun commentIdsByParaId(document: Document?): Map<String, CommentIds> {
        val root = document?.documentElement ?: return emptyMap()
        return root.descendantsOrSelf { it.matchesNs(Ns.W16CID, "commentId") }
            .mapNotNull { cid ->
                val paraId = cid.attrNs(Ns.W16CID, "paraId") ?: return@mapNotNull null
                paraId to CommentIds(durableId = cid.attrNs(Ns.W16CID, "durableId"))
            }
            .toMap()
    }

    private fun commentEditedAtByParaId(document: Document?): Map<String, String> {
        val root = document?.documentElement ?: return emptyMap()
        return root.descendantsOrSelf { it.matchesNs(Ns.W16CEX, "commentExtensible") }
            .mapNotNull { ex ->
                val paraId = ex.attrNs(Ns.W14, "paraId")
                    ?: ex.attrNs(Ns.W15, "paraId")
                    ?: return@mapNotNull null
                val dateUtc = ex.attrNs(Ns.W16CEX, "dateUtc") ?: return@mapNotNull null
                paraId to dateUtc
            }
            .toMap()
    }

    /** `people.xml` authors are parsed for presence; mention resolution is
     *  deferred to the editor layer (WF-M6). */
    private fun parsePeople(document: Document?) {
        val root = document?.documentElement ?: return
        root.descendantsOrSelf { it.matchesNs(Ns.W15, "person") }
    }

    private fun Element.descendantsOrSelf(predicate: (Element) -> Boolean): List<Element> {
        val output = mutableListOf<Element>()
        fun walk(node: org.w3c.dom.Node) {
            val children = node.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i) as? Element ?: continue
                if (predicate(child)) output += child
                walk(child)
            }
        }
        if (predicate(this)) output += this
        walk(this)
        return output
    }

    private fun plainText(blocks: List<BlockNode>): String = blocks.filterIsInstance<BlockNode.Paragraph>()
        .joinToString("\n") { paragraph ->
            paragraph.inlines.filterIsInstance<com.tosin.docprocessor.domain.document.model.InlineNode.Text>()
                .joinToString("") { it.text }
        }
}
