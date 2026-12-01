package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.doc.DocBinary.u16
import com.tosin.docprocessor.data.parser.doc.DocBinary.u32
import com.tosin.docprocessor.data.parser.doc.DocSprm.Operand
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign

/**
 * Character properties accumulated from a CHPX grpprl (or a style's CHP
 * layer). Tri-state booleans: null = unspecified.
 */
class DocCharProps {
    var bold: Boolean? = null
    var italic: Boolean? = null
    var strike: Boolean? = null
    var dstrike: Boolean? = null
    var underline: Int? = null // raw kul value
    var fontAscii: Int? = null // ftc index into the font table
    var hps: Int? = null // half-points
    var hpsPos: Int? = null // baseline position half-points (super/sub)
    var icoHighlight: Int? = null
    var fHighlight: Boolean = false
    var cvColor: Int? = null // Colorref 0x00BBGGRR
    var sfxText: Int? = null // 1 super, 2 sub, ...
    var lid: Int? = null
    var ftcSym: Int? = null
    var xchSym: Int? = null
    var fSpec: Boolean = false
    var fcPic: Int? = null
    var dxaSpace: Int? = null

    fun copy(): DocCharProps {
        val d = DocCharProps()
        d.bold = bold; d.italic = italic; d.strike = strike; d.dstrike = dstrike
        d.underline = underline; d.fontAscii = fontAscii; d.hps = hps
        d.hpsPos = hpsPos; d.icoHighlight = icoHighlight; d.fHighlight = fHighlight
        d.cvColor = cvColor; d.sfxText = sfxText; d.lid = lid
        d.ftcSym = ftcSym; d.xchSym = xchSym; d.fSpec = fSpec
        d.fcPic = fcPic; d.dxaSpace = dxaSpace
        return d
    }
}

/** Applies a CHPX grpprl over [current]; toggles resolve against [styleBase]. */
fun applyChpx(grpprl: ByteArray, current: DocCharProps, styleBase: DocCharProps): DocCharProps {
    val out = current.copy()
    DocSprm.walk(grpprl) { sprm, operand ->
        if (DocSprm.type(sprm) != DocSprm.TYPE_CHP) return@walk
        when (DocSprm.op(sprm)) {
            0x35 -> DocSprm.toggle(operand, styleBase.bold == true)?.let { out.bold = it }
            0x36 -> DocSprm.toggle(operand, styleBase.italic == true)?.let { out.italic = it }
            0x37 -> DocSprm.toggle(operand, styleBase.strike == true)?.let { out.strike = it }
            0x53 -> DocSprm.toggle(operand, styleBase.dstrike == true)?.let { out.dstrike = it }
            0x3D -> out.fontAscii = operand.u16 // sprmCFac / ftcAscii
            0x3E -> out.underline = operand.u8 // sprmCKul
            0x0C -> { // sprmCHighlight: operand = WdColorIndex-ish byte
                out.icoHighlight = operand.u8
                out.fHighlight = operand.u8 != 0
            }
            0x42 -> Unit // sprmCIco (icon) — symbol fonts only
            0x43, 0x49 -> out.hps = operand.i16 // sprmCHps absolute half-points
            0x40 -> out.dxaSpace = operand.i16 // sprmCDxaSpace letter spacing
            0x44 -> { // sprmCHps delta (i8 half-point units *2)
                out.hps = (out.hps ?: styleBase.hps ?: 0) + operand.i8 * 2
            }
            0x48 -> Unit // sprmCIss script size — approximated via sfxText
            0x59 -> out.sfxText = operand.u8 // sprmCSfxText
            0x6D -> out.lid = operand.u16 // sprmCLidDefault
            0x70 -> out.cvColor = operand.i32 // sprmCCv Colorref
            0x09 -> { // sprmCSym: ftcSym + xchSym
                out.ftcSym = operand.u16At(0)
                out.xchSym = operand.u16At(2)
            }
            0x03 -> { // sprmCPicLocation (type CHP variant)
                out.fcPic = operand.i32
            }
            0x33 -> out.fSpec = DocSprm.flag(operand) // sprmCFSpec
            else -> Unit
        }
    }
    return out
}

