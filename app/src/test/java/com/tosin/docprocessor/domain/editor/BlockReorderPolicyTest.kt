package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.editor.BlockReorderPolicy.VerticalRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** WF-C33 block drag reorder policy coverage. */
class BlockReorderPolicyTest {

    private fun vr(top: Float, bottom: Float) = VerticalRange(top, bottom)

    @Test
    fun `normalizedTarget clamps and rejects no-ops`() {
        assertEquals(3, BlockReorderPolicy.normalizedTarget(0, 9, 4))
        assertNull(BlockReorderPolicy.normalizedTarget(1, 1, 4))
        assertNull(BlockReorderPolicy.normalizedTarget(-1, 0, 4))
        assertNull(BlockReorderPolicy.normalizedTarget(0, 0, 0))
    }

    @Test
    fun `insertionBeforeIndex returns first item below drag point`() {
        val bounds = listOf(
            0 to vr(0f, 100f),
            5 to vr(100f, 200f),
            9 to vr(200f, 300f)
        )
        assertEquals(0, BlockReorderPolicy.insertionBeforeIndex(40f, bounds))
        assertEquals(5, BlockReorderPolicy.insertionBeforeIndex(120f, bounds))
        assertNull(BlockReorderPolicy.insertionBeforeIndex(260f, bounds))
        assertNull(BlockReorderPolicy.insertionBeforeIndex(10f, emptyList()))
    }

    @Test
    fun `dropTargetIndex maps gaps to moveBlock indices`() {
        // size 4: indices 0..3
        // Insert before element 2, dragging element 0 -> lands at 1.
        assertEquals(1, BlockReorderPolicy.dropTargetIndex(0, 2, 4))
        // Insert before element 0, dragging element 2 -> lands at 0.
        assertEquals(0, BlockReorderPolicy.dropTargetIndex(2, 0, 4))
        // Append at end (before=null), dragging element 1 -> last index.
        assertEquals(3, BlockReorderPolicy.dropTargetIndex(1, null, 4))
        // No-ops: before itself or right after itself.
        assertNull(BlockReorderPolicy.dropTargetIndex(1, 1, 4))
        assertNull(BlockReorderPolicy.dropTargetIndex(1, 2, 4))
        // Bad inputs.
        assertNull(BlockReorderPolicy.dropTargetIndex(9, 0, 4))
        assertNull(BlockReorderPolicy.dropTargetIndex(0, 5, 4))
    }
}
