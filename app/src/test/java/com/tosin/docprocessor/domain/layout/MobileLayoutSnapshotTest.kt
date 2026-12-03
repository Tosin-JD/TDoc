package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.StableNodeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MobileLayoutSnapshotTest {
    @Test
    fun hitTestMapsLinePositionToUtf16Offset() {
        val record = MobileBlockRecord(
            blockId = "paragraph-1",
            blockIndex = 0,
            kind = "paragraph",
            bounds = SelectionRect(0f, 0f, 200f, 40f),
            textStartUtf16 = 0,
            textEndUtf16 = 10,
            renderedText = "1. Hello",
            listLabelUtf16Length = 3,
            lines = listOf(
                MobileTextLine(
                    startOffset = 0,
                    endOffset = 7,
                    bounds = SelectionRect(0f, 0f, 100f, 20f)
                )
            )
        )
        val snapshot = MobileLayoutSnapshot(
            key = MobileLayoutKey(DocumentRevision(1), 200, 1000, 0),
            records = listOf(record),
            contentHeightPx = 40f
        )

        val position = snapshot.hitTest(75f, 10f)
        assertEquals(StableNodeId("paragraph-1"), position?.blockId)
        assertEquals(2, position?.utf16Offset)
        assertNull(snapshot.hitTest(250f, 10f))
    }

    @Test
    fun cacheInvalidatesFullSnapshotOnTypographyChange() {
        val key = MobileLayoutKey(DocumentRevision(1), 320, 1000, 0)
        val cache = MobileLayoutRevisionCache()
        cache.publish(
            MobileLayoutSnapshot(
                key = key,
                records = emptyList(),
                contentHeightPx = 100f
            )
        )
        assertEquals(0, cache.current(key)?.records?.size)

        cache.invalidate(setOf("paragraph-1"))
        assertNull(cache.current(key))

        cache.invalidateWidthOrTypography()
        assertNull(cache.current(key))
    }
}