/** Converts accumulated [DocCharProps] into the domain [TextStyle]. */
fun DocCharProps.toTextStyle(fontNames: (Int) -> String?): TextStyle {
    val sizePt = hps?.let { it / 2.0 }
    val va = when (sfxText) {
        1 -> VerticalAlign.SUPERSCRIPT
        2 -> VerticalAlign.SUBSCRIPT
        else -> hpsPos?.let {
            if (it > 0) VerticalAlign.SUPERSCRIPT else if (it < 0) VerticalAlign.SUBSCRIPT else null
        }
    }
    return TextStyle(
        fontAscii = fontAscii?.let { fontNames(it) },
        fontHAnsi = fontAscii?.let { fontNames(it) },
        fontSizePoints = sizePt,
        bold = bold,
        italic = italic,
        strike = (strike == true || dstrike == true).takeIf { it },
        underline = when (underline) {
            0 -> UnderlineKind.NONE
            1, 2 -> UnderlineKind.SINGLE
            3 -> UnderlineKind.DOUBLE
            4 -> UnderlineKind.DOTTED
            5, 6, 7 -> UnderlineKind.DASHED
            8 -> UnderlineKind.WAVE
            else -> null
        },
        verticalAlign = va,
        color = cvColor?.let { colorrefToHex(it) },
        highlight = if (fHighlight) highlightName(icoHighlight ?: 0) else null,
        letterSpacingPoints = dxaSpace?.let { it / 20.0 }
    )
}

/** COLORREF (0x00BBGGRR) → "#RRGGBB". */
internal fun colorrefToHex(cv: Int): String {
    val b = (cv ushr 16) and 0xFF
    val g = (cv ushr 8) and 0xFF
    val r = cv and 0xFF
    return "#%02X%02X%02X".format(r, g, b)
}

/** WdColorIndex highlight index → OOXML `w:highlight` name. */
internal fun highlightName(index: Int): String? = when (index) {
    1 -> "black"
    2 -> "blue"
    3 -> "cyan"
    4 -> "green"
    5 -> "magenta"
    6 -> "red"
    7 -> "yellow"
    8 -> "darkBlue"
    9 -> "darkCyan"
    10 -> "darkGreen"
    11 -> "darkMagenta"
    12 -> "darkRed"
    13 -> "darkYellow"
    14 -> "darkGray"
    15 -> "lightGray"
    else -> null
}

// ---------------------------------------------------------------------------
// STSHF style sheet (in the table stream)
// ---------------------------------------------------------------------------

/** One resolved style: effective char props, pap delta, heading level. */
class DocStyle {
    var chp = DocCharProps()
    var pap = DocSprm.PapDelta()
    var headingLevel: Int? = null
    var styleName: String? = null
}

class DocStyleSheet {
    private val styles = HashMap<Int, DocStyle>()
    private val stds = HashMap<Int, StdRecord>()

    private class StdRecord(
        val sti: Int,
        val istdBase: Int,
        val isParagraph: Boolean,
        val upxPapx: ByteArray, // includes leading u16 istd
        val upxChpx: ByteArray
    )

    fun get(istd: Int): DocStyle = styles[istd] ?: DocStyle()

