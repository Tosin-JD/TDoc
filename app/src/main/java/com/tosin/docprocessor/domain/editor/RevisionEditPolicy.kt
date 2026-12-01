package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextRevision
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.RevisionKind
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * Track-changes-aware span helpers (WF-C30).
 *
 * When suggesting mode is on, edits mark the affected spans with
 * [TextSpan.revision] instead of silently mutating text: inserted text gets
 * [TextRevision.Kind.INSERTION], deleted-but-retained text gets
 * [TextRevision.Kind.DELETION]. Renderers draw them Word-style and the export
 * adapter emits `InlineNode.Revision` markup.
 */
object RevisionEditPolicy {

    /** Default author when no display name is configured. */
    const val DEFAULT_AUTHOR = "TDoc User"

    fun nowIso(): String =
        DateTimeFormatter.ISO_INSTANT.format(Instant.now())

    /** Wraps every span in [spans] as a pending insertion. */
    fun markInserted(
        spans: List<TextSpan>,
        author: String = DEFAULT_AUTHOR,
        date: String = nowIso()
    ): List<TextSpan> = spans.map { it.withRevision(TextRevision(TextRevision.Kind.INSERTION, author, date)) }

    /** Wraps every span in [spans] as a pending deletion (text retained). */
    fun markDeleted(
        spans: List<TextSpan>,
        author: String = DEFAULT_AUTHOR,
        date: String = nowIso()
    ): List<TextSpan> = spans.map { it.withRevision(TextRevision(TextRevision.Kind.DELETION, author, date)) }

    private fun TextSpan.withRevision(revision: TextRevision): TextSpan =
        copy(revision = revision)

    fun isRevisioned(span: TextSpan): Boolean = span.revision != null

    /** All spans in a block that carry revision markup. */
    fun revisionedSpans(spans: List<TextSpan>): List<TextSpan> =
        spans.filter { it.revision != null }

    /** Maps the flat revision kind to the rich-model [RevisionKind]. */
    fun toRichKind(kind: TextRevision.Kind): RevisionKind = when (kind) {
        TextRevision.Kind.INSERTION -> RevisionKind.INSERTION
        TextRevision.Kind.DELETION -> RevisionKind.DELETION
        TextRevision.Kind.MOVE_FROM -> RevisionKind.MOVE_FROM
        TextRevision.Kind.MOVE_TO -> RevisionKind.MOVE_TO
        TextRevision.Kind.FORMAT_CHANGE -> RevisionKind.FORMAT_CHANGE
    }

    /** Maps the rich-model [RevisionKind] back to the flat [TextRevision.Kind]. */
    fun toFlatKind(kind: RevisionKind): TextRevision.Kind = when (kind) {
        RevisionKind.INSERTION -> TextRevision.Kind.INSERTION
        RevisionKind.DELETION -> TextRevision.Kind.DELETION
        RevisionKind.MOVE_FROM -> TextRevision.Kind.MOVE_FROM
        RevisionKind.MOVE_TO -> TextRevision.Kind.MOVE_TO
        RevisionKind.FORMAT_CHANGE -> TextRevision.Kind.FORMAT_CHANGE
    }
}
