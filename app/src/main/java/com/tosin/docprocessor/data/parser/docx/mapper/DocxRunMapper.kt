package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.elementsNs
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.data.parser.common.w
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.data.parser.docx.resolve.BulletGlyphMapper
import com.tosin.docprocessor.data.parser.docx.resolve.DocxRunProperties
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.RevisionDetails
import com.tosin.docprocessor.domain.document.model.RevisionKind
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.w3c.dom.Element

/** Result of scanning a single `w:r` element. */
data class RunChildren(
    val nodes: List<InlineNode>,
    val instructionText: String = "",
    val fieldChar: String? = null
)

/** Maps `w:r` (and its `rPr`) into ordered inline nodes. */
class DocxRunMapper(private val context: DocxMapContext) {

    private var blockMapper: DocxBlockMapper? = null

    /** Threaded from [DocxBlockMapper] so shapes with text payload can recurse into blocks. */
    fun attach(blockMapper: DocxBlockMapper) {
        this.blockMapper = blockMapper
    }

    fun runStyle(run: Element, baseStyle: TextStyle): TextStyle {
        val rPr = run.wFirst("rPr")
        var style = baseStyle
        rPr?.wFirst("rStyle")?.wAttr("val")?.let {
            style = style.mergedWith(context.styles.characterStyle(it))
                .copy(characterStyleId = it)
        }
        style = style.mergedWith(DocxRunProperties.parse(rPr))
        // Theme font names and theme colors become concrete values here.
        style = context.theme.resolve(style)
        return style
    }

    fun parseRun(run: Element, baseStyle: TextStyle): RunChildren {
        val style = runStyle(run, baseStyle)
        val nodes = mutableListOf<InlineNode>()
        val instruction = StringBuilder()
        var fieldChar: String? = null
        val anchor = SourceAnchor(context.part, "w:r")

        run.childNodes.let { children ->
            for (i in 0 until children.length) {
                val child = children.item(i) as? Element ?: continue
                when {
                    child.matchesNs(Ns.W, "t") || child.matchesNs(Ns.W, "delText") ->
                        if (child.textContent.isNotEmpty()) {
                            nodes += InlineNode.Text(child.textContent, style, anchor)
                        }

                    child.matchesNs(Ns.W, "tab") -> nodes += InlineNode.Tab(anchor)
                    child.matchesNs(Ns.W, "br") -> {
                        val kind = when (child.wAttr("type")?.lowercase()) {
                            "page" -> BreakKind.PAGE
                            "column" -> BreakKind.COLUMN
                            else -> BreakKind.LINE
                        }
                        nodes += InlineNode.Break(kind, anchor)
                    }

                    child.matchesNs(Ns.W, "cr") -> nodes += InlineNode.Break(BreakKind.CARRIAGE, anchor)
                    child.matchesNs(Ns.W, "noBreakHyphen") -> nodes += InlineNode.NoBreakHyphen(anchor)
                    child.matchesNs(Ns.W, "softHyphen") -> nodes += InlineNode.SoftHyphen(anchor)
                    child.matchesNs(Ns.W, "sym") -> {
                        val font = child.wAttr("font")
                        nodes += InlineNode.Symbol(
                            characterCode = BulletGlyphMapper.decodeSymbol(child.wAttr("char"), font),
                            font = font,
                            anchor = anchor
                        )
                    }

                    child.matchesNs(Ns.W, "lastRenderedPageBreak") ->
                        nodes += InlineNode.Break(BreakKind.CACHED_PAGE, anchor)

                    child.matchesNs(Ns.W, "instrText") -> instruction.append(child.textContent)
                    child.matchesNs(Ns.W, "fldChar") -> fieldChar = child.wAttr("fldCharType")
                    child.matchesNs(Ns.W, "footnoteReference") -> nodes += InlineNode.NoteReference(
                        NoteKind.FOOTNOTE,
                        child.wAttr("id").orEmpty(),
                        SourceAnchor(context.part, "w:footnoteReference", nativeId = child.wAttr("id"))
                    )

                    child.matchesNs(Ns.W, "endnoteReference") -> nodes += InlineNode.NoteReference(
                        NoteKind.ENDNOTE,
                        child.wAttr("id").orEmpty(),
                        SourceAnchor(context.part, "w:endnoteReference", nativeId = child.wAttr("id"))
                    )

                    child.matchesNs(Ns.W, "commentReference") -> nodes += InlineNode.CommentReference(
                        child.wAttr("id").orEmpty(),
                        SourceAnchor(context.part, "w:commentReference", nativeId = child.wAttr("id"))
                    )

                    child.matchesNs(Ns.MC, "AlternateContent") -> {
                        // D-04: prefer mc:Choice (modern drawing), fall back to
                        // mc:Fallback (usually VML w:pict).
                        val branch = child.elementsNs(Ns.MC, "Choice").firstOrNull()
                            ?: child.elementsNs(Ns.MC, "Fallback").firstOrNull()
                        val drawingMapper = DocxDrawingMapper(context, blockMapper)
                        branch?.childNodes?.let { branchChildren ->
                            for (j in 0 until branchChildren.length) {
                                val node = branchChildren.item(j) as? Element ?: continue
                                when {
                                    node.matchesNs(Ns.W, "drawing") ->
                                        nodes += drawingMapper.parseDrawing(node)

                                    node.matchesNs(Ns.W, "pict") ->
                                        nodes += drawingMapper.parseVmlPicture(node)
                                }
                            }
                        }
                    }

                    child.matchesNs(Ns.W, "drawing") -> nodes += DocxDrawingMapper(context, blockMapper).parseDrawing(
                        child
                    )

                    child.matchesNs(Ns.W, "pict") -> nodes += DocxDrawingMapper(context, blockMapper).parseVmlPicture(
                        child
                    )

                    child.matchesNs(Ns.W, "object") -> {
                        context.diagnostics.preserve("w:object", "w:r")
                        val ole = child.descendantsNs(Ns.O, "OLEObject").firstOrNull()
                        val progId = ole?.getAttribute("ProgID")?.takeIf { it.isNotBlank() }
                        val name = ole?.getAttribute("ShapeID")?.takeIf { it.isNotBlank() }
                        nodes += InlineNode.Opaque(
                            com.tosin.docprocessor.data.parser.common.OpaqueFragmentCapture.capture(
                                child,
                                anchor,
                                listOfNotNull("embedded object not rendered", progId?.let { "ProgID=$it" }, name)
                                    .joinToString("; ")
                            )
                        )
                    }

                    child.matchesNs(Ns.W, "ruby") -> nodes += parseRuby(child, style)
                    // `w:annotationRef` never carries a comment id of its own;
                    // the sibling `w:commentReference` supplies identity.
                    child.matchesNs(Ns.W, "annotationRef") -> Unit
                }
            }
        }

        return RunChildren(
            nodes = formatChangeWrap(run, nodes),
            instructionText = instruction.toString(),
            fieldChar = fieldChar
        )
    }

