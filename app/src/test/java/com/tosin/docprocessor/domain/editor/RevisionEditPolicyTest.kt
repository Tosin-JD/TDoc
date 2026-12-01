package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextRevision
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.RevisionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-C30 revision policy coverage. */
class RevisionEditPolicyTest {

    @Test
    fun `markInserted and markDeleted tag every span`() {
        val spans = listOf(TextSpan("a"), TextSpan("b", isBold = true))
        val ins = RevisionEditPolicy.markInserted(spans, author = "Me", date = "2026-01-01T00:00:00Z")
        assertTrue(ins.all { it.revision?.kind == TextRevision.Kind.INSERTION })
        assertTrue(ins.all { it.revision?.author == "Me" })
        assertTrue(ins[1].isBold) // style preserved

        val del = RevisionEditPolicy.markDeleted(spans)
        assertTrue(del.all { it.revision?.kind == TextRevision.Kind.DELETION })
        assertTrue(RevisionEditPolicy.isRevisioned(del[0]))
        assertEquals(2, RevisionEditPolicy.revisionedSpans(ins).size)
    }

    @Test
    fun `toRichKind maps flat kinds to rich RevisionKind`() {
        assertEquals(RevisionKind.INSERTION, RevisionEditPolicy.toRichKind(TextRevision.Kind.INSERTION))
        assertEquals(RevisionKind.DELETION, RevisionEditPolicy.toRichKind(TextRevision.Kind.DELETION))
        assertNull(TextSpan("x").revision)
    }
}
