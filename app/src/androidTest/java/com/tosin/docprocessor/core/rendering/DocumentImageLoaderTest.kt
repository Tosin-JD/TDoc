package com.tosin.docprocessor.core.rendering

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Device-only decode/cache checks. A generated large fixture is written to the
 * cache directory; the source bitmap is recycled as soon as the PNG is saved.
 */
class DocumentImageLoaderTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun mediumImageDecodesAtFullResolutionEvenWhenTargetIsHalf() = runBlocking {
        val file = writeImage("medium_${System.nanoTime()}.png", 492, 408)
        val loader = DocumentImageLoader(context)

        val result = loader.load(file.absolutePath, 246, 204)
        val bitmap = requireNotNull(result.bitmap)

        assertEquals(492, bitmap.width)
        assertEquals(408, bitmap.height)
        assertNull(result.diagnostic)
        file.delete()
    }

    @Test
    fun forcedDownscaleDiagnosticIsInfo() = runBlocking {
        val file = writeImage("large_${System.nanoTime()}.png", 2000, 2000)
        var reported: ParseDiagnostic? = null
        val loader = DocumentImageLoader(
            context,
            maxDecodedPixels = 1_000_000,
            onDiagnostic = { reported = it }
        )

        val result = loader.load(file.absolutePath, 400, 400)
        val bitmap = requireNotNull(result.bitmap)

        assertTrue(bitmap.width < 2000)
        assertEquals("image-decode-downscale", result.diagnostic?.construct)
        assertEquals(ParseDiagnostic.Severity.INFO, result.diagnostic?.severity)
        assertEquals(ParseDiagnostic.Severity.INFO, reported?.severity)
        file.delete()
    }

    @Test
    fun hugeImageDecodesUnderCap() = runBlocking {
        val file = writeImage("huge_${System.nanoTime()}.png", HUGE_IMAGE_SIZE)
        val cacheBudget = 8 * 1024 * 1024
        val loader = DocumentImageLoader(
            context,
            maxDecodedPixels = 1_000_000,
            maxCacheBytes = cacheBudget
        )

        val result = loader.load(Uri.fromFile(file).toString(), targetWidth = 400, targetHeight = 400)
        val bitmap = requireNotNull(result.bitmap)

        assertTrue(bitmap.width * bitmap.height <= 1_000_000)
        assertEquals(bitmap.width, bitmap.height) // square fixture keeps aspect ratio
        assertTrue(loader.cacheBytes <= cacheBudget)
        file.delete()
    }

    @Test
    fun secondLoadIsCacheHit() = runBlocking {
        val file = writeImage("cache_${System.nanoTime()}.png", 1024)
        val loader = DocumentImageLoader(context, maxDecodedPixels = 1_000_000)

        val first = loader.load(file.absolutePath, 256, 256)
        val second = loader.load(file.absolutePath, 256, 256)

        assertNotNull(first.bitmap)
        assertTrue(second.fromCache)
        assertSame(first.bitmap, second.bitmap)
        file.delete()
    }

    @Test
    fun evictRemovesEntry() = runBlocking {
        val file = writeImage("evict_${System.nanoTime()}.png", 512)
        val loader = DocumentImageLoader(context, maxDecodedPixels = 1_000_000)

        loader.load(file.absolutePath, 128, 128)
        assertTrue(loader.isCached(file.absolutePath, 128, 128))

        loader.evict(file.absolutePath)
        assertFalse(loader.isCached(file.absolutePath, 128, 128))

        val reloaded = loader.load(file.absolutePath, 128, 128)
        assertFalse(reloaded.fromCache)
        file.delete()
    }

    @Test
    fun contentUriIsDecodedThroughResolver() = runBlocking {
        val source = writeImage("resolver_${System.nanoTime()}.png", 512)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "tdoc_loader_${System.nanoTime()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        }
        val uri = requireNotNull(
            context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        )
        try {
            val output = requireNotNull(context.contentResolver.openOutputStream(uri))
            output.use { source.inputStream().use { input -> input.copyTo(it) } }

            val loader = DocumentImageLoader(context, maxDecodedPixels = 1_000_000)
            val result = loader.load(uri.toString(), 128, 128)

            val bitmap = requireNotNull(result.bitmap)
            assertTrue(bitmap.width <= 128)
            assertTrue(bitmap.height <= 128)
        } finally {
            context.contentResolver.delete(uri, null, null)
            source.delete()
        }
    }

    @Test
    fun decodeFailureEmitsDiagnostic() = runBlocking {
        val file = File(context.cacheDir, "invalid_${System.nanoTime()}.png")
        file.writeText("not an image")
        var reported: ParseDiagnostic? = null
        val loader = DocumentImageLoader(context, onDiagnostic = { reported = it })

        val result = loader.load(file.absolutePath)

        assertNull(result.bitmap)
        assertNotNull(result.diagnostic)
        assertEquals(ParseDiagnostic.Severity.ERROR, result.diagnostic!!.severity)
        assertEquals(result.diagnostic!!.message, reported?.message)
        file.delete()
    }

    private fun writeImage(name: String, size: Int): File = writeImage(name, size, size)

    private fun writeImage(name: String, width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(40, 90, 160))
        val file = File(context.cacheDir, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    private companion object {
        const val HUGE_IMAGE_SIZE = 8000
    }
}