    /** `w:rPrChange` marks a run-format revision; keep the run's current
     *  formatting visible inside a FORMAT_CHANGE revision node. */
    private fun formatChangeWrap(run: Element, nodes: List<InlineNode>): List<InlineNode> {
        if (nodes.isEmpty()) return nodes
        val rPr = run.wFirst("rPr")
        DocxChangeMarkers.warnUnhandled(rPr, context.diagnostics, "w:rPr")
        val change = rPr?.wFirst("rPrChange") ?: return nodes
        context.diagnostics.warning(
            "w:rPrChange",
            "Current run formatting retained; old run-property snapshot preserved as revision details"
        )
        return listOf(
            InlineNode.Revision(
                kind = RevisionKind.FORMAT_CHANGE,
                author = change.wAttr("author"),
                date = change.wAttr("date"),
                children = nodes,
                details = RevisionDetails(
                    changeId = change.wAttr("id")?.takeIf { it.isNotBlank() },
                    rsid = change.wAttr("rsid")?.takeIf { it.isNotBlank() },
                    kind = RevisionKind.FORMAT_CHANGE,
                    author = change.wAttr("author"),
                    date = change.wAttr("date"),
                    oldProperties = DocxChangeMarkers.oldPropertiesSnapshot(
                        change, context.part, "w:rPrChange"
                    )
                ),
                anchor = SourceAnchor(context.part, "w:rPrChange", nativeId = change.wAttr("id"))
            )
        )
    }

    private fun parseRuby(ruby: Element, style: TextStyle): InlineNode {
        val base = mutableListOf<InlineNode>()
        val rubyText = mutableListOf<InlineNode>()
        ruby.w("rubyBase")?.firstOrNull()?.let { baseElement ->
            baseElement.w("r").forEach { run ->
                parseRun(run, style).nodes.forEach(base::add)
            }
        }
        ruby.w("rt")?.firstOrNull()?.let { rtElement ->
            rtElement.w("r").forEach { run ->
                parseRun(run, style).nodes.forEach(rubyText::add)
            }
        }
        return InlineNode.Ruby(base = base, rubyText = rubyText, anchor = SourceAnchor(context.part, "w:ruby"))
    }
}
