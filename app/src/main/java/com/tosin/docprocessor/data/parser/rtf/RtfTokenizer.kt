package com.tosin.docprocessor.data.parser.rtf

/**
 * Pure lexer for the RTF 1.x token stream. Understands groups, control words
 * with optional signed arguments, control symbols, `\'hh` hex bytes, `\uN`
 * (emitted as a normal control word — the parser resolves the `\ucN` fallback
 * skip) and `\binN` raw binary payloads.
 *
 * The lexer never throws on malformed input: truncated control sequences are
 * emitted as far as they parse and the stream simply ends.
 */
object RtfTokenizer {

    /** Upper bound on nested `{` groups before a warning is recorded. */
    const val MAX_GROUP_DEPTH = 256

    /** Control word whose argument is a raw byte count (`\binN`). */
    private const val BINARY_WORD = "bin"

    fun tokenize(bytes: ByteArray): RtfTokenStream {
        val tokens = mutableListOf<RtfToken>()
        val warnings = mutableListOf<String>()
        var depth = 0
        var depthWarned = false
        var i = 0
        val n = bytes.size

        fun isLetter(b: Byte) = b in 'a'.code.toByte()..'z'.code.toByte() ||
            b in 'A'.code.toByte()..'Z'.code.toByte()
        fun isDigit(b: Byte) = b in '0'.code.toByte()..'9'.code.toByte()
        fun isHex(b: Byte) = isDigit(b) || b in 'a'.code.toByte()..'f'.code.toByte() ||
            b in 'A'.code.toByte()..'F'.code.toByte()

        while (i < n) {
            when (bytes[i]) {
                '{'.code.toByte() -> {
                    depth++
                    if (depth > MAX_GROUP_DEPTH && !depthWarned) {
                        depthWarned = true
                        warnings += "RTF group nesting exceeded $MAX_GROUP_DEPTH levels; " +
                            "deeper structure may be misread."
                    }
                    tokens += RtfToken.GroupStart
                    i++
                }
                '}'.code.toByte() -> {
                    depth = maxOf(0, depth - 1)
                    tokens += RtfToken.GroupEnd
                    i++
                }
                '\\'.code.toByte() -> {
                    i++
                    if (i >= n) break
                    val c = bytes[i]
                    when {
                        // \'hh hex byte
                        c == '\''.code.toByte() -> {
                            i++
                            if (i + 1 < n && isHex(bytes[i]) && isHex(bytes[i + 1])) {
                                val hi = hexValue(bytes[i])
                                val lo = hexValue(bytes[i + 1])
                                tokens += RtfToken.HexByte(hi * 16 + lo)
                                i += 2
                            } else {
                                tokens += RtfToken.ControlSymbol("'")
                            }
                        }
                        isLetter(c) -> {
                            val start = i
                            while (i < n && isLetter(bytes[i])) i++
                            val name = String(bytes, start, i - start, Charsets.US_ASCII).lowercase()
                            // Optional signed decimal argument.
                            var arg: Int? = null
                            if (i < n && (isDigit(bytes[i]) || bytes[i] == '-'.code.toByte())) {
                                val neg = bytes[i] == '-'.code.toByte()
                                if (neg) i++
                                val dStart = i
                                while (i < n && isDigit(bytes[i])) i++
                                if (i > dStart) {
                                    arg = bytes.copyOfRange(dStart, i)
                                        .toString(Charsets.US_ASCII).toIntOrNull()
                                        ?.let { if (neg) -it else it }
                                } else if (neg) {
                                    // A bare '-' is not a valid argument; push it back is
                                    // impossible, so treat the word as flag-only.
                                }
                            }
                            // A single space (or newline) after a control word is a
                            // delimiter, not content — regardless of whether the word
                            // carried an argument.
                            if (i < n &&
                                (bytes[i] == ' '.code.toByte() || bytes[i] == '\n'.code.toByte() ||
                                    bytes[i] == '\r'.code.toByte() || bytes[i] == '\t'.code.toByte())
                            ) {
                                i++
                            }
                            if (name == BINARY_WORD && arg != null && arg > 0) {
                                val count = minOf(arg, n - i)
                                if (count == arg) {
                                    tokens += RtfToken.BinaryData(bytes.copyOfRange(i, i + count))
                                    i += count
                                } else {
                                    // Truncated binary payload: keep the control word so
                                    // the parser can record a diagnostic.
                                    tokens += RtfToken.ControlWord(name, arg)
                                }
                            } else {
                                tokens += RtfToken.ControlWord(name, arg)
                            }
                        }
                        else -> {
                            // Control symbol: \\ \{ \} \~ \- \_ \* \| \  etc.
                            tokens += RtfToken.ControlSymbol(String(bytes, i, 1, Charsets.ISO_8859_1))
                            i++
                        }
                    }
                }
                else -> {
                    val start = i
                    while (i < n) {
                        val b = bytes[i]
                        if (b == '{'.code.toByte() || b == '}'.code.toByte() ||
                            b == '\\'.code.toByte()
                        ) break
                        i++
                    }
                    if (i > start) {
                        tokens += RtfToken.TextChunk(bytes.copyOfRange(start, i))
                    }
                }
            }
        }
        return RtfTokenStream(tokens, warnings)
    }

    private fun hexValue(b: Byte): Int = when (b) {
        in '0'.code.toByte()..'9'.code.toByte() -> b - '0'.code.toByte()
        in 'a'.code.toByte()..'f'.code.toByte() -> b - 'a'.code.toByte() + 10
        else -> b - 'A'.code.toByte() + 10
    }
}
