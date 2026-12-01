package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.doc.DocBinary.u16
import com.tosin.docprocessor.data.parser.doc.DocBinary.u32

/**
 * Reads the fixed-offset fields of the Word 97+ File Information Block (FIB)
 * at the start of the `WordDocument` stream. Offsets follow MS-DOC /
 * FibRgFcLcb97 layout; the fc/lcb pairs all live in the table stream
 * (`0Table`/`1Table`).
 */
class FibReader internal constructor(private val fib: ByteArray) {

    val wIdent: Int = u16(fib, 0x00) ?: 0
    val nFib: Int = u16(fib, 0x02) ?: 0
    val lid: Int = u16(fib, 0x06) ?: 0

    /** FibBase flags (u16 @ 0x0A). */
    private val flags: Int = u16(fib, 0x0A) ?: 0

    /** fEncrypted: the document is encrypted/obfuscated. */
    val encrypted: Boolean get() = flags and FLAG_ENCRYPTED != 0

    /** fWhichTblStm: table-stream offsets refer to `1Table` instead of `0Table`. */
    val whichTableStream: Boolean get() = flags and FLAG_WHICH_TBL_STM != 0

    /** fFarEast: lidFE (FibRgLw97) applies for double-byte text. */
    private val farEast: Boolean get() = flags and FLAG_FAR_EAST != 0

    /** fcMin/fcMac: byte range of the text in the WordDocument stream. */
    val fcMin: Int = (u32(fib, 0x18) ?: 0).toInt()
    val fcMac: Int = (u32(fib, 0x1C) ?: 0).toInt()

    /** Character counts (FibRgLw97) bounding the piece table's CP space. */
    val ccpText: Int = (u32(fib, 0x4C) ?: 0).toInt()
    val ccpFtn: Int = (u32(fib, 0x50) ?: 0).toInt()
    val ccpHdd: Int = (u32(fib, 0x54) ?: 0).toInt()
    val ccpMcr: Int = (u32(fib, 0x58) ?: 0).toInt()
    val ccpAtn: Int = (u32(fib, 0x5C) ?: 0).toInt()
    val ccpEdn: Int = (u32(fib, 0x60) ?: 0).toInt()

    /** Language id for compressed-piece decoding (lid or lidFE). */
    val textLanguageId: Int
        get() = if (farEast) {
            (u16(fib, 0x3C) ?: 0).takeIf { it != 0 } ?: lid
        } else lid

    // --- FC/LCB pairs inside fibRgFcLcb97 (blob starts at absolute 0x9A) ---

    /** Style sheet (STSHF) in the table stream. */
    val fcStshf: Int get() = fcLcb(FIELD_STSHF).first
    val lcbStshf: Int get() = fcLcb(FIELD_STSHF).second

    /** PlcfBteChpx: BTE list of CHP FKP page numbers (table stream). */
    val fcPlcfBteChpx: Int get() = fcLcb(FIELD_PLCFBTECHPX).first
    val lcbPlcfBteChpx: Int get() = fcLcb(FIELD_PLCFBTECHPX).second

    /** PlcfBtePapx: BTE list of PAP FKP page numbers (table stream). */
    val fcPlcfBtePapx: Int get() = fcLcb(FIELD_PLCFBTEPAPX).first
    val lcbPlcfBtePapx: Int get() = fcLcb(FIELD_PLCFBTEPAPX).second

    /** CLX: complex-file table (grpprls + piece table) in the table stream. */
    val fcClx: Int get() = fcLcb(FIELD_CLX).first
    val lcbClx: Int get() = fcLcb(FIELD_CLX).second

    /** Plc numbered in footnote/endnote reference + text position lists. */
    fun fcLcbAt(fibOffset: Int): Pair<Int, Int> =
        ((u32(fib, fibOffset) ?: 0).toInt() to (u32(fib, fibOffset + 4) ?: 0).toInt())

    private fun fcLcb(fieldIndex: Int): Pair<Int, Int> {
        val off = FIB_RG_FC_LCB_OFFSET + fieldIndex * FC_LCB_ENTRY_SIZE
        return (u32(fib, off)?.toInt() ?: 0) to (u32(fib, off + 4)?.toInt() ?: 0)
    }

    companion object {
        const val W_IDENT = 0xA5EC

        private const val FLAG_ENCRYPTED = 0x0100
        private const val FLAG_WHICH_TBL_STM = 0x0200
        private const val FLAG_FAR_EAST = 0x4000

        /** fibRgFcLcb97 blob start (absolute offset in WordDocument stream). */
        private const val FIB_RG_FC_LCB_OFFSET = 0x9A
        private const val FC_LCB_ENTRY_SIZE = 8

        // Field ordinals inside fibRgFcLcb97.
        private const val FIELD_STSHF = 1
        private const val FIELD_PLCFBTECHPX = 12
        private const val FIELD_PLCFBTEPAPX = 13
        private const val FIELD_CLX = 33

        // Absolute FIB offsets of fc/lcb pairs used for note extraction.
        const val FC_LCB_FTN_REF = 0xAA
        const val FC_LCB_FTN_TXT = 0xB2
        const val FC_LCB_ENDNOTE_REF = 0x20A
        const val FC_LCB_ENDNOTE_TXT = 0x212

        fun fromWordDocument(stream: ByteArray): FibReader? {
            if (stream.size < 0x60) return null
            val reader = FibReader(stream)
            return if (reader.wIdent == W_IDENT) reader else null
        }
    }
}
