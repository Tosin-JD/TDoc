package com.tosin.docprocessor.core.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.data.writer.docx.DocxDocumentWriter
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Guards the real-runtime link between Android decoding and DOCX byte export. */
class DownscaleRoundTripAndroidTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun downscaledDecodeDoesNotChangeSavedMediaBytes() = runBlocking {
        val medium = writeImage("tdoc_medium_${System.nanoTime()}.png", 492, 408)
        val large = writeImage("tdoc_large_${System.nanoTime()}.png", 2000, 2000)
        val originalHashes = setOf(sha256(medium.readBytes()), sha256(large.readBytes()))

        try {
            val crisp = DocumentImageLoader(context).load(medium.absolutePath, 246, 204)
            val crispBitmap = requireNotNull(crisp.bitmap)
            assertEquals(492, crispBitmap.width)
            assertEquals(408, crispBitmap.height)
            assertNull(crisp.diagnostic)

            var reported: ParseDiagnostic? = null
            val boundedLoader = DocumentImageLoader(
                context,
                maxDecodedPixels = 1_000_000,
                onDiagnostic = { reported = it }
            )
            val downscaled = boundedLoader.load(large.absolutePath, 400, 400)
            val downscaledBitmap = requireNotNull(downscaled.bitmap)
            assertTrue(downscaledBitmap.width < 2000)
            assertEquals("image-decode-downscale", downscaled.diagnostic?.construct)
            assertEquals(ParseDiagnostic.Severity.INFO, downscaled.diagnostic?.severity)
            assertEquals(ParseDiagnostic.Severity.INFO, reported?.severity)

            val exported = LegacyDocumentExportAdapter().adapt(
                listOf(
                    DocumentElement.Image(sourceUri = medium.absolutePath, altText = null),
                    DocumentElement.Image(sourceUri = large.absolutePath, altText = null)
                )
            )
            val output = ByteArrayOutputStream()
            DocxDocumentWriter().write(exported, output)
            val savedHashes = unzip(output.toByteArray())
                .filterKeys { it.startsWith("word/media/") }
                .values.map(::sha256).toSet()

            assertEquals(originalHashes, savedHashes)
        } finally {
            medium.delete()
            large.delete()
        }
    }

    private fun writeImage(name: String, width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.rgb(40, 90, 160))
        val file = File(context.cacheDir, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
            }
        }
        return entries
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
