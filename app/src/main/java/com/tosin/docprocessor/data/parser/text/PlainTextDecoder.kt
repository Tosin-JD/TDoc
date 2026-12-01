package com.tosin.docprocessor.data.parser.text

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Result of [PlainTextDecoder.decode]: the decoded text, the charset that was
 * used, human-readable notes for lossy paths, and a binary-content flag.
 */
data class DecodedText(
    val text: String,
    val charset: String,
    val warnings: List<String> = emptyList(),
    /** True when the decoded text is mostly C0 control characters (binary dump). */
    val looksBinary: Boolean = false
)

/**
 * Pure-Kotlin byte-to-text decoder for plain-text documents.
 *
 * Detection order:
 *  1. BOM sniffing: UTF-8, UTF-16LE/BE, UTF-32LE/BE (UTF-32 is checked first
 *     because `FF FE 00 00` also starts with the UTF-16LE BOM).
 *  2. NUL-byte heuristic for BOM-less UTF-16 (ASCII text in UTF-16 has NULs on
 *     one byte parity; UTF-16BE puts them on even indices, UTF-16LE on odd).
 *  3. Strict UTF-8 decode.
 *  4. windows-1252 fallback, which never fails.
 */
object PlainTextDecoder {

    private const val NUL_SAMPLE_LENGTH = 4096
    /** A byte parity must exceed this fraction of the sample to suggest UTF-16. */
    private const val NUL_RATIO_THRESHOLD = 0.2
    /** Fraction of C0 control characters (excluding \t \n \r \f) that marks binary. */
    private const val CONTROL_CHAR_RATIO_THRESHOLD = 0.05

    private val WINDOWS_1252: Charset = Charset.forName("windows-1252")

