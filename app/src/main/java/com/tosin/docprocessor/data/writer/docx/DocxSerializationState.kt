package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.NoteKind
import java.util.concurrent.atomic.AtomicInteger

internal class DocxSerializationState {
    val drawingIds = AtomicInteger()

    /** Section index → header/footer references for the document being serialized. */
    var sectionRefs: Map<Int, List<DocxHeaderFooterRef>> = emptyMap()

    /** (note kind, note id) → `w:id` for footnote/endnote references (WF-L13/L14). */
    var noteIds: Map<Pair<NoteKind, String>, Int> = emptyMap()
}
