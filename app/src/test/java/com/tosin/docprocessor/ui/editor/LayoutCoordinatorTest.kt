package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.layout.LayoutRevision
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.pagination.LayoutEngine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * RF-01: every layout pass must receive an immutable [DocumentData] snapshot.
 * `previousData` and `currentData` must never alias the same mutable content
 * list, and an in-flight snapshot must survive later document mutations.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LayoutCoordinatorTest : EditorViewModelTestSupport() {

    private class SnapshotCapturingEngine : LayoutEngine {
        data class Call(val previousData: DocumentData?, val currentData: DocumentData)

        val calls = CopyOnWriteArrayList<Call>()

        override fun paginate(
            data: DocumentData,
            dimensions: PageDimensions,
            isDarkMode: Boolean,
            revision: LayoutRevision?
        ): LayoutEngine.Snapshot = LayoutEngine.Snapshot(
            pages = emptyList(),
            estimatedPageCount = 0,
            isFinal = true,
            revision = revision
        )

        override fun update(
            previous: LayoutEngine.Snapshot?,
            previousData: DocumentData?,
            currentData: DocumentData,
            dimensions: PageDimensions,
            isDarkMode: Boolean,
            revision: LayoutRevision?
        ): LayoutEngine.Snapshot {
            calls += Call(previousData, currentData)
            return paginate(currentData, dimensions, isDarkMode, revision)
        }

        override fun estimate(data: DocumentData, dimensions: PageDimensions): Int = 0
        override fun invalidate() = Unit
        override fun stats(): LayoutEngine.Stats = LayoutEngine.Stats()
    }

    @Test
    fun `consecutive layout passes use distinct content list instances`() = runBlocking {
        val engine = SnapshotCapturingEngine()
        val viewModel = createViewModel(injectedLayoutEngine = engine)
        openDocument(viewModel)
        viewModel.attachLayoutEngine(engine)
        engine.calls.clear()

        viewModel.requestLayout(force = true)
        // Issue follow-up passes until one observes a non-null previousData;
        // earlier passes may still be in flight from document open.
        var pair: SnapshotCapturingEngine.Call? = null
        repeat(5) {
            if (pair == null) {
                val before = engine.calls.size
                viewModel.requestLayout()
                awaitCondition { engine.calls.size > before }
            }
            pair = engine.calls.firstOrNull { it.previousData != null }
        }
        val previousData = checkNotNull(pair?.previousData)
        val currentData = checkNotNull(pair).currentData
        // Each pass snapshots content into a fresh list instance even when the
        // document is unchanged.
        assertNotSame(previousData.content, currentData.content)
        assertEquals(previousData.content, currentData.content)
    }

    @Test
    fun `in-flight layout input is isolated from later document mutations`() = runBlocking {
        val engine = SnapshotCapturingEngine()
        val viewModel = createViewModel(injectedLayoutEngine = engine)
        openDocument(viewModel)
        viewModel.attachLayoutEngine(engine)
        awaitCondition { engine.calls.isNotEmpty() }

        val baseline = engine.calls.last().currentData.content
        assertEquals(2, baseline.size)

        viewModel.enterEditMode()
        viewModel.requestLayout()
        viewModel.updateParagraph(0, AnnotatedString("mutated"))
        awaitCondition {
            engine.calls.any { it.currentData.content != baseline }
        }

        // The snapshot handed to the earlier pass still describes the
        // pre-mutation document.
        assertEquals(
            "Hello world",
            paragraphText(baseline[0] as DocumentElement)
        )
        assertTrue(baseline[1] is DocumentElement.SectionHeader)
    }

}
