package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.doc.DocBinary.i16
import com.tosin.docprocessor.data.parser.doc.DocBinary.i32
import com.tosin.docprocessor.data.parser.doc.DocBinary.u16

/**
 * Sprm (single property modifier) walking and application per MS-DOC.
 * A grpprl is a sequence of sprms; each sprm is a u16 opcode
 * ([sizeCode:3][special:1][type:3][op:9]) followed by an operand whose
 * width is determined by sizeCode. Properties are matched on (type, op) so
 * size-code/special-bit variants decode uniformly.
 */
object DocSprm {

    const val TYPE_PAP = 1
    const val TYPE_CHP = 2
    const val TYPE_PIC = 3
    const val TYPE_SEP = 4
    const val TYPE_TAP = 5

    fun op(sprm: Int): Int = sprm and 0x1FF
    fun type(sprm: Int): Int = (sprm ushr 10) and 0x7

    /** Operand of a sprm as raw bytes plus decoded integer views. */
    class Operand(val bytes: ByteArray) {
        val u8: Int get() = bytes.firstOrNull()?.toInt()?.and(0xFF) ?: 0
        val i8: Int get() = bytes.firstOrNull()?.toInt() ?: 0
        val u16: Int get() = DocBinary.u16(bytes, 0) ?: 0
        val i16: Int get() = DocBinary.i16(bytes, 0) ?: 0
        val i32: Int get() = DocBinary.i32(bytes, 0) ?: 0
        fun u16At(i: Int): Int = DocBinary.u16(bytes, i) ?: 0
        fun u8At(i: Int): Int = bytes.getOrNull(i)?.toInt()?.and(0xFF) ?: 0
    }

    /**
     * Iterates sprms in [grpprl]. [onSprm] receives the full opcode and its
     * operand sliced to the declared length.
     */
    fun walk(grpprl: ByteArray, onSprm: (sprm: Int, operand: Operand) -> Unit) {
        var pos = 0
        while (pos + 2 <= grpprl.size) {
            val opcode = DocBinary.u16(grpprl, pos) ?: break
            pos += 2
            val len = operandLength(opcode, grpprl, pos)
            if (len < 0 || pos + len > grpprl.size) break
            onSprm(opcode, Operand(grpprl.copyOfRange(pos, pos + len)))
            pos += len
        }
    }

