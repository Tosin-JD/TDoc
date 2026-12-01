package com.tosin.docprocessor.data.parser.rtf

/**
 * Result of [RtfTokenizer.tokenize]: the token stream plus non-fatal lexer
 * warnings (e.g. group nesting beyond the depth cap).
 */
class RtfTokenStream(
    val tokens: List<RtfToken>,
    val warnings: List<String> = emptyList()
)
