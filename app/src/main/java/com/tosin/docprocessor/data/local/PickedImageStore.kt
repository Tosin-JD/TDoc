package com.tosin.docprocessor.data.local

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import java.io.File
import java.util.UUID

/** Copies gallery/camera images into app storage so documents never depend on transient URI grants. */
object PickedImageStore {

    fun copy(context: Context, uri: Uri): String? = runCatching {
        val mime = context.contentResolver.getType(uri)?.lowercase()
        if (mime != null && !mime.startsWith("image/")) return null
        val extension = when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/svg+xml" -> "svg"
            "image/gif" -> "gif"
            else -> "jpg"
        }
        val directory = File(context.filesDir, "document-images").apply { mkdirs() }
        val file = File(directory, "image-${UUID.randomUUID()}.$extension")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        file.absolutePath
    }.getOrNull()

    fun fromBitmap(context: Context, bitmap: Bitmap): String? = runCatching {
        val directory = File(context.filesDir, "document-images").apply { mkdirs() }
        val file = File(directory, "photo-${UUID.randomUUID()}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file.absolutePath
    }.getOrNull()
}
