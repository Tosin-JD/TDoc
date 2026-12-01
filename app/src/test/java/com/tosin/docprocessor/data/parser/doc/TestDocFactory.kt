package com.tosin.docprocessor.data.parser.doc

/**
 * Builds minimal but structurally valid Word 97-2003 `.doc` files entirely in
 * test code: a 512-byte-sector OLE2/CFB container holding `WordDocument`,
 * `0Table` and (optionally) `Data` streams, with a hand-encoded FIB, CLX piece
 * table, FKP CHPX/PAPX pages and STSHF-free defaults.
 */
object TestDocFactory {

    private const val SECTOR = 512
    private const val ENDOFCHAIN = 0xFFFFFFFE.toInt()
    private const val FREESECT = 0xFFFFFFFF.toInt()
    private const val NOSTREAM = 0xFFFFFFFF.toInt()
    private const val TEXT_FC = 0x400
    private const val FKP_PAGE = 0x1000

    class Spec(
        val text: String,
        /** CHPX grpprl applied to the whole text (sprm bytes). */
        val chpxGrpprl: ByteArray = ByteArray(0),
        /** PAPX grpprl (including leading u16 istd) applied to all paragraphs. */
        val papxGrpprl: ByteArray = ByteArray(0),
        val encrypted: Boolean = false,
        val includeWordDocument: Boolean = true,
        val includeData: Boolean = false
    )

    fun build(spec: Spec): ByteArray {
        val textBytes = spec.text.toByteArray(Charsets.ISO_8859_1)
        val wordDoc = buildWordDocument(spec, textBytes)
        val table = buildTableStream(textBytes.size)
        val data = if (spec.includeData) ByteArray(SECTOR * 8) else null

        val streams = ArrayList<Triple<String, ByteArray, Int>>()
        if (spec.includeWordDocument) streams += Triple("WordDocument", wordDoc, 2)
        streams += Triple("0Table", table, 2)
        if (data != null) streams += Triple("Data", data, 2)

        return buildCfb(streams)
    }

    /** CFB without a WordDocument stream (e.g. an old XLS/PPT file). */
    fun buildForeignCfb(): ByteArray =
        buildCfb(listOf(Triple("Workbook", ByteArray(SECTOR * 8), 2)))

    // ------------------------------------------------------------------
    // WordDocument stream
    // ------------------------------------------------------------------

    private fun buildWordDocument(spec: Spec, textBytes: ByteArray): ByteArray {
        val nChars = textBytes.size
        val size = FKP_PAGE + SECTOR * 4
        val doc = ByteArray(size)

        // FIB
        put16(doc, 0x00, 0xA5EC) // wIdent
        put16(doc, 0x02, 0x00C1) // nFib
        put16(doc, 0x0A, if (spec.encrypted) 0x0100 else 0) // flags
        put32(doc, 0x18, TEXT_FC) // fcMin
        put32(doc, 0x1C, TEXT_FC + textBytes.size) // fcMac
        put32(doc, 0x4C, nChars) // ccpText

        // fibRgFcLcb97 @ 0x9A: field -> (fc,lcb) in 0Table stream.
        // CLX at table offset 0.
        put32(doc, 0x9A + 33 * 8, 0) // fcClx
        put32(doc, 0x9A + 33 * 8 + 4, clxLength(nChars))
        if (spec.chpxGrpprl.isNotEmpty()) {
            put32(doc, 0x9A + 12 * 8, plcOffset()) // fcPlcfBteChpx
            put32(doc, 0x9A + 12 * 8 + 4, PLC_LEN)
        }
        if (spec.papxGrpprl.isNotEmpty()) {
            put32(doc, 0x9A + 13 * 8, plcOffset() + PLC_LEN) // fcPlcfBtePapx
            put32(doc, 0x9A + 13 * 8 + 4, PLC_LEN)
        }

        // Text bytes (compressed piece, CP1252-ish).
        textBytes.copyInto(doc, TEXT_FC)

        // One CHPX FKP page and one PAPX FKP page.
        if (spec.chpxGrpprl.isNotEmpty()) buildChpxPage(doc, spec.chpxGrpprl)
        if (spec.papxGrpprl.isNotEmpty()) buildPapxPage(doc, spec.papxGrpprl)

        return doc
    }

