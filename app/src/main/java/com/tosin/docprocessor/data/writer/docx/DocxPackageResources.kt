package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.writer.common.XmlSerializerSupport
import com.tosin.docprocessor.data.writer.common.XmlTextSanitizer
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode

/** Pure helpers for locating, naming and validating DOCX package resources. */
internal object DocxPackageResources {

    /** Collects resource ids referenced by blocks, inlines and nested stories. */
    fun referencedResources(blocks: List<BlockNode>): Set<String> = buildSet {
        lateinit var visitInline: (InlineNode) -> Unit
        lateinit var visitBlock: (BlockNode) -> Unit
        visitInline = { node ->
            when (node) {
                is InlineNode.Drawing -> node.resourceId?.let(::add)
                is InlineNode.Span -> node.children.forEach(visitInline)
                is InlineNode.Hyperlink -> node.children.forEach(visitInline)
                is InlineNode.Revision -> node.children.forEach(visitInline)
                is InlineNode.ContentControl -> node.children.forEach(visitInline)
                is InlineNode.Field -> node.result.forEach(visitInline)
                is InlineNode.Ruby -> (node.base + node.rubyText).forEach(visitInline)
                is InlineNode.TextBox -> node.blocks.forEach(visitBlock)
                else -> Unit
            }
        }
        visitBlock = { node ->
            when (node) {
                is BlockNode.Figure -> node.resourceId?.let(::add)
                is BlockNode.Paragraph -> node.inlines.forEach(visitInline)
                is BlockNode.Heading -> node.inlines.forEach(visitInline)
                is BlockNode.ListBlock -> node.items.forEach { it.blocks.forEach(visitBlock) }
                is BlockNode.ListItem -> node.blocks.forEach(visitBlock)
                is BlockNode.Table -> node.rows.forEach { row -> row.cells.forEach { it.blocks.forEach(visitBlock) } }
                is BlockNode.TextBox -> node.blocks.forEach(visitBlock)
                is BlockNode.NoteBody, is BlockNode.RevisionBlock -> when (node) {
                    is BlockNode.NoteBody -> node.blocks.forEach(visitBlock)
                    is BlockNode.RevisionBlock -> node.blocks.forEach(visitBlock)
                    else -> Unit
                }

                else -> Unit
            }
        }
        blocks.forEach(visitBlock)
    }

    /** Returns true when [node] needs a numbering part. */
    fun containsList(node: BlockNode): Boolean = when (node) {
        is BlockNode.ListBlock -> true
        is BlockNode.Paragraph -> node.listMarker != null
        is BlockNode.ListItem -> node.blocks.any(::containsList)
        is BlockNode.Table -> node.rows.any { row -> row.cells.any { it.blocks.any(::containsList) } }
        else -> false
    }

    /** Rejects blank, absolute and traversal entry names before preserving opaque parts. */
    fun isUnsafeEntryName(path: String): Boolean =
        path.isBlank() || path.startsWith('/') ||
                path.split('/').any { it == ".." || it.isEmpty() }

    /** Chooses a media file extension for a registered resource MIME type. */
    fun extensionFor(mime: String?): String = when (mime?.lowercase()) {
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpeg"
        "image/gif" -> "gif"
        "image/svg+xml" -> "svg"
        "image/bmp" -> "bmp"
        "image/webp" -> "webp"
        else -> "bin"
    }

    /** Maps a media extension back to its content type. */
    fun mimeType(extension: String): String = when (extension) {
        "png" -> "image/png"
        "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "svg" -> "image/svg+xml"
        "bmp" -> "image/bmp"
        "webp" -> "image/webp"
        else -> "application/octet-stream"
    }

    /** Content type for a preserved opaque part extension, including OPC defaults. */
    fun mimeTypeForExtension(extension: String): String = when (extension.lowercase()) {
        "xml" -> "application/xml"
        "rels" -> "application/vnd.openxmlformats-package.relationships+xml"
        else -> mimeType(extension)
    }
}

/** Validates a generated XML string and serializes it as sanitized UTF-8 bytes. */
internal fun String.validated(): ByteArray {
    XmlSerializerSupport.validate(this)
    return utf8()
}

/** Sanitizes XML text and encodes it as UTF-8 bytes. */
internal fun String.utf8() = XmlTextSanitizer.sanitize(this).toByteArray(Charsets.UTF_8)
