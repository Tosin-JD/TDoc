package com.tosin.docprocessor.testing

import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentBreakType
import com.tosin.docprocessor.domain.model.DocumentElement
import java.util.Base64

/** Deterministic byte format used by [InMemoryDocumentRepository]; no binaries checked in. */
object EditorDocumentBytes {
    private const val FIELD = ''
    private const val RECORD = ''
    private const val ROW = ''
    private const val CELL = ''
    private const val SPAN_FIELD = ''

    fun encode(elements: List<DocumentElement>): ByteArray = buildString {
        elements.forEach { element ->
            val line = when (element) {
                is DocumentElement.Paragraph -> listOf(
                    "P",
                    encodeText(element.style.alignment.name),
                    element.spans.joinToString(RECORD.toString()) { span ->
                        listOf(
                            encodeText(span.text),
                            span.isBold.toString(),
                            span.isItalic.toString(),
                            (span.isUnderline || span.underlineKind != null).toString(),
                            span.color.orEmpty()
                        ).joinToString(SPAN_FIELD.toString())
                    }
                ).joinToString(FIELD.toString())

                is DocumentElement.SectionHeader -> listOf(
                    "H", element.level.toString(), encodeText(element.text)
                ).joinToString(FIELD.toString())

                is DocumentElement.PageBreak -> listOf("B", element.kind.name)
                    .joinToString(FIELD.toString())

                is DocumentElement.Table -> listOf(
                    "T",
                    element.rows.joinToString(ROW.toString()) { row ->
                        row.joinToString(CELL.toString()) { encodeText(it) }
                    }
                ).joinToString(FIELD.toString())

                is DocumentElement.Image -> listOf(
                    "I", encodeText(element.sourceUri), encodeText(element.altText.orEmpty())
                ).joinToString(FIELD.toString())

                else -> null
            }
            if (!line.isNullOrEmpty()) {
                append(line).append('\n')
            }
        }
    }.toByteArray(Charsets.UTF_8)

    fun decode(bytes: ByteArray): List<DocumentElement> =
        String(bytes, Charsets.UTF_8).lineSequence().filter { it.isNotBlank() }
            .mapNotNull { line -> decodeLine(line) }.toList()

    private fun decodeLine(line: String): DocumentElement? {
        val fields = line.split(FIELD)
        return when (fields.firstOrNull()) {
            "P" -> {
                val alignment = runCatching {
                    ParagraphAlignment.valueOf(fields.getOrNull(1) ?: "START")
                }.getOrDefault(ParagraphAlignment.START)
                val spans = fields.getOrNull(2).orEmpty()
                    .split(RECORD).filter { it.isNotBlank() }.map { raw ->
                        val spanFields = raw.split(SPAN_FIELD)
                        TextSpan(
                            text = decodeText(spanFields.getOrNull(0).orEmpty()),
                            isBold = spanFields.getOrNull(1).toBoolean(),
                            isItalic = spanFields.getOrNull(2).toBoolean(),
                            isUnderline = spanFields.getOrNull(3).toBoolean(),
                            color = spanFields.getOrNull(4)?.takeIf { it.isNotBlank() }
                        )
                    }
                DocumentElement.Paragraph(
                    spans = spans,
                    style = ParagraphStyle(alignment = alignment)
                )
            }

            "H" -> DocumentElement.SectionHeader(
                text = decodeText(fields.getOrNull(2).orEmpty()),
                level = fields.getOrNull(1)?.toIntOrNull() ?: 1
            )

            "B" -> DocumentElement.PageBreak(
                kind = runCatching {
                    DocumentBreakType.valueOf(fields.getOrNull(1) ?: "PAGE")
                }.getOrDefault(DocumentBreakType.PAGE)
            )

            "T" -> DocumentElement.Table(
                rows = fields.getOrNull(1).orEmpty()
                    .split(ROW).filter { it.isNotBlank() }.map { row ->
                        row.split(CELL).map(::decodeText)
                    }
            )

            "I" -> DocumentElement.Image(
                sourceUri = decodeText(fields.getOrNull(1).orEmpty()),
                altText = decodeText(fields.getOrNull(2).orEmpty())
            )

            else -> null
        }
    }

    private fun encodeText(value: String): String =
        Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun decodeText(value: String): String = runCatching {
        String(Base64.getDecoder().decode(value), Charsets.UTF_8)
    }.getOrDefault("")
}
