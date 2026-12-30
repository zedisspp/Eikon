package app.eikon.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private fun svgAttr(tag: String, name: String): String? {
    val regex = Regex("""$name\s*=\s*"([^"]*)"""")
    return regex.find(tag)?.groupValues?.get(1)
}

private fun svgFloat(value: String?, fallback: Float = 0f): Float =
    value?.trim()?.removeSuffix("px")?.removeSuffix("%")?.toFloatOrNull() ?: fallback

private fun svgColor(value: String?, fallback: Int = Color.BLACK): Int {
    if (value == null) return fallback
    val text = value.trim().lowercase()
    if (text == "none" || text == "transparent") return Color.TRANSPARENT
    val named = mapOf(
        "black" to Color.BLACK, "white" to Color.WHITE, "red" to Color.RED,
        "green" to Color.rgb(0, 128, 0), "blue" to Color.BLUE,
        "yellow" to Color.YELLOW, "orange" to Color.rgb(255, 165, 0),
        "purple" to Color.rgb(128, 0, 128), "gray" to Color.GRAY,
        "grey" to Color.GRAY, "cyan" to Color.CYAN, "magenta" to Color.MAGENTA
    )
    named[text]?.let { return it }
    if (text.startsWith("#")) {
        return try {
            when (text.length) {
                4 -> Color.rgb(
                    (text[1].toString().repeat(2)).toInt(16),
                    (text[2].toString().repeat(2)).toInt(16),
                    (text[3].toString().repeat(2)).toInt(16)
                )
                7 -> Color.parseColor(text)
                9 -> Color.parseColor(text)
                else -> fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }
    if (text.startsWith("rgb")) {
        val numbers = Regex("""\d+""").findAll(text).map { it.value.toInt() }.toList()
        if (numbers.size >= 3) return Color.rgb(numbers[0], numbers[1], numbers[2])
    }
    return fallback
}

private fun svgStyleValue(tag: String, name: String): String? {
    val style = svgAttr(tag, "style") ?: return null
    return style.split(';').firstNotNullOfOrNull { part ->
        val pieces = part.split(':', limit = 2)
        if (pieces.size == 2 && pieces[0].trim() == name) pieces[1].trim() else null
    }
}

private fun svgPaint(tag: String, stroke: Boolean): Paint? {
    val fillValue = svgAttr(tag, if (stroke) "stroke" else "fill")
        ?: svgStyleValue(tag, if (stroke) "stroke" else "fill")
    if (!stroke && fillValue == null) {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    }
    if (fillValue == null || fillValue.trim().lowercase() == "none") return null
    val opacity = svgFloat(
        svgAttr(tag, if (stroke) "stroke-opacity" else "fill-opacity")
            ?: svgStyleValue(tag, if (stroke) "stroke-opacity" else "fill-opacity")
            ?: svgAttr(tag, "opacity"),
        1f
    ).coerceIn(0f, 1f)
    return Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = svgColor(fillValue)
        alpha = (opacity * 255f).roundToInt()
        if (stroke) {
            style = Paint.Style.STROKE
            strokeWidth = svgFloat(svgAttr(tag, "stroke-width"), 1f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
}

private fun svgTransform(tag: String): Matrix {
    val matrix = Matrix()
    val transform = svgAttr(tag, "transform") ?: return matrix
    val regex = Regex("""(\w+)\s*\(([^)]*)\)""")
    regex.findAll(transform).forEach { match ->
        val name = match.groupValues[1]
        val values = match.groupValues[2].split(Regex("""[\s,]+"""))
            .mapNotNull { it.toFloatOrNull() }
        when (name) {
            "translate" -> matrix.preTranslate(
                values.getOrElse(0) { 0f }, values.getOrElse(1) { 0f }
            )
            "scale" -> matrix.preScale(
                values.getOrElse(0) { 1f },
                values.getOrElse(1) { values.getOrElse(0) { 1f } }
            )
            "rotate" -> {
                if (values.size >= 3) {
                    matrix.preRotate(values[0], values[1], values[2])
                } else if (values.isNotEmpty()) {
                    matrix.preRotate(values[0])
                }
            }
            "matrix" -> if (values.size >= 6) {
                val other = Matrix()
                other.setValues(
                    floatArrayOf(
                        values[0], values[2], values[4],
                        values[1], values[3], values[5],
                        0f, 0f, 1f
                    )
                )
                matrix.preConcat(other)
            }
        }
    }
    return matrix
}

private fun parseSvgPath(data: String): Path {
    val path = Path()
    val tokens = Regex("""[MmLlHhVvCcSsQqTtAaZz]|-?\d*\.?\d+(?:e[-+]?\d+)?""")
        .findAll(data).map { it.value }.toList()
    var index = 0
    var command = 'M'
    var x = 0f
    var y = 0f
    var startX = 0f
    var startY = 0f
    var prevControlX = 0f
    var prevControlY = 0f
    fun next(): Float = tokens.getOrNull(index++)?.toFloatOrNull() ?: 0f
    fun hasNumber(): Boolean =
        tokens.getOrNull(index)?.firstOrNull()?.let { it.isDigit() || it == '-' || it == '.' }
            ?: false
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
        when (command.uppercaseChar()) {
            'M' -> {
                var first = true
                while (hasNumber()) {
                    var nx = next()
                    var ny = next()
                    if (relative) {
                        nx += x
                        ny += y
                    }
                    if (first) {
                        path.moveTo(nx, ny)
                        startX = nx
                        startY = ny
                        first = false
                    } else {
                        path.lineTo(nx, ny)
                    }
                    x = nx
                    y = ny
                }
                command = if (relative) 'l' else 'L'
            }
            'L' -> while (hasNumber()) {
                var nx = next()
                var ny = next()
                if (relative) {
                    nx += x
                    ny += y
                }
                path.lineTo(nx, ny)
                x = nx
                y = ny
            }
            'H' -> while (hasNumber()) {
                var nx = next()
                if (relative) nx += x
                path.lineTo(nx, y)
                x = nx
            }
            'V' -> while (hasNumber()) {
                var ny = next()
                if (relative) ny += y
                path.lineTo(x, ny)
                y = ny
            }
            'C' -> while (hasNumber()) {
                var x1 = next(); var y1 = next()
                var x2 = next(); var y2 = next()
                var nx = next(); var ny = next()
                if (relative) {
                    x1 += x; y1 += y; x2 += x; y2 += y; nx += x; ny += y
                }
                path.cubicTo(x1, y1, x2, y2, nx, ny)
                prevControlX = x2
                prevControlY = y2
                x = nx
                y = ny
            }
            'S' -> while (hasNumber()) {
                val x1 = 2f * x - prevControlX
                val y1 = 2f * y - prevControlY
                var x2 = next(); var y2 = next()
                var nx = next(); var ny = next()
                if (relative) {
                    x2 += x; y2 += y; nx += x; ny += y
                }
                path.cubicTo(x1, y1, x2, y2, nx, ny)
                prevControlX = x2
                prevControlY = y2
                x = nx
                y = ny
            }
            'Q' -> while (hasNumber()) {
                var x1 = next(); var y1 = next()
                var nx = next(); var ny = next()
                if (relative) {
                    x1 += x; y1 += y; nx += x; ny += y
                }
                path.quadTo(x1, y1, nx, ny)
                prevControlX = x1
                prevControlY = y1
                x = nx
                y = ny
            }
            'T' -> while (hasNumber()) {
                val x1 = 2f * x - prevControlX
                val y1 = 2f * y - prevControlY
                var nx = next(); var ny = next()
                if (relative) {
                    nx += x; ny += y
                }
                path.quadTo(x1, y1, nx, ny)
                prevControlX = x1
                prevControlY = y1
                x = nx
                y = ny
            }
            'A' -> while (hasNumber()) {
                val rx = abs(next())
                val ry = abs(next())
                next()
                next()
                next()
                var nx = next(); var ny = next()
                if (relative) {
                    nx += x; ny += y
                }
                val rect = RectF(
                    min(x, nx) - rx * 0.2f, min(y, ny) - ry * 0.2f,
                    max(x, nx) + rx * 0.2f, max(y, ny) + ry * 0.2f
                )
                path.arcTo(rect, 0f, 180f, false)
                path.lineTo(nx, ny)
                x = nx
                y = ny
            }
            else -> index++
        }
    }
    return path
}

fun svgDimensions(svg: String): Pair<Int, Int> {
    val root = Regex("""<svg[^>]*>""").find(svg)?.value ?: return 512 to 512
    val viewBox = svgAttr(root, "viewBox")?.split(Regex("""[\s,]+"""))
        ?.mapNotNull { it.toFloatOrNull() }
    if (viewBox != null && viewBox.size >= 4) {
        return max(1, viewBox[2].roundToInt()) to max(1, viewBox[3].roundToInt())
    }
    return max(1, svgFloat(svgAttr(root, "width"), 512f).roundToInt()) to
        max(1, svgFloat(svgAttr(root, "height"), 512f).roundToInt())
}

fun renderSvg(svg: String, targetW: Int, targetH: Int): Bitmap? {
    return try {
        val root = Regex("""<svg[^>]*>""").find(svg)?.value ?: return null
        val viewBox = svgAttr(root, "viewBox")?.split(Regex("""[\s,]+"""))
            ?.mapNotNull { it.toFloatOrNull() }
        val (sourceW, sourceH) = svgDimensions(svg)
        val bitmap = Bitmap.createBitmap(
            max(1, targetW), max(1, targetH), Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        val scale = min(
            targetW.toFloat() / max(1, sourceW),
            targetH.toFloat() / max(1, sourceH)
        )
        canvas.translate(
            (targetW - sourceW * scale) / 2f,
            (targetH - sourceH * scale) / 2f
        )
        canvas.scale(scale, scale)
        if (viewBox != null && viewBox.size >= 4) {
            canvas.translate(-viewBox[0], -viewBox[1])
        }
        val gradients = mutableMapOf<String, Pair<Int, Int>>()
        Regex("""<linearGradient[^>]*id="([^"]+)"[^>]*>(.*?)</linearGradient>""",
            RegexOption.DOT_MATCHES_ALL).findAll(svg).forEach { match ->
            val stops = Regex("""stop-color\s*[:=]\s*"?([^";]+)""")
                .findAll(match.groupValues[2]).map { svgColor(it.groupValues[1]) }.toList()
            if (stops.isNotEmpty()) {
                gradients[match.groupValues[1]] =
                    stops.first() to stops.last()
            }
        }
        val elementRegex = Regex(
            """<(path|rect|circle|ellipse|line|polyline|polygon|text)\b[^>]*?(?:/>|>(.*?)</\1>)""",
            RegexOption.DOT_MATCHES_ALL
        )
        elementRegex.findAll(svg).forEach { match ->
            val whole = match.value
            val tag = whole.substringBefore('>')
            val name = match.groupValues[1]
            canvas.save()
            canvas.concat(svgTransform(tag))
            val fillPaint = svgPaint(tag, false)
            val fillValue = svgAttr(tag, "fill") ?: svgStyleValue(tag, "fill")
            if (fillPaint != null && fillValue != null &&
                fillValue.startsWith("url(#")
            ) {
                val id = fillValue.removePrefix("url(#").removeSuffix(")")
                gradients[id]?.let { (start, end) ->
                    fillPaint.shader = LinearGradient(
                        0f, 0f, sourceW.toFloat(), sourceH.toFloat(),
                        start, end, Shader.TileMode.CLAMP
                    )
                    fillPaint.color = Color.WHITE
                }
            }
            val strokePaint = svgPaint(tag, true)
            fun drawPath(path: Path) {
                fillPaint?.let { canvas.drawPath(path, it) }
                strokePaint?.let { canvas.drawPath(path, it) }
            }
            when (name) {
                "path" -> svgAttr(tag, "d")?.let { drawPath(parseSvgPath(it)) }
                "rect" -> {
                    val x = svgFloat(svgAttr(tag, "x"))
                    val y = svgFloat(svgAttr(tag, "y"))
                    val w = svgFloat(svgAttr(tag, "width"))
                    val h = svgFloat(svgAttr(tag, "height"))
                    val rx = svgFloat(svgAttr(tag, "rx"))
                    val path = Path()
                    path.addRoundRect(RectF(x, y, x + w, y + h), rx, rx, Path.Direction.CW)
                    drawPath(path)
                }
                "circle" -> {
                    val path = Path()
                    path.addCircle(
                        svgFloat(svgAttr(tag, "cx")), svgFloat(svgAttr(tag, "cy")),
                        svgFloat(svgAttr(tag, "r")), Path.Direction.CW
                    )
                    drawPath(path)
                }
                "ellipse" -> {
                    val cx = svgFloat(svgAttr(tag, "cx"))
                    val cy = svgFloat(svgAttr(tag, "cy"))
                    val rx = svgFloat(svgAttr(tag, "rx"))
                    val ry = svgFloat(svgAttr(tag, "ry"))
                    val path = Path()
                    path.addOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), Path.Direction.CW)
                    drawPath(path)
                }
                "line" -> strokePaint?.let {
                    canvas.drawLine(
                        svgFloat(svgAttr(tag, "x1")), svgFloat(svgAttr(tag, "y1")),
                        svgFloat(svgAttr(tag, "x2")), svgFloat(svgAttr(tag, "y2")), it
                    )
                }
                "polyline", "polygon" -> {
                    val numbers = svgAttr(tag, "points")
                        ?.split(Regex("""[\s,]+"""))?.mapNotNull { it.toFloatOrNull() }
                        ?: emptyList()
                    if (numbers.size >= 4) {
                        val path = Path()
                        path.moveTo(numbers[0], numbers[1])
                        var i = 2
                        while (i + 1 < numbers.size) {
                            path.lineTo(numbers[i], numbers[i + 1])
                            i += 2
                        }
                        if (name == "polygon") path.close()
                        drawPath(path)
                    }
                }
                "text" -> {
                    val content = match.groupValues[2]
                        .replace(Regex("""<[^>]+>"""), "").trim()
                    if (content.isNotEmpty()) {
                        val paint = fillPaint ?: Paint(Paint.ANTI_ALIAS_FLAG)
                        paint.textSize = svgFloat(svgAttr(tag, "font-size"), 16f)
                        canvas.drawText(
                            content,
                            svgFloat(svgAttr(tag, "x")),
                            svgFloat(svgAttr(tag, "y")),
                            paint
                        )
                    }
                }
            }
            canvas.restore()
        }
        bitmap
    } catch (_: Exception) {
        null
    }
}

fun buildSvgExport(editor: EditorState): String {
    val builder = StringBuilder()
    builder.append(
        """<svg xmlns="http://www.w3.org/2000/svg" width="${editor.docW}" height="${editor.docH}" viewBox="0 0 ${editor.docW} ${editor.docH}">"""
    )
    editor.layers.filter { it.visible }.forEach { layer ->
        val info = layer.textInfo
        if (info != null) {
            val color = String.format("#%06X", 0xFFFFFF and info.color)
            val anchor = when (info.align) {
                0 -> "start"
                2 -> "end"
                else -> "middle"
            }
            val escaped = info.text.replace("&", "&amp;")
                .replace("<", "&lt;").replace(">", "&gt;")
            info.text.split("\n").forEachIndexed { index, line ->
                val lineEscaped = line.replace("&", "&amp;")
                    .replace("<", "&lt;").replace(">", "&gt;")
                builder.append(
                    """<text x="${info.x}" y="${info.y + index * info.sizePx * info.lineHeight}" font-size="${info.sizePx}" fill="$color" text-anchor="$anchor" opacity="${layer.opacity}">$lineEscaped</text>"""
                )
            }
            if (escaped.isEmpty()) builder.append("")
        }
    }
    if (editor.penAnchors.size >= 2) {
        val color = String.format("#%06X", 0xFFFFFF and editor.colorFg)
        val path = StringBuilder()
        val first = editor.penAnchors[0]
        path.append("M ${first.x} ${first.y} ")
        for (i in 1 until editor.penAnchors.size) {
            val prev = editor.penAnchors[i - 1]
            val current = editor.penAnchors[i]
            path.append(
                "C ${prev.outX} ${prev.outY}, ${current.inX} ${current.inY}, ${current.x} ${current.y} "
            )
        }
        if (editor.penClosed) path.append("Z")
        builder.append(
            """<path d="$path" fill="none" stroke="$color" stroke-width="${editor.brushSize}"/>"""
        )
    }
    builder.append("</svg>")
    return builder.toString()
}

fun decodeIco(bytes: ByteArray): Bitmap? {
    return try {
        if (bytes.size < 6) return null
        fun u16(offset: Int): Int =
            (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
        fun u32(offset: Int): Int =
            (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 3].toInt() and 0xFF) shl 24)
        if (u16(0) != 0 || (u16(2) != 1 && u16(2) != 2)) return null
        val count = u16(4)
        var bestIndex = -1
        var bestArea = -1
        for (i in 0 until count) {
            val entry = 6 + i * 16
            if (entry + 16 > bytes.size) break
            val width = if (bytes[entry].toInt() == 0) 256 else bytes[entry].toInt() and 0xFF
            val height = if (bytes[entry + 1].toInt() == 0) 256 else bytes[entry + 1].toInt() and 0xFF
            val area = width * height
            if (area > bestArea) {
                bestArea = area
                bestIndex = i
            }
        }
        if (bestIndex < 0) return null
        val entry = 6 + bestIndex * 16
        val size = u32(entry + 8)
        val offset = u32(entry + 12)
        if (offset < 0 || size <= 0 || offset + size > bytes.size) return null
        val data = bytes.copyOfRange(offset, offset + size)
        if (data.size >= 8 && data[0] == 0x89.toByte() && data[1] == 'P'.code.toByte()) {
            return BitmapFactory.decodeByteArray(data, 0, data.size)
        }
        decodeIcoBmp(data)
    } catch (_: Exception) {
        null
    }
}

private fun decodeIcoBmp(data: ByteArray): Bitmap? {
    if (data.size < 40) return null
    fun u16(offset: Int): Int =
        (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
    fun i32(offset: Int): Int =
        (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8) or
            ((data[offset + 2].toInt() and 0xFF) shl 16) or
            ((data[offset + 3].toInt() and 0xFF) shl 24)
    val headerSize = i32(0)
    val width = i32(4)
    val height = abs(i32(8)) / 2
    val bitCount = u16(14)
    if (width <= 0 || height <= 0 || bitCount != 32) return null
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(width * height)
    var source = headerSize
    for (row in height - 1 downTo 0) {
        for (x in 0 until width) {
            if (source + 4 > data.size) return null
            val b = data[source].toInt() and 0xFF
            val g = data[source + 1].toInt() and 0xFF
            val r = data[source + 2].toInt() and 0xFF
            val a = data[source + 3].toInt() and 0xFF
            pixels[row * width + x] = Color.argb(a, r, g, b)
            source += 4
        }
    }
    bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
    return bitmap
}

fun encodeIco(source: Bitmap): ByteArray {
    val sizes = listOf(16, 32, 48, 64, 128, 256)
    val images = sizes.map { size ->
        val scaled = Bitmap.createScaledBitmap(source, size, size, true)
        val output = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.PNG, 100, output)
        size to output.toByteArray()
    }
    val output = ByteArrayOutputStream()
    fun writeU16(value: Int) {
        output.write(value and 0xFF)
        output.write((value shr 8) and 0xFF)
    }
    fun writeU32(value: Int) {
        output.write(value and 0xFF)
        output.write((value shr 8) and 0xFF)
        output.write((value shr 16) and 0xFF)
        output.write((value shr 24) and 0xFF)
    }
    writeU16(0)
    writeU16(1)
    writeU16(images.size)
    var offset = 6 + images.size * 16
    images.forEach { (size, data) ->
        output.write(if (size == 256) 0 else size)
        output.write(if (size == 256) 0 else size)
        output.write(0)
        output.write(0)
        writeU16(1)
        writeU16(32)
        writeU32(data.size)
        writeU32(offset)
        offset += data.size
    }
    images.forEach { (_, data) -> output.write(data) }
    return output.toByteArray()
}
