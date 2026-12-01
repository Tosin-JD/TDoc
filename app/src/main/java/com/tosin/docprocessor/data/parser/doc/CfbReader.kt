package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.doc.DocBinary.i32
import com.tosin.docprocessor.data.parser.doc.DocBinary.u16
import com.tosin.docprocessor.data.parser.doc.DocBinary.u32
import com.tosin.docprocessor.data.parser.doc.DocBinary.u64
import com.tosin.docprocessor.data.parser.doc.DocBinary.utf16Name

/**
 * Minimal reader for the OLE2/CFB (Compound File Binary) container used by
 * legacy `.doc` files. Pure Kotlin; implements MS-CFB sector/FAT/DIFAT,
 * directory entries, and the mini-stream for small streams.
 */
class CfbReader private constructor(
    private val data: ByteArray,
    private val sectorSize: Int,
    private val miniSectorSize: Int,
    private val miniCutoff: Long,
    private val fat: IntArray,
    private val directory: List<DirEntry>,
    private val miniFat: IntArray,
    private val miniStream: ByteArray
) {

    class DirEntry(
        val name: String,
        val type: Int,
        val startSector: Int,
        val size: Long
    )

    fun streamNames(): List<String> = directory.filter { it.type == TYPE_STREAM }.map { it.name }

    fun hasStream(name: String): Boolean = directory.any { it.type == TYPE_STREAM && it.name == name }

    /** Reads a named stream's bytes, or null when absent/unreadable. */
    fun stream(name: String): ByteArray? {
        val entry = directory.firstOrNull { it.type == TYPE_STREAM && it.name == name } ?: return null
        val size = entry.size.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if (size <= 0) return ByteArray(0)
        return if (size < miniCutoff && entry.startSector != ENDOFCHAIN) {
            readMiniStream(entry.startSector, size)
        } else {
            readRegularStream(entry.startSector, size)
        }
    }

    fun allStreams(): Map<String, ByteArray> =
        streamNames().mapNotNull { name -> stream(name)?.let { name to it } }.toMap()

    private fun sectorOffset(sid: Int): Long = (sid.toLong() + 1) * sectorSize

    private fun readSector(sid: Int): ByteArray? {
        if (sid < 0 || sid == FREESECT || sid == ENDOFCHAIN || sid == FATSECT || sid == DIFSECT) return null
        val off = sectorOffset(sid)
        if (off + sectorSize > data.size.toLong()) return null
        return data.copyOfRange(off.toInt(), (off + sectorSize).toInt())
    }

    private fun readChain(startSid: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var sid = startSid
        var guard = 0
        val maxSectors = data.size / sectorSize + 1
        while (sid >= 0 && sid != ENDOFCHAIN && sid != FREESECT && guard++ < maxSectors) {
            if (sid == FATSECT || sid == DIFSECT) break
            val sector = readSector(sid) ?: break
            out.write(sector)
            sid = if (sid < fat.size) fat[sid] else ENDOFCHAIN
        }
        return out.toByteArray()
    }

    private fun readRegularStream(startSid: Int, size: Int): ByteArray? {
        if (startSid == ENDOFCHAIN) return ByteArray(0)
        val bytes = readChain(startSid)
        return if (bytes.size >= size) bytes.copyOf(size) else bytes
    }

    private fun readMiniStream(startSid: Int, size: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        var sid = startSid
        var guard = 0
        while (sid >= 0 && sid != ENDOFCHAIN && guard++ < miniFat.size + 1) {
            val off = sid * miniSectorSize
            if (off + miniSectorSize > miniStream.size) break
            out.write(miniStream, off, miniSectorSize)
            sid = if (sid < miniFat.size) miniFat[sid] else ENDOFCHAIN
        }
        val bytes = out.toByteArray()
        return if (bytes.size >= size) bytes.copyOf(size) else bytes
    }

    companion object {
        private val SIGNATURE = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()
        )

        private const val ENDOFCHAIN = 0xFFFFFFFE.toInt()
        private const val FATSECT = 0xFFFFFFFD.toInt()
        private const val DIFSECT = 0xFFFFFFFC.toInt()
        private const val FREESECT = 0xFFFFFFFF.toInt()

        private const val TYPE_STREAM = 2
        private const val TYPE_ROOT = 5

        private const val HEADER_DIFAT_COUNT = 109
        private const val DEFAULT_MINI_CUTOFF = 4096L
        private const val MAX_FAT_SECTORS = 1_000_000

        /** CFB magic: D0 CF 11 E0 A1 B1 1A E1. */
        fun isCfb(magic: ByteArray): Boolean =
            magic.size >= 8 && SIGNATURE.indices.all { magic[it] == SIGNATURE[it] }

        /**
         * Parses a CFB file. Returns null when the signature is absent or the
         * header is too short/corrupt to describe a container.
         */
        fun parse(data: ByteArray): CfbReader? {
            if (data.size < 512 || !isCfb(data.copyOfRange(0, 8))) return null
            val majorVersion = u16(data, 26) ?: return null
            val sectorShift = u16(data, 30) ?: return null
            val miniSectorShift = u16(data, 32) ?: return null
            val sectorSize = 1 shl sectorShift
            val miniSectorSize = 1 shl miniSectorShift
            if (sectorSize < 512 || sectorSize > 65536 || miniSectorSize <= 0) return null

            val numFatSectors = (u32(data, 44) ?: 0).toInt()
            val firstDirSector = (u32(data, 48) ?: ENDOFCHAIN.toLong()).toInt()
            val miniCutoff = u64(data, 56) ?: DEFAULT_MINI_CUTOFF
            val firstMiniFatSector = (u32(data, 60) ?: ENDOFCHAIN.toLong()).toInt()
            val numMiniFatSectors = (u32(data, 64) ?: 0).toInt()
            val firstDifatSector = (u32(data, 68) ?: ENDOFCHAIN.toLong()).toInt()
            val numDifatSectors = (u32(data, 72) ?: 0).toInt()

            // DIFAT: 109 sector ids in the header, then the DIFAT chain.
            val difat = ArrayList<Int>(HEADER_DIFAT_COUNT + numDifatSectors * 128)
            for (i in 0 until HEADER_DIFAT_COUNT) {
                val sid = (u32(data, 76 + i * 4) ?: FREESECT.toLong()).toInt()
                if (sid != FREESECT) difat += sid
            }
            var difatSid = firstDifatSector
            var difatGuard = 0
            while (difatSid >= 0 && difatSid != ENDOFCHAIN && difatSid != FREESECT &&
                difatGuard++ < numDifatSectors + 1 && difat.size < MAX_FAT_SECTORS
            ) {
                val sector = readSectorStatic(data, sectorSize, difatSid) ?: break
                val entriesPerSector = sectorSize / 4 - 1
                for (i in 0 until entriesPerSector) {
                    val sid = i32(sector, i * 4)
                    if (sid != null && sid != FREESECT) difat += sid
                }
                difatSid = i32(sector, entriesPerSector * 4) ?: ENDOFCHAIN
            }

            // FAT: concatenate the listed FAT sectors.
            val fatList = ArrayList<Int>()
            for (sid in difat.take(numFatSectors.coerceAtLeast(0))) {
                val sector = readSectorStatic(data, sectorSize, sid) ?: continue
                for (i in 0 until sectorSize / 4) {
                    fatList += i32(sector, i * 4) ?: FREESECT
                }
            }
            val fat = IntArray(fatList.size) { fatList[it] }

            // Directory entries: linear walk of the directory stream.
            val dirBytes = readChainStatic(data, sectorSize, fat, firstDirSector)
            val entries = ArrayList<DirEntry>()
            var rootEntry: DirEntry? = null
            var pos = 0
            while (pos + 128 <= dirBytes.size) {
                val nameLen = u16(dirBytes, pos + 64) ?: 0
                val type = dirBytes[pos + 66].toInt() and 0xFF
                val startSector = (u32(dirBytes, pos + 116) ?: ENDOFCHAIN.toLong()).toInt()
                val size = u64(dirBytes, pos + 120) ?: 0L
                if (type == TYPE_STREAM || type == TYPE_ROOT) {
                    val nameBytes = minOf(nameLen.toLong(), 64L).toInt()
                    val name = if (nameBytes >= 2) utf16Name(dirBytes, pos, nameBytes - 2) else ""
                    val entry = DirEntry(name, type, startSector, size)
                    if (type == TYPE_ROOT) rootEntry = entry else entries += entry
                }
                pos += 128
            }

            // Mini stream = the root entry's stream, read through the FAT.
            val miniStream = rootEntry?.let { root ->
                val bytes = readChainStatic(data, sectorSize, fat, root.startSector)
                if (root.size in 1 until Int.MAX_VALUE) {
                    bytes.copyOf(minOf(bytes.size, root.size.toInt()))
                } else bytes
            } ?: ByteArray(0)

            // Mini FAT: chains of 64-byte mini sectors inside the mini stream.
            val miniFatBytes = readChainStatic(data, sectorSize, fat, firstMiniFatSector)
            val miniFat = IntArray(if (numMiniFatSectors > 0) miniFatBytes.size / 4 else 0) {
                i32(miniFatBytes, it * 4) ?: FREESECT
            }

            return CfbReader(
                data, sectorSize, miniSectorSize,
                if (miniCutoff <= 0) DEFAULT_MINI_CUTOFF else miniCutoff,
                fat, entries, miniFat, miniStream
            )
        }

        private fun readSectorStatic(data: ByteArray, sectorSize: Int, sid: Int): ByteArray? {
            if (sid < 0) return null
            val off = (sid.toLong() + 1) * sectorSize
            if (off + sectorSize > data.size.toLong()) return null
            return data.copyOfRange(off.toInt(), (off + sectorSize).toInt())
        }

        private fun readChainStatic(
            data: ByteArray,
            sectorSize: Int,
            fat: IntArray,
            startSid: Int
        ): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            var sid = startSid
            var guard = 0
            val maxSectors = data.size / sectorSize + 1
            while (sid >= 0 && sid != ENDOFCHAIN && sid != FREESECT && sid != FATSECT &&
                sid != DIFSECT && guard++ < maxSectors
            ) {
                val sector = readSectorStatic(data, sectorSize, sid) ?: break
                out.write(sector)
                sid = if (sid < fat.size) fat[sid] else ENDOFCHAIN
            }
            return out.toByteArray()
        }
    }
}
