package com.tosin.docprocessor.data.mailmerge

import com.tosin.docprocessor.domain.mailmerge.MailMergePolicy
import com.tosin.docprocessor.domain.mailmerge.MergeDataSource
import com.tosin.docprocessor.domain.mailmerge.MergeDataSourceResult
import com.tosin.docprocessor.domain.mailmerge.MergeRecord
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Custom, dependency-free CSV/TSV parser for mail merge (WF-Q1).
 * Supports quoted fields, escaped quotes (""), configurable delimiter,
 * UTF-8 with optional BOM, and LF/CRLF line endings.
 */
class CsvMergeDataSourceParser(
    private val maxRecords: Int = 10_000
) {
    fun parse(
        input: InputStream,
        sourceName: String,
        sourceUri: String? = null,
        delimiter: Char? = null
    ): MergeDataSourceResult {
        return try {
            val reader = BufferedReader(InputStreamReader(bomAware(input), StandardCharsets.UTF_8))
            val all = reader.readText()
            if (all.isBlank()) return MergeDataSourceResult.Error("The selected data source is empty.")
            val rows = readRows(all, delimiter ?: detectDelimiter(all))
            if (rows.isEmpty()) return MergeDataSourceResult.Error("The selected data source has no rows.")
            val headerRow = rows.first()
            if (headerRow.all { it.isBlank() }) {
                return MergeDataSourceResult.Error("The selected data source has no header row.")
            }
            val headers = MailMergePolicy.normalizeHeaders(headerRow)
            val warnings = mutableListOf<String>()
            if (headers.size != headerRow.size) warnings += "Some headers were normalized."
            val records = mutableListOf<MergeRecord>()
            rows.drop(1).forEach { row ->
                if (row.all { it.isBlank() }) return@forEach
                if (records.size >= maxRecords) {
                    warnings += "Only the first $maxRecords records were loaded."
                    return@forEach
                }
                val values = linkedMapOf<String, String>()
                headers.forEachIndexed { index, header ->
                    values[header] = row.getOrNull(index)?.trim().orEmpty()
                }
                records += MergeRecord(values)
            }
            if (records.isEmpty()) warnings += "No data records were found after the header row."
            MergeDataSourceResult.Success(
                MergeDataSource(
                    name = sourceName,
                    headers = headers,
                    records = records,
                    sourceUri = sourceUri
                ),
                warnings
            )
        } catch (e: Exception) {
            MergeDataSourceResult.Error(e.message ?: "Unable to read the selected data source.")
        }
    }

    private fun bomAware(input: InputStream): InputStream {
        val bytes = input.readBytes()
        val start = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) 3 else 0
        return bytes.copyOfRange(start, bytes.size).inputStream()
    }

    private fun detectDelimiter(text: String): Char {
        val sample = text.lineSequence().firstOrNull().orEmpty()
        val commas = sample.count { it == ',' }
        val tabs = sample.count { it == '\t' }
        val semis = sample.count { it == ';' }
        return when {
            tabs >= commas && tabs >= semis && tabs > 0 -> '\t'
            semis > commas && semis > 0 -> ';'
            else -> ','
        }
    }

    internal fun readRows(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var i = 0
        var inQuotes = false
        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes && c == '"' -> {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"'); i += 2; continue
                    } else {
                        inQuotes = false
                    }
                }
                !inQuotes && c == '"' -> inQuotes = true
                !inQuotes && c == delimiter -> {
                    row += field.toString(); field.setLength(0)
                }
                !inQuotes && (c == '\n' || c == '\r') -> {
                    row += field.toString(); field.setLength(0)
                    rows += row.toList(); row.clear()
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row += field.toString()
            rows += row.toList()
        }
        return rows
    }
}
