package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.formatting.CharacterFormat

/**
 * Caret typing-style resolution and text diffing (TODO6).
 *
 * The editable text field is an input event, not a style source: newly typed
 * text inherits the document model's run style at the caret — never the
 * resolved/scale-baked `SpanStyle`s the field happens to carry. All offsets
 * are UTF-16 indices into the concatenated [TextSpan.text] values.
 */
object CaretStylePolicy {

    /**
     * Style that text inserted at [offset] inherits. Word-style left-gravity:
     * a caret exactly on a run boundary continues the *preceding* run; the
     * following run is used only at offset 0, and the last non-empty run at
     * end of text.
     *
     * The result is a style-only span ([TextSpan.text] cleared). Payload
     * fields that must not be duplicated onto typed characters
     * ([TextSpan.richInline]) are stripped; range metadata such as
     * [TextSpan.hyperlink], [TextSpan.revision], language and character
     * styles are inherited like Word does.
     */
    fun typingSpan(spans: List<TextSpan>, offset: Int): TextSpan {
        val position = offset.coerceIn(0, TextSpanPolicy.length(spans))
        val nonEmpty = spans.filter { it.text.isNotEmpty() }
        if (nonEmpty.isEmpty()) return (spans.firstOrNull() ?: TextSpan("")).copy(text = "")
        if (position <= 0) return styleOf(nonEmpty.first())
        if (position >= TextSpanPolicy.length(spans)) return styleOf(nonEmpty.last())
        var consumed = 0
        for (span in spans) {
            val end = consumed + span.text.length
            if (span.text.isEmpty()) {
                consumed = end
                continue
            }
            if (position > consumed && position < end) return styleOf(span)
            // Caret exactly at this run's end: left-gravity keeps this run.
            if (position == end) return styleOf(span)
            consumed = end
        }
        return styleOf(nonEmpty.last())
    }

    /**
     * [typingSpan] with pending toolbar state layered on top: clear-formatting
     * first ([ClearFormattingPolicy.clearedSpan]), then the pending character
     * patch ([CharacterFormatPolicy.applyToSpan]).
     */
    fun typingSpan(
        spans: List<TextSpan>,
        offset: Int,
        patch: CharacterFormat?,
        clearFirst: Boolean
    ): TextSpan {
        var base = typingSpan(spans, offset)
        if (clearFirst) base = ClearFormattingPolicy.clearedSpan(base)
        return if (patch != null) CharacterFormatPolicy.applyToSpan(base, patch) else base
    }

    /** Replaced/inserted range between two versions of the same plain text. */
    data class EditRange(
        /** Start of the replaced range in the *old* text. */
        val oldStart: Int,
        /** End of the replaced range in the *old* text. */
        val oldEnd: Int,
        /** Start of the replacement in the *new* text. */
        val newStart: Int,
        /** End of the replacement in the *new* text. */
        val newEnd: Int
    ) {
        val insertedLength: Int get() = newEnd - newStart
        val isPureInsertion: Boolean get() = oldStart == oldEnd && insertedLength > 0
    }

    /**
     * Common prefix+suffix trim returning the single contiguous replaced range.
     * Returns null when the texts are identical. Prefix/suffix trimming always
     * yields one contiguous edit, so IME composition updates, autocorrect and
     * selection-replace are all covered; callers fall back safely on null.
     */
    fun editRange(before: String, after: String): EditRange? {
        if (before == after) return null
        var prefix = 0
        val limit = minOf(before.length, after.length)
        while (prefix < limit && before[prefix] == after[prefix]) prefix++
        var suffix = 0
        val suffixLimit = minOf(before.length - prefix, after.length - prefix)
        while (suffix < suffixLimit &&
            before[before.length - 1 - suffix] == after[after.length - 1 - suffix]
        ) {
            suffix++
        }
        return EditRange(
            oldStart = prefix,
            oldEnd = before.length - suffix,
            newStart = prefix,
            newEnd = after.length - suffix
        )
    }

    /**
     * Re-anchors a pure-insertion [edit] using the caret position [caretAfter]
     * (in `after` coordinates). Repeated characters make the prefix/suffix diff
     * ambiguous (typing "a" into "aa" could be reported at any position); the
     * caret disambiguates which equivalent position was actually edited. The
     * candidate is only accepted when inserting at it reproduces [after]
     * exactly, so a stale/wrong caret can never corrupt the result.
     */
    fun refineCaret(
        edit: EditRange,
        before: String,
        after: String,
        caretAfter: Int?
    ): EditRange {
        if (caretAfter == null || !edit.isPureInsertion) return edit
        val insertedLength = edit.insertedLength
        val idealOld = caretAfter - insertedLength
        if (idealOld < 0 || idealOld > before.length || idealOld == edit.oldStart) return edit
        val reproduces = before.regionMatches(0, after, 0, idealOld) &&
                before.regionMatches(
                    idealOld, after, idealOld + insertedLength,
                    before.length - idealOld
                )
        return if (reproduces) {
            EditRange(
                oldStart = idealOld,
                oldEnd = idealOld,
                newStart = idealOld,
                newEnd = idealOld + insertedLength
            )
        } else {
            edit
        }
    }

    private fun styleOf(span: TextSpan): TextSpan =
        span.copy(text = "", richInline = null)
}
