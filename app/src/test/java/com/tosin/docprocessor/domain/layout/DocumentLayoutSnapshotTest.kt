package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.StableNodeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DocumentLayoutSnapshotTest {

    @Test
    fun `offscreen hitTest and cross-page range reconstruction work without documentElements`() {
        val rev = LayoutRevision(DocumentRevision(1L), widthKey = 1080, fontScaleKey = 100)
        val p1 = StableNodeId("p1")
        val p2 = StableNodeId("p2")
        val snapshot = DocumentLayoutSnapshot(
            revision = rev,
            fragments = listOf(
                DocumentLayoutFragment(
                    pageIndex = 0,
                    blockId = "p1",
                    modelStart = DocumentPosition(p1, utf16Offset = 0),
                    modelEnd = DocumentPosition(p1, utf16Offset = 10),
                    bounds = SelectionRect(0f, 0f, 100f, 20f)
                ),
                DocumentLayoutFragment(
                    pageIndex = 3,
                    blockId = "p2",
                    modelStart = DocumentPosition(p2, utf16Offset = 0),
                    modelEnd = DocumentPosition(p2, utf16Offset = 10),
                    bounds = SelectionRect(0f, 800f, 100f, 820f)
                )
            )
        )

        val hit = snapshot.hitTest(pageIndex = 3, x = 50f, y = 810f)
        assertNotNull(hit)
        assertEquals(p2, hit!!.blockId)
        assertEquals(5, hit.utf16Offset)

        val range = snapshot.reconstructRange(
            anchor = DocumentPosition(p1, utf16Offset = 2),
            focus = hit
        )
        assertEquals(p1, range.anchor.blockId)
        assertEquals(p2, range.focus.blockId)
    }
}