    private fun plcOffset(): Int = 0x100

    private fun clxLength(nChars: Int): Int = 5 + 4 + 4 * 2 + 8 // PCDT hdr + 2 CPs + 1 PCD

    // ------------------------------------------------------------------
    // 0Table stream
    // ------------------------------------------------------------------

    private fun buildTableStream(textLength: Int): ByteArray {
        val table = ByteArray(SECTOR * 8)
        // CLX at offset 0: PCDT + PlcPcd (one compressed piece).
        table[0] = 0x02 // CLX_PCDT
        val plcLen = 16 // 2 CPs + 1 PCD
        put32(table, 1, plcLen)
        put32(table, 5, 0) // cpStart
        put32(table, 9, textLength) // cpEnd
        // PCD @ offset 13: u16 flags, u32 fc, u16 prm
        put16(table, 13, 0)
        put32(table, 15, (TEXT_FC * 2) or 0x40000000) // compressed fc
        put16(table, 19, 0) // prm
        // PlcfBte placeholders are written by buildWordDocument's FIB; the
        // actual PlcBte records live at plcOffset().
        put32(table, plcOffset(), 0)
        put32(table, plcOffset() + 4, textLength)
        put32(table, plcOffset() + 8, FKP_PAGE / SECTOR) // page number
        // Papx PlcBte (if used) reuses the same layout at plcOffset()+PLC_LEN.
        put32(table, plcOffset() + PLC_LEN, 0)
        put32(table, plcOffset() + PLC_LEN + 4, textLength)
        put32(table, plcOffset() + PLC_LEN + 8, (FKP_PAGE + SECTOR) / SECTOR)
        return table
    }

    private const val PLC_LEN = 12

    // ------------------------------------------------------------------
    // FKP pages inside WordDocument
    // ------------------------------------------------------------------

    private fun buildChpxPage(doc: ByteArray, grpprl: ByteArray) {
        val page = FKP_PAGE
        put32(doc, page + 0, TEXT_FC) // fcStart
        put32(doc, page + 4, TEXT_FC + grpprlTextLength(doc)) // fcEnd (approx: whole text)
        put32(doc, page + 8, TEXT_FC + 0x10000) // fcEnd upper bound
        // BX array @ (count+1)*4 = 8: bOffset = 64 → grpprl at byte 128.
        doc[page + 8] = 64
        val off = page + 128
        doc[off] = grpprl.size.toByte()
        grpprl.copyInto(doc, off + 1)
        doc[page + SECTOR - 1] = 1 // count = 1
    }

    private fun buildPapxPage(doc: ByteArray, grpprl: ByteArray) {
        val page = FKP_PAGE + SECTOR
        put32(doc, page + 0, TEXT_FC)
        put32(doc, page + 4, TEXT_FC + 0x10000)
        put32(doc, page + 8, TEXT_FC + 0x20000)
        // BX_PAP @ offset 8, 13 bytes; bOffset at entry start.
        doc[page + 8] = 64
        val off = page + 128
        // PAPX grpprl already includes u16 istd; length encoding cb*2-1.
        val cb = (grpprl.size + 1) / 2
        doc[off] = cb.toByte()
        grpprl.copyInto(doc, off + 1)
        doc[page + SECTOR - 1] = 1
    }

    private fun grpprlTextLength(doc: ByteArray): Int {
        // fcEnd for CHPX: end of compressed text = fcMac - fcMin bytes.
        return ((doc.let { Bin_u32(it, 0x1C) } ?: 0) - TEXT_FC).toInt()
    }

    private fun Bin_u32(b: ByteArray, off: Int): Long? =
        com.tosin.docprocessor.data.parser.doc.DocBinary.u32(b, off)

    // ------------------------------------------------------------------
    // CFB container
    // ------------------------------------------------------------------