    /** Operand byte length for [opcode] given remaining grpprl bytes at [pos]. */
    fun operandLength(opcode: Int, grpprl: ByteArray, pos: Int): Int {
        return when (opcode ushr 13) {
            0, 1 -> 1
            2, 4, 5 -> 2
            3 -> 4
            7 -> 3
            else -> {
                when {
                    // sprmTDefTable: u16 cb then payload of cb bytes.
                    opcode == 0xD608 -> (DocBinary.u16(grpprl, pos)?.toInt() ?: 0) + 1
                    // sprmPHugePapx / other complex sprms: u8 length prefix.
                    else -> (grpprl.getOrNull(pos)?.toInt()?.and(0xFF) ?: 0) + 1
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Toggle resolution: 0 → false, 1 → true, 0x80 → base, 0x81 → !base.
    // ------------------------------------------------------------------

    fun toggle(operand: Operand, base: Boolean): Boolean? = when (operand.u8) {
        0 -> false
        1 -> true
        0x80 -> base
        0x81 -> !base
        else -> null
    }

    fun flag(operand: Operand): Boolean = operand.u8 != 0

    // ------------------------------------------------------------------
    // CHPX helpers
    // ------------------------------------------------------------------

    /** `sprmCIstd` character-style index inside a CHPX grpprl. */
    fun chpxIstd(grpprl: ByteArray): Int? {
        var istd: Int? = null
        walk(grpprl) { sprm, operand ->
            if (type(sprm) == TYPE_CHP && op(sprm) == 0x30) istd = operand.u16
        }
        return istd
    }

    /** `sprmCPicLocation` Data-stream offset inside a CHPX grpprl. */
    fun chpxPicLocation(grpprl: ByteArray): Int? {
        var location: Int? = null
        walk(grpprl) { sprm, operand ->
            if (type(sprm) == TYPE_PIC && op(sprm) == 0x03) location = operand.i32
        }
        return location
    }

    /**
     * `sprmCFSpec` (0x0855) inside a CHPX grpprl: marks characters with a
     * special meaning — field begin/separator/end (0x13/0x14/0x15), pictures,
     * annotation references, etc. (WF-L1). The operand is a ToggleOperand;
     * field characters always carry the applied value 1.
     */
    fun chpxCfSpec(grpprl: ByteArray): Boolean {
        var spec = false
        walk(grpprl) { sprm, operand ->
            if (type(sprm) == TYPE_CHP && op(sprm) == 0x55 && operand.u8 == 1) spec = true
        }
        return spec
    }

    // ------------------------------------------------------------------
    // PAPX application → PapDelta
    // ------------------------------------------------------------------

    fun applyPapSprms(grpprl: ByteArray, dataStream: ByteArray, delta: PapDelta) {
        walk(grpprl) { sprm, operand ->
            val t = type(sprm)
            val o = op(sprm)
            when {
                t == TYPE_PAP && o == 0x00 -> delta.istd = operand.i8 // sprmPIstd
                t == TYPE_PAP && o == 0x03 -> delta.jc = operand.u8
                t == TYPE_PAP && o == 0x05 -> delta.keepNext = flag(operand)
                t == TYPE_PAP && o == 0x06 -> delta.keepLines = flag(operand)
                t == TYPE_PAP && o == 0x07 -> delta.pageBreakBefore = flag(operand)
                t == TYPE_PAP && o == 0x0A -> delta.ilvl = operand.u8
                t == TYPE_PAP && o == 0x0B -> delta.ilfo = operand.u16
                t == TYPE_PAP && o == 0x0D -> delta.tabs = operand.bytes.copyOf()
                t == TYPE_PAP && o == 0x0E -> delta.dxaRight = operand.i16
                t == TYPE_PAP && o == 0x0F -> delta.dxaLeft = operand.i16
                t == TYPE_PAP && o == 0x11 -> delta.dxaLeft1 = operand.i16
                t == TYPE_PAP && o == 0x12 -> delta.lspd = operand.bytes.copyOf()
                t == TYPE_PAP && o == 0x13 -> delta.dyaBefore = operand.i16
                t == TYPE_PAP && o == 0x14 -> delta.dyaAfter = operand.i16
                t == TYPE_PAP && o == 0x16 -> delta.inTable = flag(operand)
                t == TYPE_PAP && o == 0x17 -> delta.ttp = flag(operand)
                t == TYPE_PAP && o == 0x31 -> delta.widowControl = flag(operand)
                t == TYPE_PAP && o == 0x40 -> {
                    // sprmPOutLvl: 0-8 → outline level, 9 → body text.
                    val v = operand.u8
                    delta.outlineLevel = if (v < 9) v + 1 else null
                    delta.outlineCleared = v >= 9
                }
                t == TYPE_PAP && o == 0x46 -> {
                    // sprmPHugePapx: real grpprl lives in the Data stream,
                    // u32 offset then u16 cb then grpprl bytes.
                    val off = operand.i32
                    if (off >= 0) {
                        val cb = DocBinary.u16(dataStream, off)?.toInt() ?: 0
                        val huge = DocBinary.slice(dataStream, off + 2, cb)
                        if (huge != null) applyPapSprms(huge, ByteArray(0), delta)
                    }
                }
                t == TYPE_PAP && o == 0x49 -> delta.itap = operand.i32
                t == TYPE_PAP && o == 0x4A -> delta.itap = (delta.itap ?: 0) + operand.i32
                t == TYPE_PAP && o == 0x4B -> delta.innerCell = flag(operand)
                t == TYPE_PAP && o == 0x4C -> delta.innerTtp = flag(operand)
                t == TYPE_TAP && o == 0x08 -> {
                    parseTdefTable(operand.bytes)?.let { tap ->
                        delta.tap = tap.copy(header = delta.tap?.header == true)
                    }
                }
                t == TYPE_TAP && o == 0x04 -> {
                    val on = flag(operand)
                    delta.tap = (delta.tap ?: Tap()).copy(header = on)
                }
                t == TYPE_TAP && o == 0x2B -> {
                    val itc = operand.u8At(1)
                    val mergeFlag = operand.u8At(2)
                    delta.tap?.cells?.getOrNull(itc)?.let { cell ->
                        cell.vertCont = mergeFlag == 0x01
                        cell.vertRestart = mergeFlag == 0x03
                    }
                }
                else -> Unit
            }
        }
    }

    /**
     * `TDefTableOperand`: u16 cb, u8 NumberOfColumns, `rgdxaCenter`
     * boundaries (i16 twips), then TC80 records (20 bytes each).
     */
    fun parseTdefTable(operand: ByteArray): Tap? {
        if (operand.size < 4) return null
        val columns = operand[2].toInt() and 0xFF
        if (columns > 63) return null
        val boundaries = ArrayList<Int>(columns + 1)
        for (i in 0..columns) {
            boundaries += i16(operand, 3 + i * 2) ?: return null
        }
        val cells = ArrayList<TapCell>(columns)
        repeat(columns) { cells += TapCell() }
        val tcBase = 3 + (columns + 1) * 2
        for (i in cells.indices) {
            val tcgrf = u16(operand, tcBase + i * TC80_SIZE) ?: break
            val horz = tcgrf and 0x3
            cells[i].horzCont = horz == 1
            cells[i].horzFirst = horz >= 2
            val vert = (tcgrf ushr 5) and 0x3
            cells[i].vertCont = vert == 1
            cells[i].vertRestart = vert == 3
        }
        return Tap(boundaries = boundaries, cells = cells, header = false)
    }

    // ------------------------------------------------------------------
    // Model types
    // ------------------------------------------------------------------

    class TapCell {
        var horzFirst: Boolean = false
        var horzCont: Boolean = false
        var vertRestart: Boolean = false
        var vertCont: Boolean = false
    }

    data class Tap(
        val boundaries: List<Int> = emptyList(),
        val cells: List<TapCell> = emptyList(),
        val header: Boolean = false
    )

    /**
     * Paragraph properties contributed by a PAPX or style PAPX. `null` fields
     * mean "not specified here" and inherit from the style chain.
     */
    class PapDelta {
        var istd: Int? = null
        var inTable: Boolean? = null
        var ttp: Boolean? = null
        var outlineLevel: Int? = null
        var outlineCleared: Boolean = false
        var ilvl: Int? = null
        var ilfo: Int? = null
        var itap: Int? = null
        var innerCell: Boolean? = null
        var innerTtp: Boolean? = null
        var jc: Int? = null
        var dxaLeft: Int? = null
        var dxaLeft1: Int? = null
        var dxaRight: Int? = null
        var dyaBefore: Int? = null
        var dyaAfter: Int? = null
        var lspd: ByteArray? = null
        var tabs: ByteArray? = null
        var keepNext: Boolean? = null
        var keepLines: Boolean? = null
        var pageBreakBefore: Boolean? = null
        var widowControl: Boolean? = null
        var tap: Tap? = null

        fun merge(over: PapDelta): PapDelta {
            val d = PapDelta()
            d.istd = over.istd ?: istd
            d.inTable = over.inTable ?: inTable
            d.ttp = over.ttp ?: ttp
            d.outlineLevel = over.outlineLevel ?: outlineLevel
            d.outlineCleared = over.outlineCleared || outlineCleared
            d.ilvl = over.ilvl ?: ilvl
            d.ilfo = over.ilfo ?: ilfo
            d.itap = over.itap ?: itap
            d.innerCell = over.innerCell ?: innerCell
            d.innerTtp = over.innerTtp ?: innerTtp
            d.jc = over.jc ?: jc
            d.dxaLeft = over.dxaLeft ?: dxaLeft
            d.dxaLeft1 = over.dxaLeft1 ?: dxaLeft1
            d.dxaRight = over.dxaRight ?: dxaRight
            d.dyaBefore = over.dyaBefore ?: dyaBefore
            d.dyaAfter = over.dyaAfter ?: dyaAfter
            d.lspd = over.lspd ?: lspd
            d.tabs = over.tabs ?: tabs
            d.keepNext = over.keepNext ?: keepNext
            d.keepLines = over.keepLines ?: keepLines
            d.pageBreakBefore = over.pageBreakBefore ?: pageBreakBefore
            d.widowControl = over.widowControl ?: widowControl
            d.tap = over.tap ?: tap
            return d
        }
    }

    private const val TC80_SIZE = 20
}
