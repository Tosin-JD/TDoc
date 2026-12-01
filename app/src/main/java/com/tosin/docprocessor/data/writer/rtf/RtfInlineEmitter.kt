package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign

/** Emits flattened [Out] runs, character properties, fields, notes and pictures. */
internal class RtfInlineEmitter(
    private val session: RtfWriteSession,
    private val emitNestedBlock: (BlockNode, ParsedDocument, RtfTables.Tables, RtfListPlan, StringBuilder) -> Unit
) {
    private val flattener = RtfInlineFlattener(session)

    fun emitInlines(
        inlines: List<InlineNode>,
        document: ParsedDocument,
        tables: RtfTables.Tables,
        plan: RtfListPlan,
        out: StringBuilder,
        inherited: TextStyle
    ) {
        emitRuns(flattener.flatten(inlines, inherited), document, tables, plan, out)
    }

    private fun emitRuns(
        runs: List<Out>,
        document: ParsedDocument,
        tables: RtfTables.Tables,
        plan: RtfListPlan,
        out: StringBuilder
    ) {
        var i = 0
        while (i < runs.size) {
            when (val run = runs[i]) {
                is Out.Text -> {
                    val sb = StringBuilder()
                    var j = i
                    while (j < runs.size && runs[j] is Out.Text &&
                        (runs[j] as Out.Text).style == run.style
                    ) {
                        sb.append((runs[j] as Out.Text).text)
                        j++
                    }
                    emitRun(sb.toString(), run.style, tables, out)
                    i = j
                }

                Out.LineBreak -> {
                    out.append("\\line "); i++
                }

                Out.PageBreak -> {
                    out.append("\\page "); i++
                }

                Out.ColumnBreak -> {
                    out.append("\\column "); i++
                }

                Out.Tab -> {
                    out.append("\\tab "); i++
                }

                Out.SoftHyphen -> {
                    out.append("\\-"); i++
                }

                Out.NoBreakHyphen -> {
                    out.append("\\_"); i++
                }

                is Out.Image -> {
                    emitImage(run.resourceId, document, out, run.alt); i++
                }

                is Out.Hyperlink -> {
                    out.append("{\\field{\\*\\fldinst HYPERLINK ")
                    val dest = run.target ?: run.anchor
                    if (dest != null) out.append('"').append(RtfEscaping.escapeRtf(dest)).append('"')
                    out.append("}{\\fldrslt")
                    emitRuns(run.children, document, tables, plan, out)
                    out.append("}}")
                    i++
                }

                is Out.FieldNode -> {
                    out.append("{\\field{\\*\\fldinst ").append(RtfEscaping.escapeRtf(run.instruction))
                    out.append("}{\\fldrslt")
                    emitRuns(run.children, document, tables, plan, out)
                    out.append("}}")
                    i++
                }

                is Out.NoteRef -> {
                    val note = document.notes[run.id]
                    if (note is BlockNode.NoteBody) {
                        out.append("{\\footnote ")
                        note.blocks.forEach { emitNestedBlock(it, document, tables, plan, out) }
                        out.append("}")
                    }
                    i++
                }

                is Out.RawText -> {
                    out.append(RtfEscaping.escapeRtf(run.text)); i++
                }
            }
        }
    }

    private fun emitRun(text: String, style: TextStyle, tables: RtfTables.Tables, out: StringBuilder) {
        // Group the run so character properties restore at `}` instead of
        // bleeding into following text.
        out.append('{')
        emitCharProps(style, tables, out)
        out.append(RtfEscaping.escapeRtf(text))
        out.append('}')
    }

    private fun emitCharProps(style: TextStyle, tables: RtfTables.Tables, out: StringBuilder) {
        if (style.bold == true) out.append("\\b ")
        if (style.italic == true) out.append("\\i ")
        when (style.underline) {
            UnderlineKind.SINGLE -> out.append("\\ul ")
            UnderlineKind.DOUBLE -> out.append("\\uldb ")
            UnderlineKind.DOTTED -> out.append("\\uldot ")
            UnderlineKind.DASHED -> out.append("\\uldash ")
            UnderlineKind.WAVE, UnderlineKind.WAVY_DOUBLE -> out.append("\\ulwave ")
            UnderlineKind.NONE, null -> if (style.underline == UnderlineKind.NONE) out.append("\\ulnone ")
        }
        style.underlineColor?.let { tables.colorId(it)?.let { idx -> out.append("\\ulc").append(idx).append(' ') } }
        if (style.strike == true) out.append("\\strike ")
        when (style.verticalAlign) {
            VerticalAlign.SUPERSCRIPT -> out.append("\\super ")
            VerticalAlign.SUBSCRIPT -> out.append("\\sub ")
            else -> Unit
        }
        style.fontSizePoints?.let {
            out.append("\\fs").append(Math.round(it * 2)).append(' ')
        }
        tables.fontId(style.fontAscii ?: style.fontHAnsi)
            .takeIf { it != 0 || style.fontAscii != null || style.fontHAnsi != null }
            ?.let { out.append("\\f").append(it).append(' ') }
        tables.colorId(style.color)?.let { out.append("\\cf").append(it).append(' ') }
        tables.colorId(style.shading?.fill)?.let { out.append("\\cb").append(it).append(' ') }
        style.highlight?.let { hex ->
            RtfEscaping.highlightIndex(hex)?.let { idx -> out.append("\\highlight").append(idx).append(' ') }
        }
        if (style.rightToLeft == true) out.append("\\rtlch ")
        if (style.caps == true) out.append("\\caps ")
        if (style.smallCaps == true) out.append("\\scaps ")
        if (style.hidden == true) out.append("\\v ")
        style.letterSpacingPoints?.let {
            out.append("\\expnd").append(Math.round(it * 20)).append(' ')
        }
    }

    fun emitImage(
        resourceId: String?,
        document: ParsedDocument,
        out: StringBuilder,
        alt: String? = null
    ) {
        val resource = resourceId?.let { document.resources[it] } ?: run {
            session.warnOnce("image-missing", "An image reference could not be resolved and was skipped.")
            return
        }
        val bytes = resource.bytes ?: run {
            session.warnOnce("image-bytes", "An image had no embedded data and was skipped.")
            return
        }
        val pict = when (resource.mimeType?.lowercase()) {
            "image/png" -> "\\pngblip"
            "image/jpeg", "image/jpg" -> "\\jpegblip"
            else -> null
        }
        if (pict == null) {
            session.warnOnce(
                "image-format",
                "Only PNG/JPEG images are written to RTF; other images were skipped."
            )
            return
        }
        // Picture data is hex-encoded as \'hh pairs: always valid RTF and safe
        // to emit through the UTF-8 text pipeline (unlike raw \binN bytes).
        out.append("{\\pict").append(pict)
        val hex = StringBuilder(bytes.size * 4)
        for (b in bytes) {
            hex.append("\\'").append("%02X".format(b.toInt() and 0xFF))
        }
        out.append(hex)
        out.append('}')
    }
}
