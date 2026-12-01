package com.tosin.docprocessor.data.parser.rtf

import java.nio.charset.Charset

/**
 * Codepage handling for RTF 8-bit text. RTF documents declare their text
 * encoding with `\ansicpgN` (Windows code page) or the `\ansi`/`\mac`/`\pc`/
 * `\pca` shorthands. `\uN` escapes are Unicode and bypass this decoder.
 */
object RtfTextDecoder {

    /** Fallback when the declared codepage is unknown or unsupported. */
    val DEFAULT_CHARSET: Charset = Charset.forName("windows-1252")

    /** `\ansicpgN` → JVM charset name. Unknown values return null. */
    fun charsetForCodepage(codepage: Int): Charset? = when (codepage) {
        65001 -> runCatching { Charset.forName("UTF-8") }.getOrNull()
        1200 -> runCatching { Charset.forName("UTF-16LE") }.getOrNull()
        1201 -> runCatching { Charset.forName("UTF-16BE") }.getOrNull()
        10000 -> runCatching { Charset.forName("MacRoman") }.getOrNull()
            ?: runCatching { Charset.forName("x-MacRoman") }.getOrNull()
        else -> when (codepage) {
            // Windows ANSI code pages 1250–1258 cover the common cases.
            in 1250..1258 -> runCatching { Charset.forName("windows-$codepage") }.getOrNull()
            437, 850 -> runCatching { Charset.forName("IBM$codepage-$codepage") }.getOrNull()
                ?: runCatching { Charset.forName("Cp$codepage") }.getOrNull()
            else -> null
        }
    }

    /** Charset implied by the `\ansi`/`\mac`/`\pc`/`\pca` shorthand words. */
    fun charsetForShorthand(word: String): Charset? = when (word) {
        "ansi", "pca" -> DEFAULT_CHARSET
        "mac" -> charsetForCodepage(10000) ?: DEFAULT_CHARSET
        "pc" -> charsetForCodepage(437) ?: DEFAULT_CHARSET
        else -> null
    }

    /** Decode raw bytes with [charset]; malformed input yields replacement chars. */
    fun decode(bytes: ByteArray, charset: Charset): String =
        String(bytes, charset)

    fun decodeSingleByte(value: Int, charset: Charset): String =
        String(byteArrayOf(value.toByte()), charset)
}
