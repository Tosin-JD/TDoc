package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.rendering.AndroidMathMeasurer
import com.tosin.docprocessor.core.rendering.EquationCanvasPainter
import com.tosin.docprocessor.domain.equation.EquationContentDefaults
import com.tosin.docprocessor.domain.equation.layout.EquationLayoutEngine
import com.tosin.docprocessor.domain.equation.layout.EquationStyle
import kotlin.math.ceil

/**
 * Typeset equation view (WF-P2): lays out the equation's linear/LaTeX/OMML
 * source through [EquationLayoutEngine] and draws it with
 * [EquationCanvasPainter]. Falls back to plain text when the source cannot be
 * parsed — it never crashes or drops content.
 */
@Composable
fun EquationView(
    linear: String?,
    latex: String?,
    omml: String?,
    modifier: Modifier = Modifier,
    fontSizePt: Float = 12f,
    color: Color = Color.Unspecified
) {
    val source = remember(linear, latex, omml) {
        linear?.trim()?.takeIf { it.isNotEmpty() }
            ?: latex?.trim()?.takeIf { it.isNotEmpty() }
            ?: omml?.let { EquationContentDefaults.stripEquationMarkup(it) }?.takeIf { it.isNotEmpty() }
            ?: "Equation"
    }
    val density = LocalDensity.current
    // 1pt = 160/72 dp on Android's 160dpi baseline.
    val pxPerPt = density.density * (160f / 72f)
    val measurer = remember { AndroidMathMeasurer() }
    val painter = remember { EquationCanvasPainter() }
    val box = remember(source, fontSizePt) {
        EquationLayoutEngine.layoutLinear(
            linear = source,
            style = EquationStyle(fontSizePt = fontSizePt),
            measurer = measurer
        )
    }
    val drawColor = if (color == Color.Unspecified) Color.Black else color
    val widthDp = with(density) { (box.width * pxPerPt).toDp() }
    val heightDp = with(density) { (ceil(box.height * pxPerPt)).toDp() }

    Canvas(
        modifier = modifier
            .size(widthDp, heightDp)
            .semantics { contentDescription = source }
    ) {
        drawIntoCanvas { canvas ->
            painter.paint(
                canvas = canvas.nativeCanvas,
                box = box,
                left = 0f,
                top = 0f,
                scale = pxPerPt,
                color = drawColor.toArgb()
            )
        }
    }
}
