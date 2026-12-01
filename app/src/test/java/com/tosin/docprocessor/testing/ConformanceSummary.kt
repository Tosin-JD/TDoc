package com.tosin.docprocessor.testing

import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Deterministic, diffable projection of a parse. Expected files under
 * `conformance/expected/` are plain JSON in this shape — no Kotlin
 * serialisation, no volatile ids/timestamps/messages.
 */
data class ConformanceSummary(
    val format: String,
    val parseError: String = "",
    val compatibility: String = "",
    val blockCount: Int = 0,
    val elementTypeCounts: Map<String, Int> = emptyMap(),
    val textLength: Int = 0,
    val textHash: String = "",
    val styleIds: List<String> = emptyList(),
    val diagnostics: List<String> = emptyList(),
    val opaqueNodeCount: Int = 0,
    val resourceCount: Int = 0,
    val mediaPartCount: Int = 0,
    val packagePartCount: Int = 0,
    val sectionCount: Int = 0,
    val headerFooterCount: Int = 0,
    val commentCount: Int = 0,
    val noteCount: Int = 0
) {

    fun toJson(): String {
        val json = JSONObject()
        json.put("format", format)
        json.put("parseError", parseError)
        json.put("compatibility", compatibility)
        json.put("blockCount", blockCount)
        json.put("elementTypeCounts", JSONObject(elementTypeCounts.toSortedMap()))
        json.put("textLength", textLength)
        json.put("textHash", textHash)
        json.put("styleIds", styleIds)
        json.put("diagnostics", diagnostics)
        json.put("opaqueNodeCount", opaqueNodeCount)
        json.put("resourceCount", resourceCount)
        json.put("mediaPartCount", mediaPartCount)
        json.put("packagePartCount", packagePartCount)
        json.put("sectionCount", sectionCount)
        json.put("headerFooterCount", headerFooterCount)
        json.put("commentCount", commentCount)
        json.put("noteCount", noteCount)
        return json.toString(2)
    }

    companion object {
        fun from(result: ParseResult, format: String): ConformanceSummary {
            val projection = RoundTripProjection.of(result)
            val joinedText = projection.texts.joinToString("\n")
            val counts = linkedMapOf<String, Int>()
            result.document.blocks.forEach { countType(it, counts) }
            return ConformanceSummary(
                format = format,
                compatibility = result.compatibility.name,
                blockCount = result.document.blocks.size,
                elementTypeCounts = counts.toSortedMap(),
                textLength = joinedText.length,
                textHash = sha256(joinedText),
                styleIds = projection.styleIds,
                diagnostics = projection.diagnostics,
                opaqueNodeCount = counts.filterKeys { it == "Opaque" }.values.sum(),
                resourceCount = result.document.resources.size,
                mediaPartCount = result.packageInventory.entries.count { entry ->
                    val path = entry.path.lowercase()
                    path.startsWith("word/media/") || path.startsWith("pictures/") ||
                        path.startsWith("media/") || path.endsWith(".png") ||
                        path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".gif")
                },
                packagePartCount = result.packageInventory.entries.size,
                sectionCount = result.document.sections.size,
                headerFooterCount = result.document.headerFooters.size,
                commentCount = result.document.comments.size,
                noteCount = result.document.notes.size
            )
        }

        /** Summary for a file the parser refused; the exception class is the stable signal. */
        fun failed(format: String, error: Throwable): ConformanceSummary = ConformanceSummary(
            format = format,
            parseError = error::class.simpleName ?: "Throwable",
            compatibility = "REJECTED_UNSAFE"
        )

        fun fromJson(json: String): ConformanceSummary {
            val obj = JSONObject(json)
            val counts = obj.getJSONObject("elementTypeCounts")
            return ConformanceSummary(
                format = obj.getString("format"),
                parseError = obj.optString("parseError"),
                compatibility = obj.optString("compatibility"),
                blockCount = obj.optInt("blockCount"),
                elementTypeCounts = counts.keys().asSequence().associateWith { counts.getInt(it) }.toSortedMap(),
                textLength = obj.optInt("textLength"),
                textHash = obj.optString("textHash"),
                styleIds = obj.getJSONArray("styleIds").let { array ->
                    (0 until array.length()).map { array.getString(it) }
                },
                diagnostics = obj.getJSONArray("diagnostics").let { array ->
                    (0 until array.length()).map { array.getString(it) }
                },
                opaqueNodeCount = obj.optInt("opaqueNodeCount"),
                resourceCount = obj.optInt("resourceCount"),
                mediaPartCount = obj.optInt("mediaPartCount"),
                packagePartCount = obj.optInt("packagePartCount"),
                sectionCount = obj.optInt("sectionCount"),
                headerFooterCount = obj.optInt("headerFooterCount"),
                commentCount = obj.optInt("commentCount"),
                noteCount = obj.optInt("noteCount")
            )
        }

        private fun countType(block: BlockNode, counts: MutableMap<String, Int>) {
            counts[block::class.simpleName ?: "Block"] = (counts[block::class.simpleName ?: "Block"] ?: 0) + 1
            when (block) {
                is BlockNode.Paragraph -> block.inlines.forEach { countType(it, counts) }
                is BlockNode.Heading -> block.inlines.forEach { countType(it, counts) }
                is BlockNode.ListBlock -> block.items.forEach { countType(it, counts) }
                is BlockNode.ListItem -> block.blocks.forEach { countType(it, counts) }
                is BlockNode.Table -> block.rows.forEach { countType(it, counts) }
                is BlockNode.TableRow -> block.cells.forEach { countType(it, counts) }
                is BlockNode.TableCell -> block.blocks.forEach { countType(it, counts) }
                is BlockNode.Figure -> block.caption.forEach { countType(it, counts) }
                is BlockNode.TextBox -> block.blocks.forEach { countType(it, counts) }
                is BlockNode.RevisionBlock -> block.blocks.forEach { countType(it, counts) }
                is BlockNode.NoteBody -> block.blocks.forEach { countType(it, counts) }
                else -> Unit
            }
        }

        private fun countType(inline: InlineNode, counts: MutableMap<String, Int>) {
            counts[inline::class.simpleName ?: "Inline"] = (counts[inline::class.simpleName ?: "Inline"] ?: 0) + 1
            when (inline) {
                is InlineNode.Span -> inline.children.forEach { countType(it, counts) }
                is InlineNode.Hyperlink -> inline.children.forEach { countType(it, counts) }
                is InlineNode.Revision -> inline.children.forEach { countType(it, counts) }
                is InlineNode.ContentControl -> inline.children.forEach { countType(it, counts) }
                is InlineNode.Field -> inline.result.forEach { countType(it, counts) }
                else -> Unit
            }
        }

        private fun sha256(text: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
