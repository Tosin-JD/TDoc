package com.tosin.docprocessor.ui.editor.layouts

import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tosin.docprocessor.ui.editor.renderer.ThumbTextField
import com.tosin.docprocessor.ui.editor.selection.SelectionGeometryTolerance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * TODO10E E.2 — print measurement parity harness.
 *
 * Print fragments paint via Android `StaticLayout` (built by
 * `NativeTextMeasurer`/`TextLayoutBuilder` with `includePad=false`,
 * high-quality break strategy, normal hyphenation) while the print editor's
 * `ThumbTextField` lays out with the Compose text engine. This test builds a
 * `StaticLayout` with matching inputs and compares it against the field's
 * `onTextLayout`: line count, total height, per-line bounds, and
 * offset→x mapping.
 *
 * Run on device: `adb shell am instrument -w -e class
 * com.tosin.docprocessor.ui.editor.layouts.PrintMeasurementParityTest
 * com.tosin.docprocessor.test/androidx.test.runner.AndroidJUnitRunner`
 */
class PrintMeasurementParityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private data class Fixture(val name: String, val text: String)

    private val fixtures = listOf(
        Fixture("short", "A short printed paragraph."),
        Fixture(
            "wrapped",
            "Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do " +
                    "eiusmod tempor incididunt ut labore et dolore magna aliqua."
        ),
        Fixture(
            "multi-line",
            "First printed line\nSecond printed line\nThird printed line."
        )
    )

    private val widthDp = 320.dp
    private val fontSizeSp = 14f

    /** Mirrors NativeTextMeasurer.createLayout's StaticLayout parameters. */
    private fun buildStatic(text: String, widthPx: Int, fontSizePx: Float): StaticLayout {
        val paint = TextPaint().apply {
            textSize = fontSizePx
            typeface = Typeface.DEFAULT
            isAntiAlias = true
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1f)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NORMAL)
            .setIncludePad(false)
            .build()
    }

    @Composable
    private fun FixtureRow(
        fixture: Fixture,
        onStatic: (StaticLayout) -> Unit,
        onField: (TextLayoutResult) -> Unit
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { widthDp.toPx().toInt() }
        val fontSizePx = with(density) { fontSizeSp.sp.toPx() }
        val sl = remember(fixture.text, widthPx) {
            buildStatic(fixture.text, widthPx, fontSizePx)
        }
        onStatic(sl)
        val heightDp: Dp = with(density) { (sl.height / density.density).dp }
        Box(Modifier.width(widthDp).height(heightDp)) {
            ThumbTextField(
                value = TextFieldValue(fixture.text),
                onValueChange = {},
                modifier = Modifier.width(widthDp).height(heightDp),
                textStyle = TextStyle(
                    fontSize = fontSizeSp.sp,
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Proportional,
                        trim = LineHeightStyle.Trim.None
                    )
                ),
                cursorColor = Color.Black,
                onTextLayout = onField
            )
        }
    }

    @Test
    fun staticLayoutAndFieldAgreeOnMetrics() {
        val statics = arrayOfNulls<StaticLayout>(fixtures.size)
        val fields = arrayOfNulls<TextLayoutResult>(fixtures.size)

        composeTestRule.setContent {
            Column {
                fixtures.forEachIndexed { i, f ->
                    FixtureRow(
                        fixture = f,
                        onStatic = { statics[i] = it },
                        onField = { fields[i] = it }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        fixtures.forEachIndexed { i, fixture ->
            val sl = statics[i]
            assertNotNull("static layout missing for ${fixture.name}", sl)
            val active = fields[i]
            assertNotNull("field layout missing for ${fixture.name}", active)

            assertEquals(
                "line count mismatch for ${fixture.name}",
                sl!!.lineCount, active!!.lineCount
            )
            val staticHeight = sl.height.toFloat()
            val fieldHeight = active.size.height.toFloat()
            assertTrue(
                "height delta ${kotlin.math.abs(staticHeight - fieldHeight)}px " +
                        "for ${fixture.name} (static=$staticHeight field=$fieldHeight)",
                SelectionGeometryTolerance.heightMatches(staticHeight, fieldHeight)
            )
            for (line in 0 until sl.lineCount) {
                assertTrue(
                    "line $line top delta ${kotlin.math.abs(sl.getLineTop(line) - active.getLineTop(line))}px " +
                            "for ${fixture.name}",
                    kotlin.math.abs(sl.getLineTop(line) - active.getLineTop(line)) <=
                            SelectionGeometryTolerance.MAX_LINE_DELTA_PX
                )
                assertTrue(
                    "line $line bottom delta ${kotlin.math.abs(sl.getLineBottom(line) - active.getLineBottom(line))}px " +
                            "for ${fixture.name}",
                    kotlin.math.abs(sl.getLineBottom(line) - active.getLineBottom(line)) <=
                            SelectionGeometryTolerance.MAX_LINE_DELTA_PX
                )
            }
            if (fixture.text.isNotEmpty()) {
                val offset = fixture.text.length / 2
                val staticX = sl.getPrimaryHorizontal(offset)
                val fieldX = active.getCursorRect(offset).left
                android.util.Log.i(
                    "TODO10E-PRINT",
                    "fixture=${fixture.name} lines=${sl.lineCount}/${active.lineCount} " +
                            "height=${sl.height}/${active.size.height} " +
                            "dHeight=${kotlin.math.abs(sl.height - active.size.height)} " +
                            "xDrift=${kotlin.math.abs(staticX - fieldX)}"
                )
                assertTrue(
                    "offset $offset x drift for ${fixture.name}: static=$staticX field=$fieldX",
                    SelectionGeometryTolerance.xMatches(staticX, fieldX)
                )
            }
        }
    }
}
