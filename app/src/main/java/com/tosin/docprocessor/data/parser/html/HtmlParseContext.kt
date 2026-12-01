package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.domain.document.model.Resource
import java.security.MessageDigest

/**
 * Mutable state shared by the HTML block/inline mappers during one parse:
 * the diagnostics collector, the resource table for `data:` URI images, and
 * once-only diagnostic guards so repeated constructs don't spam the report.
 */
internal class HtmlParseContext(
    val diagnostics: DiagnosticsCollector
) {
    val resources = linkedMapOf<String, Resource>()

    private var imageCount = 0
    private var ignoredCount = 0
    private var cssNoteEmitted = false
    private var svgNoteEmitted = false
    private val warnedOnce = mutableSetOf<String>()

    /** Registers a `data:` URI image and returns its resource id, or null. */
    fun registerDataImage(src: String, alt: String?): String? {
        val image = HtmlResourceExtractor.parseImageDataUri(src) ?: return null
        val id = "html-img-${++imageCount}"
        resources[id] = Resource(
            id = id,
            logicalUri = "data:${image.mimeType};base64,…",
            mimeType = image.mimeType,
            contentHash = hash(image.bytes),
            bytes = image.bytes
        )
        if (image.mimeType == "image/svg+xml" && !svgNoteEmitted) {
            svgNoteEmitted = true
            diagnostics.info(
                "Img",
                "SVG image embedded as data was preserved; rendering support is limited."
            )
        }
        return id
    }

    /** Placeholder shown where an image could not be inlined. */
    fun imagePlaceholder(alt: String?, src: String?): String {
        val label = alt?.trim()?.takeIf { it.isNotEmpty() }
            ?: src?.let { runCatching { java.net.URI(it).host }.getOrNull() }
            ?: "image"
        return "[Image: $label]"
    }

    fun warnOnce(key: String, message: String) {
        if (warnedOnce.add(key)) diagnostics.warning("Html", message)
    }

    fun noteIgnoredElement() {
        ignoredCount++
    }

    fun noteCssClassOrId() {
        if (!cssNoteEmitted) {
            cssNoteEmitted = true
            diagnostics.info(
                "Css",
                "CSS classes and ids are not applied; page styling was approximated."
            )
        }
    }

    /** Emits the aggregate once-only diagnostics collected during the parse. */
    fun finish() {
        if (ignoredCount > 0) {
            diagnostics.info(
                "Html",
                "Skipped $ignoredCount non-text HTML element(s) " +
                    "(scripts, styles, embedded objects)."
            )
        }
    }

    private fun hash(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
