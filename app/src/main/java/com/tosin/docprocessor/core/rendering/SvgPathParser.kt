package com.tosin.docprocessor.core.rendering

import android.graphics.Path
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Minimal SVG path parser, sufficient for icon/vector exports from DOCX/ODT. */
internal object SvgPathParser {

    private val tokenRegex = Regex("""[MmLlHhVvCcSsQqTtAaZz]|[-+]?(?:\d*\.\d+|\d+\.?)(?:[eE][-+]?\d+)?""")

    /** Parses the SVG `d` attribute into a Canvas path. */
    fun parse(data: String): Path {
        val tokens = tokenRegex.findAll(data).map { it.value }.toList()
        val path = Path()
        var index = 0
        var command = ' '
        var x = 0f
        var y = 0f
        var startX = 0f
        var startY = 0f
        var previousCubicControlX = 0f
        var previousCubicControlY = 0f
        var previousQuadControlX = 0f
        var previousQuadControlY = 0f

        while (index < tokens.size) {
            val token = tokens[index]
            if (token.length == 1 && token[0].isLetter()) {
                command = token[0]
                index++
                if (command == 'Z' || command == 'z') {
                    path.close()
                    x = startX
                    y = startY
                    continue
                }
            }
            val relative = command.isLowerCase()
            fun arg(): Float = tokens.getOrNull(index++)?.toFloatOrNull() ?: 0f
            fun px(v: Float) = if (relative) x + v else v
            fun py(v: Float) = if (relative) y + v else v

            when (command.uppercaseChar()) {
                'M' -> {
                    x = px(arg()); y = py(arg())
                    path.moveTo(x, y)
                    startX = x; startY = y
                    command = if (relative) 'l' else 'L'
                }

                'L' -> {
                    x = px(arg()); y = py(arg())
                    path.lineTo(x, y)
                }

                'H' -> {
                    x = px(arg())
                    path.lineTo(x, y)
                }

                'V' -> {
                    y = py(arg())
                    path.lineTo(x, y)
                }

                'C' -> {
                    val c1x = px(arg()); val c1y = py(arg())
                    val c2x = px(arg()); val c2y = py(arg())
                    x = px(arg()); y = py(arg())
                    path.cubicTo(c1x, c1y, c2x, c2y, x, y)
                    previousCubicControlX = c2x
                    previousCubicControlY = c2y
                }

                'S' -> {
                    val reflectedX = 2 * x - previousCubicControlX
                    val reflectedY = 2 * y - previousCubicControlY
                    val c2x = px(arg()); val c2y = py(arg())
                    x = px(arg()); y = py(arg())
                    path.cubicTo(reflectedX, reflectedY, c2x, c2y, x, y)
                    previousCubicControlX = c2x
                    previousCubicControlY = c2y
                }

                'Q' -> {
                    val cx = px(arg()); val cy = py(arg())
                    x = px(arg()); y = py(arg())
                    path.quadTo(cx, cy, x, y)
                    previousQuadControlX = cx
                    previousQuadControlY = cy
                }

                'T' -> {
                    val cx = 2 * x - previousQuadControlX
                    val cy = 2 * y - previousQuadControlY
                    x = px(arg()); y = py(arg())
                    path.quadTo(cx, cy, x, y)
                    previousQuadControlX = cx
                    previousQuadControlY = cy
                }

                'A' -> {
                    val rx = abs(arg()); val ry = abs(arg())
                    val rotation = arg()
                    arg() // large-arc flag
                    arg() // sweep flag
                    val endX = px(arg()); val endY = py(arg())
                    // Approximate elliptical arcs with a quadratic curve; icons
                    // rarely depend on exact arc sweep, and this keeps ObjC/Android
                    // rendering consistent without a full endpoint conversion.
                    val midX = (x + endX) / 2f + ry * 0.15f * sin(rotation)
                    val midY = (y + endY) / 2f - rx * 0.15f * cos(rotation)
                    path.quadTo(midX, midY, endX, endY)
                    x = endX; y = endY
                }

                else -> {
                    // Unknown command: skip one token to avoid an infinite loop.
                    if (index <= tokens.size) index++
                }
            }
        }
        return path
    }
}
