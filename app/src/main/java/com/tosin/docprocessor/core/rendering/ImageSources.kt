package com.tosin.docprocessor.core.rendering

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/** A normalised source reference shared by bounds, decode and header reads. */
internal sealed interface ImageSourceRef {
    data class FileSource(val path: String) : ImageSourceRef
    data class UriSource(val uri: Uri) : ImageSourceRef
}

/** Source IO shared by the bounded loader, the decoder and the SVG header sniff. */
internal object ImageSources {

    /** Trim and canonicalise `file://` URIs so paths and file URIs share a key. */
    fun normalize(raw: String?): String? {
        val value = raw?.trim()?.takeUnless { it.isEmpty() } ?: return null
        if (value.startsWith("file://", ignoreCase = true)) {
            runCatching { Uri.parse(value) }.getOrNull()?.path?.takeUnless { it.isEmpty() }
                ?.let { return it }
        }
        return value
    }

    fun resolve(context: Context?, raw: String?): ImageSourceRef? {
        val value = normalize(raw) ?: return null
        val uri = runCatching { Uri.parse(value) }.getOrNull()
        if (uri?.scheme == null) return ImageSourceRef.FileSource(value)

        // A file URI can be resolved without a resolver; content/resource URIs
        // need one, and are unsupported when no Context is available.
        if (uri.scheme.equals("file", ignoreCase = true)) {
            uri.path?.takeUnless { it.isEmpty() }?.let { return ImageSourceRef.FileSource(it) }
        }
        if (context == null) return null
        return ImageSourceRef.UriSource(uri)
    }

    fun openInputStream(context: Context?, source: ImageSourceRef): InputStream? = when (source) {
        is ImageSourceRef.FileSource ->
            runCatching { FileInputStream(File(source.path)) }.getOrNull()
        is ImageSourceRef.UriSource ->
            context?.let { runCatching { it.contentResolver.openInputStream(source.uri) }.getOrNull() }
    }

    /** Reads at most [limit] leading bytes (used to detect SVG without loading all bytes). */
    fun readHead(context: Context?, raw: String?, limit: Int = 4096): ByteArray? {
        val source = resolve(context, raw) ?: return null
        val input = openInputStream(context, source) ?: return null
        return input.use { stream ->
            val output = ByteArrayOutputStream(minOf(limit, 4096))
            val buffer = ByteArray(minOf(limit, 4096))
            var total = 0
            while (total < limit) {
                val read = stream.read(buffer, 0, minOf(buffer.size, limit - total))
                if (read <= 0) break
                output.write(buffer, 0, read)
                total += read
            }
            output.toByteArray()
        }
    }

    /** Only used for SVG sources, which require the complete document bytes. */
    fun readAll(context: Context?, raw: String?): ByteArray? {
        val source = resolve(context, raw) ?: return null
        return openInputStream(context, source)?.use { it.readBytes() }
    }
}

/** Bounds-only decoder; never allocates a pixel buffer. */
internal object ImageBoundsReader {

    fun read(context: Context?, raw: String?): ImageSourceDimensions? {
        val source = ImageSources.resolve(context, raw) ?: return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }

        runCatching {
            when (source) {
                is ImageSourceRef.FileSource -> {
                    if (File(source.path).isFile) BitmapFactory.decodeFile(source.path, options)
                }
                is ImageSourceRef.UriSource -> {
                    ImageSources.openInputStream(context, source)?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    }
                }
            }
        }

        return if (options.outWidth > 0 && options.outHeight > 0) {
            ImageSourceDimensions(options.outWidth, options.outHeight)
        } else {
            null
        }
    }
}