    private fun buildCfb(streams: List<Triple<String, ByteArray, Int>>): ByteArray {
        // Sector map: 0 = FAT, 1 = DIR, then stream chains.
        var nextSid = 2
        val chains = streams.map { (_, bytes, _) ->
            val count = (bytes.size + SECTOR - 1) / SECTOR
            val start = nextSid
            nextSid += count
            start to count
        }
        val totalSectors = nextSid

        val fat = IntArray(totalSectors + 8) { FREESECT }
        fat[0] = ENDOFCHAIN // FAT sector itself
        fat[1] = ENDOFCHAIN // directory sector
        chains.forEach { (start, count) ->
            for (i in 0 until count) {
                fat[start + i] = if (i == count - 1) ENDOFCHAIN else start + i + 1
            }
        }

        val out = ByteArray(512 + totalSectors * SECTOR)
        // Header
        val sig = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()
        )
        sig.copyInto(out, 0)
        put16(out, 24, 0x003E) // minor version
        put16(out, 26, 0x0003) // major version (512-byte sectors)
        put16(out, 28, 0xFFFE) // byte order
        put16(out, 30, 9) // sector shift
        put16(out, 32, 6) // mini sector shift
        put32(out, 44, 1) // num FAT sectors
        put32(out, 48, 1) // first directory sector
        put64(out, 56, 4096) // mini stream cutoff
        put32(out, 60, ENDOFCHAIN.toLong()) // first miniFAT
        put32(out, 64, 0) // num miniFAT
        put32(out, 68, ENDOFCHAIN.toLong()) // first DIFAT
        put32(out, 72, 0) // num DIFAT
        put32(out, 76, 0) // DIFAT[0] = FAT sector id
        for (i in 1..109) put32(out, 76 + i * 4, FREESECT.toLong())

        // FAT sector (sid 0) at offset 512
        for (i in fat.indices) put32(out, 512 + i * 4, fat[i].toLong() and 0xFFFFFFFFL)

        // Directory sector (sid 1) at offset 512 + 512
        val dirBase = 512 + SECTOR
        // Entry 0: Root Entry
        writeDirEntry(out, dirBase, 0, "Root Entry", 5, ENDOFCHAIN, 0)
        streams.forEachIndexed { idx, (name, bytes, _) ->
            val (start, _) = chains[idx]
            writeDirEntry(out, dirBase, idx + 1, name, 2, start, bytes.size.toLong())
        }

        // Stream data
        streams.forEachIndexed { idx, (_, bytes, _) ->
            val (start, _) = chains[idx]
            bytes.copyInto(out, 512 + start * SECTOR)
        }
        return out
    }

    private fun writeDirEntry(
        out: ByteArray, dirBase: Int, index: Int,
        name: String, type: Int, startSector: Int, size: Long
    ) {
        val pos = dirBase + index * 128
        var p = pos
        for (c in name) {
            put16(out, p, c.code); p += 2
        }
        put16(out, p, 0); p += 2 // null terminator
        put16(out, pos + 64, (name.length + 1) * 2)
        out[pos + 66] = type.toByte()
        put32(out, pos + 116, startSector.toLong() and 0xFFFFFFFFL)
        put64(out, pos + 120, size)
        if (index == 0) {
            // Root's child points at first stream entry.
            put32(out, pos + 76, 1) // child = entry 1
        }
    }

    // ------------------------------------------------------------------
    // Little-endian writers
    // ------------------------------------------------------------------

    private fun put16(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = (v ushr 8 and 0xFF).toByte()
    }

    private fun put32(b: ByteArray, off: Int, v: Int) =
        put32(b, off, v.toLong() and 0xFFFFFFFFL)

    private fun put32(b: ByteArray, off: Int, v: Long) {
        for (i in 0 until 4) b[off + i] = (v ushr (8 * i) and 0xFF).toByte()
    }

    private fun put64(b: ByteArray, off: Int, v: Long) {
        for (i in 0 until 8) b[off + i] = (v ushr (8 * i) and 0xFF).toByte()
    }
}
