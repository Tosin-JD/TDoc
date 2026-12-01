package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.doc.DocSprm.PapDelta
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/**
 * Resolves effective paragraph and character properties for a character
 * position, combining the stylesheet, PAPX/CHPX runs and piece-level Prc
 * overrides. Caches results by (fc, piece) so the assembly loop stays linear.
 */
internal class DocStyleProjection(
    private val text: DocTextStream,
    private val chpxRuns: DocFkp.RunTable,
    private val papxRuns: DocFkp.RunTable,
    private val stylesheet: DocStyleSheet,
    private val prcs: List<ByteArray>,
    private val piecePrcs: List<Int?>,
    private val dataStream: ByteArray
) {
    private val papCache = HashMap<Long, EffectivePap>()
    private val chpCache = HashMap<Long, TextStyle>()
    private val cfSpecCache = HashMap<Long, Boolean>()

    /** Effective paragraph properties for the character at [charIndex]. */
    fun effectivePap(fc: Int, charIndex: Int): EffectivePap {
        val pieceIdx = text.pieceOf.getOrElse(charIndex) { 0 }
        val key = (fc.toLong() shl 20) or pieceIdx.toLong()
        papCache[key]?.let { return it }
        val run = papxRuns.lookup(fc)
        val style = stylesheet.get(run?.istd ?: 0)
        var delta = style.pap
        run?.papx?.let { papx ->
            if (papx.size > 2) {
                val d = PapDelta()
                DocSprm.applyPapSprms(papx.copyOfRange(2, papx.size), dataStream, d)
                delta = delta.merge(d)
            }
        }
        pieceGrpprl(pieceIdx)?.let { prc ->
            val d = PapDelta()
            DocSprm.applyPapSprms(prc, dataStream, d)
            delta = delta.merge(d)
        }
        val result = EffectivePap(run?.istd ?: 0, delta)
        papCache[key] = result
        return result
    }

    /** Effective character style for the character at [charIndex]. */
    fun charStyle(fc: Int, charIndex: Int, paraIstd: Int): TextStyle {
        val pieceIdx = text.pieceOf.getOrElse(charIndex) { 0 }
        val key = (fc.toLong() shl 20) or pieceIdx.toLong()
        chpCache[key]?.let { return it }
        val chpxRun = chpxRuns.lookup(fc)
        val chpxIstd = chpxRun?.chpx?.let { DocSprm.chpxIstd(it) }
        val istd = chpxIstd ?: paraIstd
        val base = stylesheet.get(istd).chp
        var props = base.copy()
        chpxRun?.chpx?.let { props = applyChpx(it, props, base) }
        pieceGrpprl(pieceIdx)?.let { props = applyChpx(it, props, base) }
        // sprmCPicLocation can also arrive via the piece prc.
        val pic = chpxRun?.chpx?.let { DocSprm.chpxPicLocation(it) }
            ?: pieceGrpprl(pieceIdx)?.let { DocSprm.chpxPicLocation(it) }
        if (pic != null) props.fcPic = pic
        val style = props.toTextStyle { null }
        chpCache[key] = style
        return style
    }

    /** Appends styled text, coalescing adjacent runs with identical style. */
    fun appendText(para: ParaAcc, s: String, fc: Int, charIndex: Int) {
        val pap = effectivePap(fc, charIndex)
        val style = charStyle(fc, charIndex, pap.istd)
        // Coalesce adjacent text with identical style.
        val last = para.inlines.lastOrNull()
        if (last is InlineNode.Text && last.style == style) {
            para.inlines[para.inlines.lastIndex] =
                InlineNode.Text(last.text + s, style, last.anchor)
        } else {
            para.inlines += InlineNode.Text(s, style)
        }
    }

    /** Picture location from the CHPX or piece Prc, if present. */
    fun picLocation(fc: Int, charIndex: Int): Int? {
        val pieceIdx = text.pieceOf.getOrElse(charIndex) { 0 }
        chpxRuns.lookup(fc)?.chpx?.let { DocSprm.chpxPicLocation(it) }?.let { return it }
        return pieceGrpprl(pieceIdx)?.let { DocSprm.chpxPicLocation(it) }
    }

    /**
     * `sprmCFSpec` for the char at [charIndex]: true when its CHPX (run or
     * piece grpprl) marks it as a special character — field begin/separator/
     * end (0x13/0x14/0x15) per MS-DOC Plcfld (WF-L1).
     */
    fun cfSpec(fc: Int, charIndex: Int): Boolean {
        val pieceIdx = text.pieceOf.getOrElse(charIndex) { 0 }
        val key = (fc.toLong() shl 20) or pieceIdx.toLong()
        cfSpecCache[key]?.let { return it }
        var spec = false
        chpxRuns.lookup(fc)?.chpx?.let { if (DocSprm.chpxCfSpec(it)) spec = true }
        if (!spec) pieceGrpprl(pieceIdx)?.let { if (DocSprm.chpxCfSpec(it)) spec = true }
        cfSpecCache[key] = spec
        return spec
    }

    /** grpprl bytes for the piece at [pieceIdx], resolved through the CLX Prc table. */
    private fun pieceGrpprl(pieceIdx: Int): ByteArray? =
        piecePrcs.getOrNull(pieceIdx)?.let { prcs.getOrNull(it) }
}
