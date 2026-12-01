package com.tosin.docprocessor.domain.mailmerge

/** Immutable merge data source models (WF-Q1). */
data class MergeRecord(
    val values: Map<String, String>
) {
    fun valueFor(fieldName: String): String? {
        if (values.isEmpty()) return null
        values[fieldName]?.let { return it }
        val key = values.keys.firstOrNull { it.equals(fieldName, ignoreCase = true) }
        return key?.let { values[it] }
    }
}

data class MergeDataSource(
    val name: String,
    val headers: List<String>,
    val records: List<MergeRecord>,
    val sourceUri: String? = null
) {
    val recordCount: Int get() = records.size
}

sealed interface MergeDataSourceResult {
    data class Success(val source: MergeDataSource, val warnings: List<String> = emptyList()) : MergeDataSourceResult
    data class Error(val message: String) : MergeDataSourceResult
}

data class MailMergeState(
    val dataSource: MergeDataSource? = null,
    val isConnecting: Boolean = false,
    val errorMessage: String? = null,
    val warnings: List<String> = emptyList(),
    val previewEnabled: Boolean = false,
    val selectedRecordIndex: Int = 0
)

object MailMergePolicy {
    fun normalizeHeaders(raw: List<String>): List<String> {
        val seen = mutableMapOf<String, Int>()
        return raw.mapIndexed { index, value ->
            val base = value.trim().ifEmpty { "Column${index + 1}" }
            val key = base.lowercase()
            val count = (seen[key] ?: 0) + 1
            seen[key] = count
            if (count == 1) base else "${base}_$count"
        }
    }

    fun clampRecordIndex(index: Int, source: MergeDataSource?): Int {
        val size = source?.records?.size ?: 0
        if (size <= 0) return 0
        return index.coerceIn(0, size - 1)
    }
}
