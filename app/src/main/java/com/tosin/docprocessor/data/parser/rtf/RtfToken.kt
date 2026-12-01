package com.tosin.docprocessor.data.parser.rtf

/**
 * Lexical tokens produced by [RtfTokenizer]. The tokenizer is a pure lexer:
 * it knows nothing about RTF destinations, properties or document structure.
 */
sealed interface RtfToken {

    /** `{` — opens a group. */
    data object GroupStart : RtfToken

    /** `}` — closes a group. Stray closes are still emitted; the parser tolerates them. */
    data object GroupEnd : RtfToken

    /**
     * `\name` optionally followed by a signed decimal argument and a single
     * delimiter space. [arg] is null for flag control words (`\b`, `\pard`).
     */
    data class ControlWord(val name: String, val arg: Int?) : RtfToken

    /**
     * `\x` where `x` is a non-letter, non-hex-escape symbol: `\\`, `\{`, `\}`,
     * `\~`, `\-`, `\_`, `\*`, `\|`, backslash-space, … [char] is the literal.
     */
    data class ControlSymbol(val char: String) : RtfToken

    /**
     * Raw text bytes between control sequences. Bytes are undecoded; the
     * parser decodes them with the active codepage ([RtfTextDecoder]).
     */
    data class TextChunk(val bytes: ByteArray) : RtfToken {
        override fun equals(other: Any?): Boolean =
            this === other || (other is TextChunk && bytes.contentEquals(other.bytes))

        override fun hashCode(): Int = bytes.contentHashCode()
    }

    /** `\'hh` — a single raw byte in the document codepage. */
    data class HexByte(val value: Int) : RtfToken

    /**
     * `\binN` followed by exactly [bytes].size raw bytes. Only emitted when the
     * declared count fits inside the remaining input; otherwise the control
     * word degrades to a normal [ControlWord] so the parser can warn.
     */
    data class BinaryData(val bytes: ByteArray) : RtfToken {
        override fun equals(other: Any?): Boolean =
            this === other || (other is BinaryData && bytes.contentEquals(other.bytes))

        override fun hashCode(): Int = bytes.contentHashCode()
    }
}