    companion object {
        private const val ISTD_NIL = 0xFFF

        fun parse(wordDoc: ByteArray, tableStream: ByteArray, fc: Int, lcb: Int): DocStyleSheet {
            val sheet = DocStyleSheet()
            val stsh = DocBinary.slice(tableStream, fc, lcb) ?: return sheet
            val cbStshi = u16(stsh, 0) ?: return sheet
            val cstd = u16(stsh, 2) ?: return sheet
            val cbStdBase = u16(stsh, 4) ?: 0
            var pos = 2 + cbStshi
            for (istd in 0 until cstd) {
                val cbStd = u16(stsh, pos) ?: break
                pos += 2
                if (cbStd == 0) continue
                val record = DocBinary.slice(stsh, pos, cbStd) ?: break
                pos += cbStd
                parseStd(record, cbStdBase)?.let { sheet.stds[istd] = it }
            }
            // Resolve each style's istdBase chain root-to-leaf.
            val memo = HashMap<Int, DocStyle>()
            for (istd in sheet.stds.keys) {
                resolve(istd, sheet.stds, memo)?.let { sheet.styles[istd] = it }
            }
            return sheet
        }

        private fun parseStd(record: ByteArray, cbStdBase: Int): StdRecord? {
            val first = u16(record, 0) ?: return null
            val sti = first and 0x0FFF
            val second = u16(record, 2) ?: return null
            val sgc = second and 0x000F // 1 = paragraph, 2 = character
            val istdBase = (second ushr 4) and 0x0FFF
            val cupx = (u16(record, 4) ?: 0) and 0x000F
            // Xstz style name follows the fixed STDF area; UPX payloads follow it.
            val nameOff = maxOf(cbStdBase, 10)
            val nameLen = u16(record, nameOff) ?: 0
            var upxPos = nameOff + 2 + nameLen * 2 + 2
            val upx = ArrayList<ByteArray>()
            for (i in 0 until cupx) {
                if (upxPos % 2 == 1) upxPos++
                val cb = u16(record, upxPos) ?: break
                val payload = DocBinary.slice(record, upxPos + 2, cb) ?: break
                upx += payload
                upxPos += 2 + cb
            }
            val isParagraph = sgc == 1
            val papx = if (isParagraph) upx.getOrNull(0) ?: ByteArray(0) else ByteArray(0)
            val chpx = upx.getOrNull(if (isParagraph) 1 else 0) ?: ByteArray(0)
            return StdRecord(sti, istdBase, isParagraph, papx, chpx)
        }

        private fun resolve(
            istd: Int,
            stds: Map<Int, StdRecord>,
            memo: MutableMap<Int, DocStyle>
        ): DocStyle? {
            memo[istd]?.let { return it }
            // Walk root-ward collecting the istdBase chain, then apply
            // root-to-leaf so each level inherits the resolved parent state.
            val chain = ArrayList<Int>()
            var parent: DocStyle? = null
            var cursor: Int? = istd
            val visiting = HashSet<Int>()
            while (cursor != null) {
                val cur = cursor
                memo[cur]?.let { parent = it; break }
                if (!visiting.add(cur)) break // cycle: cut
                val std = stds[cur] ?: break
                chain += cur
                cursor = if (std.istdBase != ISTD_NIL && std.istdBase != cur) std.istdBase else null
            }
            var resolved = parent ?: DocStyle()
            for (cur in chain.asReversed()) {
                val std = stds[cur] ?: continue
                val curStyle = DocStyle()
                curStyle.chp = resolved.chp.copy()
                curStyle.pap = resolved.pap.merge(DocSprm.PapDelta())
                curStyle.headingLevel = resolved.headingLevel
                if (std.isParagraph && std.upxPapx.size >= 2) {
                    val delta = DocSprm.PapDelta()
                    DocSprm.applyPapSprms(std.upxPapx.copyOfRange(2, std.upxPapx.size), ByteArray(0), delta)
                    curStyle.pap = curStyle.pap.merge(delta)
                }
                if (std.upxChpx.isNotEmpty()) {
                    curStyle.chp = applyChpx(std.upxChpx, curStyle.chp, resolved.chp)
                }
                if (std.sti in 1..9) curStyle.headingLevel = std.sti
                memo[cur] = curStyle
                resolved = curStyle
            }
            return memo[istd] ?: resolved.takeIf { it !== parent }
        }
    }
}
