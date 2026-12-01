package com.tosin.docprocessor.data.mailmerge

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tosin.docprocessor.domain.mailmerge.MergeDataSourceResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface MailMergeDataSourceRepository {
    suspend fun load(uri: Uri): MergeDataSourceResult
}

class ContentResolverMailMergeDataSourceRepository(
    private val context: Context,
    private val parser: CsvMergeDataSourceParser = CsvMergeDataSourceParser()
) : MailMergeDataSourceRepository {

    override suspend fun load(uri: Uri): MergeDataSourceResult = withContext(Dispatchers.IO) {
        try {
            val name = displayName(uri) ?: "Data source"
            context.contentResolver.openInputStream(uri)?.use { input ->
                parser.parse(input, name, uri.toString())
            } ?: MergeDataSourceResult.Error("Unable to open the selected data source.")
        } catch (e: SecurityException) {
            MergeDataSourceResult.Error("Permission to read the selected data source was denied.")
        } catch (e: Exception) {
            MergeDataSourceResult.Error(e.message ?: "Unable to read the selected data source.")
        }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }.getOrNull()
}
