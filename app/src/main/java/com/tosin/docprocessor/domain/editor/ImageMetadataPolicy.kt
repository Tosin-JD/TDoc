package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Pure image alt-text / caption updates (WF-C25).
 *
 * Blank or whitespace-only strings normalize to `null`. Unknown [imageId]
 * leaves the list unchanged; non-image elements are never touched.
 */
object ImageMetadataPolicy {

    fun updateImage(
        elements: List<DocumentElement>,
        imageId: String,
        altText: String?,
        caption: String?
    ): List<DocumentElement> {
        val normalizedAlt = normalize(altText)
        val normalizedCaption = normalize(caption)
        var changed = false
        val updated = elements.map { element ->
            val image = element as? DocumentElement.Image ?: return@map element
            if (image.id != imageId) return@map element
            changed = true
            image.copy(altText = normalizedAlt, caption = normalizedCaption)
        }
        return if (changed) updated else elements
    }

    /** Shared normalization so all picture metadata edits agree on blank values. */
    internal fun normalize(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() }
}
