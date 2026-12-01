package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.InlineNode

/**
 * Binds a resolved RTF [Dest] to the [RtfSink] that consumes its content. Split
 * by destination family so each table/field/story/media branch stays readable;
 * the branch order and the final ignorable-destination override mirror the
 * original single `when` exactly.
 */
internal class RtfSinkInstaller(
    private val state: RtfDocumentState
) {

    fun install(frame: Frame, dest: Dest) {
        val inherited = frame.sink
        when (dest) {
            Dest.FONTBL, Dest.COLORTBL, Dest.STYLESHEET, Dest.INFO ->
                installTableSink(frame, dest)

            is Dest.HEADER, is Dest.FOOTER, is Dest.FOOTNOTE ->
                installStorySink(frame, dest, inherited)

            Dest.ANNOTATION -> installAnnotationSink(frame, inherited)
            Dest.FIELD, Dest.FLDINST, Dest.FLDRSLT ->
                installFieldSink(frame, dest, inherited)

            Dest.ANNOTATION_AUTHOR, Dest.ANNOTATION_ID -> installAttrSink(frame, dest)
            Dest.PICT -> installImageSink(frame, inherited)

            Dest.SHPPICT -> Unit // keep the inherited sink for the nested {\pict …}
            Dest.OBJECT -> state.warnOnce(
                "object",
                "Embedded OLE objects are not supported and were skipped."
            )

            Dest.SHP -> state.warnOnce(
                "shp",
                "Drawing shapes are not supported; shape content was skipped."
            )

            Dest.SHPTXT -> state.warnOnce(
                "shptxt",
                "Text inside drawing shapes is not extracted."
            )

            Dest.NONSHPPICT -> state.warnedWords += "non-native pictures"
            Dest.IGNORABLE -> state.ignoredDestCount++
            else -> Unit
        }
        if (dest == Dest.IGNORABLE || dest == Dest.QUIET || dest == Dest.OBJECT ||
            dest == Dest.SHP || dest == Dest.SHPTXT || dest == Dest.NONSHPPICT
        ) {
            frame.sink = IgnoreSink
        }
    }

    private fun installTableSink(frame: Frame, dest: Dest) {
        when (dest) {
            Dest.FONTBL -> {
                val sink = FontTableSink(
                    fonts = state.fonts,
                    decodeByte = { RtfTextDecoder.decodeSingleByte(it, state.charset) }
                )
                frame.sink = sink
                frame.onPop = { sink.finishEntry() }
            }

            Dest.COLORTBL -> {
                val sink = ColorTableSink(state.colors)
                frame.sink = sink
                frame.onPop = { sink.finishEntry() }
            }

            Dest.STYLESHEET -> {
                val sink = StylesheetSink(state.styleDefs)
                frame.sink = sink
                frame.onPop = { sink.finishEntry() }
            }

            Dest.INFO -> {
                val sink = InfoSink { key, value -> state.infoFields[key] = value }
                frame.sink = sink
                frame.onPop = { sink.commit() }
            }

            else -> Unit
        }
    }

    private fun installStorySink(frame: Frame, dest: Dest, inherited: RtfSink?) {
        when (dest) {
            is Dest.HEADER, is Dest.FOOTER -> {
                state.diagnostics.info(
                    "Rtf",
                    "Header/footer content captured as a separate story."
                )
                val (kind, variant) = when (dest) {
                    is Dest.HEADER -> dest.kind to dest.variant
                    is Dest.FOOTER -> dest.kind to dest.variant
                    else -> error("unreachable")
                }
                val flow = state.newFlow()
                frame.sink = flow
                frame.onPop = {
                    state.headerFooterStories += HeaderFooterStory(
                        kind = kind,
                        variant = variant,
                        blocks = flow.finish(frame.paraProps)
                    )
                }
            }

            is Dest.FOOTNOTE -> {
                state.diagnostics.info(
                    "Rtf",
                    "Footnote/endnote content captured as a note reference."
                )
                val id = "rtf-note-${++state.footnoteCount}"
                val flow = state.newFlow()
                inherited?.inline(
                    InlineNode.NoteReference(
                        kind = dest.noteKind,
                        referenceId = id
                    )
                )
                frame.sink = flow
                frame.onPop = {
                    state.notes[id] = BlockNode.NoteBody(
                        kind = dest.noteKind,
                        noteId = id,
                        blocks = flow.finish(frame.paraProps)
                    )
                }
            }

            else -> Unit
        }
    }

    private fun installAnnotationSink(frame: Frame, inherited: RtfSink?) {
        val id = "rtf-comment-${++state.commentCount}"
        val flow = AnnotationSink(
            resolverProvider = { state.resolver() },
            charsetProvider = { state.charset },
            diagnostics = state.diagnostics,
            markerFor = { props -> state.listMarkers.markerFor(props) }
        )
        inherited?.inline(InlineNode.CommentReference(commentId = id))
        frame.sink = flow
        frame.onPop = {
            val blocks = flow.finish(frame.paraProps)
            state.comments[id] = CommentDefinition(
                id = id,
                author = flow.author,
                text = RtfMetadataBuilder.plainText(blocks),
                blocks = blocks
            )
        }
    }

    private fun installFieldSink(frame: Frame, dest: Dest, inherited: RtfSink?) {
        when (dest) {
            Dest.FIELD -> {
                val sink = FieldSink(outer = inherited)
                frame.sink = sink
                frame.onPop = { sink.emit() }
            }

            Dest.FLDINST -> {
                val parentField = frame.nearestSink<FieldSink>()
                if (parentField == null) {
                    frame.sink = IgnoreSink
                    return
                }
                val sink = InstructionSink(parentField)
                frame.sink = sink
                frame.onPop = { sink.commit() }
            }

            Dest.FLDRSLT -> {
                val parentField = frame.nearestSink<FieldSink>()
                val collector = InlineCollector(
                    resolverProvider = { state.resolver() },
                    charsetProvider = { state.charset }
                )
                frame.sink = collector
                frame.onPop = {
                    if (parentField != null) {
                        parentField.result += collector.inlines
                        parentField.resultSeen = true
                    } else {
                        inherited?.inlines(collector.inlines)
                    }
                }
            }

            else -> Unit
        }
    }

    private fun installAttrSink(frame: Frame, dest: Dest) {
        val annotation = frame.nearestSink<AnnotationSink>()
        if (annotation == null) {
            frame.sink = IgnoreSink
            return
        }
        val isAuthor = dest == Dest.ANNOTATION_AUTHOR
        val sink = AttrTextSink(
            decodeByte = { RtfTextDecoder.decodeSingleByte(it, state.charset) }
        ) { text ->
            val clean = text.trim()
            if (clean.isNotEmpty()) {
                if (isAuthor) annotation.author = clean else annotation.annotationId = clean
            }
        }
        frame.sink = sink
        frame.onPop = { sink.commit() }
    }

    private fun installImageSink(frame: Frame, inherited: RtfSink?) {
        val sink = ImageSink(
            resources = state.resources,
            diagnostics = state.diagnostics,
            nextId = { "rtf-image-${++state.imageCount}" },
            outer = inherited
        )
        frame.sink = sink
        frame.onPop = { sink.finalize() }
    }
}

/** Nearest ancestor frame sink of type [T]; starts at the current frame's parent. */
internal inline fun <reified T : RtfSink> Frame.nearestSink(): T? {
    var f: Frame? = parent
    while (f != null) {
        (f.sink as? T)?.let { return it }
        f = f.parent
    }
    return null
}
