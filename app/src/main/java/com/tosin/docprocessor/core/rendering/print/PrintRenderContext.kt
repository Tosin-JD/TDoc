package com.tosin.docprocessor.core.rendering.print

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.rendering.DocumentImageLoader
import com.tosin.docprocessor.core.rendering.ImageSourceDecoder
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.pagination.UnitConverter
import java.io.File

/** One owner for the converter, decoders, diagnostic sink and theme tokens. */
internal class PrintRenderContext(
    val unitConverter: UnitConverter,
    private val imageDecoder: ImageSourceDecoder?,
    private val imageLoader: DocumentImageLoader?,
    private val onDiagnostic: ((ParseDiagnostic) -> Unit)?
) {
    fun tokens(isDarkMode: Boolean): DocumentColorTokens =
        if (isDarkMode) DocumentColorTokens.Dark else DocumentColorTokens.Light

    /** Single bounded decode path: loader → decoder → File/BitmapFactory, one diagnostic. */
    fun decodeImageBitmap(sourceUri: String?, targetWidth: Int, targetHeight: Int): Bitmap? {
        var diagnostic: ParseDiagnostic? = null
        val bitmap = when {
            imageLoader != null -> imageLoader.decodeBlocking(sourceUri, targetWidth, targetHeight)
                .also { diagnostic = it.diagnostic }
                .bitmap

            imageDecoder != null -> imageDecoder.decode(sourceUri, targetWidth, targetHeight) {
                diagnostic = it
            }

            else -> File(sourceUri.orEmpty()).takeIf { it.isFile }
                ?.let { BitmapFactory.decodeFile(it.absolutePath) }
        }
        diagnostic?.let { onDiagnostic?.invoke(it) }
        return bitmap
    }
}
