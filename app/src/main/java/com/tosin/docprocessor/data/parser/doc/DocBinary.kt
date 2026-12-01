package com.tosin.docprocessor.data.parser.doc

/** Little-endian readers over raw buffers; every accessor is bounds-safe. */
internal object DocBinary {

    fun u8(b: ByteArray, off: Int): Int? =
        if (off in b.indices) b[off].toInt() and 0xFF else null

    fun bool(b: ByteArray, off: Int): Boolean? = u8(b, off)?.let { it != 0 }

    fun i8(b: ByteArray, off: Int): Int? =
        if (off in b.indices) b[off].toInt() else null

    fun u16(b: ByteArray, off: Int): Int? =
        if (off + 1 < b.size) {
            (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)
        } else null

    fun i16(b: ByteArray, off: Int): Int? = u16(b, off)?.let {
        if (it >= 0x8000) it - 0x10000 else it
    }

    fun u24(b: ByteArray, off: Int): Int? =
        if (off + 2 < b.size) {
            (b[off].toInt() and 0xFF) or
                ((b[off + 1].toInt() and 0xFF) shl 8) or
                ((b[off + 2].toInt() and 0xFF) shl 16)
        } else null

    fun u32(b: ByteArray, off: Int): Long? =
        if (off + 3 < b.size) {
            ((b[off].toLong() and 0xFF)) or
                ((b[off + 1].toLong() and 0xFF) shl 8) or
                ((b[off + 2].toLong() and 0xFF) shl 16) or
                ((b[off + 3].toLong() and 0xFF) shl 24)
        } else null

    fun i32(b: ByteArray, off: Int): Int? = u32(b, off)?.let { it.toInt() }

    fun u64(b: ByteArray, off: Int): Long? =
        if (off + 7 < b.size) {
            var v = 0L
            for (i in 0 until 8) v = v or ((b[off + i].toLong() and 0xFF) shl (8 * i))
            v
        } else null

    /** UTF-16LE name of `byteLen` bytes starting at [off]. */
    fun utf16Name(b: ByteArray, off: Int, byteLen: Int): String {
        val chars = StringBuilder()
        var i = off
        val end = minOf(off + byteLen, b.size)
        while (i + 1 < end) {
            val c = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)
            if (c == 0) break
            chars.append(c.toChar())
            i += 2
        }
        return chars.toString()
    }

    fun slice(b: ByteArray, off: Int, len: Int): ByteArray? =
        if (off >= 0 && len >= 0 && off + len <= b.size) {
            b.copyOfRange(off, off + len)
        } else null
}
