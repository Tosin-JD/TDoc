package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.doc.DocBinary.u16
import com.tosin.docprocessor.data.parser.doc.DocBinary.u32

/**
 * CLX (complex file table) parsing: zero or more `Prc` grpprl blocks followed
 * by a `Pcdt` piece table (`PlcPcd` = n+1 CPs then n 8-byte PCDs). CPs count
 * UTF-16 code units.
 */
object DocPieceTable {

    /** A PCD: maps a CP range to bytes in the WordDocument stream. */
    data class Piece(
        val cpStart: Int,
        val cpEnd: Int,
        /** Byte offset into WordDocument (already decoded: compressed fc halved). */
        val fc: Int,
        val compressed: Boolean,
        /** PCD descriptor: low bits flags, high byte piece type (`fn`). */
        val fn: Int,
        /** Index into [prcs] when the piece carries complex properties. */
        val prmPrc: Int?
    ) {
        val charCount: Int get() = cpEnd - cpStart
        /** Byte length of this piece's text in WordDocument. */
        val byteLength: Int get() = charCount * (if (compressed) 1 else 2)
    }

    class Clx(
        val pieces: List<Piece>,
        /** grpprl payloads referenced by complex piece Prms. */
        val prcs: List<ByteArray>
    )

    /**
     * Parses the CLX region of the table stream. [clx] must be the slice at
     * `fcClx..fcClx+lcbClx`.
     */
    fun parse(clx: ByteArray): Clx {
        val prcs = ArrayList<ByteArray>()
        var pos = 0
        while (pos < clx.size) {
            when (clx[pos].toInt() and 0xFF) {
                CLX_GRPPRL -> {
                    val cb = u16(clx, pos + 1) ?: break
                    val end = minOf(pos + 3 + cb, clx.size)
                    if (end > pos + 3) prcs += clx.copyOfRange(pos + 3, end)
                    pos += 3 + cb
                }
                CLX_PCDT -> {
                    val lcbPlc = (u32(clx, pos + 1) ?: 0).toInt()
                    val plcEnd = minOf(pos + 5 + lcbPlc, clx.size)
                    val pieces = parsePlcPcd(clx.copyOfRange(pos + 5, plcEnd), prcs)
                    return Clx(pieces, prcs)
                }
                else -> throw DocFormatException("Malformed CLX: expected Prc/Pcdt at offset $pos")
            }
        }
        throw DocFormatException("Malformed CLX: no Pcdt piece table found")
    }

    private fun parsePlcPcd(plc: ByteArray, prcs: MutableList<ByteArray>): List<Piece> {
        if (plc.size < 4 + 12) return emptyList()
        val n = (plc.size - 4) / 12
        val pieces = ArrayList<Piece>(n)
        val cpCount = n + 1
        for (i in 0 until n) {
            val cpStart = (u32(plc, i * 4) ?: 0).toInt()
            val cpEnd = (u32(plc, (i + 1) * 4) ?: 0).toInt()
            val pcdOff = cpCount * 4 + i * 8
            val descriptor = u16(plc, pcdOff) ?: 0
            val fcRaw = (u32(plc, pcdOff + 2) ?: 0).toInt()
            val prm = u16(plc, pcdOff + 6) ?: 0
            val compressed = fcRaw and FC_COMPRESSED != 0
            val fc = if (compressed) (fcRaw and FC_MASK) / 2 else fcRaw and FC_MASK
            val prmPrc = decodePrm(prm, prcs)
            pieces += Piece(
                cpStart = cpStart,
                cpEnd = cpEnd,
                fc = fc,
                compressed = compressed,
                fn = descriptor ushr 8,
                prmPrc = prmPrc
            )
        }
        return pieces
    }

    /**
     * Decodes a PCD property modifier. Complex Prms index the CLX Prc array;
     * compressed `Prm0` values carry one (isprm, val) pair that materializes
     * as a single-sprm grpprl (only the sprms our model uses are decoded).
     */
    private fun decodePrm(prm: Int, prcs: MutableList<ByteArray>): Int? {
        if (prm and PRM_COMPLEX != 0) {
            val idx = (prm ushr 1) and 0x7FFF
            return if (idx in prcs.indices) idx else null
        }
        if (prm == 0) return null
        val grpprl = prm0Grpprl(prm) ?: return null
        prcs += grpprl
        return prcs.size - 1
    }

    /**
     * `Prm0` (compressed piece Prm): 7-bit `isprm` selects a sprm per the
     * MS-DOC Prm0 table, `val` is its one-byte operand. Only sprms with a
     * representable effect in our model decode; others are ignored.
     */
    private fun prm0Grpprl(prm: Int): ByteArray? {
        val isprm = (prm ushr 1) and 0x7F
        val value = (prm ushr 8) and 0xFF
        val sprm: Int = when (isprm) {
            0x0C -> 0x260A // sprmPIlvl
            0x18 -> 0x2416 // sprmPFInTable
            0x19 -> 0x2417 // sprmPFTtp
            0x55 -> 0x0835 // sprmCFBold
            0x56 -> 0x0836 // sprmCFItalic
            0x57 -> 0x0837 // sprmCFStrike
            0x78 -> 0x2640 // sprmPOutLvl
            else -> return null
        }
        return byteArrayOf(
            (sprm and 0xFF).toByte(),
            (sprm ushr 8).toByte(),
            value.toByte()
        )
    }

    private const val CLX_GRPPRL = 0x01
    private const val CLX_PCDT = 0x02
    private const val FC_COMPRESSED = 0x40000000
    private const val FC_MASK = 0x3FFFFFFF
    private const val PRM_COMPLEX = 0x0001
}

class DocFormatException(message: String) : Exception(message)
