package com.tosin.docprocessor.domain.browser

/**
 * One row in the SAF folder browser (WF-A20). [documentUri] is the URI used to
 * open the entry; [documentId] identifies it inside its tree for descending
 * into directories. URIs are always SAF — never filesystem paths.
 */
data class BrowserEntry(
    val name: String,
    val documentId: String,
    val documentUri: String,
    val mimeType: String,
    val isDirectory: Boolean,
    val sizeBytes: Long? = null,
    val lastModified: Long? = null
)
