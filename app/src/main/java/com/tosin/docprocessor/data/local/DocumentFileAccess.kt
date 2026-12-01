package com.tosin.docprocessor.data.local

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Takes a persistable URI permission grant for a document picked through SAF.
 *
 * Some providers do not support persistable grants and throw [SecurityException];
 * the transient grant from the picker result still allows the current session to
 * read (and, where granted, write) the document, so failures are ignored.
 */
fun takePersistableDocumentAccess(context: Context, uri: Uri) {
    runCatching {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
    }.recoverCatching {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    }
}
