package com.tosin.docprocessor.perf

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tosin.docprocessor.core.perf.StageTimer
import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
import com.tosin.docprocessor.data.writer.docx.DocxDocumentWriter
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.pagination.DefaultLayoutEngine
import com.tosin.docprocessor.domain.pagination.IncrementalLayoutOps
import com.tosin.docprocessor.domain.pagination.IncrementalPaginator
import com.tosin.docprocessor.domain.pagination.PaginationEngineFactory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * P5-T07 stage-timing gate (docs/profiling.md).
 *
 * Drives the production parse → layout → write stages on-device and asserts
 * [StageTimer] captured a sample for each. Durations are reported to logcat
 * under [TAG] so `adb logcat -s TDocBenchmark` shows median/p95 per stage;
 * absolute thresholds live in the `:benchmark` module because they are
 * device-class dependent.
 *
 * Run with:
 * `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.tosin.docprocessor.perf.StageTimingInstrumentedTest`
 */
@RunWith(AndroidJUnit4::class)
class StageTimingInstrumentedTest {

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun resetTimer() {
        StageTimer.reset()
    }

    @Test
    fun productionStagesRecordSamples() = runBlocking {
        val document = fixtureDocument()

        // EXPORT: the same writer production uses for DOCX save.
        val packageBytes = ByteArrayOutputStream()
        StageTimer.measureSuspend(DiagnosticEvent.Stage.EXPORT) {
            DocxDocumentWriter().write(document, packageBytes)
        }
        val bytes = packageBytes.toByteArray()
        assertTrue("fixture DOCX is empty", bytes.isNotEmpty())

        // PARSE: the same rich parser production uses when opening a file.
        val elements = StageTimer.measureSuspend(DiagnosticEvent.Stage.PARSE) {
            DocxDocumentParser.fromBytes(bytes, context.cacheDir)
                .parse(ByteArrayInputStream(bytes))
                .getOrThrow()
        }
        assertTrue("parsed document has no elements", elements.isNotEmpty())

        // LAYOUT: the same engine stack production wires in LayoutModule.
        val data = DocumentData(
            filename = "stage-timing.docx",
            content = elements,
            format = MimeTypes.DOCX
        )
        val incremental = PaginationEngineFactory(context)
            .createPaginator(useIncrementalUpdates = true) as IncrementalPaginator
        val engine = DefaultLayoutEngine(
            fullPaginator = incremental,
            incrementalPaginator = incremental as IncrementalLayoutOps
        )
        val snapshot = StageTimer.measure(DiagnosticEvent.Stage.LAYOUT) {
            engine.paginate(data, PageDimensions.Default)
        }
        assertTrue("layout produced no pages", snapshot.pages.isNotEmpty())

        reportAndAssert(DiagnosticEvent.Stage.PARSE)
        reportAndAssert(DiagnosticEvent.Stage.LAYOUT)
        reportAndAssert(DiagnosticEvent.Stage.EXPORT)
    }

    private fun reportAndAssert(stage: DiagnosticEvent.Stage) {
        val stats = StageTimer.stats(stage)
        assertNotNull("StageTimer recorded no $stage samples", stats)
        android.util.Log.i(TAG, "$stage ${stats}")
        // Sanity bound only: catches pathological regressions (e.g. an
        // accidental main-thread or quadratic blowup) without encoding a
        // device-specific budget. Real budgets live in :benchmark.
        assertTrue(
            "$stage p95 ${stats!!.p95Millis}ms exceeds sanity bound",
            stats.p95Millis < SANITY_P95_MILLIS
        )
    }

    private fun fixtureDocument(): ParsedDocument = ParsedDocument(
        blocks = List(PARAGRAPH_COUNT) { index ->
            BlockNode.Paragraph(
                inlines = listOf(
                    InlineNode.Text(
                        "Stage timing paragraph $index. " +
                                LOREM.repeat(4)
                    )
                )
            )
        }
    )

    private companion object {
        const val TAG = "TDocBenchmark"
        const val PARAGRAPH_COUNT = 160
        const val LOREM =
            "Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do " +
                    "eiusmod tempor incididunt ut labore et dolore magna aliqua. "
        const val SANITY_P95_MILLIS = 30_000.0
    }
}
