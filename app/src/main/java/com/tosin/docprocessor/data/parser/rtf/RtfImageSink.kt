package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.ResourceCollector
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import java.io.ByteArrayOutputStream

/** `\pict`/`{\*\shppict}` image data: `\binN` blobs and `\'hh` hex pairs. */
internal class ImageSink(
    private val resources: ResourceCollector,
    private val diagnostics: DiagnosticsCollector,
    private val nextId: () -> String,
    private val outer: RtfSink?
) : RtfSink {
    private val data = ByteArrayOutputStream()
    private var formatHint: String? = null
    private var warned = false

    override fun binary(bytes: ByteArray) {
        data.write(bytes)
    }

    override fun byte(value: Int, props: RtfCharProps) {
        data.write(value)
    }

    override fun controlWord(name: String, arg: Int?): Boolean = when (name) {
        "pngblip" -> {
            formatHint = "png"; true
        }

        "jpegblip" -> {
            formatHint = "jpeg"; true
        }

        "wmetafile" -> {
            formatHint = "wmf"; true
        }

        "emfblip" -> {
            formatHint = "emf"; true
        }

        "macpict" -> {
            formatHint = "macpict"; true
        }

        "picw", "pich", "picwgoal", "pichgoal", "picscalex", "picscaley",
        "picprop", "blipuid", "objclass", "rtfblip", "piccropl", "piccropr",
        "piccropt", "piccropb", "picscalex", "picscaley"
            -> true

        else -> false
    }

    fun finalize() {
        val bytes = data.toByteArray()
        if (bytes.isEmpty()) {
            if (!warned) {
                warned = true
                diagnostics.info("Rtf", "An image destination contained no picture data.")
            }
            return
        }
        val mime = detectMime(bytes) ?: when (formatHint) {
            "png" -> "image/png"
            "jpeg" -> "image/jpeg"
            "wmf" -> "image/wmf"
            "emf" -> "image/emf"
            "macpict" -> "image/x-macpict"
            else -> "application/octet-stream"
        }
        val id = nextId()
        resources.add(logicalUri = id, mimeType = mime, bytes = bytes)
        if (mime == "image/wmf" || mime == "image/emf" || mime == "image/x-macpict") {
            diagnostics.info(
                "Rtf",
                "A vector/legacy image was preserved as a resource; preview may not render."
            )
        } else if (mime == "application/octet-stream") {
            diagnostics.warning("Rtf", "Unrecognised embedded image data was preserved as a resource.")
        }
        outer?.inline(
            InlineNode.Drawing(
                frameStyle = FrameStyle(anchor = com.tosin.docprocessor.domain.document.model.style.FrameAnchor.INLINE),
                resourceId = id,
                altText = "Image"
            )
        )
    }

    private fun detectMime(bytes: ByteArray): String? = when {
        bytes.size >= 4 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() &&
                bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte() -> "image/png"

        bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte() -> "image/jpeg"

        bytes.size >= 4 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() -> "image/gif"

        bytes.size >= 2 && bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte() ->
            "image/bmp"

        bytes.size >= 4 && bytes[0] == 0xD7.toByte() && bytes[1] == 0xCD.toByte() &&
                bytes[2] == 0xC6.toByte() && bytes[3] == 0x9A.toByte() -> "image/wmf"

        bytes.size >= 44 && bytes[40] == ' '.code.toByte() &&
                bytes[41] == 'E'.code.toByte() && bytes[42] == 'M'.code.toByte() &&
                bytes[43] == 'F'.code.toByte() -> "image/emf"

        else -> null
    }
}
