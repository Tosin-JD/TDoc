package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Evaluates deterministic document fields against a render context. Pure and
 * JVM-testable; the parser captures fields, the render pipeline evaluates them
 * per page. Fields without a resolvable value fall back to the cached result
 * captured at parse time.
 */
object FieldEvaluator {

    /** Render-time values a field may reference. */
    data class FieldContext(
        val pageNumber: Int? = null,
        val pageCount: Int? = null,
        val sectionNumber: Int? = null,
        val sectionName: String? = null,
        val date: String? = null,
        val styleReferences: Map<String, String> = emptyMap(),
        /** Pre-formatted page label (WF-K10); preferred over [pageNumber]. */
        val pageNumberText: String? = null,
        /** Pre-formatted total-pages label (WF-K11); preferred over [pageCount]. */
        val pageCountText: String? = null,
        /** Pages in the current section only (WF-K11 `SECTIONPAGES`). */
        val sectionPageCount: Int? = null,
        /** Pre-formatted section page-count label. */
        val sectionPageCountText: String? = null
    )

    /**
     * @return the inlines to display for [field]: a computed text node for
     *         deterministic kinds, otherwise the cached parse-time result.
     */
    fun evaluate(field: InlineNode.Field, context: FieldContext): List<InlineNode> {
        val computed = when (field.kind?.uppercase()) {
            "PAGE" -> context.pageNumberText ?: context.pageNumber?.toString()
            "NUMPAGES" -> context.pageCountText ?: context.pageCount?.toString()
            "SECTIONPAGES" -> context.sectionPageCountText
                ?: context.sectionPageCount?.toString()

            "SECTION" -> context.sectionNumber?.toString() ?: context.sectionName
            "STYLEREF" -> {
                val requestedStyle = field.instruction.trim()
                    .removePrefix(field.kind.orEmpty())
                    .trim().trim('"')
                context.styleReferences[requestedStyle]
            }

            "DATE" -> formatDateTime(field, context.date, dateOnly = true)
            "TIME" -> formatDateTime(field, context.date, dateOnly = false)
            else -> null
        }
        if (computed == null) return field.result
        val cachedStyle = field.result.firstOrNull() as? InlineNode.Text
        return listOf(InlineNode.Text(computed, cachedStyle?.style ?: TextStyle(), field.anchor))
    }

    /**
     * `DATE \@ "format"` / `TIME \@ "format"` (WF-L2). Supports `yyyy`, `MM`,
     * `dd`, `HH`, `mm`, `ss` and locale defaults; unknown patterns fall back
     * to the ISO cached value.
     */
    private fun formatDateTime(
        field: InlineNode.Field,
        rawDate: String?,
        dateOnly: Boolean
    ): String? {
        if (rawDate == null) return null
        val pattern = dateTimePattern(field.instruction)
        val temporal = parseTemporal(rawDate) ?: return rawDate
        if (pattern == null) {
            return if (dateOnly) temporal.first.toString()
            else temporal.second?.toString() ?: temporal.first.toString()
        }
        return runCatching {
            temporal.second?.let { dateTime ->
                DateTimeFormatter.ofPattern(pattern).format(dateTime)
            } ?: DateTimeFormatter.ofPattern(pattern).format(temporal.first)
        }.getOrNull() ?: temporal.first.toString()
    }

    /** Extracts the quoted `\@ "…"` pattern from a field instruction. */
    private fun dateTimePattern(instruction: String): String? {
        val match = Regex("""\\@\s*"([^"]+)"""").find(instruction) ?: return null
        val raw = match.groupValues[1]
        // Map common Word date-picture tokens to java.time patterns.
        return raw
            .replace("yyyy", "yyyy").replace("yy", "yy")
            .replace("MMMM", "MMMM").replace("MMM", "MMM")
            .replace("MM", "MM").replace("dd", "dd")
            .replace("HH", "HH").replace("hh", "hh")
            .replace("mm", "mm").replace("ss", "ss")
            .let { candidate ->
                // Reject patterns containing unsupported tokens.
                if (candidate.any { it == '\\' }) null else candidate
            }
    }

    /** (date, optional time) parsed from an ISO-ish cached value. */
    private fun parseTemporal(raw: String): Pair<LocalDate, LocalDateTime?>? {
        val trimmed = raw.trim()
        runCatching { LocalDateTime.parse(trimmed) }.getOrNull()?.let {
            return it.toLocalDate() to it
        }
        runCatching { LocalDate.parse(trimmed) }.getOrNull()?.let {
            return it to null
        }
        // Tolerate "yyyy-MM-ddTHH:mm" style prefixes.
        val datePart = trimmed.substringBefore('T')
        runCatching { LocalDate.parse(datePart) }.getOrNull()?.let { date ->
            val timePart = trimmed.substringAfter('T', "").take(8)
            val time = runCatching { java.time.LocalTime.parse(timePart) }.getOrNull()
            return date to time?.let { date.atTime(it) }
        }
        return null
    }

    /** Plain cached result lines, useful for exposing DOCX TOC entries to consumers. */
    fun cachedEntries(field: InlineNode.Field): List<String> =
        cachedText(field.result).split('\n').map(String::trim).filter(String::isNotEmpty)

    private fun cachedText(nodes: List<InlineNode>): String = buildString {
        nodes.forEach { node ->
            append(
                when (node) {
                    is InlineNode.Text -> node.text
                    is InlineNode.Span -> cachedText(node.children)
                    is InlineNode.Hyperlink -> cachedText(node.children)
                    is InlineNode.Revision -> cachedText(node.children)
                    is InlineNode.ContentControl -> cachedText(node.children)
                    is InlineNode.Field -> cachedText(node.result)
                    is InlineNode.Ruby -> cachedText(node.base)
                    is InlineNode.Tab -> "\t"
                    is InlineNode.Break -> if (node.kind == BreakKind.LINE || node.kind == BreakKind.CARRIAGE) "\n" else ""
                    else -> ""
                }
            )
        }
    }
}
