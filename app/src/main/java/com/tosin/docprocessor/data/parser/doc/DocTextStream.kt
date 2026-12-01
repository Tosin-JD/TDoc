package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.doc.DocPieceTable.Piece
import java.nio.charset.Charset

/**
 * Materializes the piece table into a flat character stream. Each character
 * records its piece index, its FC (byte offset into WordDocument) and its CP
 * (UTF-16 code-unit position) so FKP runs (keyed by FC) and PLC structures
 * (keyed by CP) can both be resolved.
 */
class DocTextStream private constructor(
    val chars: CharArray,
    /** FC (WordDocument byte offset) of each char. */
    val fcs: IntArray,
    /** CP (UTF-16 unit position) of each char. */
    val cps: IntArray,
    /** Piece index owning each char. */
    val pieceOf: IntArray,
    private val pieces: List<Piece>,
    /** First char index of each piece (parallel to [pieces]). */
    private val pieceCharStart: IntArray
) {
    val length: Int get() = chars.size

    /** First char index at or after [cp] (`length` when past the end). */
    fun indexOfCp(cp: Int): Int {
        var lo = 0
        var hi = cps.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (cps[mid] < cp) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /**
     * FC byte range [byteStart,byteEnd) in WordDocument → sorted list of
     * [charStart,charEnd) ranges, matching the piece-table's char indexing.
     */
    fun charIndexRanges(byteStart: Int, byteEnd: Int): List<IntArray> {
        val result = ArrayList<IntArray>()
        if (byteEnd <= byteStart) return result
        for ((idx, piece) in pieces.withIndex()) {
            val pieceByteStart = piece.fc
            val pieceByteEnd = piece.fc + piece.byteLength
            if (pieceByteEnd <= byteStart || pieceByteStart >= byteEnd) continue
            val overlapStart = maxOf(byteStart, pieceByteStart)
            val overlapEnd = minOf(byteEnd, pieceByteEnd)
            if (overlapEnd <= overlapStart) continue
            val unitsPerByte = if (piece.compressed) 1 else 2
            // CPs are UTF-16 units; compressed pieces use 1 unit per byte.
            val cpStart = piece.cpStart + (overlapStart - pieceByteStart) * unitsPerByte
            val cpEnd = piece.cpStart + (overlapEnd - pieceByteStart) * unitsPerByte
            val charLo = indexOfCp(cpStart)
            val charHi = indexOfCp(cpEnd)
            if (charHi > charLo) result += intArrayOf(charLo, charHi)
        }
        return result.sortedBy { it[0] }
    }

    companion object {
        private val CP_1252: Charset = Charset.forName("windows-1252")
        private val UTF16: Charset = Charset.forName("UTF-16LE")

        /**
         * Builds the character stream. [totalCp] bounds extraction; callers
         * normally pass `ccpText` so only the main story is materialized.
         */
        fun build(
            wordDoc: ByteArray,
            pieces: List<Piece>,
            totalCp: Int,
            compressedCharset: Charset = CP_1252
        ): DocTextStream {
            val chars = ArrayList<Char>(totalCp.coerceAtLeast(0))
            val fcs = ArrayList<Int>(totalCp.coerceAtLeast(0))
            val cps = ArrayList<Int>(totalCp.coerceAtLeast(0))
            val pieceOf = ArrayList<Int>(totalCp.coerceAtLeast(0))
            val pieceCharStart = IntArray(pieces.size)
            var cp = 0
            pieces.forEachIndexed { pieceIdx, piece ->
                pieceCharStart[pieceIdx] = chars.size
                if (cp >= totalCp) return@forEachIndexed
                val len = minOf(piece.cpEnd - piece.cpStart, totalCp - cp)
                if (len <= 0) return@forEachIndexed
                if (piece.compressed) {
                    val bytes = DocBinary.slice(wordDoc, piece.fc, len) ?: return@forEachIndexed
                    // Each byte is one CP; decode the byte run as text.
                    val text = String(bytes, compressedCharset)
                    // DBCS code pages can merge bytes; CP accounting stays
                    // byte-accurate by iterating chars and tracking consumed
                    // bytes is complex — CP1252-style pages are 1:1, which is
                    // what virtually all .doc files use.
                    for (c in text) {
                        chars += c
                        fcs += piece.fc + (chars.size - pieceCharStart[pieceIdx] - 1)
                        cps += cp
                        pieceOf += pieceIdx
                        cp++
                    }
                } else {
                    val bytes = DocBinary.slice(wordDoc, piece.fc, len * 2) ?: return@forEachIndexed
                    // Decode UTF-16LE unit-by-unit so CP (units) and chars stay aligned.
                    var unit = 0
                    while (unit < len) {
                        val lo = DocBinary.u16(bytes, unit * 2) ?: break
                        val high = if (lo in 0xD800..0xDBFF && unit + 1 < len) {
                            DocBinary.u16(bytes, (unit + 1) * 2)
                        } else null
                        if (high != null && high in 0xDC00..0xDFFF) {
                            val cpVal = 0x10000 + ((lo - 0xD800) shl 10) + (high - 0xDC00)
                            val s = String(Character.toChars(cpVal))
                            for (c in s) {
                                chars += c
                                fcs += piece.fc + unit * 2
                                cps += cp
                                pieceOf += pieceIdx
                            }
                            unit += 2
                            cp += 2
                        } else {
                            chars += lo.toChar()
                            fcs += piece.fc + unit * 2
                            cps += cp
                            pieceOf += pieceIdx
                            unit++
                            cp++
                        }
                    }
                }
            }
            return DocTextStream(
                chars.toCharArray(),
                fcs.toIntArray(),
                cps.toIntArray(),
                pieceOf.toIntArray(),
                pieces,
                pieceCharStart
            )
        }
    }
}
