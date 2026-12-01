package com.tosin.docprocessor.data.local

import android.content.Context
import android.content.Intent
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks SAF tree grants picked through `OpenDocumentTree` (WF-A20). Grants are
 * persisted through the standard `takePersistableUriPermission` mechanism so
 * folders stay accessible across restarts; revocation by the user or provider
 * shows up via [hasPersistedPermission] returning false.
 */
interface DocumentTreePermissionStore {
    /** True when a persisted grant (read is enough to browse) exists for [treeUri]. */
    fun hasPersistedPermission(treeUri: Uri): Boolean

    /** Best-effort persist of the grant delivered with the tree picker result. */
    fun persist(treeUri: Uri)

    fun release(treeUri: Uri)
}

@Singleton
class DocumentTreePermissionStoreImpl @Inject constructor(
    @param:ApplicationContext private val context: Context
) : DocumentTreePermissionStore {

    override fun hasPersistedPermission(treeUri: Uri): Boolean = runCatching {
        context.contentResolver.persistedUriPermissions
            .any { it.uri == treeUri && it.isReadPermission }
    }.getOrDefault(false)

    override fun persist(treeUri: Uri) {
        takePersistableDocumentAccess(context, treeUri)
    }

    override fun release(treeUri: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
    }

}
