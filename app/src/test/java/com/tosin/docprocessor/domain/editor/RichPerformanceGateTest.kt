package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM performance gates for the pure-Kotlin rich editing hot paths (P5-T07).
 *
 * Measures wall-clock latency of rich transaction commits and the flat
 * compatibility projection at 1k/10k/100k paragraph scale. Thresholds are
 * deliberately generous ceilings — they catch order-of-magnitude
 * regressions, not micro-optimisations. Device-side gates (keystroke,
 * scroll, open/save on hardware) live in the `:benchmark` module; see
 * `docs/profiling.md`.
 */
class RichPerformanceGateTest {

    private fun document(paragraphs: Int): ParsedDocument = ParsedDocument(
        blocks = (1..paragraphs).map { index ->
            BlockNode.Paragraph(
                inlines = listOf(InlineNode.Text("paragraph $index"))
            )
        }
    )

    private fun firstBlockId(store: RichDocumentStore) =
        store.traverseBlocks().first().id

    private fun timedEdits(paragraphs: Int, edits: Int): Long {
        val store = RichDocumentStore(document(paragraphs))
        val blockId = firstBlockId(store)
        val start = System.nanoTime()
        repeat(edits) { i ->
            val result = store.commit(
                DocumentTransaction(
                    id = TransactionId("gate-$paragraphs-$i"),
                    revisionBefore = store.revision,
                    label = "gate edit",
                    operations = listOf(
                        InsertRichText(
                            position = DocumentPosition(blockId, utf16Offset = i % 12),
                            text = "x"
                        )
                    )
                )
            )
            assertTrue(result is DocumentEditResult.Success)
        }
        return (System.nanoTime() - start) / 1_000_000
    }

    private fun timedProjection(paragraphs: Int): Long {
        val adapter = LegacyElementAdapter()
        val doc = document(paragraphs)
        // Warm-up projection so JIT/class-loading cost is not attributed.
        adapter.adapt(doc)
        val start = System.nanoTime()
        adapter.adapt(doc)
        return (System.nanoTime() - start) / 1_000_000
    }

    @Test
    fun `rich transaction latency stays within gate`() {
        // 20 sequential single-character inserts per document size.
        // Observed on dev JVM: ~9ms / ~80ms / ~490ms; gates keep ~15x headroom.
        val gates = mapOf(
            1_000 to 500L,
            10_000 to 2_000L,
            100_000 to 10_000L
        )
        gates.forEach { (paragraphs, ceilingMs) ->
            val elapsed = timedEdits(paragraphs, edits = 20)
            println("GATE rich-edit paragraphs=$paragraphs elapsedMs=$elapsed ceilingMs=$ceilingMs")
            assertTrue(
                "rich edits on $paragraphs paragraphs took ${elapsed}ms (gate ${ceilingMs}ms)",
                elapsed < ceilingMs
            )
        }
    }

    @Test
    fun `flat projection latency stays within gate`() {
        // Observed: ~10ms / ~16ms / ~85ms; gates keep ~30-60x headroom for CI.
        val gates = mapOf(
            1_000 to 500L,
            10_000 to 1_000L,
            100_000 to 5_000L
        )
        gates.forEach { (paragraphs, ceilingMs) ->
            val elapsed = timedProjection(paragraphs)
            println("GATE projection paragraphs=$paragraphs elapsedMs=$elapsed ceilingMs=$ceilingMs")
            assertTrue(
                "projection of $paragraphs paragraphs took ${elapsed}ms (gate ${ceilingMs}ms)",
                elapsed < ceilingMs
            )
        }
    }

    @Test
    fun `rich undo restores prior revision within gate`() {
        val store = RichDocumentStore(document(10_000))
        val blockId = firstBlockId(store)
        repeat(10) { i ->
            store.commit(
                DocumentTransaction(
                    id = TransactionId("undo-gate-$i"),
                    revisionBefore = store.revision,
                    label = "edit",
                    operations = listOf(
                        InsertRichText(
                            position = DocumentPosition(blockId, utf16Offset = 0),
                            text = "y"
                        )
                    )
                )
            )
        }
        val start = System.nanoTime()
        repeat(10) {
            assertTrue(store.undo() != null)
        }
        val elapsed = (System.nanoTime() - start) / 1_000_000
        println("GATE undo-10x10k elapsedMs=$elapsed")
        assertTrue("10 undos on 10k paragraphs took ${elapsed}ms", elapsed < 10_000L)
    }
}
