package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.model.DocumentElement

data class DocumentWordCount(
    val words: Int,
    val characters: Int,
    val charactersNoSpaces: Int,
    val paragraphs: Int
)

data class SearchMatch(
    val elementIndex: Int,
    val spanIndex: Int,
    val startOffset: Int,
    val endOffset: Int,
    val matchedText: String
)

/**
 * Pure-Kotlin document tools for MVP features: word count, find/replace,
 * hyperlink navigation, and track-changes accept/reject.
 */
object DocumentMvpTools {

    fun wordCount(elements: List<DocumentElement>): DocumentWordCount {
        var words = 0
        var chars = 0
        var charsNoSpaces = 0
        var paragraphs = 0
        for (el in elements) {
            if (el is DocumentElement.Paragraph) {
                paragraphs++
                val text = el.spans.joinToString("") { it.text }
                chars += text.length
                charsNoSpaces += text.count { !it.isWhitespace() }
                val trimmed = text.trim()
                if (trimmed.isNotEmpty()) {
                    words += trimmed.split(Regex("\\s+")).size
                }
            }
        }
        return DocumentWordCount(
            words = words,
            characters = chars,
            charactersNoSpaces = charsNoSpaces,
            paragraphs = paragraphs
        )
    }

    fun find(
        elements: List<DocumentElement>,
        query: String,
        ignoreCase: Boolean = true
    ): List<SearchMatch> {
        if (query.isEmpty()) return emptyList()
        val matches = mutableListOf<SearchMatch>()
        elements.forEachIndexed { elIdx, el ->
            if (el is DocumentElement.Paragraph) {
                el.spans.forEachIndexed { spanIdx, span ->
                    var start = 0
                    while (true) {
                        val found = span.text.indexOf(query, startIndex = start, ignoreCase = ignoreCase)
                        if (found < 0) break
                        matches += SearchMatch(
                            elementIndex = elIdx,
                            spanIndex = spanIdx,
                            startOffset = found,
                            endOffset = found + query.length,
                            matchedText = span.text.substring(found, found + query.length)
                        )
                        start = found + query.length
                    }
                }
            }
        }
        return matches
    }

    fun replaceAll(
        elements: List<DocumentElement>,
        query: String,
        replacement: String,
        ignoreCase: Boolean = true
    ): List<DocumentElement> {
        if (query.isEmpty()) return elements
        return elements.map { el ->
            if (el is DocumentElement.Paragraph) {
                val updatedSpans = el.spans.map { span ->
                    if (span.text.contains(query, ignoreCase = ignoreCase)) {
                        span.copy(text = span.text.replace(query, replacement, ignoreCase = ignoreCase))
                    } else {
                        span
                    }
                }
                el.copy(spans = updatedSpans)
            } else {
                el
            }
        }
    }

    fun acceptAllChanges(elements: List<DocumentElement>): List<DocumentElement> =
        elements.map { el ->
            if (el is DocumentElement.Paragraph) {
                val accepted = el.spans.mapNotNull { span ->
                    when (span.revision?.kind?.name?.uppercase()) {
                        "DELETE", "DELETION", "MOVE_FROM" -> null
                        "INSERT", "INSERTION", "MOVE_TO" -> span.copy(revision = null)
                        else -> span
                    }
                }
                el.copy(spans = accepted)
            } else {
                el
            }
        }

    fun rejectAllChanges(elements: List<DocumentElement>): List<DocumentElement> =
        elements.map { el ->
            if (el is DocumentElement.Paragraph) {
                val rejected = el.spans.mapNotNull { span ->
                    when (span.revision?.kind?.name?.uppercase()) {
                        "INSERT", "INSERTION", "MOVE_TO" -> null
                        "DELETE", "DELETION", "MOVE_FROM" -> span.copy(revision = null)
                        else -> span
                    }
                }
                el.copy(spans = rejected)
            } else {
                el
            }
        }
}
