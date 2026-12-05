package com.tosin.docprocessor.ui.editor.layouts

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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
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
 * TODO10E E.1 — mobile measurement parity harness.
 *
 * For each fixture paragraph this compares the inactive painted layout
 * (`rememberTextMeasurer.measure`, the same call `MobileCanvasLayout` uses
 * for rows) against the active `ThumbTextField`'s own `onTextLayout`, using
 * the same [TextStyle] and width. Divergence beyond
 * [SelectionGeometryTolerance] is a conformance defect.
 *
 * Run on device: `adb shell am instrument -w -e class
 * com.tosin.docprocessor.ui.editor.layouts.MobileMeasurementParityTest
 * com.tosin.docprocessor.test/androidx.test.runner.AndroidJUnitRunner`
 */
class MobileMeasurementParityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private data class Fixture(
        val name: String,
        val text: androidx.compose.ui.text.AnnotatedString,
        val fontScale: Float = 1f
    )

    private fun fixture(name: String, text: String, fontScale: Float = 1f) =
        Fixture(name, androidx.compose.ui.text.AnnotatedString(text), fontScale)

    private val styledRuns = AnnotatedString.Builder().apply {
        fun seg(text: String, style: SpanStyle? = null) {
            val start = length
            append(text)
            if (style != null) addStyle(style, start, length)
        }
        seg("Normal text, ")
        seg("bold text, ", SpanStyle(fontWeight = FontWeight.Bold))
        seg("italic text, ", SpanStyle(fontStyle = FontStyle.Italic))
        seg("large text. ", SpanStyle(fontSize = 22.sp))
        seg(
            "Red tail that keeps going to force a wrap around the width.",
            SpanStyle(color = Color.Red)
        )
    }.toAnnotatedString()

    private val fixtures = listOf(
        fixture("short", "Hello world"),
        fixture(
            "wrapped",
            "The quick brown fox jumps over the lazy dog. Pack my box with five dozen liquor jugs. " +
                    "How vexingly quick daft zebras jump! Sphinx of black quartz, judge my vow."
        ),
        fixture(
            "explicit-newlines",
            "First line of the paragraph\nSecond line after soft break\nThird and final line."
        ),
        fixture("empty", ""),
        fixture(
            "fontScale-1.3",
            "Scaled text that should wrap onto multiple lines at a larger font scale.",
            fontScale = 1.3f
        ),
        Fixture("styled-runs", styledRuns)
    )

    private val widthDp = 280.dp

    @Composable
    private fun FixtureRow(
        fixture: Fixture,
        onMeasured: (TextLayoutResult) -> Unit,
        onField: (TextLayoutResult) -> Unit
    ) {
        val baseDensity = LocalDensity.current
        val density = androidx.compose.runtime.remember(baseDensity, fixture.fontScale) {
            androidx.compose.ui.unit.Density(
                baseDensity.density,
                baseDensity.fontScale * fixture.fontScale
            )
        }
        val widthPx = with(density) { widthDp.toPx().toInt() }
        val style = TextStyle(
            fontSize = 16.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Proportional,
                trim = LineHeightStyle.Trim.None
            )
        )
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides density
        ) {
            val measurer = rememberTextMeasurer()
            val m = remember(fixture.text, widthPx) {
                measurer.measure(
                    text = fixture.text,
                    style = style,
                    constraints = Constraints(maxWidth = widthPx)
                )
            }
            onMeasured(m)
            val heightDp: Dp = with(density) { m.size.height.toDp() }
            Box(Modifier.width(widthDp).height(heightDp)) {
                ThumbTextField(
                    value = TextFieldValue(fixture.text),
                    onValueChange = {},
                    modifier = Modifier.width(widthDp).height(heightDp),
                    textStyle = style,
                    cursorColor = Color.Black,
                    onTextLayout = onField
                )
            }
        }
    }

    @Test
    fun measurerAndFieldAgreeOnLineCountHeightAndLineBounds() {
        val measured = arrayOfNulls<TextLayoutResult>(fixtures.size)
        val field = arrayOfNulls<TextLayoutResult>(fixtures.size)

        composeTestRule.setContent {
            Column {
                fixtures.forEachIndexed { i, f ->
                    FixtureRow(
                        fixture = f,
                        onMeasured = { measured[i] = it },
                        onField = { field[i] = it }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        fixtures.forEachIndexed { i, fixture ->
            val painted = measured[i]
            assertNotNull("measured layout missing for ${fixture.name}", painted)
            val active = field[i]
            assertNotNull("field layout missing for ${fixture.name}", active)

            assertEquals(
                "line count mismatch for ${fixture.name}",
                painted!!.lineCount, active!!.lineCount
            )
            assertTrue(
                "height delta ${kotlin.math.abs(painted.size.height - active.size.height)}px " +
                        "for ${fixture.name} (painted=${painted.size.height} field=${active.size.height})",
                SelectionGeometryTolerance.heightMatches(
                    painted.size.height.toFloat(), active.size.height.toFloat()
                )
            )
            for (line in 0 until painted.lineCount) {
                assertTrue(
                    "line $line top delta ${kotlin.math.abs(painted.getLineTop(line) - active.getLineTop(line))}px " +
                            "for ${fixture.name}",
                    kotlin.math.abs(painted.getLineTop(line) - active.getLineTop(line)) <=
                            SelectionGeometryTolerance.MAX_LINE_DELTA_PX
                )
                assertTrue(
                    "line $line bottom delta ${kotlin.math.abs(painted.getLineBottom(line) - active.getLineBottom(line))}px " +
                            "for ${fixture.name}",
                    kotlin.math.abs(painted.getLineBottom(line) - active.getLineBottom(line)) <=
                            SelectionGeometryTolerance.MAX_LINE_DELTA_PX
                )
            }
            android.util.Log.i(
                "TODO10E-MOBILE",
                "fixture=${fixture.name} lines=${painted.lineCount}/${active.lineCount} " +
                        "height=${painted.size.height}/${active.size.height} " +
                        "dHeight=${kotlin.math.abs(painted.size.height - active.size.height)}"
            )
            if (fixture.text.isNotEmpty()) {
                val offset = fixture.text.length / 2
                val paintedX = painted.getCursorRect(offset).left
                val activeX = active.getCursorRect(offset).left
                android.util.Log.i(
                    "TODO10E-MOBILE-X",
                    "fixture=${fixture.name} offset=$offset xDrift=${kotlin.math.abs(paintedX - activeX)}"
                )
                assertTrue(
                    "offset $offset x drift for ${fixture.name}: $paintedX vs $activeX",
                    SelectionGeometryTolerance.xMatches(paintedX, activeX)
                )
            }
        }
    }
}
