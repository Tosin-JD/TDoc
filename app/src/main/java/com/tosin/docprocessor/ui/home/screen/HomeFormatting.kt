package com.tosin.docprocessor.ui.home.screen

import android.text.format.DateFormat
import com.tosin.docprocessor.ui.home.DocumentSortOption
import java.util.Date

internal fun sortOptionLabel(option: DocumentSortOption): String = when (option) {
    DocumentSortOption.LAST_MODIFIED -> "Last modified"
    DocumentSortOption.LAST_OPENED -> "Last opened"
    DocumentSortOption.NAME -> "Name"
    DocumentSortOption.SIZE -> "Size"
}

internal fun formatDate(timestamp: Long): String =
    DateFormat.format("MMM d, yyyy", Date(timestamp)).toString()
