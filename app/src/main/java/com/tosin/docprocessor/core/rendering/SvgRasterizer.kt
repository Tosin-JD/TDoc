package com.tosin.docprocessor.core.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import kotlin.math.max

/**
 * Small, dependency-free SVG rasteriser for the shapes used by office icons:
 * `rect`, `circle`, `ellipse`, `line`, `polyline`, `polygon` and `path`
 * (M/L/H/V/C/S/Q/T/A/Z). CSS is intentionally not supported; presentation
 * attributes are. Unknown elements are ignored, so the rest of the document
 * round-trips even when a vector cannot be rasterised perfectly.
 */
internal object SvgRasterizer {

    /** Rasterises an SVG document into a bounded bitmap, or null if invalid. */
    fun decode(bytes: ByteArray): Bitmap? {
        val root = parse(bytes) ?: return null
        val viewBox = root.viewBox ?: listOf(0f, 0f, root.width ?: 300f, root.height ?: 150f)
        if (viewBox.size != 4) return null
        val sourceWidth = viewBox[2]
        val sourceHeight = viewBox[3]
        if (sourceWidth <= 0f || sourceHeight <= 0f) return null
        val width = max(1, (root.width ?: sourceWidth).toInt().coerceIn(1, 4096))
        val height = max(1, (root.height ?: sourceHeight).toInt().coerceIn(1, 4096))
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)
        canvas.save()
        canvas.scale(width / sourceWidth, height / sourceHeight)
        canvas.translate(-viewBox[0], -viewBox[1])
        draw(root, canvas)
        canvas.restore()
        return bitmap
    }

    private data class Node(
        val name: String,
        val attrs: Map<String, String>,
        val children: List<Node> = emptyList(),
        val text: String = ""
    ) {
        val viewBox: List<Float>? get() = attrs["viewbox"]?.split(Regex("[\\s,]+"))
            ?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 4 }

        val width: Float? get() = length(attrs["width"])
        val height: Float? get() = length(attrs["height"])
    }

    private fun parse(bytes: ByteArray): Node? {
        val parser = Xml.newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.equals("svg", ignoreCase = true)) {
                return readNode(parser, parser.name)
            }
            event = parser.next()
        }
        return null
    }

    private fun readNode(parser: XmlPullParser, name: String): Node {
        val attrs = (0 until parser.attributeCount).associate { index ->
            parser.getAttributeName(index).lowercase() to parser.getAttributeValue(index)
        }
        val children = mutableListOf<Node>()
        val text = StringBuilder()
        var event = parser.next()
        while (event != XmlPullParser.END_TAG && event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                children += readNode(parser, parser.name)
            } else if (event == XmlPullParser.TEXT) {
                text.append(parser.text)
            }
            event = parser.next()
        }
        return Node(name.lowercase(), attrs, children, text.toString().trim())
    }

    private fun draw(node: Node, canvas: Canvas) {
        val inherited = node.attrs
        node.children.forEach { child ->
            val attrs = inherited + child.attrs
            when (child.name) {
                "g", "svg", "a", "switch" -> drawInherited(child, canvas, attrs)
                "rect" -> drawRect(child, canvas, attrs)
                "circle" -> drawCircle(child, canvas, attrs)
                "ellipse" -> drawEllipse(child, canvas, attrs)
                "line" -> drawLine(child, canvas, attrs)
                "polyline", "polygon" -> drawPoly(child, canvas, attrs)
                "path" -> drawPath(child, canvas, attrs)
            }
        }
    }

    private fun drawInherited(node: Node, canvas: Canvas, attrs: Map<String, String>) {
        val merged = node.copy(attrs = attrs)
        merged.children.forEach { child ->
            val childAttrs = attrs + child.attrs
            when (child.name) {
                "g", "svg", "a", "switch" -> drawInherited(child, canvas, childAttrs)
                "rect" -> drawRect(child, canvas, childAttrs)
                "circle" -> drawCircle(child, canvas, childAttrs)
                "ellipse" -> drawEllipse(child, canvas, childAttrs)
                "line" -> drawLine(child, canvas, childAttrs)
                "polyline", "polygon" -> drawPoly(child, canvas, childAttrs)
                "path" -> drawPath(child, canvas, childAttrs)
            }
        }
    }

    private fun drawRect(node: Node, canvas: Canvas, a: Map<String, String>) {
        val x = length(a["x"]) ?: 0f
        val y = length(a["y"]) ?: 0f
        val w = length(a["width"]) ?: return
        val h = length(a["height"]) ?: return
        val rx = length(a["rx"])?.takeIf { it > 0f }
        val path = Path()
        if (rx != null) path.addRoundRect(x, y, x + w, y + h, rx, length(a["ry"]) ?: rx, Path.Direction.CW)
        else path.addRect(x, y, x + w, y + h, Path.Direction.CW)
        paintShape(canvas, path, a)
    }

    private fun drawCircle(node: Node, canvas: Canvas, a: Map<String, String>) {
        val cx = length(a["cx"]) ?: 0f
        val cy = length(a["cy"]) ?: 0f
        val r = length(a["r"]) ?: return
        val path = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        paintShape(canvas, path, a)
    }

    private fun drawEllipse(node: Node, canvas: Canvas, a: Map<String, String>) {
        val cx = length(a["cx"]) ?: 0f
        val cy = length(a["cy"]) ?: 0f
        val rx = length(a["rx"]) ?: return
        val ry = length(a["ry"]) ?: return
        val path = Path().apply {
            addOval(cx - rx, cy - ry, cx + rx, cy + ry, Path.Direction.CW)
        }
        paintShape(canvas, path, a)
    }

    private fun drawLine(node: Node, canvas: Canvas, a: Map<String, String>) {
        val x1 = length(a["x1"]) ?: 0f
        val y1 = length(a["y1"]) ?: 0f
        val x2 = length(a["x2"]) ?: 0f
        val y2 = length(a["y2"]) ?: 0f
        val stroke = strokePaint(a)
        canvas.drawLine(x1, y1, x2, y2, stroke)
    }

    private fun drawPoly(node: Node, canvas: Canvas, a: Map<String, String>) {
        val points = a["points"]?.let(::numbers).orEmpty()
        if (points.size < 4) return
        val path = Path().apply {
            moveTo(points[0], points[1])
            for (i in 2 until points.size - 1 step 2) lineTo(points[i], points[i + 1])
            if (node.name == "polygon") close()
        }
        paintShape(canvas, path, a)
    }

    private fun drawPath(node: Node, canvas: Canvas, a: Map<String, String>) {
        val data = a["d"] ?: return
        paintShape(canvas, SvgPathParser.parse(data), a)
    }

    private fun paintShape(canvas: Canvas, path: Path, a: Map<String, String>) {
        val fill = parseColor(a["fill"]) ?: Color.BLACK
        val strokeWidth = length(a["stroke-width"]) ?: 1f
        val hasStroke = a["stroke"]?.let { it != "none" && parseColor(it) != null } == true
        if (fill != Color.TRANSPARENT && a["fill"] != "none") {
            canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = fill
            })
        }
        if (hasStroke) {
            canvas.drawPath(path, strokePaint(a).apply { this.strokeWidth = strokeWidth })
        }
    }

    private fun strokePaint(a: Map<String, String>): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = parseColor(a["stroke"]) ?: Color.TRANSPARENT
        strokeWidth = length(a["stroke-width"]) ?: 1f
        strokeCap = when (a["stroke-linecap"]) {
            "round" -> Paint.Cap.ROUND
            "square" -> Paint.Cap.SQUARE
            else -> Paint.Cap.BUTT
        }
        strokeJoin = when (a["stroke-linejoin"]) {
            "round" -> Paint.Join.ROUND
            "bevel" -> Paint.Join.BEVEL
            else -> Paint.Join.MITER
        }
    }

    private fun parseColor(value: String?): Int? {
        val raw = value?.trim()?.lowercase() ?: return null
        if (raw == "none" || raw == "transparent") return Color.TRANSPARENT
        if (raw.startsWith("#")) {
            val hex = raw.removePrefix("#")
            val normalized = when (hex.length) {
                3 -> hex.map { "$it$it" }.joinToString("")
                6 -> hex
                8 -> hex
                else -> return null
            }
            return runCatching { Color.parseColor("#$normalized") }.getOrNull()
        }
        return runCatching { Color.parseColor(raw) }.getOrNull()
    }

    private fun length(value: String?): Float? {
        val raw = value?.trim() ?: return null
        val number = Regex("""-?\d*\.?\d+(?:[eE][-+]?\d+)?""").find(raw)?.value ?: return null
        val result = number.toFloatOrNull() ?: return null
        return if (raw.endsWith("pt")) result * 1.3333f else result
    }

    private fun numbers(value: String): List<Float> =
        Regex("""-?\d*\.?\d+(?:[eE][-+]?\d+)?""").findAll(value).mapNotNull { it.value.toFloatOrNull() }.toList()
}
