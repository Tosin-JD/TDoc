package com.tosin.docprocessor.data.writer.html

import com.tosin.docprocessor.data.writer.DocumentWriter
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import javax.inject.Inject

/**
 * Writes a [ParsedDocument] back to a clean HTML5 subset (WF-A7).
 *
 * Emits `<!DOCTYPE html>` with semantic tags: `h1`–`h6`, `p`, `ul`/`ol`/`li`,
 * `table`/`tr`/`td`/`th`, `img` (as `data:` URIs when resource bytes exist),
 * `a`, `strong`/`em`/`u`/`s`/`sup`/`sub`, `code`, `br`, and `span` styles for
 * colour, highlight, size, and font family. Anything the model cannot express
 * is flattened to escaped text and recorded in [warnings]. This is the honest
 * round-trip counterpart of [com.tosin.docprocessor.data.parser.html.HtmlDocumentParser];
 * full HTML export polish remains a later feature.
 */
class HtmlDocumentWriter @Inject constructor() : DocumentWriter {

    private val warningsSink = HtmlStyleEscapeSupport()
    private val listPlanner = HtmlListPlanner(warningsSink)
    private val inlineEmitter = HtmlInlineEmitter(warningsSink)
    private val blockEmitter = HtmlBlockEmitter(listPlanner, inlineEmitter, warningsSink)

    /** Non-fatal simplifications applied during the last [write] call. */
    override val warnings: List<String> get() = warningsSink.warnings

    override suspend fun write(document: ParsedDocument, outputStream: OutputStream) {
        withContext(Dispatchers.IO) {
            warningsSink.reset()
            outputStream.write(build(document).toByteArray(Charsets.UTF_8))
        }
    }

    private fun build(document: ParsedDocument): String {
        val out = StringBuilder()
        out.append("<!DOCTYPE html>\n<html>\n<head>\n")
        out.append("<meta charset=\"utf-8\">\n")
        document.metadata.title?.takeIf { it.isNotBlank() }?.let {
            out.append("<title>").append(warningsSink.escapeText(it)).append("</title>\n")
        }
        out.append("</head>\n<body>\n")
        val plan = listPlanner.buildPlan(document)
        blockEmitter.emitBlocks(document.blocks, document, plan, out)
        document.headerFooters.forEach { story ->
            val tag = if (story.kind == HeaderFooterKind.HEADER) "header" else "footer"
            out.append('<').append(tag).append(">\n")
            blockEmitter.emitBlocks(story.blocks, document, plan, out)
            out.append("</").append(tag).append(">\n")
        }
        out.append("</body>\n</html>\n")
        return out.toString()
    }
}