    fun decode(bytes: ByteArray): DecodedText {
        if (bytes.isEmpty()) return DecodedText(text = "", charset = "UTF-8")

        // BOM sniffing. UTF-32 signatures are checked before UTF-16 because
        // FF FE 00 00 / 00 00 FE FF both contain a UTF-16 BOM prefix.
        when {
            startsWith(bytes, 0xFF, 0xFE, 0x00, 0x00) ->
                return finish(
                    decodeUtf32(bytes, offset = 4, littleEndian = true),
                    "UTF-32LE"
                )
            startsWith(bytes, 0x00, 0x00, 0xFE, 0xFF) ->
                return finish(
                    decodeUtf32(bytes, offset = 4, littleEndian = false),
                    "UTF-32BE"
                )
            startsWith(bytes, 0xEF, 0xBB, 0xBF) -> {
                decodeUtf8Strict(bytes, offset = 3)?.let {
                    return finish(it, "UTF-8")
                }
                return finish(
                    decodeSingleByte(bytes, offset = 3),
                    "windows-1252",
                    extraWarnings = listOf(
                        "File has a UTF-8 BOM but contains invalid UTF-8; " +
                            "opened as Windows-1252."
                    )
                )
            }
            startsWith(bytes, 0xFF, 0xFE) ->
                return finish(
                    String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE),
                    "UTF-16LE"
                )
            startsWith(bytes, 0xFE, 0xFF) ->
                return finish(
                    String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE),
                    "UTF-16BE"
                )
        }

        // BOM-less UTF-16 heuristic: ASCII-range UTF-16 text has a NUL byte on
        // one parity of each code unit. Even-index NULs mean UTF-16BE
        // (00 xx), odd-index NULs mean UTF-16LE (xx 00).
        val utf16 = detectUtf16ByNulls(bytes)
        if (utf16 != null) {
            val (charset, label) = utf16
            return finish(
                String(bytes, charset),
                label,
                extraWarnings = listOf("No BOM found; detected $label encoding.")
            )
        }

        decodeUtf8Strict(bytes, offset = 0)?.let { return finish(it, "UTF-8") }

        return finish(
            decodeSingleByte(bytes, offset = 0),
            "windows-1252",
            extraWarnings = listOf(
                "File is not valid UTF-8; opened as Windows-1252."
            )
        )
    }

    private fun finish(
        text: String,
        charset: String,
        extraWarnings: List<String> = emptyList()
    ): DecodedText {
        val warnings = extraWarnings +
            if (text.contains('�')) {
                listOf("Some characters could not be decoded and were replaced.")
            } else {
                emptyList()
            }
        return DecodedText(
            text = text,
            charset = charset,
            warnings = warnings,
            looksBinary = looksBinary(text)
        )
    }

    /**
     * Returns the UTF-16 charset and label when the leading bytes show a strong
     * one-parity NUL pattern, or null when the file is probably 8-bit text.
     */
    private fun detectUtf16ByNulls(bytes: ByteArray): Pair<Charset, String>? {
        val sample = minOf(bytes.size, NUL_SAMPLE_LENGTH)
        var evenZeros = 0
        var oddZeros = 0
        for (i in 0 until sample) {
            if (bytes[i] == 0.toByte()) {
                if (i % 2 == 0) evenZeros++ else oddZeros++
            }
        }
        // Need at least a few code units before trusting the heuristic.
        if (sample < 8) return null
        return when {
            evenZeros > oddZeros * 2 &&
                evenZeros.toDouble() / sample > NUL_RATIO_THRESHOLD ->
                Charsets.UTF_16BE to "UTF-16BE"
            oddZeros > evenZeros * 2 &&
                oddZeros.toDouble() / sample > NUL_RATIO_THRESHOLD ->
                Charsets.UTF_16LE to "UTF-16LE"
            else -> null
        }
    }

    /** Strict UTF-8 decode; returns null on any malformed or unmappable input. */
    private fun decodeUtf8Strict(bytes: ByteArray, offset: Int): String? {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
        } catch (e: CharacterCodingException) {
            null
        }
    }

    private fun decodeSingleByte(bytes: ByteArray, offset: Int): String =
        String(bytes, offset, bytes.size - offset, WINDOWS_1252)

    /** Minimal UTF-32 decode; the charset is not part of the Java/Android charset set. */
    private fun decodeUtf32(bytes: ByteArray, offset: Int, littleEndian: Boolean): String {
        val out = StringBuilder((bytes.size - offset) / 4)
        var i = offset
        while (i + 4 <= bytes.size) {
            val cp = if (littleEndian) {
                (bytes[i].toLong() and 0xFF) or
                    ((bytes[i + 1].toLong() and 0xFF) shl 8) or
                    ((bytes[i + 2].toLong() and 0xFF) shl 16) or
                    ((bytes[i + 3].toLong() and 0xFF) shl 24)
            } else {
                ((bytes[i].toLong() and 0xFF) shl 24) or
                    ((bytes[i + 1].toLong() and 0xFF) shl 16) or
                    ((bytes[i + 2].toLong() and 0xFF) shl 8) or
                    (bytes[i + 3].toLong() and 0xFF)
            }
            if (cp <= 0x10FFFF && cp !in 0xD800..0xDFFF) {
                out.appendCodePoint(cp.toInt())
            } else {
                out.append('�')
            }
            i += 4
        }
        return out.toString()
    }

    private fun startsWith(bytes: ByteArray, vararg prefix: Int): Boolean {
        if (bytes.size < prefix.size) return false
        return prefix.indices.all { bytes[it].toInt() and 0xFF == prefix[it] }
    }

    /**
     * True when more than [CONTROL_CHAR_RATIO_THRESHOLD] of the text is C0
     * control characters other than tab/LF/CR/form-feed. Binary files renamed
     * `.txt` decode into NUL/escape soup and trip this check.
     */
    private fun looksBinary(text: String): Boolean {
        if (text.isEmpty()) return false
        var controls = 0
        for (c in text) {
            if (c < ' ' && c != '\t' && c != '\n' && c != '\r' && c != '') {
                controls++
                if (controls.toDouble() / text.length > CONTROL_CHAR_RATIO_THRESHOLD) return true
            }
        }
        return false
    }
}
