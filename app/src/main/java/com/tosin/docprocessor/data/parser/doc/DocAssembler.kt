package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.ResourceCollector
import com.tosin.docprocessor.data.parser.doc.DocSprm.PapDelta
import com.tosin.docprocessor.data.parser.doc.DocSprm.Tap
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle

/**
 * Walks the character stream and assembles [BlockNode]s: paragraphs with
 * resolved character/paragraph styles, headings, lists, tables (via `\u0007`
 * cell marks and TAP row properties) and inline pictures.
 *
 * The loop owns the accumulators and field-character recognition; paragraph
 * emission, field state and property resolution live in focused collaborators.
 */
class DocAssembler(
    private val text: DocTextStream,
    private val chpxRuns: DocFkp.RunTable,
    private val papxRuns: DocFkp.RunTable,
    private val stylesheet: DocStyleSheet,
    private val prcs: List<ByteArray>,
    private val piecePrcs: List<Int?>,
    private val dataStream: ByteArray,
    private val resources: ResourceCollector,
    private val diagnostics: DiagnosticsCollector
) {
    private val tableAssembler = DocTableAssembler()
    private val styleProjection = DocStyleProjection(
        text, chpxRuns, papxRuns, stylesheet, prcs, piecePrcs, dataStream
    )
    private val fields = DocFieldAssembler { para, s, fc, index ->
        styleProjection.appendText(para, s, fc, index)
    }
    private val emitter = DocParagraphEmitter(stylesheet, tableAssembler)

    /** Assembles block nodes for the character range from [from] (inclusive) to [to] (exclusive). */
    fun buildBlocks(from: Int, to: Int): List<BlockNode> {
        val para = ParaAcc()

        fun onParagraphEnd(c: Char, fc: Int, charIndex: Int) {
            val inlines = para.take()
            val pap = styleProjection.effectivePap(fc, charIndex)
            emitter.onParagraphEnd(c, pap, inlines)
        }

        var i = from
        while (i < to) {
            val c = text.chars[i]
            val fc = text.fcs[i]
            // WF-L1: field state — 0x13 begin / 0x14 separate / 0x15 end chars
            // marked with sprmCFSpec. Instruction text sits between begin and
            // separate (or end); the cached result sits between separate and end.
            val isFldChar = c == '\u0013' || c == '\u0014' || c == '\u0015'
            if (isFldChar && styleProjection.cfSpec(fc, i)) {
                fields.onFieldChar(c, para)
                i++
                continue
            }
            if (fields.append(c, fc, i, para)) {
                i++
                continue
            }
            when (c) {
                '\r', '\u0007' -> onParagraphEnd(c, fc, i)
                '\t' -> styleProjection.appendText(para, "\t", fc, i)
                '\u000B' -> para.inlines += InlineNode.Break(BreakKind.LINE)
                '\u001E' -> styleProjection.appendText(para, "-", fc, i)
                '\u0001' -> {
                    // Picture: CHPX sprmCPicLocation → Data stream PICF → blip.
                    val picFc = styleProjection.picLocation(fc, i)
                    val blip = picFc?.let { DocImages.picfAt(dataStream, it) }
                    if (blip != null) {
                        val uri = "doc/image-${resources.resources().size}.${blip.extension}"
                        resources.add(uri, blip.mediaType, blip.bytes)
                        para.inlines += InlineNode.Drawing(resourceId = uri)
                    }
                }
                '\n', '\u000C' -> Unit // stray control chars dropped
                else -> if (c >= ' ' || c == '	') {
                    styleProjection.appendText(para, c.toString(), fc, i)
                }
            }
            i++
        }
        // Trailing paragraph + table/list flush.
        if (to > from) onParagraphEnd('\r', text.fcs[to - 1], to - 1)
        return emitter.finish()
    }
}

/** Accumulates inline nodes for the current paragraph or field result. */
internal class ParaAcc {
    val inlines = ArrayList<InlineNode>()
    var style: ParagraphStyle? = null

    fun take(): List<InlineNode> = inlines.toList().also { inlines.clear() }
}

/** Accumulates block nodes for the current table cell. */
internal class CellAcc {
    val blocks = ArrayList<BlockNode>()

    fun take(): List<BlockNode> = blocks.toList().also { blocks.clear() }
}

/** Cells accumulated for one table row. */
internal class RowAcc(val cells: MutableList<List<BlockNode>> = ArrayList())

/** One emitted table row and its optional TAP row properties. */
internal data class DocRow(val cells: List<List<BlockNode>>, val tap: Tap?)

/** Effective paragraph properties for a run, including its style id. */
internal class EffectivePap(val istd: Int, val effective: PapDelta)
