package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.doc.DocBinary.i32
import com.tosin.docprocessor.data.parser.doc.DocBinary.slice
import com.tosin.docprocessor.data.parser.doc.DocBinary.u16
import com.tosin.docprocessor.data.parser.doc.DocBinary.u32

/**
 * Extracts CHPX (character) and PAPX (paragraph) property runs from the FKP
 * (Formatted Disk Page) structures referenced by `PlcfBteChpx`/`PlcfBtePapx`
 * in the table stream. Each BTE holds a page number; each 512-byte FKP page in
 * the WordDocument stream holds FC ranges plus grpprl property lists.
 */
object DocFkp {

    class Run(
        /** FC (WordDocument byte offset) range this run covers. */
        val fcStart: Int,
        val fcEnd: Int,
        /** CHPX grpprl bytes (pure sprm sequence). */
        val chpx: ByteArray = ByteArray(0),
        /** PAPX grpprl bytes INCLUDING the leading u16 istd. */
        val papx: ByteArray = ByteArray(0),
        /** Paragraph style index (PAPX only; 0 when absent). */
        val istd: Int = 0
    )

    class RunTable(private val runs: List<Run>) {
        fun lookup(fc: Int): Run? {
            // Runs are sorted by fcStart; find the last run starting <= fc.
            var lo = 0
            var hi = runs.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (runs[mid].fcStart <= fc) lo = mid + 1 else hi = mid
            }
            if (lo == 0) return null
            val run = runs[lo - 1]
            return if (fc < run.fcEnd) run else null
        }
    }

    /**
     * Reads a PlcfBte* table-stream region and decodes every FKP page it
     * references. [kind] selects the CHP (1-byte BX) or PAP (13-byte BX)
     * entry layout.
     */
    fun parse(
        wordDoc: ByteArray,
        tableStream: ByteArray,
        fc: Int,
        lcb: Int,
        dataStream: ByteArray,
        kind: FkpKind
    ): RunTable {
        val runs = ArrayList<Run>()
        val plc = slice(tableStream, fc, lcb) ?: return RunTable(runs)
        if (plc.size < 8) return RunTable(runs)
        // PlcfBte: n BTEs of 4 bytes each → (plc.size - 4) / 8 entries.
        val n = (plc.size - 4) / 8
        for (i in 0 until n) {
            // BTEs sit after the n+1 CPs; each is a u32 page number.
            val pageNum = (u32(plc, (n + 1) * 4 + i * 4) ?: 0L).toInt() and 0x3FFFFF
            val pageOff = pageNum * FKP_PAGE_SIZE
            val page = slice(wordDoc, pageOff, FKP_PAGE_SIZE) ?: continue
            parsePage(page, kind, dataStream, runs)
        }
        runs.sortBy { it.fcStart }
        return RunTable(runs)
    }

    private fun parsePage(
        page: ByteArray,
        kind: FkpKind,
        dataStream: ByteArray,
        runs: MutableList<Run>
    ) {
        val count = page[FKP_PAGE_SIZE - 1].toInt() and 0xFF
        if (count == 0) return
        val entrySize = if (kind == FkpKind.PAPX) BX_PAP_SIZE else BX_CHP_SIZE
        for (k in 0 until count) {
            val fcStart = (u32(page, k * 4) ?: 0L).toInt()
            val fcEnd = (u32(page, (k + 1) * 4) ?: 0L).toInt()
            val bOffsetPos = (count + 1) * 4 + k * entrySize
            val bOffset = page.getOrNull(bOffsetPos)?.toInt()?.and(0xFF) ?: 0
            var chpx = ByteArray(0)
            var papx = ByteArray(0)
            var istd = 0
            if (bOffset != 0) {
                val off = bOffset * 2
                when (kind) {
                    FkpKind.CHPX -> {
                        val cb = page.getOrNull(off)?.toInt()?.and(0xFF)
                        if (cb != null) {
                            chpx = slice(page, off + 1, cb) ?: ByteArray(0)
                        }
                    }
                    FkpKind.PAPX -> {
                        val cb = page.getOrNull(off)?.toInt()?.and(0xFF)
                        if (cb != null) {
                            val (start, len) = if (cb == 0) {
                                val cb2 = page.getOrNull(off + 1)?.toInt()?.and(0xFF) ?: 0
                                off + 2 to cb2 * 2
                            } else {
                                off + 1 to cb * 2 - 1
                            }
                            val grpprl = slice(page, start, len)
                            if (grpprl != null && grpprl.size >= 2) {
                                // PAPX grpprl: leading u16 istd, then sprms.
                                istd = u16(grpprl, 0) ?: 0
                                papx = grpprl
                            }
                        }
                    }
                }
            }
            runs += Run(fcStart, fcEnd, chpx, papx, istd)
        }
    }

    enum class FkpKind { CHPX, PAPX }

    private const val FKP_PAGE_SIZE = 512
    private const val BX_CHP_SIZE = 1
    private const val BX_PAP_SIZE = 13
}
