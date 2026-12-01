package com.tosin.docprocessor.data.repository

import android.net.Uri
import com.tosin.docprocessor.domain.browser.BrowserEntry

/**
 * Enumerates children of a SAF document tree (WF-A20). All URIs are SAF URIs;
 * implementations must never construct filesystem paths from document ids.
 */
interface DocumentBrowserRepository {

    /**
     * Lists the children of the directory identified by [directoryDocumentId]
     * inside [treeUri]. Pass the tree's root document id (from
     * `DocumentsContract.getDocumentId(treeUri)`) for the top level.
     */
    fun browseChildren(treeUri: Uri, directoryDocumentId: String): List<BrowserEntry>

    /** Display name of the tree's root folder, or null when unavailable. */
    fun resolveTreeDisplayName(treeUri: Uri): String?
}
