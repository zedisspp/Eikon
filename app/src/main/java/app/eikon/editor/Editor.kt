package app.eikon.editor

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Pool compartilhado para loops de pixel (ajustes e blend). Sem isso,
// recompor dezenas de camadas com ajustes roda num núcleo só e o canvas
// demora a refletir mudanças.
private val pixelPool: java.util.concurrent.ExecutorService =
    java.util.concurrent.Executors.newFixedThreadPool(
        maxOf(2, minOf(8, Runtime.getRuntime().availableProcessors()))
    ) { runnable ->
        Thread(runnable, "touch-pixels").apply { isDaemon = true }
    }

fun parallelPixels(count: Int, block: (Int) -> Unit) {
    if (count < 120_000) {
        for (i in 0 until count) block(i)
        return
    }
    val threads = maxOf(2, minOf(8,
        Runtime.getRuntime().availableProcessors()))
    val chunk = (count + threads - 1) / threads
    val futures = (0 until threads).map { t ->
        pixelPool.submit {
            val start = t * chunk
            val end = minOf(count, start + chunk)
            for (i in start until end) block(i)
        }
    }
    futures.forEach { it.get() }
}

enum class Tool {
    MOVER, SELECAO, LACO, VARINHA, CORTAR, CONTA_GOTAS, PINCEL, CLONE,
    BORRACHA, PREENCHER, GRADIENTE, BORRAO, TEXTO, FORMA, TRANSFORMAR, NAVEGAR,
    POLIGONO, CANETA, CORRECAO, DEFORMAR
}

enum class ShapeKind { LINHA, RETANGULO, ELIPSE, TRIANGULO, ESTRELA, HEXAGONO }

enum class GradientKind(val label: String) {
    LINEAR("Linear"), RADIAL("Radial"), ANGULAR("Angular"),
    REFLETIDO("Refletido"), DIAMANTE("Diamante")
}

data class GradientStop(var pos: Float, var color: Int, var alpha: Float = 1f)

enum class BlendKind(val label: String, val category: String) {
    NORMAL("Normal", "Básico"),
    MULTIPLY("Multiplicar", "Escurecer"),
    SCREEN("Tela", "Clarear"),
    OVERLAY("Sobrepor", "Contraste"),
    DARKEN("Escurecer", "Escurecer"),
    DARKER_COLOR("Cor mais escura", "Escurecer"),
    LIGHTEN("Clarear", "Clarear"),
    LIGHTER_COLOR("Cor mais clara", "Clarear"),
    ADD("Adicionar", "Clarear"),
    DISSOLVE("Dissolver", "Básico"),
    COLOR_BURN("Subexposição de cor", "Escurecer"),
    LINEAR_BURN("Subexposição linear", "Escurecer"),
    COLOR_DODGE("Superexposição de cor", "Clarear"),
    SOFT_LIGHT("Luz suave", "Contraste"),
    HARD_LIGHT("Luz forte", "Contraste"),
    VIVID_LIGHT("Luz vívida", "Contraste"),
    LINEAR_LIGHT("Luz linear", "Contraste"),
    PIN_LIGHT("Luz de ponto", "Contraste"),
    HARD_MIX("Mistura definida", "Contraste"),
    DIFFERENCE("Diferença", "Inversão"),
    EXCLUSION("Exclusão", "Inversão"),
    SUBTRACT("Subtrair", "Inversão"),
    DIVIDE("Dividir", "Inversão"),
    HUE("Matiz", "Componentes"),
    SATURATION("Saturação", "Componentes"),
    COLOR("Cor", "Componentes"),
    LUMINOSITY("Luminosidade", "Componentes");

    internal val mode: PorterDuff.Mode
        get() = when (this) {
            NORMAL -> PorterDuff.Mode.SRC_OVER
            MULTIPLY -> PorterDuff.Mode.MULTIPLY
            SCREEN -> PorterDuff.Mode.SCREEN
            OVERLAY -> PorterDuff.Mode.OVERLAY
            DARKEN -> PorterDuff.Mode.DARKEN
            LIGHTEN -> PorterDuff.Mode.LIGHTEN
            ADD -> PorterDuff.Mode.ADD
            else -> PorterDuff.Mode.SRC_OVER
        }

    val isCustom: Boolean
        get() = this != NORMAL
}

private fun blendChannel(kind: BlendKind, b: Float, s: Float): Float {
    fun burn(base: Float, src: Float): Float =
        if (src <= 0f) 0f else 1f - ((1f - base) / src).coerceIn(0f, 1f)
    fun dodge(base: Float, src: Float): Float =
        if (src >= 1f) 1f else (base / (1f - src)).coerceIn(0f, 1f)
    return when (kind) {
        BlendKind.MULTIPLY -> b * s
        BlendKind.SCREEN -> 1f - (1f - b) * (1f - s)
        BlendKind.OVERLAY -> if (b <= 0.5f) 2f * b * s
        else 1f - 2f * (1f - b) * (1f - s)
        BlendKind.DARKEN -> min(b, s)
        BlendKind.LIGHTEN -> max(b, s)
        BlendKind.ADD -> (b + s).coerceIn(0f, 1f)
        BlendKind.COLOR_BURN -> burn(b, s)
        BlendKind.LINEAR_BURN -> (b + s - 1f).coerceIn(0f, 1f)
        BlendKind.COLOR_DODGE -> dodge(b, s)
        BlendKind.SOFT_LIGHT -> if (s <= 0.5f) {
            b - (1f - 2f * s) * b * (1f - b)
        } else {
            val d = if (b <= 0.25f) ((16f * b - 12f) * b + 4f) * b else kotlin.math.sqrt(b)
            b + (2f * s - 1f) * (d - b)
        }
        BlendKind.HARD_LIGHT -> if (s <= 0.5f) 2f * b * s
        else 1f - 2f * (1f - b) * (1f - s)
        BlendKind.VIVID_LIGHT -> if (s <= 0.5f) burn(b, 2f * s) else dodge(b, 2f * (s - 0.5f))
        BlendKind.LINEAR_LIGHT -> (b + 2f * s - 1f).coerceIn(0f, 1f)
        BlendKind.PIN_LIGHT -> if (s <= 0.5f) min(b, 2f * s) else max(b, 2f * (s - 0.5f))
        BlendKind.HARD_MIX -> {
            val vivid = if (s <= 0.5f) burn(b, 2f * s) else dodge(b, 2f * (s - 0.5f))
            if (vivid < 0.5f) 0f else 1f
        }
        BlendKind.DIFFERENCE -> abs(b - s)
        BlendKind.EXCLUSION -> b + s - 2f * b * s
        BlendKind.SUBTRACT -> (b - s).coerceIn(0f, 1f)
        BlendKind.DIVIDE -> if (s <= 0f) 1f else (b / s).coerceIn(0f, 1f)
        else -> s
    }.coerceIn(0f, 1f)
}

private fun lumOf(r: Float, g: Float, b: Float): Float = 0.3f * r + 0.59f * g + 0.11f * b

private fun clipColor(c: FloatArray): FloatArray {
    val lum = lumOf(c[0], c[1], c[2])
    val mn = min(c[0], min(c[1], c[2]))
    val mx = max(c[0], max(c[1], c[2]))
    val out = c.copyOf()
    if (mn < 0f) {
        for (i in 0..2) out[i] = lum + (out[i] - lum) * lum / (lum - mn)
    }
    if (mx > 1f) {
        for (i in 0..2) out[i] = lum + (out[i] - lum) * (1f - lum) / (mx - lum)
    }
    return out
}

private fun setLum(c: FloatArray, lum: Float): FloatArray {
    val d = lum - lumOf(c[0], c[1], c[2])
    return clipColor(floatArrayOf(c[0] + d, c[1] + d, c[2] + d))
}

private fun satOf(c: FloatArray): Float =
    max(c[0], max(c[1], c[2])) - min(c[0], min(c[1], c[2]))

private fun setSat(c: FloatArray, sat: Float): FloatArray {
    val order = intArrayOf(0, 1, 2).sortedBy { c[it] }
    val out = FloatArray(3)
    val lo = order[0]
    val mid = order[1]
    val hi = order[2]
    if (c[hi] > c[lo]) {
        out[mid] = (c[mid] - c[lo]) * sat / (c[hi] - c[lo])
        out[hi] = sat
    } else {
        out[mid] = 0f
        out[hi] = 0f
    }
    out[lo] = 0f
    return out
}

private fun blendColor(kind: BlendKind, back: Int, src: Int): FloatArray {
    val b = floatArrayOf(
        Color.red(back) / 255f, Color.green(back) / 255f, Color.blue(back) / 255f
    )
    val s = floatArrayOf(
        Color.red(src) / 255f, Color.green(src) / 255f, Color.blue(src) / 255f
    )
    return when (kind) {
        BlendKind.HUE -> setLum(setSat(s, satOf(b)), lumOf(b[0], b[1], b[2]))
        BlendKind.SATURATION -> setLum(setSat(b, satOf(s)), lumOf(b[0], b[1], b[2]))
        BlendKind.COLOR -> setLum(s, lumOf(b[0], b[1], b[2]))
        BlendKind.LUMINOSITY -> setLum(b, lumOf(s[0], s[1], s[2]))
        BlendKind.DARKER_COLOR ->
            if (s[0] + s[1] + s[2] < b[0] + b[1] + b[2]) s else b
        BlendKind.LIGHTER_COLOR ->
            if (s[0] + s[1] + s[2] > b[0] + b[1] + b[2]) s else b
        else -> FloatArray(3) { blendChannel(kind, b[it], s[it]) }
    }
}

fun blendBitmaps(backdrop: Bitmap, source: Bitmap, kind: BlendKind, opacity: Float) {
    val w = backdrop.width
    val h = backdrop.height
    val srcScaled = if (source.width == w && source.height == h) source
    else Bitmap.createScaledBitmap(source, w, h, true)
    val op = opacity.coerceIn(0f, 1f)
    val stripRows = maxOf(1, minOf(h, 2_000_000 / maxOf(1, w)))
    val backPixels = IntArray(w * stripRows)
    val srcPixels = IntArray(w * stripRows)
    var y0 = 0
    while (y0 < h) {
        val rows = minOf(stripRows, h - y0)
        backdrop.getPixels(backPixels, 0, w, 0, y0, w, rows)
        srcScaled.getPixels(srcPixels, 0, w, 0, y0, w, rows)
        val count = w * rows
        parallelPixels(count) { j ->
            val i = y0 * w + j
            val back = backPixels[j]
            val src = srcPixels[j]
            val srcA = Color.alpha(src) / 255f * op
            if (srcA <= 0f) return@parallelPixels
            val backA = Color.alpha(back) / 255f
            if (kind == BlendKind.DISSOLVE) {
                var hash = (i * 2654435761L) xor (i.toLong() shl 13)
                hash = hash xor (hash shr 16)
                val threshold = (hash and 0xFFFF) / 65535f
                if (threshold < srcA) {
                    backPixels[j] = Color.argb(
                        255, Color.red(src), Color.green(src), Color.blue(src)
                    )
                }
                return@parallelPixels
            }
            val blended = blendColor(kind, back, src)
            val outA = srcA + backA - srcA * backA
            if (outA <= 0f) {
                backPixels[j] = Color.TRANSPARENT
                return@parallelPixels
            }
            val srcRgb = floatArrayOf(
                Color.red(src) / 255f, Color.green(src) / 255f, Color.blue(src) / 255f
            )
            val backRgb = floatArrayOf(
                Color.red(back) / 255f, Color.green(back) / 255f, Color.blue(back) / 255f
            )
            val out = IntArray(3) { channel ->
                val value = (
                    srcA * (1f - backA) * srcRgb[channel] +
                        srcA * backA * blended[channel] +
                        (1f - srcA) * backA * backRgb[channel]
                    ) / outA
                (value.coerceIn(0f, 1f) * 255).roundToInt()
            }
            backPixels[j] = Color.argb((outA * 255).roundToInt(), out[0], out[1], out[2])
        }
        backdrop.setPixels(backPixels, 0, w, 0, y0, w, rows)
        y0 += rows
    }
    if (srcScaled !== source) srcScaled.recycle()
}

data class TextInfo(
    var text: String,
    var sizePx: Float,
    var bold: Boolean,
    var italic: Boolean,
    var color: Int,
    var x: Float,
    var y: Float,
    var fontName: String = "",
    var align: Int = 1,
    var letterSpacing: Float = 0f,
    var lineHeight: Float = 1.25f,
    var strokeWidth: Float = 0f,
    var strokeColor: Int = Color.BLACK,
    var shadow: Boolean = false,
    var rotation: Float = 0f,
    var curve: Float = 0f,
    var scaleX: Float = 100f,
    var scaleY: Float = 100f,
    var flipH: Boolean = false,
    var flipV: Boolean = false,
    var perspX: Float = 0f,
    var perspY: Float = 0f,
    var warpX: Float = 0f,
    var warpY: Float = 0f
)

object FontRegistry {
    val typefaces = mutableMapOf<String, Typeface>()

    var names by mutableStateOf<List<String>>(emptyList())
        private set

    var recentlyImported by mutableStateOf<List<String>>(emptyList())
        private set

    fun register(name: String, typeface: Typeface, recent: Boolean = false) {
        typefaces[name] = typeface
        if (name !in names) {
            names = (names + name).sortedBy { it.lowercase() }
        }
        if (recent) {
            recentlyImported = (listOf(name) + recentlyImported)
                .distinct()
                .filter { it in names }
        }
    }

    fun replaceNames(loaded: List<String>) {
        names = loaded.distinct().sortedBy { it.lowercase() }
        recentlyImported = recentlyImported.filter { it in names }
    }

    fun markRecent(name: String) {
        val actual = names.firstOrNull { it.equals(name, ignoreCase = true) }
            ?: return
        recentlyImported = (listOf(actual) + recentlyImported).distinct()
    }

    fun orderedNames(): List<String> =
        recentlyImported + names.filter { it !in recentlyImported }

    fun get(name: String): Typeface? = typefaces[name]

    fun remove(name: String) {
        typefaces.remove(name)
        names = names - name
        recentlyImported = recentlyImported - name
    }

    fun clear() {
        typefaces.clear()
        names = emptyList()
        recentlyImported = emptyList()
    }
}

fun fontsDir(context: Context): File = File(context.filesDir, "fonts").apply { mkdirs() }

fun loadImportedFonts(context: Context): List<String> {
    val dir = fontsDir(context)
    val names = mutableListOf<String>()
    dir.listFiles()?.sortedBy { it.name }?.forEach { file ->
        val lower = file.name.lowercase()
        if (isFontFileName(lower)) {
            try {
                val typeface = Typeface.createFromFile(file)
                val display = file.nameWithoutExtension
                FontRegistry.register(display, typeface)
                names.add(display)
            } catch (_: Throwable) { }
        }
    }
    FontRegistry.replaceNames(names)
    return FontRegistry.names
}

fun importFont(context: Context, uri: Uri, displayName: String): String? {
    return try {
        val safe = sanitizeFileName(displayName.substringBeforeLast('.'), "Fonte")
        val extension = if (displayName.lowercase().endsWith(".otf")) "otf" else "ttf"
        val file = File(fontsDir(context), "$safe.$extension")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(file).use { output -> input.copyTo(output) }
        } ?: return null
        val typeface = Typeface.createFromFile(file)
        FontRegistry.register(safe, typeface, recent = true)
        safe
    } catch (_: Exception) {
        null
    }
}

fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    } catch (_: Exception) {
        null
    }
}


fun isFontFileName(name: String): Boolean {
    val lower = name.lowercase()
    return lower.endsWith(".ttf") || lower.endsWith(".otf") ||
        lower.endsWith(".ttc") || lower.endsWith(".woff") || lower.endsWith(".woff2")
}

private fun saveImportedFontBytes(
    context: Context, displayName: String, bytes: ByteArray
): String? {
    if (bytes.size < 4 || bytes.size > 32 * 1024 * 1024) return null
    val magic = String(bytes.copyOfRange(0, 4), Charsets.US_ASCII)
    val validMagic = magic == "OTTO" || magic == "true" || magic == "ttcf" ||
        magic == "wOFF" || magic == "wOF2" ||
        (bytes[0].toInt() == 0 && bytes[1].toInt() == 1 &&
            bytes[2].toInt() == 0 && bytes[3].toInt() == 0)
    if (!validMagic) return null
    val safe = sanitizeFileName(displayName.substringBeforeLast('.'), "Fonte")
    val extension = displayName.substringAfterLast('.', "ttf").lowercase()
        .takeIf { it in listOf("ttf", "otf", "ttc", "woff", "woff2") } ?: "ttf"
    val file = File(fontsDir(context), "$safe.$extension")
    return try {
        file.writeBytes(bytes)
        val typeface = Typeface.createFromFile(file)
        FontRegistry.register(safe, typeface, recent = true)
        safe
    } catch (_: Exception) {
        file.delete()
        null
    }
}

fun importFonts(
    context: Context, uris: List<Uri>
): Pair<List<String>, Int> {
    val imported = mutableListOf<String>()
    var skipped = 0
    val seen = loadImportedFonts(context).map { it.lowercase() }.toMutableSet()
    fun handle(displayName: String, bytes: ByteArray) {
        val base = sanitizeFileName(
            displayName.substringBeforeLast('.'), "Fonte"
        ).lowercase()
        if (base in seen) {
            FontRegistry.markRecent(base)
            skipped++
            return
        }
        val saved = saveImportedFontBytes(context, displayName, bytes)
        if (saved != null) {
            imported.add(saved)
            seen.add(saved.lowercase())
        } else skipped++
    }
    fun readLimited(input: java.io.InputStream, limit: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (out.size() + read > limit) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
    uris.forEach { uri ->
        val name = queryDisplayName(context, uri) ?: "Fonte.ttf"
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use {
                readLimited(it, 64 * 1024 * 1024)
            }
            if (bytes == null) {
                skipped++
                return@forEach
            }
            if (name.lowercase().endsWith(".zip") ||
                (bytes.size > 4 && bytes[0].toInt() == 0x50 && bytes[1].toInt() == 0x4B)
            ) {
                java.util.zip.ZipInputStream(bytes.inputStream()).use { zip ->
                    var entry = zip.nextEntry
                    var foundAny = false
                    var entries = 0
                    while (entry != null && entries < 200) {
                        entries++
                        if (!entry.isDirectory && isFontFileName(entry.name)) {
                            foundAny = true
                            val fontBytes = readLimited(zip, 32 * 1024 * 1024)
                            if (fontBytes != null) {
                                handle(
                                    entry.name.substringAfterLast('/'),
                                    fontBytes
                                )
                            } else skipped++
                        }
                        entry = zip.nextEntry
                    }
                    if (!foundAny) skipped++
                }
            } else if (isFontFileName(name)) {
                handle(name, bytes)
            } else skipped++
        } catch (_: Throwable) {
            skipped++
        }
    }
    return imported to skipped
}

fun deleteAllImportedFonts(context: Context) {
    fontsDir(context).listFiles()?.forEach { it.delete() }
    FontRegistry.clear()
}

fun deleteImportedFont(context: Context, name: String) {
    fontsDir(context).listFiles()
        ?.filter { it.nameWithoutExtension == name }
        ?.forEach { it.delete() }
    FontRegistry.remove(name)
}

fun exportFontsZip(context: Context, names: List<String>?): ByteArray? {
    val files = fontsDir(context).listFiles()?.filter {
        isFontFileName(it.name) &&
            (names == null || it.nameWithoutExtension in names)
    }?.sortedBy { it.name } ?: return null
    if (files.isEmpty()) return null
    val stream = java.io.ByteArrayOutputStream()
    java.util.zip.ZipOutputStream(stream).use { zip ->
        files.forEach { file ->
            zip.putNextEntry(java.util.zip.ZipEntry(file.name))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
    return stream.toByteArray()
}

fun shareFontsZip(context: Context, names: List<String>?): Boolean {
    return try {
        val bytes = exportFontsZip(context, names) ?: return false
        val dir = File(context.cacheDir, "shared/fonts").apply { mkdirs() }
        val file = File(dir, "touch-studio-fontes.zip")
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(
            context, "app.eikon.editor.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, tr("Compartilhar fontes")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    } catch (_: Exception) {
        false
    }
}

object PerfMode {
    var lite by mutableStateOf(false)
    var undoHistorySteps by mutableIntStateOf(100)
    val undoBudgetBytes: Long
        get() = when {
            lite -> 96L * 1024 * 1024
            undoHistorySteps <= 50 -> 160L * 1024 * 1024
            undoHistorySteps <= 100 -> 256L * 1024 * 1024
            else -> 384L * 1024 * 1024
        }
    val undoMaxSteps: Int
        get() = if (lite) {
            minOf(50, undoHistorySteps.coerceIn(20, 200))
        } else {
            undoHistorySteps.coerceIn(20, 200)
        }
    val layerCacheBytes: Long get() = if (lite) 24L * 1024 * 1024 else 64L * 1024 * 1024
    val layerCacheEntries: Int get() = if (lite) 8 else 24
    val previewLimit: Int get() = if (lite) 720 else 1600
    val layerThumbMaxSide: Int get() = if (lite) 96 else 160
    val projectThumbTarget: Int get() = if (lite) 192 else 360
    val photoMaxDim: Int get() = if (lite) 1280 else 2048
    fun psdBudgets(): List<Double> = if (lite) {
        listOf(12_000_000.0, 6_000_000.0, 3_000_000.0, 1_500_000.0)
    } else {
        listOf(64_000_000.0, 32_000_000.0, 12_000_000.0, 4_000_000.0)
    }
}

data class LayerEffects(
    var strokeOn: Boolean = false,
    var strokeSize: Float = 6f,
    var strokeColor: Int = Color.BLACK,
    var strokePos: Int = 2,
    var shadowOn: Boolean = false,
    var shadowX: Float = 10f,
    var shadowY: Float = 10f,
    var shadowBlur: Float = 14f,
    var shadowOpacity: Float = 0.55f,
    var shadowColor: Int = Color.BLACK,
    var innerShadowOn: Boolean = false,
    var innerShadowBlur: Float = 14f,
    var outerGlowOn: Boolean = false,
    var glowSize: Float = 18f,
    var glowColor: Int = Color.rgb(111, 168, 220),
    var innerGlowOn: Boolean = false,
    var bevelOn: Boolean = false,
    var bevelSize: Float = 10f,
    var colorOverlayOn: Boolean = false,
    var overlayColor: Int = Color.rgb(43, 127, 255),
    var overlayOpacity: Float = 0.6f,
    var gradientOn: Boolean = false,
    var gradientColor: Int = Color.rgb(255, 140, 66),
    var extrusionOn: Boolean = false,
    var extrusionDepth: Float = 12f,
    var extrusionAngle: Float = 45f,
    var overlayBlend: BlendKind = BlendKind.NORMAL,
    var gradientColor2: Int = Color.rgb(43, 127, 255),
    var gradientOpacity: Float = 0.8f,
    var strokeOpacity: Float = 1f,
    var gradientBlend: BlendKind = BlendKind.NORMAL,
    var gradientAngle: Float = -45f,
    var gradientReverse: Boolean = false,
    var gradientScale: Float = 1f,
    var gradientStop0: Float = 0f,
    var gradientStop1: Float = 1f,
    var gradientAlpha0: Float = 1f,
    var gradientAlpha1: Float = 1f,
    var satinOn: Boolean = false,
    var satinSize: Float = 18f,
    var satinOpacity: Float = 0.5f,
    var patternOn: Boolean = false,
    var patternScale: Float = 24f,
    var patternOpacity: Float = 0.35f,
    var gridOn: Boolean = false,
    var gridCell: Float = 28f,
    var gridLine: Float = 3f,
    var gridColor: Int = Color.WHITE,
    var gridOpacity: Float = 0.85f,
    var gridAngle: Float = 0f,
    // Photoshop layer-effect details (lfx2). Sentinel defaults keep the
    // in-app effect presets behaving as before; PSD import fills these
    // from the descriptor so color/opacity/blend are never guessed.
    var innerGlowColor: Int = 0,
    var innerGlowOpacity: Float = -1f,
    var innerGlowSize: Float = 0f,
    var innerGlowChoke: Float = 0f,
    var innerGlowBlend: BlendKind = BlendKind.NORMAL,
    var innerGlowCenter: Boolean = false,
    var outerGlowOpacity: Float = -1f,
    var outerGlowBlend: BlendKind = BlendKind.NORMAL,
    var outerGlowChoke: Float = 0f,
    var bevelHighlightColor: Int = Color.WHITE,
    var bevelHighlightOpacity: Float = 0.9f,
    var bevelHighlightBlend: BlendKind = BlendKind.SCREEN,
    var bevelShadowColor: Int = Color.BLACK,
    var bevelShadowOpacity: Float = 0.9f,
    var bevelShadowBlend: BlendKind = BlendKind.MULTIPLY,
    var bevelAngle: Float = 120f,
    var innerShadowColor: Int = Color.BLACK,
    var innerShadowOpacity: Float = -1f,
    var innerShadowX: Float = 6f,
    var innerShadowY: Float = 6f,
    var innerShadowBlend: BlendKind = BlendKind.NORMAL,
    var innerShadowChoke: Float = 0f,
    // Bevel & Emboss (Photoshop "Chanfro e entalhe"). Style:
    // 0 outer bevel, 1 inner bevel, 2 emboss, 3 pillow emboss.
    // Technique: 0 smooth, 1 chisel hard, 2 chisel soft.
    // Direction: 0 up, 1 down. Gloss contour: 0 linear, 1 ring,
    // 2 cone, 3 cove.
    var bevelStyle: Int = 1,
    var bevelTechnique: Int = 0,
    var bevelDepth: Float = 180f,
    var bevelDirection: Int = 0,
    var bevelSoften: Float = 0f,
    var bevelAltitude: Float = 30f,
    var bevelGlossContour: Int = 0,
    // 3D extrusion: material 0 matte, 1 metal, 2 gloss,
    // 3 plastic, 4 gold. Side color 0 = automatic shading.
    var extrusionMaterial: Int = 0,
    var extrusionSideColor: Int = 0,
    var extrusionLightAngle: Float = 120f,
    var extrusionLight: Float = 0.7f,
    var extrusionGloss: Float = 0.35f,
    var extrusionTaper: Float = 0f
) {
    val anyOn: Boolean
        get() = strokeOn || shadowOn || innerShadowOn || outerGlowOn ||
            innerGlowOn || bevelOn || colorOverlayOn || gradientOn || extrusionOn || satinOn || patternOn || gridOn
}

enum class AdjustmentKind(val label: String) {
    BRIGHTNESS_CONTRAST("Brilho/Contraste"),
    HUE_SATURATION("Matiz/Saturação"),
    LEVELS("Níveis"),
    CURVES("Curvas"),
    COLOR_BALANCE("Equilíbrio de cores"),
    GRADIENT_MAP("Mapa de degradê"),
    INVERT("Inverter"),
    POSTERIZE("Posterizar"),
    THRESHOLD("Limiar"),
    BLACK_WHITE("Preto e branco"),
    SELECTIVE_COLOR("Cor seletiva"),
    CHANNEL_MIXER("Misturador de canais"),
    PHOTO_FILTER("Filtro de foto"),
    EXPOSURE("Exposição"),
    VIBRANCE("Vibração"),
    COLOR_LOOKUP("Consulta de cores")
}

class AdjustmentData(
    val kind: AdjustmentKind,
    params: List<Float> = listOf(0f, 0f, 0f)
) {
    val params: SnapshotStateList<Float> =
        mutableStateListOf<Float>().apply { addAll(params) }
    fun copy(): AdjustmentData = AdjustmentData(kind, params.toList())
}

data class ShapeInfo(
    var kind: ShapeKind,
    var x1: Float, var y1: Float, var x2: Float, var y2: Float,
    var filled: Boolean, var strokeWidth: Float, var color: Int
)

data class VectorInfo(
    val anchors: List<PenAnchor>,
    var closed: Boolean,
    var filled: Boolean,
    var strokeWidth: Float,
    var color: Int
)

private var nextLayerId = 1
fun freshLayerId(): Int = nextLayerId++

class Layer(
    var name: String,
    var bitmap: Bitmap,
    visible: Boolean = true,
    opacity: Float = 1f,
    blend: BlendKind = BlendKind.NORMAL,
    mask: Bitmap? = null,
    var textInfo: TextInfo? = null,
    locked: Boolean = false,
    clipped: Boolean = false,
    var effects: LayerEffects = LayerEffects(),
    var smartSource: Bitmap? = null,
    var smartMatrix: FloatArray? = null,
    var svgSource: String? = null,
    var adjustment: AdjustmentData? = null,
    var isGroup: Boolean = false,
    var groupId: Int = 0,
    var groupExpanded: Boolean = true,
    var id: Int = freshLayerId(),
    var shapeInfo: ShapeInfo? = null,
    var vectorInfo: VectorInfo? = null,
    var cloneOfId: Int = 0,
    var maskDensity: Float = 1f,
    var maskFeather: Float = 0f,
    var maskEdgeContrast: Float = 0f,
    var overflowSource: Bitmap? = null,
    var overflowMatrix: FloatArray? = null,
    var overflowHash: Int = 0,
    var parentGroupId: Int = 0,
    var groupPassThrough: Boolean = false,
    var blendIf: FloatArray? = null,
    var fillOpacity: Float = 1f,
    var isPsdFallback: Boolean = false,
    var effectsAlphaFromMask: Boolean = false,
    var smartFilterName: String? = null,
    var smartFilterParams: FloatArray? = null,
    var smartFilterSource: Bitmap? = null
) {
    var visible by mutableStateOf(visible)
    var opacity by mutableStateOf(opacity)
    var blend by mutableStateOf(blend)
    var mask by mutableStateOf(mask)
    var locked by mutableStateOf(locked)
    var clipped by mutableStateOf(clipped)

    fun copy(): Layer = Layer(
        name,
        bitmap.copy(Bitmap.Config.ARGB_8888, true),
        visible,
        opacity,
        blend,
        mask?.copy(Bitmap.Config.ARGB_8888, true),
        textInfo?.copy(),
        locked,
        clipped,
        effects.copy(),
        smartSource?.copy(Bitmap.Config.ARGB_8888, true),
        smartMatrix?.copyOf(),
        svgSource,
        adjustment?.copy(),
        isGroup,
        groupId,
        groupExpanded,
        id,
        shapeInfo?.copy(),
        vectorInfo?.let { v -> v.copy(anchors = v.anchors.map { it.copy() }) },
        cloneOfId, maskDensity, maskFeather, maskEdgeContrast,
        overflowSource?.copy(Bitmap.Config.ARGB_8888, true),
        overflowMatrix?.copyOf(), overflowHash,
        parentGroupId, groupPassThrough, blendIf?.copyOf(), fillOpacity,
        isPsdFallback, effectsAlphaFromMask, smartFilterName,
        smartFilterParams?.copyOf(),
        smartFilterSource?.copy(Bitmap.Config.ARGB_8888, true)
    )

    // Shares bitmaps with the original (undo snapshots). Pixel edits go
    // through ensureWritable first, which clones on write, so a shared
    // snapshot bitmap is never mutated in place.
    fun shallowCopy(): Layer = Layer(
        name, bitmap, visible, opacity, blend, mask,
        textInfo?.copy(), locked, clipped, effects.copy(),
        smartSource, smartMatrix?.copyOf(), svgSource,
        adjustment?.copy(), isGroup, groupId, groupExpanded, id,
        shapeInfo?.copy(),
        vectorInfo?.let { v -> v.copy(anchors = v.anchors.map { it.copy() }) },
        cloneOfId, maskDensity, maskFeather, maskEdgeContrast,
        overflowSource, overflowMatrix?.copyOf(), overflowHash,
        parentGroupId, groupPassThrough, blendIf?.copyOf(), fillOpacity,
        isPsdFallback, effectsAlphaFromMask, smartFilterName,
        smartFilterParams?.copyOf(), smartFilterSource
    )
}

data class Snapshot(
    val label: String,
    val w: Int,
    val h: Int,
    val dpi: Int = 72,
    val layers: List<Layer>,
    val active: Int,
    val selection: Bitmap?
)

data class PenAnchor(
    var x: Float,
    var y: Float,
    var outX: Float = x,
    var outY: Float = y,
    var inX: Float = x,
    var inY: Float = y
)

class ColorPalette(
    name: String,
    colors: List<Int>,
    val predefined: Boolean = false
) {
    var name by mutableStateOf(name)
    val colors: SnapshotStateList<Int> = mutableStateListOf<Int>().apply { addAll(colors) }
}

fun defaultPalettes(): List<ColorPalette> = listOf(
    ColorPalette(
        "Material",
        listOf(
            0xFF000000, 0xFF424242, 0xFF757575, 0xFFBDBDBD, 0xFFFFFFFF, 0xFFFFEBEE,
            0xFFF44336, 0xFFE91E63, 0xFF9C27B0, 0xFF673AB7, 0xFF3F51B5, 0xFF2196F3,
            0xFF03A9F4, 0xFF00BCD4, 0xFF009688, 0xFF4CAF50, 0xFF8BC34A, 0xFFCDDC39,
            0xFFFFEB3B, 0xFFFFC107, 0xFFFF9800, 0xFFFF5722, 0xFF795548, 0xFF607D8B
        ).map { it.toInt() }, predefined = true
    ),
    ColorPalette(
        "Pastel",
        listOf(
            0xFFFFC8DD, 0xFFFFAFCC, 0xFFBDE0FE, 0xFFA2D2FF, 0xFFCDB4DB, 0xFFFFCDB2,
            0xFFB9FBC0, 0xFFFDFFB6, 0xFFCAFFBF, 0xFF9BF6FF, 0xFFA0C4FF, 0xFFFFC6FF
        ).map { it.toInt() }, predefined = true
    ),
    ColorPalette(
        "Terra",
        listOf(
            0xFF582F0E, 0xFF7F4F24, 0xFF936639, 0xFFA68A64, 0xFFB6AD90, 0xFFC2C5AA,
            0xFFA4AC86, 0xFF656D4A, 0xFF414833, 0xFF333D29, 0xFFEDE0D4, 0xFFDDB892
        ).map { it.toInt() }, predefined = true
    )
)

class EditorState {
    var docW by mutableIntStateOf(1080)
    var docH by mutableIntStateOf(1080)
    val layers: SnapshotStateList<Layer> = mutableStateListOf()

    fun layersSnapshot(): List<Layer> {
        repeat(8) {
            try {
                return ArrayList(layers)
            } catch (_: ConcurrentModificationException) {
            }
        }
        val out = mutableListOf<Layer>()
        var i = 0
        while (i < layers.size) {
            try { out.add(layers[i]) } catch (_: Exception) { break }
            i++
        }
        return out
    }
    var activeIndex by mutableIntStateOf(0)
    var tick by mutableIntStateOf(0)
    var textPreviewTick by mutableIntStateOf(0)
    var textTransforming by mutableStateOf(false)
    var tool by mutableStateOf(Tool.PINCEL)
    var colorFg by mutableIntStateOf(Color.rgb(43, 127, 255))
    var colorBg by mutableIntStateOf(Color.WHITE)
    var editingFg by mutableStateOf(true)
    var brushSize by mutableFloatStateOf(34f)
    var brushOpacity by mutableFloatStateOf(1f)
    var brushHardness by mutableFloatStateOf(0.8f)
    var brushFlow by mutableFloatStateOf(1f)
    var shapeKind by mutableStateOf(ShapeKind.RETANGULO)
    var shapeFilled by mutableStateOf(false)
    var shapeLockAspect by mutableStateOf(true)
    var shapeFromCenter by mutableStateOf(false)
    var shapeWidth by mutableIntStateOf(0)
    var shapeHeight by mutableIntStateOf(0)
    var gradientKind by mutableStateOf(GradientKind.LINEAR)
    val gradientStops: SnapshotStateList<GradientStop> = mutableStateListOf(
        GradientStop(0f, Color.rgb(43, 127, 255)),
        GradientStop(1f, Color.WHITE)
    )
    var gradientReverse by mutableStateOf(false)
    var gradientMidpoint by mutableFloatStateOf(0.5f)
    var gradientDither by mutableStateOf(false)

    fun applyGradientPreset(stops: List<GradientStop>) {
        gradientStops.clear()
        gradientStops.addAll(stops)
        refresh()
    }
    var zoom by mutableFloatStateOf(1f)
    var panX by mutableFloatStateOf(0f)
    var panY by mutableFloatStateOf(0f)
    var projectName by mutableStateOf("Sem título")
    var projectAuthor by mutableStateOf("")
    var projectCreated by mutableStateOf(0L)
    var projectFolder by mutableStateOf("")
    var showGrid by mutableStateOf(false)
    var showRulers by mutableStateOf(false)
    var guidesLocked by mutableStateOf(false)
    var guideColor by mutableIntStateOf(Color.rgb(0, 200, 220))
    val guidesX: SnapshotStateList<Float> = mutableStateListOf()
    val guidesY: SnapshotStateList<Float> = mutableStateListOf()
    var gridType by mutableIntStateOf(0)
    var gridCols by mutableIntStateOf(3)
    var gridRows by mutableIntStateOf(3)
    var gridGutter by mutableFloatStateOf(16f)
    var gridMargin by mutableFloatStateOf(24f)
    var snapEnabled by mutableStateOf(true)
    var gridSpacing by mutableFloatStateOf(64f)
    var gridColor by mutableIntStateOf(Color.rgb(0, 168, 200))
    var rulerUnit by mutableIntStateOf(0)
    var snapDistance by mutableFloatStateOf(12f)
    var snapGuideX by mutableStateOf<Float?>(null)
    var snapGuideY by mutableStateOf<Float?>(null)
    var alphaLock by mutableStateOf(false)
    var showTouchIndicator by mutableStateOf(false)
    var mouseEnabled by mutableStateOf(false)
    var mouseX by mutableFloatStateOf(0f)
    var mouseY by mutableFloatStateOf(0f)
    var mouseLeftDown by mutableStateOf(false)
    var mouseRightDown by mutableStateOf(false)
    val mousePoints: SnapshotStateList<Pair<Float, Float>> = mutableStateListOf()
    var mouseDragStart by mutableStateOf<Pair<Float, Float>?>(null)
    var mouseDragCurrent by mutableStateOf<Pair<Float, Float>?>(null)
    var autoSelectLayer by mutableStateOf(false)
    var showTransformControls by mutableStateOf(true)

    fun pickLayerAt(x: Int, y: Int): Int? {
        if (x !in 0 until docW || y !in 0 until docH) return null
        val snapshot = layersSnapshot()
        for (index in snapshot.indices.reversed()) {
            val layer = snapshot[index]
            if (!layer.visible || layer.locked || layer.isGroup ||
                layer.adjustment != null || layer.opacity < 0.05f
            ) continue
            val group = if (layer.groupId != 0) {
                snapshot.firstOrNull { it.isGroup && it.groupId == layer.groupId }
            } else null
            if (group != null && !group.visible) continue
            var best = 0
            val radius = 6
            var dy = -radius
            while (dy <= radius && best <= 24) {
                val py = y + dy
                if (py in 0 until docH && py < layer.bitmap.height) {
                    var dx = -radius
                    while (dx <= radius) {
                        val px = x + dx
                        if (px in 0 until docW && px < layer.bitmap.width) {
                            var alpha = Color.alpha(
                                layer.bitmap.getPixel(px, py)
                            )
                            val mask = layer.mask
                            if (mask != null && px < mask.width && py < mask.height) {
                                alpha = alpha * Color.alpha(
                                    mask.getPixel(px, py)
                                ) / 255
                            }
                            if (alpha > best) best = alpha
                            if (best > 24) break
                        }
                        dx += 3
                    }
                }
                dy += 3
            }
            if (best > 24) return index
        }
        return null
    }
    var selectionMode by mutableIntStateOf(0)
    val polygonPoints: SnapshotStateList<Pair<Float, Float>> = mutableStateListOf()
    val penAnchors: SnapshotStateList<PenAnchor> = mutableStateListOf()
    var penClosed by mutableStateOf(false)
    var editingVectorIndex by mutableIntStateOf(-1)
    var tolerance by mutableIntStateOf(32)
    var paintOnMask by mutableStateOf(false)
    var settingCloneSource by mutableStateOf(false)
    var cloneSource by mutableStateOf<Pair<Float, Float>?>(null)
    var hasSelection by mutableStateOf(false)
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)
    var isDirty by mutableStateOf(false)
    var canvasRotation by mutableFloatStateOf(0f)
    var zoomSmooth by mutableStateOf(true)
    var lowQualityPreview by mutableStateOf(false)
    var brushFadeStart by mutableFloatStateOf(0f)
    var brushTaper by mutableFloatStateOf(0.7f)
    var rememberBrushSettings by mutableStateOf(false)
    var brushPressureCurve by mutableFloatStateOf(1f)
    var brushFadeEnd by mutableFloatStateOf(0f)
    val recentColors: SnapshotStateList<Int> = mutableStateListOf()
    val palettes: SnapshotStateList<ColorPalette> =
        mutableStateListOf<ColorPalette>().apply { addAll(defaultPalettes()) }
    var sampleActiveLayerOnly by mutableStateOf(false)
    var brushSpacing by mutableFloatStateOf(0.25f)
    var brushSmoothing by mutableFloatStateOf(0.5f)
    var brushTexture by mutableFloatStateOf(0f)
    var brushPressureSim by mutableStateOf(false)
    var brushSymmetry by mutableIntStateOf(0)
    var symmetryAxisX by mutableFloatStateOf(0.5f)
    var symmetryAxisY by mutableFloatStateOf(0.5f)
    var symmetryRadialCount by mutableIntStateOf(6)
    var docDpi by mutableIntStateOf(72)
    var liquifyStrength by mutableFloatStateOf(0.6f)
    var stylusPressure by mutableFloatStateOf(0f)
    var useStylusPressure by mutableStateOf(true)
    var customBrushTip: Bitmap? = null
    val savedStyles: SnapshotStateList<Pair<String, LayerEffects>> =
        mutableStateListOf()
    val selectedLayerIndices: SnapshotStateList<Int> = mutableStateListOf()
    val historySnapshots: SnapshotStateList<Pair<String, Snapshot>> = mutableStateListOf()
    private var nextGroupId = 1

    fun reserveGroupIds(upTo: Int) {
        if (nextGroupId <= upTo) nextGroupId = upTo + 1
    }

    private var _selectionMask by mutableStateOf<Bitmap?>(null)
    val selectionMask: Bitmap? get() = _selectionMask

    val active: Layer? get() = layers.getOrNull(activeIndex)

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()
    val undoLabels: List<String> get() = undoStack.map { it.label }

    private var lastPushLabel: String? = null
    private var lastPushTargetId: Int = -1
    private var lastPushTime: Long = 0L
    private var clipboardBitmap: Bitmap? = null
    private var clipboardBounds: Rect? = null
    private var previewCache: Bitmap? = null
    private var previewCacheKey: List<Any?>? = null
    private var previewCacheOld: Bitmap? = null
    private var scaledPreviewCache: Bitmap? = null
    private var scaledPreviewCacheOld: Bitmap? = null
    private var scaledPreviewKey: List<Any?>? = null
    private var fallbackOpaqueSource: Bitmap? = null
    private var fallbackOpaqueBitmap: Bitmap? = null
    private var fallbackOpaqueTick: Int = -1

    // A camada de aparência original do PSD é a imagem final do arquivo.
    // Se ela está visível e é a camada visível mais alta, o resultado é
    // ela mesma: sem recompor dezenas de camadas (rápido) e sem nenhum
    // ajuste abaixo vazar por cima (fiel). Alfa parcial vindo de projeto
    // antigo é forçado opaco onde há pixel, para a reconstrução errada
    // não aparecer através dela.
    fun psdFallbackTopBitmap(): Bitmap? {
        val snapshot = layersSnapshot()
        val fallback = snapshot.lastOrNull {
            it.isPsdFallback && it.visible && !it.isGroup &&
                it.adjustment == null && it.opacity >= 0.999f &&
                it.blend == BlendKind.NORMAL && !it.clipped &&
                it.mask == null && it.groupId == 0
        } ?: return null
        val index = snapshot.indexOf(fallback)
        val anythingAbove = snapshot.drop(index + 1).any {
            it.visible && (it.adjustment != null || it.isGroup ||
                it.opacity > 0.001f)
        }
        if (anythingAbove) return null
        val src = fallback.bitmap
        if (src.isRecycled || src.width != docW || src.height != docH) {
            return null
        }
        val cached = fallbackOpaqueBitmap
        if (fallbackOpaqueSource === src && cached != null &&
            !cached.isRecycled && fallbackOpaqueTick == tick
        ) return cached
        val pixels = IntArray(docW * docH)
        src.getPixels(pixels, 0, docW, 0, 0, docW, docH)
        var changed = false
        for (i in pixels.indices) {
            val a = pixels[i] ushr 24
            if (a in 1..254) {
                pixels[i] = (0xFF shl 24) or (pixels[i] and 0xFFFFFF)
                changed = true
            }
        }
        val out = if (changed) {
            Bitmap.createBitmap(docW, docH, Bitmap.Config.ARGB_8888)
                .also { it.setPixels(pixels, 0, docW, 0, 0, docW, docH) }
        } else src
        fallbackOpaqueSource = src
        fallbackOpaqueBitmap = out
        fallbackOpaqueTick = tick
        return out
    }

    init { newDocument(1080, 1080, withWhiteBackground = true) }

    fun refresh() {
        if (layers.isNotEmpty() && activeIndex !in layers.indices) {
            activeIndex = activeIndex.coerceIn(0, layers.size - 1)
        }
        tick++
    }

    private fun insertIndex(): Int =
        (activeIndex + 1).coerceIn(0, layers.size)

    private fun inheritActiveGroup(layer: Layer): Layer {
        val current = layers.getOrNull(activeIndex)
        if (current != null) {
            layer.groupId = if (current.isGroup) {
                current.groupId
            } else {
                current.groupId
            }
        }
        return layer
    }

    // ---------- Histórico ----------

    // Bitmaps referenced by undo/redo snapshots. Identity set: a bitmap
    // here must never be mutated or recycled while a snapshot holds it.
    private val sharedBitmaps: MutableSet<Bitmap> =
        java.util.Collections.newSetFromMap(
            java.util.WeakHashMap<Bitmap, Boolean>()
        )

    private fun markShared(layers: List<Layer>) {
        synchronized(sharedBitmaps) {
            for (l in layers) {
                sharedBitmaps.add(l.bitmap)
                l.mask?.let { sharedBitmaps.add(it) }
                l.smartSource?.let { sharedBitmaps.add(it) }
                l.overflowSource?.let { sharedBitmaps.add(it) }
                l.smartFilterSource?.let { sharedBitmaps.add(it) }
            }
        }
    }

    // Copy-on-write: clone only this layer's bitmap/mask when a snapshot
    // shares them, right before pixels change. Structural ops (eye,
    // reorder, group) copy nothing at all.
    fun ensureWritable(layer: Layer) {
        val bitmapShared: Boolean
        val maskShared: Boolean
        synchronized(sharedBitmaps) {
            bitmapShared = layer.bitmap in sharedBitmaps
            maskShared = layer.mask?.let { it in sharedBitmaps } ?: false
        }
        if (bitmapShared) {
            layer.bitmap = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        }
        val m = layer.mask
        if (m != null && maskShared) {
            layer.mask = m.copy(Bitmap.Config.ARGB_8888, true)
        }
    }

    private fun snapshot(label: String): Snapshot {
        val copied = layersSnapshot().map { it.shallowCopy() }
        markShared(copied)
        return Snapshot(
            label, docW, docH, docDpi, copied, activeIndex,
            _selectionMask?.copy(Bitmap.Config.ARGB_8888, true)
        )
    }

    private fun snapshotBytes(
        s: Snapshot,
        seen: MutableSet<Bitmap> = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Bitmap, Boolean>()
        )
    ): Long {
        var total = 0L
        fun add(b: Bitmap?) {
            if (b != null && seen.add(b)) total += b.byteCount
        }
        add(s.selection)
        for (l in s.layers) {
            add(l.bitmap); add(l.mask)
            add(l.smartSource); add(l.overflowSource); add(l.smartFilterSource)
        }
        return total
    }

    private fun referencedBitmaps(
        stacks: List<ArrayDeque<Snapshot>>
    ): MutableSet<Bitmap> {
        val keep: MutableSet<Bitmap> =
            java.util.Collections.newSetFromMap(
                java.util.IdentityHashMap<Bitmap, Boolean>()
            )
        fun add(b: Bitmap?) { if (b != null) keep.add(b) }
        fun addLayer(l: Layer) {
            add(l.bitmap); add(l.mask); add(l.smartSource)
            add(l.overflowSource); add(l.smartFilterSource)
        }
        layersSnapshot().forEach(::addLayer)
        for (stack in stacks) {
            for (snap in stack) {
                add(snap.selection)
                snap.layers.forEach(::addLayer)
            }
        }
        for ((_, snap) in historySnapshots) {
            add(snap.selection)
            snap.layers.forEach(::addLayer)
        }
        return keep
    }

    private fun disposeSnapshot(s: Snapshot, keep: Set<Bitmap>) {
        for (l in s.layers) {
            listOf(
                l.bitmap, l.mask, l.smartSource, l.overflowSource,
                l.smartFilterSource
            ).forEach { bmp ->
                if (bmp != null && bmp !in keep && !bmp.isRecycled) {
                    bmp.recycle()
                }
            }
        }
        s.selection?.let {
            if (it !in keep && !it.isRecycled) it.recycle()
        }
    }

    private fun trimStack(stack: ArrayDeque<Snapshot>) {
        // Only bitmaps retained solely by history cost memory. Bitmaps
        // still live in the document (structural snapshots share them
        // through copy-on-write) or held by the other stack must not
        // count, otherwise a many-layer document trims itself down to
        // a single undo step.
        val excluded: MutableSet<Bitmap> =
            java.util.Collections.newSetFromMap(
                java.util.IdentityHashMap<Bitmap, Boolean>()
            )
        fun exclude(b: Bitmap?) {
            if (b != null) excluded.add(b)
        }
        for (l in layersSnapshot()) {
            exclude(l.bitmap); exclude(l.mask)
            exclude(l.smartSource); exclude(l.overflowSource)
            exclude(l.smartFilterSource)
        }
        val other = if (stack === undoStack) redoStack else undoStack
        for (s in other) {
            exclude(s.selection)
            for (l in s.layers) {
                exclude(l.bitmap); exclude(l.mask)
                exclude(l.smartSource); exclude(l.overflowSource)
            exclude(l.smartFilterSource)
            }
        }
        fun retainedBytes(): Long {
            val seen: MutableSet<Bitmap> =
                java.util.Collections.newSetFromMap(
                    java.util.IdentityHashMap<Bitmap, Boolean>()
                )
            seen.addAll(excluded)
            return stack.sumOf { snapshotBytes(it, seen) }
        }
        var total = retainedBytes()
        while (stack.size > 1 &&
            (stack.size > PerfMode.undoMaxSteps || total > PerfMode.undoBudgetBytes)
        ) {
            val removed = stack.removeFirst()
            disposeSnapshot(removed, referencedBitmaps(listOf(undoStack, redoStack)))
            total = retainedBytes()
        }
    }

    fun trimHistoryToPerfBudget() {
        trimStack(undoStack)
        trimStack(redoStack)
        syncUndoFlags()
    }

    companion object {
        private val STRUCTURAL_LABELS = setOf(
            "Agrupar camadas", "Ajuste de camada", "Aplicar estilo",
            "Camada de ajuste", "Carimbar visíveis", "Clonar camada vinculada",
            "Colar", "Colar estilo", "Desvincular clone", "Duplicar camada",
            "Editar texto", "Efeitos", "Excluir camada", "Excluir camadas",
            "Excluir máscara", "Inverter seleção", "Mesclagem", "Modo solo",
            "Mostrar todas as camadas", "Mover camada", "Mover para pasta",
            "Mover texto", "Nova camada", "Nova camada de cor", "Nova pasta",
            "Nova pasta com camada", "Opacidade", "Propriedades da máscara",
            "Reordenar camada", "Selecionar camada", "Tirar da pasta",
            "Transformar", "Adicionar foto", "Adicionar máscara",
            "Objeto inteligente", "Substituir objeto", "Forma", "Texto",
            "Máscara vetorial"
        )
    }

    fun pushUndo(label: String = "Editar") {
        val now = System.currentTimeMillis()
        val coalescable = label in setOf(
            "Mover camada", "Transformar", "Reordenar camada", "Opacidade",
            "Editar texto", "Efeitos", "Ajuste de camada"
        )
        if (coalescable && label == lastPushLabel &&
            (active?.id ?: -1) == lastPushTargetId &&
            now - lastPushTime < 1500L && redoStack.isEmpty()) {
            lastPushTime = now
            isDirty = true
            if (label !in STRUCTURAL_LABELS) {
                active?.let { ensureWritable(it) }
            }
            return
        }
        lastPushLabel = label
        lastPushTargetId = active?.id ?: -1
        lastPushTime = now
        isDirty = true
        undoStack.addLast(snapshot(label))
        // Structural ops copy nothing; pixel ops clone only the active
        // layer (copy-on-write) before mutating it.
        if (label !in STRUCTURAL_LABELS) {
            active?.let { ensureWritable(it) }
        }
        trimStack(undoStack)
        while (redoStack.isNotEmpty()) {
            val removed = redoStack.removeFirst()
            disposeSnapshot(removed, referencedBitmaps(listOf(undoStack, redoStack)))
        }
        syncUndoFlags()
    }

    private fun restore(s: Snapshot) {
        docW = s.w; docH = s.h; docDpi = s.dpi
        layers.clear(); layers.addAll(s.layers.map { it.shallowCopy() })
        markShared(layers)
        activeIndex = s.active.coerceIn(0, max(0, layers.size - 1))
        _selectionMask = s.selection?.copy(Bitmap.Config.ARGB_8888, true)
        hasSelection = s.selection != null
        lastPushLabel = null
        isDirty = true
        previewCache = null; previewCacheKey = null
        refresh()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val s = undoStack.removeLast()
        redoStack.addLast(snapshot(s.label))
        trimStack(redoStack)
        restore(s)
        syncUndoFlags()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val s = redoStack.removeLast()
        undoStack.addLast(snapshot(s.label))
        trimStack(undoStack)
        restore(s)
        syncUndoFlags()
    }

    fun undoSteps(n: Int) {
        if (n <= 0) return
        repeat(n) { undo() }
    }

    private fun syncUndoFlags() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }

    fun setLayerOpacity(index: Int, value: Float) {
        val layer = layers.getOrNull(index) ?: return
        val v = value.coerceIn(0f, 1f)
        if (layer.opacity == v) return
        pushUndo("Opacidade")
        layer.opacity = v
        refresh()
    }

    fun setLayerBlend(index: Int, blend: BlendKind) {
        val layer = layers.getOrNull(index) ?: return
        if (layer.blend == blend) return
        pushUndo("Mesclagem")
        layer.blend = blend
        refresh()
    }

    fun setLayerVisible(index: Int, visible: Boolean) {
        val layer = layers.getOrNull(index) ?: return
        if (layer.visible == visible) return
        pushUndo(if (visible) "Mostrar camada" else "Ocultar camada")
        layer.visible = visible
        // A camada de aparência original do PSD é opaca e fica no topo:
        // com ela visível, ocultar/mostrar qualquer camada ou grupo
        // abaixo não mudava nada no canvas. Ao mexer na visibilidade
        // de outra camada, ela sai de cena e a reconstrução aparece.
        if (!layer.isPsdFallback) {
            layers.forEach { if (it.isPsdFallback) it.visible = false }
        }
        refresh()
    }

    fun setLayerLocked(index: Int, locked: Boolean) {
        val layer = layers.getOrNull(index) ?: return
        if (layer.locked == locked) return
        pushUndo(if (locked) "Bloquear camada" else "Desbloquear camada")
        layer.locked = locked
        refresh()
    }

    fun beginEffectsEdit() {
        pushUndo("Efeitos")
    }

    // ---------- Documento e camadas ----------

    fun blankBitmap(w: Int = docW, h: Int = docH): Bitmap =
        Bitmap.createBitmap(max(1, w), max(1, h), Bitmap.Config.ARGB_8888)

    fun newDocument(w: Int, h: Int, withWhiteBackground: Boolean, dpi: Int = 72) {
        docDpi = dpi.coerceIn(36, 1200)
        var cw = w.coerceIn(1, 8192); var ch = h.coerceIn(1, 8192)
        val maxPixels = 24_000_000L
        if (cw.toLong() * ch > maxPixels) {
            val scale = kotlin.math.sqrt(maxPixels.toDouble() / (cw.toLong() * ch))
            cw = max(1, (cw * scale).toInt()); ch = max(1, (ch * scale).toInt())
        }
        docW = cw; docH = ch
        layers.clear()
        val bg = blankBitmap(docW, docH)
        if (withWhiteBackground) Canvas(bg).drawColor(Color.WHITE)
        layers.add(Layer("Fundo", bg))
        activeIndex = 0
        zoom = 1f; panX = 0f; panY = 0f
        projectName = "Sem título"
        projectAuthor = ""; projectCreated = System.currentTimeMillis()
        projectFolder = ""
        _selectionMask = null; hasSelection = false
        paintOnMask = false; settingCloneSource = false; cloneSource = null
        selectedLayerIndices.clear()
        polygonPoints.clear()
        penAnchors.clear(); penClosed = false
        guidesX.clear(); guidesY.clear()
        historySnapshots.clear()
        clipboardBitmap = null; clipboardBounds = null
        undoStack.clear(); redoStack.clear(); syncUndoFlags()
        lastPushLabel = null
        isDirty = false
        canvasRotation = 0f
        previewCache = null; previewCacheKey = null
        refresh()
    }

    fun setBackgroundFill(color: Int?) {
        pushUndo("Fundo")
        val existing = layers.firstOrNull()
        val target = if (existing != null && existing.name == "Fundo") {
            existing
        } else {
            Layer("Fundo", blankBitmap(docW, docH)).also {
                layers.add(0, it)
                activeIndex = (activeIndex + 1).coerceIn(0, layers.size - 1)
            }
        }
        ensureWritable(target)
        val canvas = Canvas(target.bitmap)
        canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        if (color != null) canvas.drawColor(color)
        target.visible = true
        isDirty = true
        refresh()
    }

    fun openPhoto(bmp: Bitmap, name: String) {
        docW = bmp.width; docH = bmp.height
        layers.clear()
        layers.add(Layer(name, bmp.copy(Bitmap.Config.ARGB_8888, true)))
        activeIndex = 0
        zoom = 1f; panX = 0f; panY = 0f
        projectName = name.substringBeforeLast('.').ifBlank { "Sem título" }
        _selectionMask = null; hasSelection = false
        paintOnMask = false; settingCloneSource = false; cloneSource = null
        selectedLayerIndices.clear()
        polygonPoints.clear()
        penAnchors.clear(); penClosed = false
        guidesX.clear(); guidesY.clear()
        historySnapshots.clear()
        clipboardBitmap = null; clipboardBounds = null
        undoStack.clear(); redoStack.clear(); syncUndoFlags()
        lastPushLabel = null
        isDirty = false
        canvasRotation = 0f
        previewCache = null; previewCacheKey = null
        refresh()
    }

    fun addLayer(name: String? = null): Layer {
        pushUndo("Nova camada")
        val layer = Layer(name ?: "Camada ${layers.size + 1}", blankBitmap())
        remapSelectionForInsert(insertIndex())
        layers.add(insertIndex(), inheritActiveGroup(layer))
        activeIndex = (activeIndex + 1).coerceIn(0, layers.size - 1)
        refresh()
        return layer
    }

    fun addSolidColorLayer() {
        pushUndo("Nova camada de cor")
        val bmp = blankBitmap()
        Canvas(bmp).drawColor(colorFg)
        remapSelectionForInsert(insertIndex())
        layers.add(insertIndex(), inheritActiveGroup(Layer("Cor sólida", bmp)))
        activeIndex = (activeIndex + 1).coerceIn(0, layers.size - 1)
        refresh()
    }

    fun addPhotoLayer(bmp: Bitmap, name: String) {
        pushUndo("Adicionar foto")
        val layerBmp = blankBitmap()
        val scale = min(docW.toFloat() / bmp.width, docH.toFloat() / bmp.height)
        val w = max(1, (bmp.width * scale).roundToInt())
        val h = max(1, (bmp.height * scale).roundToInt())
        val dst = Rect((docW - w) / 2, (docH - h) / 2, (docW + w) / 2, (docH + h) / 2)
        Canvas(layerBmp).drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        val layer = Layer(name, layerBmp)
        layer.smartSource = bmp.copy(Bitmap.Config.ARGB_8888, true)
        layer.smartMatrix = floatArrayOf(
            scale, 0f, 0f, scale, dst.left.toFloat(), dst.top.toFloat()
        )
        remapSelectionForInsert(insertIndex())
        layers.add(insertIndex(), inheritActiveGroup(layer))
        activeIndex = (activeIndex + 1).coerceIn(0, layers.size - 1)
        refresh()
    }

    private fun remapSelectionForInsert(at: Int, count: Int = 1) {
        if (selectedLayerIndices.isEmpty()) return
        val remapped = selectedLayerIndices.map {
            if (it >= at) it + count else it
        }
        selectedLayerIndices.clear()
        selectedLayerIndices.addAll(remapped)
    }

    fun deleteLayer(index: Int) {
        if (layers.size <= 1 || index !in layers.indices) return
        if (layers[index].locked) return
        pushUndo("Excluir camada")
        layers.removeAt(index)
        if (index < activeIndex) activeIndex--
        activeIndex = activeIndex.coerceIn(0, layers.size - 1)
        selectedLayerIndices.remove(index)
        val remapped = selectedLayerIndices.map { if (it > index) it - 1 else it }
        selectedLayerIndices.clear(); selectedLayerIndices.addAll(remapped)
        refresh()
    }

    fun duplicateLayer(index: Int) {
        if (index !in layers.indices) return
        pushUndo("Duplicar camada")
        val source = layers[index]
        if (source.isGroup) {
            val newGroupId = nextGroupId++
            val children = layers.filter {
                !it.isGroup && it.groupId == source.groupId &&
                    source.groupId != 0
            }
            val childCopies = children.map { child ->
                child.copy().apply {
                    id = freshLayerId()
                    groupId = newGroupId
                }
            }
            val groupCopy = source.copy().apply {
                id = freshLayerId()
                name = source.name + " cópia"
                groupId = newGroupId
            }
            remapSelectionForInsert(index + 1, childCopies.size + 1)
            layers.addAll(index + 1, childCopies + groupCopy)
            activeIndex = index + childCopies.size + 1
        } else {
            val copy = source.copy()
            copy.id = freshLayerId()
            copy.name = source.name + " cópia"
            remapSelectionForInsert(index + 1)
            layers.add(index + 1, copy)
            activeIndex = index + 1
        }
        refresh()
    }

    fun moveLayer(index: Int, delta: Int) {
        val target = index + delta
        if (index !in layers.indices || target !in layers.indices) return
        pushUndo("Reordenar camada")
        selectedLayerIndices.clear()
        val item = layers.removeAt(index)
        layers.add(target, item)
        activeIndex = target
        refresh()
    }

    fun moveLayerTo(from: Int, to: Int, recordUndo: Boolean = true) {
        if (from !in layers.indices || to !in layers.indices || from == to) return
        if (recordUndo) pushUndo("Reordenar camada")
        selectedLayerIndices.clear()
        val item = layers.removeAt(from)
        layers.add(to, item)
        activeIndex = to
        refresh()
    }

    fun toggleClipping(index: Int) {
        if (index <= 0 || index !in layers.indices) return
        pushUndo(if (layers[index].clipped) "Soltar recorte" else "Recortar para camada abaixo")
        layers[index].clipped = !layers[index].clipped
        refresh()
    }

    fun mergeDown(index: Int) {
        val topLayer = layers.getOrNull(index) ?: return
        val bottomLayer = layers.getOrNull(index - 1) ?: return
        if (topLayer.isGroup || bottomLayer.isGroup || topLayer.adjustment != null || bottomLayer.adjustment != null) return
        if (index <= 0 || index !in layers.indices) return
        if (layers[index].locked || layers[index - 1].locked) return
        pushUndo("Mesclar para baixo")
        val top = layers[index]
        val bottom = layers[index - 1]
        fun clippedRendered(): Bitmap {
            val rendered = renderSingleLayer(top, top.bitmap)
            if (!top.clipped) return rendered
            val clippedBmp = blankBitmap()
            val clipCanvas = Canvas(clippedBmp)
            clipCanvas.drawBitmap(rendered, 0f, 0f, null)
            val clipPaint = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            clipCanvas.drawBitmap(
                renderSingleLayer(bottom, bottom.bitmap), 0f, 0f, clipPaint
            )
            return clippedBmp
        }
        if (top.visible && top.blend.isCustom) {
            val rendered = clippedRendered()
            ensureWritable(bottom)
            blendBitmaps(bottom.bitmap, rendered, top.blend, top.opacity)
        } else if (top.visible) {
            val rendered = clippedRendered()
            val paint = Paint().apply {
                alpha = (top.opacity.coerceIn(0f, 1f) * 255).roundToInt()
                if (top.blend != BlendKind.NORMAL) {
                    xfermode = PorterDuffXfermode(top.blend.mode)
                }
            }
            ensureWritable(bottom)
            Canvas(bottom.bitmap).drawBitmap(rendered, 0f, 0f, paint)
        }
        bottom.textInfo = null
        selectedLayerIndices.clear()
        layers.removeAt(index)
        activeIndex = index - 1
        detachAllSmartFilters()
        refresh()
    }

    fun mergeVisible() {
        val visibleIdx = layers.indices.filter { layers[it].visible }
        if (visibleIdx.size < 2) return
        if (visibleIdx.any { layers[it].locked }) return
        pushUndo("Mesclar visíveis")
        val merged = composite()
        val insertAt = visibleIdx.first()
        val hidden = layers.filterIndexed { i, _ -> i !in visibleIdx }
        layers.clear()
        layers.addAll(hidden)
        val layer = Layer("Mescladas", merged)
        layers.add(min(insertAt, layers.size), layer)
        activeIndex = layers.indexOf(layer)
        selectedLayerIndices.clear()
        refresh()
    }

    fun colorToTransparent(index: Int, white: Boolean): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        if (layer.locked || layer.isGroup || layer.adjustment != null) return false
        pushUndo(if (white) "Branco para transparente" else "Preto para transparente")
        ensureWritable(layer)
        val bmp = layer.bitmap
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = Color.alpha(c)
            if (a == 0) continue
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            val lum = max(r, max(g, b))
            val factor = if (white) 255 - lum else lum
            val newA = a * factor / 255
            pixels[i] = if (newA <= 0) 0 else {
                val un = if (white) {
                    fun unmul(v: Int): Int {
                        val denom = 255 - lum
                        if (denom <= 0) return 0
                        return ((v - lum) * 255 / denom).coerceIn(0, 255)
                    }
                    Color.argb(newA, unmul(r), unmul(g), unmul(b))
                } else {
                    fun unmul(v: Int): Int =
                        if (lum <= 0) 0 else (v * 255 / lum).coerceIn(0, 255)
                    Color.argb(newA, unmul(r), unmul(g), unmul(b))
                }
                un
            }
        }
        bmp.setPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        isDirty = true
        refresh()
        return true
    }

    fun soloLayer(index: Int) {
        if (index !in layers.indices) return
        pushUndo("Modo solo")
        layers.forEachIndexed { i, layer ->
            layer.visible = i == index ||
                (layer.isGroup && layer.groupId != 0 &&
                    layer.groupId == layers[index].groupId)
        }
        refresh()
    }

    fun showAllLayers() {
        pushUndo("Mostrar todas as camadas")
        layers.forEach { if (!it.isPsdFallback) it.visible = true }
        refresh()
    }

    fun stampVisible(name: String = "Camada do visível") {
        if (layers.none { it.visible }) return
        pushUndo("Carimbar visíveis")
        val layer = Layer(name, composite())
        layers.add(layer)
        activeIndex = layers.lastIndex
        refresh()
    }

    fun flattenImage() {
        if (layers.size < 2) return
        pushUndo("Achatar imagem")
        val flat = composite()
        layers.clear()
        layers.add(Layer("Fundo", flat).apply { locked = false })
        activeIndex = 0
        selectedLayerIndices.clear()
        refresh()
    }

    fun trimTransparentBorders(): Boolean {
        val flat = composite()
        var left = docW
        var top = docH
        var right = -1
        var bottom = -1
        val row = IntArray(docW)
        for (y in 0 until docH) {
            flat.getPixels(row, 0, docW, 0, y, docW, 1)
            for (x in 0 until docW) {
                if (Color.alpha(row[x]) > 0) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (right < 0) return false
        if (left == 0 && top == 0 && right == docW - 1 && bottom == docH - 1) {
            return false
        }
        crop(Rect(left, top, right + 1, bottom + 1))
        return true
    }

    fun contentBoundsOf(layer: Layer): RectF {
        val step = max(1, max(docW, docH) / 256)
        var minX = docW; var minY = docH; var maxX = -1; var maxY = -1
        var y = 0
        while (y < docH) {
            var x = 0
            while (x < docW) {
                if (Color.alpha(layer.bitmap.getPixel(x, y)) > 8) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x += step
            }
            y += step
        }
        if (maxX < 0) return RectF(0f, 0f, docW.toFloat(), docH.toFloat())
        return RectF(
            max(0, minX - step).toFloat(), max(0, minY - step).toFloat(),
            min(docW, maxX + step + 1).toFloat(),
            min(docH, maxY + step + 1).toFloat()
        )
    }

    private fun translateLayer(layer: Layer, dx: Int, dy: Int) {
        if (dx == 0 && dy == 0) return
        val moved = blankBitmap()
        Canvas(moved).drawBitmap(layer.bitmap, dx.toFloat(), dy.toFloat(), null)
        layer.bitmap = moved
        layer.mask?.let { mask ->
            val movedMask = blankBitmap()
            Canvas(movedMask).drawBitmap(mask, dx.toFloat(), dy.toFloat(), null)
            layer.mask = movedMask
        }
        layer.textInfo?.let { it.x += dx; it.y += dy }
    }

    fun alignLayers(mode: String): Boolean {
        val indices = selectedLayerIndices
            .filter { it in layers.indices && !layers[it].isGroup && !layers[it].locked }
            .distinct()
        val targets = if (indices.size >= 2) indices
        else listOf(activeIndex).filter {
            it in layers.indices && !layers[it].isGroup && !layers[it].locked
        }
        if (targets.isEmpty()) return false
        val bounds = targets.associateWith { contentBoundsOf(layers[it]) }
        val ref = if (targets.size >= 2) RectF(
            bounds.values.minOf { it.left }, bounds.values.minOf { it.top },
            bounds.values.maxOf { it.right }, bounds.values.maxOf { it.bottom }
        ) else RectF(0f, 0f, docW.toFloat(), docH.toFloat())
        pushUndo("Alinhar camadas")
        for (index in targets) {
            val b = bounds.getValue(index)
            val dx = when (mode) {
                "esquerda" -> (ref.left - b.left).roundToInt()
                "centroH" -> ((ref.left + ref.right) / 2f -
                    (b.left + b.right) / 2f).roundToInt()
                "direita" -> (ref.right - b.right).roundToInt()
                else -> 0
            }
            val dy = when (mode) {
                "topo" -> (ref.top - b.top).roundToInt()
                "centroV" -> ((ref.top + ref.bottom) / 2f -
                    (b.top + b.bottom) / 2f).roundToInt()
                "base" -> (ref.bottom - b.bottom).roundToInt()
                else -> 0
            }
            translateLayer(layers[index], dx, dy)
        }
        refresh()
        return true
    }

    fun distributeLayers(horizontal: Boolean): Boolean {
        val indices = selectedLayerIndices
            .filter { it in layers.indices && !layers[it].isGroup && !layers[it].locked }
            .distinct()
        if (indices.size < 3) return false
        val bounds = indices.associateWith { contentBoundsOf(layers[it]) }
        val sorted = indices.sortedBy {
            val b = bounds.getValue(it)
            if (horizontal) (b.left + b.right) / 2f else (b.top + b.bottom) / 2f
        }
        val first = bounds.getValue(sorted.first())
        val last = bounds.getValue(sorted.last())
        val startCenter = if (horizontal) (first.left + first.right) / 2f
        else (first.top + first.bottom) / 2f
        val endCenter = if (horizontal) (last.left + last.right) / 2f
        else (last.top + last.bottom) / 2f
        pushUndo("Distribuir camadas")
        sorted.forEachIndexed { position, index ->
            if (position == 0 || position == sorted.lastIndex) return@forEachIndexed
            val target = startCenter +
                (endCenter - startCenter) * position / sorted.lastIndex
            val b = bounds.getValue(index)
            val current = if (horizontal) (b.left + b.right) / 2f
            else (b.top + b.bottom) / 2f
            val delta = (target - current).roundToInt()
            if (horizontal) translateLayer(layers[index], delta, 0)
            else translateLayer(layers[index], 0, delta)
        }
        refresh()
        return true
    }

    fun frequencySeparation(radius: Int): Boolean {
        val source = active ?: return false
        if (source.adjustment != null || source.isGroup) return false
        pushUndo("Separação de frequências")
        val original = source.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val low = blurBitmap(original, radius.coerceIn(2, 40))
        val w = docW; val h = docH
        val origPixels = IntArray(w * h)
        val lowPixels = IntArray(w * h)
        original.getPixels(origPixels, 0, w, 0, 0, w, h)
        low.getPixels(lowPixels, 0, w, 0, 0, w, h)
        val highPixels = IntArray(w * h)
        for (i in origPixels.indices) {
            val o = origPixels[i]
            val l = lowPixels[i]
            highPixels[i] = Color.argb(
                Color.alpha(o),
                (Color.red(o) - Color.red(l) + 128).coerceIn(0, 255),
                (Color.green(o) - Color.green(l) + 128).coerceIn(0, 255),
                (Color.blue(o) - Color.blue(l) + 128).coerceIn(0, 255)
            )
        }
        val high = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        high.setPixels(highPixels, 0, w, 0, 0, w, h)
        val groupIdValue = nextGroupId++
        val group = Layer("Separação de frequências", blankBitmap()).apply {
            isGroup = true
            groupId = groupIdValue
        }
        val colorLayer = Layer("Cor (baixa)", low).apply {
            this.groupId = groupIdValue
        }
        val textureLayer = Layer("Textura (alta)", high).apply {
            blend = BlendKind.LINEAR_LIGHT
            this.groupId = groupIdValue
        }
        val insertAt = activeIndex + 1
        source.visible = false
        layers.add(insertAt, group)
        layers.add(insertAt + 1, colorLayer)
        layers.add(insertAt + 2, textureLayer)
        activeIndex = insertAt + 2
        refresh()
        return true
    }

    fun addAdjustmentLayer(kind: AdjustmentKind) {
        pushUndo("Camada de ajuste")
        val defaults = when (kind) {
            AdjustmentKind.BRIGHTNESS_CONTRAST -> listOf(0f, 0f, 0f)
            AdjustmentKind.HUE_SATURATION -> listOf(0f, 0f, 0f)
            AdjustmentKind.LEVELS -> listOf(0f, 1f, 1f)
            AdjustmentKind.CURVES -> listOf(0.5f, 0.5f, 0f)
            AdjustmentKind.COLOR_BALANCE -> listOf(0f, 0f, 0f)
            AdjustmentKind.POSTERIZE -> listOf(6f, 0f, 0f)
            AdjustmentKind.THRESHOLD -> listOf(0.5f, 0f, 0f)
            AdjustmentKind.SELECTIVE_COLOR -> listOf(0f, 0f, 0f)
            AdjustmentKind.CHANNEL_MIXER -> listOf(
                1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f
            )
            AdjustmentKind.PHOTO_FILTER -> listOf(1f, 0.72f, 0.35f, 0.25f, 1f)
            AdjustmentKind.EXPOSURE -> listOf(0f, 0f, 1f)
            AdjustmentKind.VIBRANCE -> listOf(0f, 0f, 0f)
            AdjustmentKind.COLOR_LOOKUP -> listOf(
                2f,
                0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 1f, 1f, 0f,
                0f, 0f, 1f, 1f, 0f, 1f, 0f, 1f, 1f, 1f, 1f, 1f
            )
            else -> listOf(0f, 0f, 0f)
        }
        val layer = Layer(kind.label, blankBitmap()).apply {
            adjustment = AdjustmentData(kind, defaults)
        }
        layers.add(insertIndex(), inheritActiveGroup(layer))
        activeIndex = (activeIndex + 1).coerceIn(0, layers.size - 1)
        refresh()
    }

    fun addGroupLayer() {
        pushUndo("Nova pasta")
        val group = Layer("Pasta", blankBitmap()).apply {
            isGroup = true
            groupId = nextGroupId++
            groupPassThrough = true
        }
        layers.add(insertIndex(), group)
        activeIndex = (activeIndex + 1).coerceIn(0, layers.size - 1)
        refresh()
    }

    fun groupSelectedLayers() {
        val indices = selectedLayerIndices.filter { it in layers.indices && !layers[it].isGroup }
            .sorted()
        if (indices.isEmpty()) return
        pushUndo("Agrupar camadas")
        val id = nextGroupId++
        val group = Layer("Pasta", blankBitmap()).apply {
            isGroup = true
            groupId = id
            groupPassThrough = true
        }
        val insertAt = indices.max() + 1
        layers.add(insertAt, group)
        indices.forEach { layers[it].groupId = id }
        activeIndex = insertAt
        selectedLayerIndices.clear()
        refresh()
    }

    fun moveLayerToFolder(index: Int, groupId: Int): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        if (layer.isGroup) return false
        if (groupId == 0) {
            if (layer.groupId == 0) return false
            pushUndo("Tirar da pasta")
            layer.groupId = 0
            refresh()
            return true
        }
        val group = layers.firstOrNull { it.isGroup && it.groupId == groupId }
            ?: return false
        if (layer.groupId == groupId) return false
        pushUndo("Mover para pasta")
        layers.removeAt(index)
        layer.groupId = groupId
        group.groupExpanded = true
        val groupIndex = layers.indexOf(group)
        val insertAt = if (groupIndex >= 0) groupIndex else layers.size
        layers.add(insertAt, layer)
        activeIndex = insertAt
        selectedLayerIndices.clear()
        refresh()
        return true
    }

    fun newFolderWithLayer(index: Int): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        if (layer.isGroup) return false
        pushUndo("Nova pasta com camada")
        val id = nextGroupId++
        val group = Layer("Pasta", blankBitmap()).apply {
            isGroup = true
            groupId = id
            groupPassThrough = true
        }
        layers.removeAt(index)
        layer.groupId = id
        val insertAt = index.coerceIn(0, layers.size)
        layers.add(insertAt, layer)
        layers.add(insertAt + 1, group)
        activeIndex = insertAt
        selectedLayerIndices.clear()
        refresh()
        return true
    }

    fun toggleLayerSelected(index: Int) {
        if (index !in layers.indices) return
        if (selectedLayerIndices.contains(index)) selectedLayerIndices.remove(index)
        else selectedLayerIndices.add(index)
        refresh()
    }

    fun deleteSelectedLayers() {
        val indices = selectedLayerIndices.filter {
            it in layers.indices && !layers[it].locked
        }.sortedDescending()
        if (indices.isEmpty() || layers.size - indices.size < 1) return
        pushUndo("Excluir camadas")
        indices.forEach { layers.removeAt(it) }
        selectedLayerIndices.clear()
        activeIndex = activeIndex.coerceIn(0, layers.size - 1)
        refresh()
    }

    fun mergeSelectedLayers() {
        val indices = selectedLayerIndices.filter {
            it in layers.indices && !layers[it].isGroup && layers[it].adjustment == null
        }.sorted()
        if (indices.size < 2) return
        pushUndo("Mesclar selecionadas")
        val merged = blankBitmap()
        val canvas = Canvas(merged)
        indices.forEach { i ->
            val layer = layers[i]
            if (layer.visible) {
                val paint = Paint().apply {
                    alpha = (layer.opacity.coerceIn(0f, 1f) * 255).roundToInt()
                }
                var rendered = renderSingleLayer(layer, layer.bitmap)
                if (layer.clipped && i > 0) {
                    val base = layers[i - 1]
                    val clippedBmp = blankBitmap()
                    val clipCanvas = Canvas(clippedBmp)
                    clipCanvas.drawBitmap(rendered, 0f, 0f, null)
                    val clipPaint = Paint().apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    }
                    clipCanvas.drawBitmap(
                        renderSingleLayer(base, base.bitmap), 0f, 0f, clipPaint
                    )
                    rendered = clippedBmp
                }
                canvas.drawBitmap(rendered, 0f, 0f, paint)
            }
        }
        val insertAt = indices.first()
        indices.sortedDescending().forEach { layers.removeAt(it) }
        layers.add(min(insertAt, layers.size), Layer("Mescladas", merged))
        activeIndex = min(insertAt, layers.size - 1)
        selectedLayerIndices.clear()
        refresh()
    }

    fun vectorMaskFromPen(index: Int): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        val path = penPath() ?: return false
        pushUndo("Máscara vetorial")
        val mask = blankBitmap()
        val canvas = Canvas(mask)
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        layer.mask = mask
        refresh()
        return true
    }

    fun createHistorySnapshot(name: String) {
        historySnapshots.add(0, name.ifBlank { "Snapshot ${historySnapshots.size + 1}" } to snapshot(name))
        while (historySnapshots.size > 1 && (historySnapshots.size > 10 ||
            historySnapshots.sumOf { snapshotBytes(it.second) } > 64L * 1024 * 1024)) {
            historySnapshots.removeAt(historySnapshots.lastIndex)
        }
        refresh()
    }

    fun restoreHistorySnapshot(index: Int) {
        val entry = historySnapshots.getOrNull(index) ?: return
        pushUndo("Voltar ao snapshot")
        val copy = entry.second.copy(
            layers = entry.second.layers.map { it.copy() },
            selection = entry.second.selection?.copy(Bitmap.Config.ARGB_8888, true)
        )
        restore(copy)
    }

    fun deleteHistorySnapshot(index: Int) {
        if (index in historySnapshots.indices) historySnapshots.removeAt(index)
        refresh()
    }

    private fun applyAdjustmentLayer(
        target: Bitmap,
        layer: Layer,
        clipAlpha: Bitmap? = null
    ) {
        val data = layer.adjustment ?: return
        val w = target.width
        val h = target.height
        val pixels = IntArray(w * h)
        target.getPixels(pixels, 0, w, 0, 0, w, h)
        val maskPixels = layer.mask?.let { mask ->
            IntArray(w * h).also { mask.getPixels(it, 0, w, 0, 0, w, h) }
        }
        val clipPixels = clipAlpha?.let { clip ->
            IntArray(w * h).also { clip.getPixels(it, 0, w, 0, 0, w, h) }
        }
        val params = data.params
        fun p(index: Int, default: Float = 0f): Float =
            params.getOrElse(index) { default }
        val opacity = layer.opacity.coerceIn(0f, 1f)
        val maskDensity = layer.maskDensity.coerceIn(0f, 1f)
        val levelsLuts: Array<IntArray>? = if (
            data.kind == AdjustmentKind.LEVELS && params.size >= 20
        ) {
            Array(4) { record ->
                val base = record * 5
                val inB = p(base).coerceIn(0f, 0.99f)
                val inW = max(inB + 0.01f, p(base + 1, 1f).coerceIn(0.01f, 1f))
                val gamma = p(base + 2, 1f).coerceIn(0.1f, 9.99f)
                val outB = p(base + 3).coerceIn(0f, 1f)
                val outW = p(base + 4, 1f).coerceIn(0f, 1f)
                IntArray(256) { v ->
                    val t = ((v / 255f - inB) / (inW - inB)).coerceIn(0f, 1f)
                    val g = Math.pow(t.toDouble(), 1.0 / gamma).toFloat()
                    ((outB + (outW - outB) * g) * 255f).roundToInt()
                        .coerceIn(0, 255)
                }
            }
        } else null
        val curveLuts: Array<IntArray>? = if (
            data.kind == AdjustmentKind.CURVES && params.size >= 68
        ) {
            Array(4) { channel ->
                IntArray(256) { v ->
                    val x = v / 255f * 16f
                    val i = min(15, x.toInt())
                    val f = x - i
                    val a = p(channel * 17 + i, i / 16f)
                    val b = p(channel * 17 + i + 1, (i + 1) / 16f)
                    ((a + (b - a) * f) * 255f).roundToInt().coerceIn(0, 255)
                }
            }
        } else null
        val gradientLut: IntArray? = if (
            data.kind == AdjustmentKind.GRADIENT_MAP && params.size >= 12
        ) {
            val reversed = p(0) > 0.5f
            val stopCount = p(1).roundToInt().coerceIn(2, 32)
            val stops = (0 until stopCount).mapNotNull { i ->
                val base = 2 + i * 5
                if (base + 4 >= params.size) null else floatArrayOf(
                    p(base).coerceIn(0f, 1f),
                    p(base + 1).coerceIn(0f, 1f),
                    p(base + 2).coerceIn(0f, 1f),
                    p(base + 3).coerceIn(0f, 1f),
                    p(base + 4, 1f).coerceIn(0f, 1f)
                )
            }.sortedBy { it[0] }
            if (stops.size >= 2) {
                IntArray(256) { v ->
                    var t = v / 255f
                    if (reversed) t = 1f - t
                    val upper = stops.indexOfFirst { it[0] >= t }
                    val stop = when {
                        upper <= 0 -> stops.first()
                        upper < 0 -> stops.last()
                        else -> {
                            val a = stops[upper - 1]
                            val b = stops[upper]
                            val f = if (b[0] > a[0]) {
                                (t - a[0]) / (b[0] - a[0])
                            } else 0f
                            FloatArray(5) { k -> a[k] + (b[k] - a[k]) * f }
                        }
                    }
                    Color.argb(
                        (stop[4] * 255f).roundToInt(),
                        (stop[1] * 255f).roundToInt(),
                        (stop[2] * 255f).roundToInt(),
                        (stop[3] * 255f).roundToInt()
                    )
                }
            } else null
        } else null
        val lookupSize = if (data.kind == AdjustmentKind.COLOR_LOOKUP) {
            p(0).roundToInt().coerceIn(0, 64)
        } else 0
        val lookupTable: FloatArray? = if (lookupSize >= 2 &&
            params.size >= 1 + lookupSize * lookupSize * lookupSize * 3
        ) {
            FloatArray(lookupSize * lookupSize * lookupSize * 3) {
                params[it + 1]
            }
        } else null
        parallelPixels(pixels.size) { i ->
            val c = pixels[i]
            val a = Color.alpha(c)
            if (a == 0) return@parallelPixels
            var r = Color.red(c).toFloat()
            var g = Color.green(c).toFloat()
            var b = Color.blue(c).toFloat()
            when (data.kind) {
                AdjustmentKind.BRIGHTNESS_CONTRAST -> {
                    val contrast = 1f + p(1)
                    r = (r - 127.5f) * contrast + 127.5f + p(0) * 127.5f
                    g = (g - 127.5f) * contrast + 127.5f + p(0) * 127.5f
                    b = (b - 127.5f) * contrast + 127.5f + p(0) * 127.5f
                }
                AdjustmentKind.EXPOSURE -> {
                    val gain = Math.pow(2.0, p(0).toDouble()).toFloat()
                    val offset = p(1)
                    val gamma = p(2, 1f).coerceIn(0.01f, 9.99f)
                    fun expose(v: Float): Float {
                        val t = (v / 255f * gain + offset).coerceAtLeast(0f)
                        return Math.pow(t.toDouble(), 1.0 / gamma)
                            .toFloat() * 255f
                    }
                    r = expose(r); g = expose(g); b = expose(b)
                }
                AdjustmentKind.VIBRANCE -> {
                    val hsv = FloatArray(3)
                    Color.RGBToHSV(
                        r.roundToInt().coerceIn(0, 255),
                        g.roundToInt().coerceIn(0, 255),
                        b.roundToInt().coerceIn(0, 255), hsv
                    )
                    val factor = 1f + p(0) * (1f - hsv[1]) + p(1)
                    hsv[1] = (hsv[1] * factor).coerceIn(0f, 1f)
                    val out = Color.HSVToColor(hsv)
                    r = Color.red(out).toFloat()
                    g = Color.green(out).toFloat()
                    b = Color.blue(out).toFloat()
                }
                AdjustmentKind.HUE_SATURATION -> {
                    val hsl = rgbToHsl(r / 255f, g / 255f, b / 255f)
                    if (p(3) > 0.5f) {
                        hsl[0] = (p(4) * 180f + 360f) % 360f
                        hsl[1] = p(5).coerceIn(0f, 1f)
                        hsl[2] = shiftLightness(hsl[2], p(6))
                    } else {
                        hsl[0] = (hsl[0] + p(0) * 180f + 360f) % 360f
                        hsl[1] = shiftSaturation(hsl[1], p(1))
                        hsl[2] = shiftLightness(hsl[2], p(2))
                        val rangeCount = p(7).roundToInt().coerceIn(0, 6)
                        for (range in 0 until rangeCount) {
                            val base = 8 + range * 7
                            if (base + 6 >= params.size) break
                            val weight = hueRangeWeight(
                                hsl[0], p(base), p(base + 1),
                                p(base + 2), p(base + 3)
                            )
                            if (weight > 0f) {
                                hsl[0] = (hsl[0] +
                                    p(base + 4) * 180f * weight + 360f) % 360f
                                hsl[1] = shiftSaturation(
                                    hsl[1], p(base + 5) * weight
                                )
                                hsl[2] = shiftLightness(
                                    hsl[2], p(base + 6) * weight
                                )
                            }
                        }
                    }
                    val rgb = hslToRgb(hsl[0], hsl[1], hsl[2])
                    r = rgb[0] * 255f; g = rgb[1] * 255f; b = rgb[2] * 255f
                }
                AdjustmentKind.LEVELS -> {
                    if (levelsLuts != null) {
                        r = levelsLuts[0][levelsLuts[1][
                            r.roundToInt().coerceIn(0, 255)]].toFloat()
                        g = levelsLuts[0][levelsLuts[2][
                            g.roundToInt().coerceIn(0, 255)]].toFloat()
                        b = levelsLuts[0][levelsLuts[3][
                            b.roundToInt().coerceIn(0, 255)]].toFloat()
                    } else {
                        val black = p(0).coerceIn(0f, 0.9f) * 255f
                        val white = max(
                            black + 1f, p(1, 1f).coerceIn(0.1f, 1f) * 255f
                        )
                        val gamma = p(2, 1f).coerceIn(0.2f, 3f)
                        fun level(v: Float): Float {
                            val t = ((v - black) / (white - black))
                                .coerceIn(0f, 1f)
                            return Math.pow(t.toDouble(), 1.0 / gamma)
                                .toFloat() * 255f
                        }
                        r = level(r); g = level(g); b = level(b)
                    }
                }
                AdjustmentKind.CURVES -> {
                    if (curveLuts != null) {
                        r = curveLuts[0][curveLuts[1][
                            r.roundToInt().coerceIn(0, 255)]].toFloat()
                        g = curveLuts[0][curveLuts[2][
                            g.roundToInt().coerceIn(0, 255)]].toFloat()
                        b = curveLuts[0][curveLuts[3][
                            b.roundToInt().coerceIn(0, 255)]].toFloat()
                    } else {
                        fun curve(v: Float): Float {
                            val t = v / 255f
                            val mid = p(0, 0.5f).coerceIn(0.05f, 0.95f)
                            val out = if (t < 0.5f) {
                                t * (mid / 0.5f)
                            } else {
                                mid + (t - 0.5f) * ((1f - mid) / 0.5f)
                            }
                            return out.coerceIn(0f, 1f) * 255f
                        }
                        r = curve(r); g = curve(g); b = curve(b)
                    }
                }
                AdjustmentKind.COLOR_BALANCE -> {
                    val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                    val shadowW = ((0.5f - lum) * 2f).coerceIn(0f, 1f)
                    val highW = ((lum - 0.5f) * 2f).coerceIn(0f, 1f)
                    val midW = (1f - shadowW - highW).coerceIn(0f, 1f)
                    val extended = params.size >= 9
                    fun shift(channel: Int): Float {
                        val mid = if (extended) p(3 + channel) else p(channel)
                        val total = if (extended) {
                            p(channel) * shadowW + mid * midW +
                                p(6 + channel) * highW
                        } else mid
                        return total * 90f
                    }
                    val oldLum = 0.299f * r + 0.587f * g + 0.114f * b
                    r += shift(0); g += shift(1); b += shift(2)
                    if (extended && p(9) > 0.5f) {
                        val newLum = 0.299f * r + 0.587f * g + 0.114f * b
                        val delta = oldLum - newLum
                        r += delta; g += delta; b += delta
                    }
                }
                AdjustmentKind.GRADIENT_MAP -> {
                    val lum = (0.299f * r + 0.587f * g + 0.114f * b)
                        .roundToInt().coerceIn(0, 255)
                    if (gradientLut != null) {
                        val mapped = gradientLut[lum]
                        val mixA = Color.alpha(mapped) / 255f
                        r = r + (Color.red(mapped) - r) * mixA
                        g = g + (Color.green(mapped) - g) * mixA
                        b = b + (Color.blue(mapped) - b) * mixA
                    } else {
                        val t = lum / 255f
                        r = Color.red(colorBg) +
                            (Color.red(colorFg) - Color.red(colorBg)) * t
                        g = Color.green(colorBg) +
                            (Color.green(colorFg) - Color.green(colorBg)) * t
                        b = Color.blue(colorBg) +
                            (Color.blue(colorFg) - Color.blue(colorBg)) * t
                    }
                }
                AdjustmentKind.INVERT -> {
                    r = 255f - r; g = 255f - g; b = 255f - b
                }
                AdjustmentKind.POSTERIZE -> {
                    val levels = p(0, 6f).roundToInt().coerceIn(2, 255)
                    fun post(v: Float): Float =
                        (v / 255f * (levels - 1)).roundToInt() *
                            255f / (levels - 1)
                    r = post(r); g = post(g); b = post(b)
                }
                AdjustmentKind.THRESHOLD -> {
                    val lum = 0.299f * r + 0.587f * g + 0.114f * b
                    val v = if (lum >= p(0, 0.5f).coerceIn(0f, 1f) * 255f) {
                        255f
                    } else 0f
                    r = v; g = v; b = v
                }
                AdjustmentKind.BLACK_WHITE -> {
                    val lum = 0.299f * r + 0.587f * g + 0.114f * b
                    var gray = lum
                    if (params.size >= 6) {
                        val hsl = rgbToHsl(r / 255f, g / 255f, b / 255f)
                        val weights = FloatArray(6) { p(it) }
                        val sector = hsl[0] / 60f
                        val index = sector.toInt().coerceIn(0, 5)
                        val next = (index + 1) % 6
                        val frac = sector - index
                        val weight = weights[index] * (1f - frac) +
                            weights[next] * frac
                        val average = weights.average().toFloat()
                        val factor = if (average > 0.01f) {
                            weight / average
                        } else 1f
                        gray = lum * (1f + (factor - 1f) * hsl[1])
                    }
                    r = gray; g = gray; b = gray
                    if (params.size >= 10 && p(6) > 0.5f) {
                        val tint = floatArrayOf(p(7), p(8), p(9))
                        val lumNorm = gray / 255f
                        r = gray + (tint[0] * 255f - gray) *
                            (1f - kotlin.math.abs(lumNorm - 0.5f) * 2f) * 0.6f
                        g = gray + (tint[1] * 255f - gray) *
                            (1f - kotlin.math.abs(lumNorm - 0.5f) * 2f) * 0.6f
                        b = gray + (tint[2] * 255f - gray) *
                            (1f - kotlin.math.abs(lumNorm - 0.5f) * 2f) * 0.6f
                    }
                }
                AdjustmentKind.SELECTIVE_COLOR -> {
                    if (params.size >= 37) {
                        val relative = p(0) < 0.5f
                        val hsl = rgbToHsl(r / 255f, g / 255f, b / 255f)
                        val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                        val weights = FloatArray(10)
                        val centers = floatArrayOf(
                            0f, 60f, 120f, 180f, 240f, 300f
                        )
                        for (k in 0 until 6) {
                            var dist = kotlin.math.abs(hsl[0] - centers[k])
                            if (dist > 180f) dist = 360f - dist
                            weights[k] = ((90f - dist) / 90f)
                                .coerceIn(0f, 1f) * hsl[1]
                        }
                        weights[6] = ((lum - 0.7f) / 0.3f)
                            .coerceIn(0f, 1f) * (1f - hsl[1] * 0.5f)
                        weights[7] = (1f - kotlin.math.abs(lum - 0.5f) * 2f)
                            .coerceIn(0f, 1f) * (1f - hsl[1])
                        weights[8] = ((0.3f - lum) / 0.3f)
                            .coerceIn(0f, 1f) * (1f - hsl[1] * 0.5f)
                        var cyan = 1f - r / 255f
                        var magenta = 1f - g / 255f
                        var yellow = 1f - b / 255f
                        var black = min(cyan, min(magenta, yellow))
                        cyan -= black; magenta -= black; yellow -= black
                        val ink = floatArrayOf(cyan, magenta, yellow, black)
                        for (plate in 0 until 9) {
                            val weight = weights[plate]
                            if (weight <= 0f) continue
                            for (channel in 0 until 4) {
                                val adj = p(1 + plate * 4 + channel)
                                ink[channel] += if (relative) {
                                    ink[channel] * adj * weight
                                } else {
                                    adj * weight
                                }
                            }
                        }
                        r = (1f - min(1f, ink[0] + ink[3])) * 255f
                        g = (1f - min(1f, ink[1] + ink[3])) * 255f
                        b = (1f - min(1f, ink[2] + ink[3])) * 255f
                    } else {
                        val maxChannel = max(r, max(g, b))
                        val minChannel = min(r, min(g, b))
                        val sat = if (maxChannel > 0) {
                            (maxChannel - minChannel) / maxChannel
                        } else 0f
                        val factor = 1f + p(0) * sat
                        val avg = (r + g + b) / 3f
                        r = avg + (r - avg) * factor
                        g = avg + (g - avg) * factor
                        b = avg + (b - avg) * factor
                    }
                }
                AdjustmentKind.CHANNEL_MIXER -> {
                    val source = floatArrayOf(r, g, b)
                    val out = FloatArray(3)
                    for (channel in 0 until 3) {
                        val base = channel * 4
                        out[channel] = source[0] * p(base, if (channel == 0) 1f else 0f) +
                            source[1] * p(base + 1, if (channel == 1) 1f else 0f) +
                            source[2] * p(base + 2, if (channel == 2) 1f else 0f) +
                            p(base + 3) * 255f
                    }
                    if (p(12) > 0.5f) {
                        val gray = if (params.size >= 17) {
                            source[0] * p(13) + source[1] * p(14) +
                                source[2] * p(15) + p(16) * 255f
                        } else out[0]
                        r = gray; g = gray; b = gray
                    } else {
                        r = out[0]; g = out[1]; b = out[2]
                    }
                }
                AdjustmentKind.PHOTO_FILTER -> {
                    val density = p(3, 0.25f).coerceIn(0f, 1f)
                    val filter = floatArrayOf(p(0, 1f), p(1, 0.72f), p(2, 0.35f))
                    val oldLum = 0.299f * r + 0.587f * g + 0.114f * b
                    val source = floatArrayOf(r, g, b)
                    val out = FloatArray(3) { channel ->
                        val multiplied = source[channel] *
                            (0.35f + filter[channel] * 1.3f)
                        source[channel] + (multiplied - source[channel]) *
                            density
                    }
                    r = out[0]; g = out[1]; b = out[2]
                    if (p(4, 1f) > 0.5f) {
                        val newLum = 0.299f * r + 0.587f * g + 0.114f * b
                        if (newLum > 1f) {
                            val scale = oldLum / newLum
                            r *= scale; g *= scale; b *= scale
                        }
                    }
                }
                AdjustmentKind.COLOR_LOOKUP -> {
                    val table = lookupTable
                    if (table != null) {
                        val n = lookupSize
                        fun axis(v: Float): Pair<Int, Float> {
                            val scaled = (v / 255f).coerceIn(0f, 1f) *
                                (n - 1)
                            val base = min(n - 2, scaled.toInt())
                            return base to (scaled - base)
                        }
                        val (r0, fr) = axis(r)
                        val (g0, fg) = axis(g)
                        val (b0, fb) = axis(b)
                        val out = FloatArray(3)
                        for (db in 0..1) {
                            val wb = if (db == 0) 1f - fb else fb
                            for (dg in 0..1) {
                                val wg = if (dg == 0) 1f - fg else fg
                                for (dr in 0..1) {
                                    val wr = if (dr == 0) 1f - fr else fr
                                    val weight = wr * wg * wb
                                    if (weight <= 0f) continue
                                    val index = (((b0 + db) * n +
                                        (g0 + dg)) * n + (r0 + dr)) * 3
                                    out[0] += table[index] * weight
                                    out[1] += table[index + 1] * weight
                                    out[2] += table[index + 2] * weight
                                }
                            }
                        }
                        r = out[0] * 255f
                        g = out[1] * 255f
                        b = out[2] * 255f
                    }
                }
            }
            var outR = r.coerceIn(0f, 255f)
            var outG = g.coerceIn(0f, 255f)
            var outB = b.coerceIn(0f, 255f)
            if (layer.blend != BlendKind.NORMAL) {
                val adjusted = Color.rgb(
                    outR.roundToInt(), outG.roundToInt(), outB.roundToInt()
                )
                val blended = blendColor(layer.blend, c, adjusted)
                outR = blended[0] * 255f
                outG = blended[1] * 255f
                outB = blended[2] * 255f
            }
            val maskAlpha = maskPixels?.let {
                1f - maskDensity * (1f - Color.alpha(it[i]) / 255f)
            } ?: 1f
            val clipMix = clipPixels?.let {
                Color.alpha(it[i]) / 255f
            } ?: 1f
            var blendIfMix = 1f
            val blendIf = layer.blendIf
            if (blendIf != null && blendIf.size >= 8) {
                fun rangeFactor(
                    lum: Float, blackMin: Float, blackMax: Float,
                    whiteMin: Float, whiteMax: Float
                ): Float {
                    var f = 1f
                    if (blackMax > 0.001f) {
                        f *= when {
                            lum <= blackMin -> 0f
                            lum >= blackMax -> 1f
                            else -> (lum - blackMin) / (blackMax - blackMin)
                        }
                    }
                    if (whiteMin < 0.999f) {
                        f *= when {
                            lum >= whiteMax -> 0f
                            lum <= whiteMin -> 1f
                            else -> (whiteMax - lum) / (whiteMax - whiteMin)
                        }
                    }
                    return f.coerceIn(0f, 1f)
                }
                val srcLum = (0.299f * outR + 0.587f * outG +
                    0.114f * outB) / 255f
                val dstLum = (0.299f * Color.red(c) +
                    0.587f * Color.green(c) +
                    0.114f * Color.blue(c)) / 255f
                blendIfMix = rangeFactor(
                    srcLum, blendIf[0], blendIf[1], blendIf[2], blendIf[3]
                ) * rangeFactor(
                    dstLum, blendIf[4], blendIf[5], blendIf[6], blendIf[7]
                )
            }
            val mix = opacity * layer.fillOpacity.coerceIn(0f, 1f) *
                maskAlpha * clipMix * blendIfMix
            pixels[i] = Color.argb(
                a,
                (Color.red(c) + (outR - Color.red(c)) * mix).roundToInt(),
                (Color.green(c) + (outG - Color.green(c)) * mix).roundToInt(),
                (Color.blue(c) + (outB - Color.blue(c)) * mix).roundToInt()
            )
        }
        target.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun rgbToHsl(r: Float, g: Float, b: Float): FloatArray {
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val lightness = (mx + mn) / 2f
        if (mx == mn) return floatArrayOf(0f, 0f, lightness)
        val delta = mx - mn
        val saturation = if (lightness > 0.5f) {
            delta / (2f - mx - mn)
        } else {
            delta / (mx + mn)
        }
        var hue = when (mx) {
            r -> (g - b) / delta + if (g < b) 6f else 0f
            g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        }
        hue *= 60f
        return floatArrayOf(hue, saturation.coerceIn(0f, 1f), lightness)
    }

    private fun hslToRgb(hue: Float, saturation: Float, lightness: Float): FloatArray {
        val h = ((hue % 360f) + 360f) % 360f / 360f
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)
        if (s == 0f) return floatArrayOf(l, l, l)
        val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
        val p = 2f * l - q
        fun channel(t0: Float): Float {
            var t = t0
            if (t < 0f) t += 1f
            if (t > 1f) t -= 1f
            return when {
                t < 1f / 6f -> p + (q - p) * 6f * t
                t < 0.5f -> q
                t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
                else -> p
            }
        }
        return floatArrayOf(
            channel(h + 1f / 3f), channel(h), channel(h - 1f / 3f)
        )
    }

    private fun shiftSaturation(saturation: Float, amount: Float): Float =
        (saturation * (1f + amount)).coerceIn(0f, 1f)

    private fun shiftLightness(lightness: Float, amount: Float): Float =
        if (amount >= 0f) {
            lightness + (1f - lightness) * amount.coerceIn(0f, 1f)
        } else {
            lightness * (1f + amount.coerceIn(-1f, 0f))
        }

    private fun hueRangeWeight(
        hue: Float,
        a: Float,
        b: Float,
        c: Float,
        d: Float
    ): Float {
        fun norm(v: Float): Float = ((v % 360f) + 360f) % 360f
        fun span(from: Float, to: Float): Float {
            var diff = norm(to) - norm(from)
            if (diff < 0f) diff += 360f
            return diff
        }
        val total = span(a, d)
        if (total <= 0f || total >= 360f) return 1f
        val pos = span(a, hue)
        if (pos > total) return 0f
        val rise = span(a, b)
        val fallStart = span(a, c)
        return when {
            pos < rise -> if (rise > 0f) pos / rise else 1f
            pos > fallStart -> {
                val fall = total - fallStart
                if (fall > 0f) (total - pos) / fall else 1f
            }
            else -> 1f
        }.coerceIn(0f, 1f)
    }


    // ---------- Renderização ----------

    private val singleLayerCache =
        object : LinkedHashMap<List<Any?>, Bitmap>(32, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<List<Any?>, Bitmap>
            ): Boolean = size > PerfMode.layerCacheEntries
        }

    private fun renderSingleLayer(layer: Layer, bmp: Bitmap): Bitmap {
        val mask = layer.mask
        if (mask == null && !layer.effects.anyOn &&
            bmp.width == docW && bmp.height == docH
        ) return bmp
        val key = listOf<Any?>(
            layer.id, System.identityHashCode(bmp), bmp.generationId,
            mask?.let { System.identityHashCode(it) }, mask?.generationId,
            layer.effects.copy(), layer.maskDensity, layer.maskFeather,
            layer.maskEdgeContrast, layer.effectsAlphaFromMask, docW, docH
        )
        synchronized(singleLayerCache) {
            singleLayerCache[key]?.let {
                if (!it.isRecycled) return it
            }
        }
        val rendered = renderSingleLayerUncached(layer, bmp)
        synchronized(singleLayerCache) {
            singleLayerCache[key] = rendered
            var totalBytes = singleLayerCache.values.sumOf {
                it.byteCount.toLong()
            }
            val iterator = singleLayerCache.entries.iterator()
            while (totalBytes > PerfMode.layerCacheBytes && iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.value === rendered) continue
                totalBytes -= entry.value.byteCount
                iterator.remove()
            }
        }
        return rendered
    }

    private fun renderSingleLayerUncached(layer: Layer, bmp: Bitmap): Bitmap {
        val mask = layer.mask
        if (mask == null && !layer.effects.anyOn &&
            bmp.width == docW && bmp.height == docH
        ) return bmp
        val temp = blankBitmap()
        val canvas = Canvas(temp)
        if (bmp.width == docW && bmp.height == docH) {
            canvas.drawBitmap(bmp, 0f, 0f, null)
        } else {
            canvas.drawBitmap(bmp, null, Rect(0, 0, docW, docH), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        if (mask != null) {
            val paint = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            val density = layer.maskDensity.coerceIn(0f, 1f)
            val feather = layer.maskFeather.roundToInt().coerceIn(0, 24)
            val contrast = layer.maskEdgeContrast.coerceIn(-1f, 1f)
            if (density >= 0.999f && feather == 0 &&
                kotlin.math.abs(contrast) < 0.001f
            ) {
                canvas.drawBitmap(mask, 0f, 0f, paint)
            } else {
                var effective = mask
                if (feather > 0) effective = blurBitmap(effective, feather)
                val pixels = IntArray(effective.width * effective.height)
                effective.getPixels(
                    pixels, 0, effective.width, 0, 0,
                    effective.width, effective.height
                )
                for (i in pixels.indices) {
                    var a = Color.alpha(pixels[i]) / 255f
                    a = ((a - 0.5f) * (1f + contrast * 2f) + 0.5f)
                        .coerceIn(0f, 1f)
                    a = 1f - (1f - a) * density
                    pixels[i] = Color.argb(
                        (a * 255f).roundToInt(), 255, 255, 255
                    )
                }
                val adjusted = Bitmap.createBitmap(
                    effective.width, effective.height,
                    Bitmap.Config.ARGB_8888
                )
                adjusted.setPixels(
                    pixels, 0, effective.width, 0, 0,
                    effective.width, effective.height
                )
                canvas.drawBitmap(adjusted, 0f, 0f, paint)
            }
        }
        if (!layer.effects.anyOn) return temp
        // Shape/fill do PSD: o alfa do bitmap é o preenchimento (ex.
        // degradê transparente), mas os efeitos do Photoshop usam o
        // alfa da forma (máscara vetorial). Sem isso, um Color Overlay
        // branco 100% ficava semi-transparente e vazava a cor de baixo.
        val alphaSource = if (layer.effectsAlphaFromMask) mask else null
        return applyLayerEffects(temp, layer.effects, alphaSource)
    }

    private fun silhouette(src: Bitmap, color: Int, alpha: Float = 1f): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(src, 0f, 0f, null)
        val paint = Paint().apply {
            this.color = color
            this.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        canvas.drawRect(0f, 0f, src.width.toFloat(), src.height.toFloat(), paint)
        return out
    }

    private fun applyLayerEffects(
        base: Bitmap,
        fx: LayerEffects,
        alphaSource: Bitmap? = null
    ): Bitmap {
        val silSource = alphaSource ?: base
        val w = base.width; val h = base.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val filterPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        if (fx.extrusionOn) {
            val depth = fx.extrusionDepth.coerceIn(1f, 120f)
            val rad = Math.toRadians(fx.extrusionAngle.toDouble())
            val steps = min(40, max(2, depth.roundToInt()))
            val material = fx.extrusionMaterial.coerceIn(0, 4)
            val baseSide = when {
                fx.extrusionSideColor != 0 -> fx.extrusionSideColor
                material == 4 -> Color.rgb(184, 134, 44)
                material == 1 -> Color.rgb(128, 134, 144)
                else -> Color.rgb(96, 96, 104)
            }
            val light = fx.extrusionLight.coerceIn(0f, 1f)
            val gloss = fx.extrusionGloss.coerceIn(0f, 1f)
            // Light facing: sides pointing toward the light angle
            // read brighter, opposite sides darker.
            val lightRad = Math.toRadians(
                fx.extrusionLightAngle.toDouble()
            )
            val facing = (cos(rad - lightRad).toFloat() * 0.5f + 0.5f)
            val taper = fx.extrusionTaper.coerceIn(-0.6f, 0.6f)
            // Alpha bbox center so taper scales around the artwork,
            // not the document center.
            var cx = w / 2f; var cy = h / 2f
            if (taper != 0f) {
                var minX = w; var minY = h; var maxX = -1; var maxY = -1
                val stepPx = max(1, min(w, h) / 256)
                var yy = 0
                while (yy < h) {
                    var xx = 0
                    while (xx < w) {
                        if (Color.alpha(silSource.getPixel(xx, yy)) > 8) {
                            if (xx < minX) minX = xx
                            if (xx > maxX) maxX = xx
                            if (yy < minY) minY = yy
                            if (yy > maxY) maxY = yy
                        }
                        xx += stepPx
                    }
                    yy += stepPx
                }
                if (maxX >= 0) {
                    cx = (minX + maxX) / 2f; cy = (minY + maxY) / 2f
                }
            }
            fun shade(f: Float): Int {
                var mul = 0.45f + 0.55f * (1f - f)
                mul *= 0.65f + 0.7f * facing * light
                when (material) {
                    1 -> mul *= 0.8f + 0.45f *
                        kotlin.math.abs(kotlin.math.sin(f * 9.42f))
                    2 -> mul *= 0.85f + gloss * 0.9f *
                        (1f - f) * (1f - f)
                    3 -> mul *= 0.9f + 0.25f * (1f - f)
                    4 -> mul *= 0.75f + 0.6f *
                        kotlin.math.abs(kotlin.math.sin(f * 6.28f + 0.6f))
                }
                fun ch(v: Int) = (v * mul).roundToInt().coerceIn(0, 255)
                return Color.rgb(
                    ch(Color.red(baseSide)),
                    ch(Color.green(baseSide)),
                    ch(Color.blue(baseSide))
                )
            }
            // One silhouette per distinct shade band (max 12) keeps
            // slider drags cheap while the side still gradients.
            val bands = min(12, steps)
            val bandSils = (0 until bands).map { b ->
                silhouette(silSource, shade((b + 0.5f) / bands))
            }
            for (i in steps downTo 1) {
                val f = i.toFloat() / steps
                val sil = bandSils[min(bands - 1, (f * bands).toInt())]
                val ox = (cos(rad) * depth * f).toFloat()
                val oy = (sin(rad) * depth * f).toFloat()
                val scale = 1f - taper * f
                if (scale == 1f) {
                    canvas.drawBitmap(sil, ox, oy, filterPaint)
                } else {
                    val matrix = android.graphics.Matrix()
                    matrix.setScale(scale, scale, cx, cy)
                    matrix.postTranslate(ox, oy)
                    canvas.drawBitmap(sil, matrix, filterPaint)
                }
            }
        }
        if (fx.outerGlowOn) {
            val glowOpacity = if (fx.outerGlowOpacity >= 0f) {
                fx.outerGlowOpacity.coerceIn(0f, 1f)
            } else 0.85f
            val glow = blurBitmap(
                silhouette(silSource, fx.glowColor, 1f),
                max(
                    1,
                    (fx.glowSize * (1f - fx.outerGlowChoke.coerceIn(0f, 1f) *
                        0.5f)).roundToInt()
                )
            )
            if (fx.outerGlowBlend == BlendKind.NORMAL) {
                val glowPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (glowOpacity * 255f).roundToInt()
                }
                canvas.drawBitmap(glow, 0f, 0f, glowPaint)
                if (fx.outerGlowOpacity < 0f) {
                    canvas.drawBitmap(glow, 0f, 0f, glowPaint)
                }
            } else {
                blendBitmaps(out, glow, fx.outerGlowBlend, glowOpacity)
            }
        }
        if (fx.shadowOn) {
            val shadow = blurBitmap(
                silhouette(silSource, fx.shadowColor, fx.shadowOpacity),
                max(1, fx.shadowBlur.roundToInt())
            )
            canvas.drawBitmap(shadow, fx.shadowX, fx.shadowY, filterPaint)
        }
        if (fx.strokeOn && fx.strokePos != 0) {
            val size = fx.strokeSize.coerceIn(1f, 40f) *
                if (fx.strokePos == 1) 0.6f else 1f
            val sil = silhouette(silSource, fx.strokeColor, fx.strokeOpacity)
            val dirs = 16
            for (i in 0 until dirs) {
                val angle = i * 2.0 * Math.PI / dirs
                canvas.drawBitmap(
                    sil,
                    (cos(angle) * size).toFloat(),
                    (sin(angle) * size).toFloat(),
                    filterPaint
                )
            }
        }
        val content = base.copy(Bitmap.Config.ARGB_8888, true)
        val contentCanvas = Canvas(content)
        if (fx.colorOverlayOn) {
            if (fx.overlayBlend == BlendKind.NORMAL && alphaSource != null) {
                contentCanvas.drawBitmap(
                    silhouette(alphaSource, fx.overlayColor, fx.overlayOpacity),
                    0f, 0f, filterPaint
                )
            } else if (fx.overlayBlend == BlendKind.NORMAL) {
                val paint = Paint().apply {
                    color = fx.overlayColor
                    alpha = (fx.overlayOpacity.coerceIn(0f, 1f) * 255f)
                        .roundToInt()
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                }
                contentCanvas.drawRect(
                    0f, 0f, w.toFloat(), h.toFloat(), paint
                )
            } else {
                blendBitmaps(
                    content,
                    silhouette(silSource, fx.overlayColor, 1f),
                    fx.overlayBlend,
                    fx.overlayOpacity
                )
            }
        }
        if (fx.gradientOn) {
            val basePixels = IntArray(w * h)
            content.getPixels(basePixels, 0, w, 0, 0, w, h)
            val maskPixels = alphaSource?.let {
                val arr = IntArray(w * h)
                it.getPixels(arr, 0, w, 0, 0, w, h)
                arr
            }
            val rad = Math.toRadians(fx.gradientAngle.toDouble())
            val dx = cos(rad).toFloat()
            val dy = -sin(rad).toFloat()
            val extent = maxOf(
                1f, (kotlin.math.abs(dx) * w + kotlin.math.abs(dy) * h) / 2f
            )
            val stop0 = fx.gradientStop0.coerceIn(0f, 1f)
            val stop1 = maxOf(stop0 + 0.001f, fx.gradientStop1.coerceIn(0f, 1f))
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val i = y * w + x
                    val base = basePixels[i]
                    val baseAlpha = Color.alpha(base)
                    val maskAlpha = maskPixels?.let { Color.alpha(it[i]) }
                        ?: baseAlpha
                    if (maskAlpha == 0) continue
                    var t = ((x - w / 2f) * dx + (y - h / 2f) * dy) /
                        (2f * extent) + 0.5f
                    t = 0.5f + (t - 0.5f) /
                        fx.gradientScale.coerceIn(0.01f, 10f)
                    if (fx.gradientReverse) t = 1f - t
                    val f = ((t - stop0) / (stop1 - stop0))
                        .coerceIn(0f, 1f)
                    fun mixChannel(a: Int, b: Int): Int =
                        (a + (b - a) * f).roundToInt().coerceIn(0, 255)
                    val grad = Color.rgb(
                        mixChannel(
                            Color.red(fx.gradientColor),
                            Color.red(fx.gradientColor2)
                        ),
                        mixChannel(
                            Color.green(fx.gradientColor),
                            Color.green(fx.gradientColor2)
                        ),
                        mixChannel(
                            Color.blue(fx.gradientColor),
                            Color.blue(fx.gradientColor2)
                        )
                    )
                    val gradAlpha = fx.gradientOpacity.coerceIn(0f, 1f) *
                        (fx.gradientAlpha0.coerceIn(0f, 1f) +
                            (fx.gradientAlpha1.coerceIn(0f, 1f) -
                                fx.gradientAlpha0.coerceIn(0f, 1f)) * f)
                    if (gradAlpha <= 0f) continue
                    val blended = if (fx.gradientBlend == BlendKind.NORMAL) {
                        floatArrayOf(
                            Color.red(grad) / 255f,
                            Color.green(grad) / 255f,
                            Color.blue(grad) / 255f
                        )
                    } else {
                        blendColor(fx.gradientBlend, base, grad)
                    }
                    basePixels[i] = Color.argb(
                        maxOf(
                            baseAlpha,
                            (maskAlpha * gradAlpha).roundToInt()
                        ),
                        (Color.red(base) +
                            (blended[0] * 255f - Color.red(base)) *
                            gradAlpha).roundToInt().coerceIn(0, 255),
                        (Color.green(base) +
                            (blended[1] * 255f - Color.green(base)) *
                            gradAlpha).roundToInt().coerceIn(0, 255),
                        (Color.blue(base) +
                            (blended[2] * 255f - Color.blue(base)) *
                            gradAlpha).roundToInt().coerceIn(0, 255)
                    )
                }
            }
            content.setPixels(basePixels, 0, w, 0, 0, w, h)
        }
        if (fx.innerGlowOn) {
            // Photoshop inner glow grows from the edge (or center) of
            // the layer alpha inward; it never floods the interior.
            // The old code painted a filled blue silhouette (the
            // default glow color) over the whole shape, which turned
            // a red YouTube logo blue/purple.
            val glowColor = if (fx.innerGlowColor != 0) {
                fx.innerGlowColor
            } else fx.glowColor
            val glowOpacity = if (fx.innerGlowOpacity >= 0f) {
                fx.innerGlowOpacity.coerceIn(0f, 1f)
            } else 0.9f
            val glowSize = if (fx.innerGlowSize > 0f) {
                fx.innerGlowSize
            } else fx.glowSize / 2f
            val choke = fx.innerGlowChoke.coerceIn(0f, 1f)
            val radius = max(
                1, (glowSize * (1f + choke)).roundToInt()
            ).coerceAtMost(250)
            val blurred = blurBitmap(
                silhouette(silSource, Color.WHITE, 1f), radius
            )
            val silPixels = IntArray(w * h)
            silSource.getPixels(silPixels, 0, w, 0, 0, w, h)
            val blurPixels = IntArray(w * h)
            blurred.getPixels(blurPixels, 0, w, 0, 0, w, h)
            val contentPixels = IntArray(w * h)
            content.getPixels(contentPixels, 0, w, 0, 0, w, h)
            for (i in contentPixels.indices) {
                val silAlpha = Color.alpha(silPixels[i]) / 255f
                if (silAlpha <= 0f) continue
                val blurAlpha = Color.alpha(blurPixels[i]) / 255f
                var factor = if (fx.innerGlowCenter) {
                    blurAlpha
                } else {
                    ((1f - blurAlpha) * 2f).coerceIn(0f, 1f)
                }
                factor = (factor * silAlpha * glowOpacity)
                    .coerceIn(0f, 1f)
                if (factor <= 0f) continue
                val base = contentPixels[i]
                val blended = if (fx.innerGlowBlend == BlendKind.NORMAL) {
                    floatArrayOf(
                        Color.red(glowColor) / 255f,
                        Color.green(glowColor) / 255f,
                        Color.blue(glowColor) / 255f
                    )
                } else {
                    blendColor(fx.innerGlowBlend, base, glowColor)
                }
                contentPixels[i] = Color.argb(
                    Color.alpha(base),
                    (Color.red(base) +
                        (blended[0] * 255f - Color.red(base)) * factor)
                        .roundToInt().coerceIn(0, 255),
                    (Color.green(base) +
                        (blended[1] * 255f - Color.green(base)) * factor)
                        .roundToInt().coerceIn(0, 255),
                    (Color.blue(base) +
                        (blended[2] * 255f - Color.blue(base)) * factor)
                        .roundToInt().coerceIn(0, 255)
                )
            }
            content.setPixels(contentPixels, 0, w, 0, 0, w, h)
        }
        if (fx.innerShadowOn) {
            val shadowOpacity = if (fx.innerShadowOpacity >= 0f) {
                fx.innerShadowOpacity.coerceIn(0f, 1f)
            } else 0.85f
            val blurred = blurBitmap(
                silhouette(silSource, fx.innerShadowColor, 1f),
                max(1, fx.innerShadowBlur.roundToInt())
            )
            val clipped = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cc = Canvas(clipped)
            cc.drawBitmap(blurred, fx.innerShadowX, fx.innerShadowY, filterPaint)
            val erase = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            }
            cc.drawBitmap(blurred, 0f, 0f, erase)
            val clipPaint = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            cc.drawBitmap(silSource, 0f, 0f, clipPaint)
            if (fx.innerShadowBlend == BlendKind.NORMAL) {
                val shadowPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (shadowOpacity * 255f).roundToInt()
                }
                contentCanvas.drawBitmap(clipped, 0f, 0f, shadowPaint)
            } else {
                blendBitmaps(
                    content, clipped, fx.innerShadowBlend, shadowOpacity
                )
            }
        }
        if (fx.bevelOn) {
            // Bevel & Emboss shaded directly into the pixel arrays.
            // The previous version built several full-size pass
            // bitmaps and ran blendBitmaps over each one; on a large
            // document that was slow enough that the canvas looked
            // frozen, and the shading itself was too weak to see
            // (white highlight on white text, ~19% shadow on a 4px
            // edge). One alpha height field + direct shading is
            // both faster and clearly visible.
            val size = if (fx.bevelSize.isFinite()) {
                fx.bevelSize.coerceIn(1f, 100f)
            } else 10f
            val depth = if (fx.bevelDepth.isFinite()) {
                fx.bevelDepth.coerceIn(0f, 1000f) / 100f
            } else 1.8f
            val soften = if (fx.bevelSoften.isFinite()) {
                fx.bevelSoften.coerceIn(0f, 50f)
            } else 0f
            val style = fx.bevelStyle.coerceIn(0, 3)
            val direction = if (fx.bevelDirection == 1) -1f else 1f
            val blurRadius = when (fx.bevelTechnique) {
                1 -> max(1, (size * 0.45f).roundToInt())
                2 -> max(1, (size * 0.7f).roundToInt())
                else -> max(1, size.roundToInt())
            }
            val silPixels = IntArray(w * h)
            silSource.getPixels(silPixels, 0, w, 0, 0, w, h)
            var heights = FloatArray(w * h) {
                Color.alpha(silPixels[it]) / 255f
            }
            fun boxBlurAlpha(
                src: FloatArray, radius: Int
            ): FloatArray {
                if (radius < 1) return src
                val tmp = FloatArray(w * h)
                val window = (radius * 2 + 1).toFloat()
                for (y in 0 until h) {
                    val row = y * w
                    var sum = 0f
                    for (x in -radius..radius) {
                        sum += src[row + x.coerceIn(0, w - 1)]
                    }
                    for (x in 0 until w) {
                        tmp[row + x] = sum / window
                        sum -= src[row + (x - radius).coerceIn(0, w - 1)]
                        sum += src[row + (x + radius + 1).coerceIn(0, w - 1)]
                    }
                }
                val dst = FloatArray(w * h)
                for (x in 0 until w) {
                    var sum = 0f
                    for (y in -radius..radius) {
                        sum += tmp[y.coerceIn(0, h - 1) * w + x]
                    }
                    for (y in 0 until h) {
                        dst[y * w + x] = sum / window
                        sum -= tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                        sum += tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                    }
                }
                return dst
            }
            // Two passes approximate a gaussian relief profile.
            heights = boxBlurAlpha(boxBlurAlpha(heights, blurRadius), blurRadius)
            if (soften >= 1f) {
                heights = boxBlurAlpha(
                    heights, soften.roundToInt().coerceIn(1, 50)
                )
            }
            fun contour(v: Float): Float = when (fx.bevelGlossContour) {
                1 -> kotlin.math.sin(
                    v.coerceIn(0f, 1f) * Math.PI / 2
                ).toFloat()
                2 -> kotlin.math.sqrt(v.coerceIn(0f, 1f))
                3 -> {
                    val t = v.coerceIn(0f, 1f)
                    t * t * (3f - 2f * t)
                }
                else -> v.coerceIn(0f, 1f)
            }
            for (i in heights.indices) {
                var v = heights[i]
                v = when (fx.bevelTechnique) {
                    1 -> ((v - 0.5f) * 1.9f + 0.5f).coerceIn(0f, 1f)
                    2 -> v * v * (3f - 2f * v)
                    else -> v
                }
                if (style == 3) v = kotlin.math.abs(v - 0.5f) * 2f
                heights[i] = v
            }
            val angleRad = Math.toRadians(
                (if (fx.bevelAngle.isFinite()) fx.bevelAngle else 120f)
                    .toDouble()
            )
            val altitudeRad = Math.toRadians(
                (if (fx.bevelAltitude.isFinite()) fx.bevelAltitude
                else 30f).coerceIn(0f, 90f).toDouble()
            )
            val lightX = (cos(altitudeRad) * cos(angleRad)).toFloat()
            val lightY = (-cos(altitudeRad) * sin(angleRad)).toFloat()
            val lightZ = sin(altitudeRad).toFloat()
            val slopeScale = size * depth * 2.4f * direction
            val step = max(1, (size / 3f).roundToInt())
            val hiColor = fx.bevelHighlightColor
            val shColor = fx.bevelShadowColor
            val hiOpacity = fx.bevelHighlightOpacity.coerceIn(0f, 1f)
            val shOpacity = fx.bevelShadowOpacity.coerceIn(0f, 1f)
            val contentPixels = IntArray(w * h)
            content.getPixels(contentPixels, 0, w, 0, 0, w, h)
            val outPixels = IntArray(w * h)
            out.getPixels(outPixels, 0, w, 0, 0, w, h)
            parallelPixels(w * h) { i ->
                val x = i % w
                val y = i / w
                val silAlpha = Color.alpha(silPixels[i]) / 255f
                val outside = (1f - silAlpha) *
                    (heights[i] * 5f).coerceIn(0f, 1f)
                val region = when (style) {
                    0 -> outside
                    1 -> silAlpha
                    else -> maxOf(silAlpha, outside)
                }
                if (region <= 0.003f || depth <= 0f) {
                    return@parallelPixels
                }
                val left = heights[y * w + max(0, x - step)]
                val right = heights[y * w + min(w - 1, x + step)]
                val up = heights[max(0, y - step) * w + x]
                val down = heights[min(h - 1, y + step) * w + x]
                val gx = (right - left) / (2f * step) * slopeScale
                val gy = (down - up) / (2f * step) * slopeScale
                if (gx == 0f && gy == 0f) return@parallelPixels
                val invLen = 1f / kotlin.math.sqrt(
                    gx * gx + gy * gy + 1f
                )
                val diffuse = (-gx * lightX - gy * lightY + lightZ) *
                    invLen
                val delta = diffuse - lightZ
                if (delta == 0f) return@parallelPixels
                val isHighlight = delta > 0f
                val shadeColor = if (isHighlight) hiColor else shColor
                val shadeBlend = if (isHighlight) {
                    fx.bevelHighlightBlend
                } else fx.bevelShadowBlend
                val shadeOpacity = if (isHighlight) {
                    hiOpacity
                } else shOpacity
                var f = contour(
                    (kotlin.math.abs(delta) * 2.7f).coerceIn(0f, 1f)
                ) * region * shadeOpacity
                if (f <= 0.003f) return@parallelPixels
                val inside = style != 0 && silAlpha > 0.02f
                if (inside) {
                    val base = contentPixels[i]
                    val blended = if (shadeBlend == BlendKind.NORMAL) {
                        floatArrayOf(
                            Color.red(shadeColor) / 255f,
                            Color.green(shadeColor) / 255f,
                            Color.blue(shadeColor) / 255f
                        )
                    } else {
                        blendColor(shadeBlend, base, shadeColor)
                    }
                    val a = (f * silAlpha).coerceIn(0f, 1f)
                    contentPixels[i] = Color.argb(
                        Color.alpha(base),
                        (Color.red(base) +
                            (blended[0] * 255f - Color.red(base)) * a)
                            .roundToInt().coerceIn(0, 255),
                        (Color.green(base) +
                            (blended[1] * 255f - Color.green(base)) * a)
                            .roundToInt().coerceIn(0, 255),
                        (Color.blue(base) +
                            (blended[2] * 255f - Color.blue(base)) * a)
                            .roundToInt().coerceIn(0, 255)
                    )
                } else if (style != 1) {
                    // Relief outside the edge, alpha-over whatever
                    // glow/shadow already sits on the output.
                    val base = outPixels[i]
                    val baseA = Color.alpha(base) / 255f
                    val a = (f * (1f - silAlpha)).coerceIn(0f, 1f)
                    val outA = a + baseA * (1f - a)
                    if (outA <= 0f) return@parallelPixels
                    fun over(src: Int, dst: Int): Int =
                        ((src * a + dst * baseA * (1f - a)) / outA)
                            .roundToInt().coerceIn(0, 255)
                    outPixels[i] = Color.argb(
                        (outA * 255f).roundToInt(),
                        over(Color.red(shadeColor), Color.red(base)),
                        over(Color.green(shadeColor), Color.green(base)),
                        over(Color.blue(shadeColor), Color.blue(base))
                    )
                }
            }
            content.setPixels(contentPixels, 0, w, 0, 0, w, h)
            out.setPixels(outPixels, 0, w, 0, 0, w, h)
        }
        if (fx.satinOn) {
            val size = fx.satinSize.coerceIn(2f, 80f)
            val blurred = blurBitmap(
                silhouette(silSource, Color.BLACK, fx.satinOpacity),
                max(1, size.roundToInt())
            )
            val clipped = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cc = Canvas(clipped)
            cc.drawBitmap(blurred, size * 0.35f, size * 0.35f, filterPaint)
            cc.drawBitmap(blurred, -size * 0.35f, -size * 0.35f, filterPaint)
            val erase = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            }
            cc.drawBitmap(silSource, 0f, 0f, erase)
            val clipPaint = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            cc.drawBitmap(silSource, 0f, 0f, clipPaint)
            contentCanvas.drawBitmap(clipped, 0f, 0f, filterPaint)
        }
        if (fx.patternOn) {
            val cell = fx.patternScale.coerceIn(6f, 96f)
            val pattern = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val pc = Canvas(pattern)
            val paint = Paint().apply {
                color = fx.overlayColor
                alpha = (fx.patternOpacity.coerceIn(0f, 1f) * 255f)
                    .roundToInt()
            }
            var row = 0
            var y = 0f
            while (y < h) {
                var x = if (row % 2 == 0) 0f else -cell
                while (x < w) {
                    pc.drawRect(x, y, x + cell, y + cell, paint)
                    x += cell * 2f
                }
                y += cell
                row++
            }
            val clipPaint = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            pc.drawBitmap(silSource, 0f, 0f, clipPaint)
            contentCanvas.drawBitmap(pattern, 0f, 0f, filterPaint)
        }
        if (fx.gridOn) {
            // Drawn straight onto the content: no extra full-size
            // bitmap per slider step (that allocation, repeated while
            // dragging, is what crashed large documents), and visible
            // even on a transparent layer instead of being clipped
            // away by the layer alpha.
            val cell = if (fx.gridCell.isFinite()) {
                fx.gridCell.coerceIn(6f, 160f)
            } else 28f
            val line = if (fx.gridLine.isFinite()) {
                fx.gridLine.coerceIn(0.5f, 24f)
            } else 3f
            val opacity = if (fx.gridOpacity.isFinite()) {
                fx.gridOpacity.coerceIn(0f, 1f)
            } else 0.85f
            val angle = if (fx.gridAngle.isFinite()) {
                fx.gridAngle.coerceIn(-90f, 90f)
            } else 0f
            if (opacity > 0f) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = fx.gridColor
                    alpha = (opacity * 255f).roundToInt()
                    strokeWidth = line
                }
                val diag = kotlin.math.hypot(w.toFloat(), h.toFloat())
                contentCanvas.save()
                contentCanvas.clipRect(0f, 0f, w.toFloat(), h.toFloat())
                contentCanvas.rotate(angle, w / 2f, h / 2f)
                var gx = w / 2f
                while (gx > w / 2f - diag) gx -= cell
                while (gx < w / 2f + diag) {
                    contentCanvas.drawLine(
                        gx, h / 2f - diag, gx, h / 2f + diag, paint
                    )
                    gx += cell
                }
                var gy = h / 2f
                while (gy > h / 2f - diag) gy -= cell
                while (gy < h / 2f + diag) {
                    contentCanvas.drawLine(
                        w / 2f - diag, gy, w / 2f + diag, gy, paint
                    )
                    gy += cell
                }
                contentCanvas.restore()
            }
        }
        if (fx.strokeOn && fx.strokePos == 0) {
            val size = fx.strokeSize.coerceIn(1f, 40f)
            val sil = silhouette(silSource, fx.strokeColor, fx.strokeOpacity)
            val ring = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val rc = Canvas(ring)
            rc.drawBitmap(sil, 0f, 0f, filterPaint)
            val erase = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            }
            for (i in 0 until 12) {
                val angle = i * 2.0 * Math.PI / 12
                rc.drawBitmap(
                    silSource,
                    (cos(angle) * size).toFloat(),
                    (sin(angle) * size).toFloat(),
                    erase
                )
            }
            contentCanvas.drawBitmap(ring, 0f, 0f, filterPaint)
        }
        canvas.drawBitmap(content, 0f, 0f, filterPaint)
        return out
    }

    private fun modulateBlendIf(
        rendered: Bitmap,
        backdrop: Bitmap,
        blendIf: FloatArray?
    ): Bitmap {
        if (blendIf == null || blendIf.size < 8) return rendered
        val srcActive = blendIf[0] > 0.001f || blendIf[1] > 0.001f ||
            blendIf[2] < 0.999f || blendIf[3] < 0.999f
        val dstActive = blendIf[4] > 0.001f || blendIf[5] > 0.001f ||
            blendIf[6] < 0.999f || blendIf[7] < 0.999f
        if (!srcActive && !dstActive) return rendered
        fun factor(lum: Float, blackMin: Float, blackMax: Float,
                   whiteMin: Float, whiteMax: Float): Float {
            var f = 1f
            if (blackMax > 0.001f) {
                f *= when {
                    lum <= blackMin -> 0f
                    lum >= blackMax -> 1f
                    else -> (lum - blackMin) / (blackMax - blackMin)
                }
            }
            if (whiteMin < 0.999f) {
                f *= when {
                    lum >= whiteMax -> 0f
                    lum <= whiteMin -> 1f
                    else -> (whiteMax - lum) / (whiteMax - whiteMin)
                }
            }
            return f.coerceIn(0f, 1f)
        }
        val w = rendered.width
        val h = rendered.height
        val srcPixels = IntArray(w * h)
        rendered.getPixels(srcPixels, 0, w, 0, 0, w, h)
        val dstPixels = if (dstActive && backdrop.width == w &&
            backdrop.height == h
        ) {
            IntArray(w * h).also { backdrop.getPixels(it, 0, w, 0, 0, w, h) }
        } else null
        for (i in srcPixels.indices) {
            val c = srcPixels[i]
            val alpha = Color.alpha(c)
            if (alpha == 0) continue
            var f = 1f
            if (srcActive) {
                val lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) +
                    0.114f * Color.blue(c)) / 255f
                f *= factor(lum, blendIf[0], blendIf[1], blendIf[2], blendIf[3])
            }
            if (dstPixels != null) {
                val d = dstPixels[i]
                val lum = (0.299f * Color.red(d) + 0.587f * Color.green(d) +
                    0.114f * Color.blue(d)) / 255f *
                    (Color.alpha(d) / 255f)
                f *= factor(lum, blendIf[4], blendIf[5], blendIf[6], blendIf[7])
            }
            if (f < 0.999f) {
                srcPixels[i] = Color.argb(
                    (alpha * f).roundToInt(),
                    Color.red(c), Color.green(c), Color.blue(c)
                )
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(srcPixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun renderLayers(previewActive: Bitmap?, skipActive: Boolean = false, skipIndex: Int = -1): Bitmap {
        syncCloneLayers()
        val snapshot = layersSnapshot()
        return renderLevel(snapshot, 0, previewActive, skipActive, null, skipIndex)
    }

    private class PrefixEntry(
        val bitmap: Bitmap,
        val clipRendered: Bitmap?,
        val clipBaseIndex: Int,
        val drawnAny: Boolean
    )

    private val prefixCache =
        object : LinkedHashMap<List<Any?>, PrefixEntry>(16, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<List<Any?>, PrefixEntry>
            ): Boolean = size > 24
        }

    private fun layerRenderSignature(layer: Layer): List<Any?> = listOf(
        layer.id, layer.visible, layer.opacity, layer.blend,
        layer.clipped, layer.fillOpacity, layer.isGroup, layer.groupId,
        layer.parentGroupId, layer.groupPassThrough, layer.isPsdFallback,
        layer.effectsAlphaFromMask, layer.maskDensity, layer.maskFeather,
        layer.maskEdgeContrast, layer.effects.copy(),
        layer.adjustment?.kind, layer.adjustment?.params?.toList(),
        layer.blendIf?.toList(),
        System.identityHashCode(layer.bitmap), layer.bitmap.generationId,
        layer.mask?.let { System.identityHashCode(it) },
        layer.mask?.generationId
    )

    private fun renderLevel(
        snapshot: List<Layer>,
        parentGroupId: Int,
        previewActive: Bitmap?,
        skipActive: Boolean,
        initial: Bitmap?,
        skipIndex: Int = -1
    ): Bitmap {
        var out = initial ?: blankBitmap()
        var canvas = Canvas(out)
        var drawnAny = initial != null
        var clipBase: Layer? = null
        var clipBaseRendered: Bitmap? = null
        // Cache de prefixo do composite (só nível superior, sem preview):
        // ocultar/mostrar um grupo do topo reaproveita tudo que está
        // abaixo dele em vez de recompor dezenas de camadas e ajustes
        // em resolução total a cada toque no olho.
        val cacheable = parentGroupId == 0 && initial == null &&
            previewActive == null && !skipActive && skipIndex < 0 && snapshot.size > 6
        val signatures = if (cacheable) {
            snapshot.map { layerRenderSignature(it) }
        } else emptyList()
        fun prefixKey(end: Int): List<Any?> = buildList {
            add(docW); add(docH)
            for (i in 0 until end) addAll(signatures[i])
            // Children of a group inside the prefix may sit after the
            // cut; their state is already baked into the bitmap.
            val groupIds = snapshot.take(end)
                .filter { it.isGroup }.map { it.groupId }.toSet()
            if (groupIds.isNotEmpty()) {
                for (i in end until snapshot.size) {
                    if (snapshot[i].groupId in groupIds ||
                        snapshot[i].parentGroupId in groupIds
                    ) {
                        addAll(signatures[i])
                    }
                }
            }
        }
        var startIndex = 0
        if (cacheable) {
            var best = 0
            var bestEntry: PrefixEntry? = null
            synchronized(prefixCache) {
                for (end in snapshot.size downTo 1) {
                    val entry = prefixCache[prefixKey(end)]
                    if (entry != null && !entry.bitmap.isRecycled) {
                        best = end
                        bestEntry = entry
                        break
                    }
                }
            }
            val entry = bestEntry
            if (entry != null && best > 0) {
                out = entry.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                canvas = Canvas(out)
                clipBase = snapshot.getOrNull(entry.clipBaseIndex)
                clipBaseRendered = entry.clipRendered
                val base = clipBase
                if (clipBaseRendered == null && base != null &&
                    base.isGroup && base.visible &&
                    snapshot.getOrNull(best)?.clipped == true
                ) {
                    clipBaseRendered = renderLevel(
                        snapshot, base.groupId, previewActive,
                        skipActive, null, skipIndex
                    )
                }
                drawnAny = entry.drawnAny
                startIndex = best
            }
        }
        fun putPrefix(end: Int) {
            val entry = PrefixEntry(
                out.copy(Bitmap.Config.ARGB_8888, true),
                clipBaseRendered,
                clipBase?.let { snapshot.indexOf(it) } ?: -1,
                drawnAny
            )
            synchronized(prefixCache) {
                prefixCache[prefixKey(end)] = entry
                fun entryBytes(e: PrefixEntry): Long =
                    e.bitmap.byteCount.toLong() +
                        (e.clipRendered?.byteCount?.toLong() ?: 0L)
                var bytes = prefixCache.values.sumOf { entryBytes(it) }
                val iter = prefixCache.entries.iterator()
                while (bytes > PerfMode.layerCacheBytes && iter.hasNext()) {
                    val e = iter.next()
                    if (e.value === entry) continue
                    bytes -= entryBytes(e.value)
                    iter.remove()
                }
            }
        }
        var topLevelCount = 0
        var lastTopWasGroup = false
        fun groupExists(id: Int): Boolean =
            id != 0 && snapshot.any { it.isGroup && it.groupId == id }
        snapshot.forEachIndexed { index, layer ->
            if (index < startIndex) return@forEachIndexed
            if ((skipActive && index == activeIndex) || index == skipIndex) return@forEachIndexed
            if (cacheable) {
                val topLevel = if (layer.isGroup) {
                    (if (groupExists(layer.parentGroupId)) {
                        layer.parentGroupId
                    } else 0) == 0
                } else {
                    (if (groupExists(layer.groupId)) layer.groupId else 0) == 0
                }
                if (topLevel) {
                    if (index > startIndex &&
                        (lastTopWasGroup || topLevelCount % 8 == 0)
                    ) {
                        putPrefix(index)
                    }
                    topLevelCount++
                    lastTopWasGroup = layer.isGroup
                }
            }
            if (layer.isGroup) {
                val effectiveParent = if (groupExists(layer.parentGroupId)) {
                    layer.parentGroupId
                } else 0
                if (effectiveParent != parentGroupId) return@forEachIndexed
                if (!layer.visible) {
                    clipBase = layer
                    clipBaseRendered = blankBitmap()
                    return@forEachIndexed
                }
                val directPassThrough = layer.groupPassThrough &&
                    layer.opacity >= 0.999f && layer.mask == null &&
                    !layer.effects.anyOn && layer.blendIf == null &&
                    layer.blend == BlendKind.NORMAL && !layer.clipped &&
                    layer.fillOpacity >= 0.999f
                if (directPassThrough) {
                    renderLevel(
                        snapshot, layer.groupId, previewActive, skipActive, out, skipIndex
                    )
                    clipBase = layer
                    val clippedFollows = snapshot.drop(index + 1)
                        .takeWhile { it.clipped }
                        .isNotEmpty()
                    clipBaseRendered = if (clippedFollows) {
                        renderLevel(
                            snapshot, layer.groupId, previewActive,
                            skipActive, null, skipIndex
                        )
                    } else null
                    drawnAny = true
                } else if (layer.groupPassThrough &&
                    layer.blend == BlendKind.NORMAL && !layer.clipped &&
                    !layer.effects.anyOn
                ) {
                    val backdrop = out.copy(
                        Bitmap.Config.ARGB_8888, true
                    )
                    val result = renderLevel(
                        snapshot, layer.groupId, previewActive, skipActive,
                        out.copy(Bitmap.Config.ARGB_8888, true), skipIndex
                    )
                    val groupAlpha = layer.opacity.coerceIn(0f, 1f) *
                        layer.fillOpacity.coerceIn(0f, 1f)
                    val maskPixels = layer.mask?.let { maskBmp ->
                        IntArray(docW * docH).also {
                            maskBmp.getPixels(it, 0, docW, 0, 0, docW, docH)
                        }
                    }
                    val backPixels = IntArray(docW * docH)
                    backdrop.getPixels(backPixels, 0, docW, 0, 0, docW, docH)
                    val resultPixels = IntArray(docW * docH)
                    result.getPixels(resultPixels, 0, docW, 0, 0, docW, docH)
                    val blendIf = layer.blendIf
                    for (i in resultPixels.indices) {
                        var f = groupAlpha
                        if (maskPixels != null) {
                            f *= Color.alpha(maskPixels[i]) / 255f
                        }
                        if (blendIf != null && blendIf.size >= 8) {
                            val lum = (0.299f * Color.red(resultPixels[i]) +
                                0.587f * Color.green(resultPixels[i]) +
                                0.114f * Color.blue(resultPixels[i])) / 255f
                            if (blendIf[1] > 0.001f) {
                                f *= when {
                                    lum <= blendIf[0] -> 0f
                                    lum >= blendIf[1] -> 1f
                                    else -> (lum - blendIf[0]) /
                                        (blendIf[1] - blendIf[0])
                                }
                            }
                            if (blendIf[2] < 0.999f) {
                                f *= when {
                                    lum >= blendIf[3] -> 0f
                                    lum <= blendIf[2] -> 1f
                                    else -> (blendIf[3] - lum) /
                                        (blendIf[3] - blendIf[2])
                                }
                            }
                        }
                        f = f.coerceIn(0f, 1f)
                        if (f >= 0.999f) continue
                        val b = backPixels[i]
                        val r = resultPixels[i]
                        resultPixels[i] = Color.argb(
                            (Color.alpha(b) + (Color.alpha(r) -
                                Color.alpha(b)) * f).roundToInt(),
                            (Color.red(b) + (Color.red(r) -
                                Color.red(b)) * f).roundToInt(),
                            (Color.green(b) + (Color.green(r) -
                                Color.green(b)) * f).roundToInt(),
                            (Color.blue(b) + (Color.blue(r) -
                                Color.blue(b)) * f).roundToInt()
                        )
                    }
                    out.setPixels(resultPixels, 0, docW, 0, 0, docW, docH)
                    clipBase = layer
                    clipBaseRendered = result
                    drawnAny = true
                } else {
                    val isolated = renderLevel(
                        snapshot, layer.groupId, previewActive, skipActive, null, skipIndex
                    )
                    var renderedGroup = renderSingleLayer(layer, isolated)
                    if (layer.clipped && clipBaseRendered != null &&
                        clipBase !== layer
                    ) {
                        val clippedGroup = blankBitmap()
                        val groupCanvas = Canvas(clippedGroup)
                        groupCanvas.drawBitmap(renderedGroup, 0f, 0f, null)
                        val groupClipPaint = Paint().apply {
                            xfermode = PorterDuffXfermode(
                                PorterDuff.Mode.DST_IN
                            )
                        }
                        groupCanvas.drawBitmap(
                            clipBaseRendered, 0f, 0f, groupClipPaint
                        )
                        renderedGroup = clippedGroup
                    }
                    renderedGroup = modulateBlendIf(
                        renderedGroup, out, layer.blendIf
                    )
                    val groupAlpha = layer.opacity.coerceIn(0f, 1f) *
                        layer.fillOpacity.coerceIn(0f, 1f)
                    if (layer.blend.isCustom) {
                        blendBitmaps(
                            out, renderedGroup, layer.blend, groupAlpha
                        )
                    } else {
                        val paint = Paint().apply {
                            alpha = (groupAlpha * 255).roundToInt()
                        }
                        canvas.drawBitmap(renderedGroup, 0f, 0f, paint)
                    }
                    clipBase = layer
                    clipBaseRendered = renderedGroup
                    drawnAny = true
                }
                return@forEachIndexed
            }
            val effectiveGroup = if (groupExists(layer.groupId)) {
                layer.groupId
            } else 0
            if (effectiveGroup != parentGroupId) return@forEachIndexed
            val bmp = if (index == activeIndex && previewActive != null) {
                previewActive
            } else layer.bitmap
            if (layer.adjustment != null) {
                if (layer.visible) {
                    if (layer.clipped) {
                        if (clipBase != null && clipBase?.visible != false &&
                            clipBaseRendered != null
                        ) {
                            applyAdjustmentLayer(out, layer, clipBaseRendered)
                        }
                    } else {
                        applyAdjustmentLayer(out, layer)
                    }
                }
                return@forEachIndexed
            }
            var rendered: Bitmap? = null
            if (!layer.clipped) {
                clipBase = layer
                if (layer.visible) {
                    rendered = renderSingleLayer(layer, bmp)
                    clipBaseRendered = rendered
                } else {
                    clipBaseRendered = blankBitmap()
                }
            }
            if (!layer.visible) return@forEachIndexed
            if (layer.clipped && clipBase?.visible == false) {
                return@forEachIndexed
            }
            var renderedLayer = rendered ?: renderSingleLayer(layer, bmp)
            if (layer.clipped && clipBaseRendered != null &&
                clipBase !== layer
            ) {
                val clippedBmp = blankBitmap()
                val clipCanvas = Canvas(clippedBmp)
                if (renderedLayer.width == docW && renderedLayer.height == docH) {
                    clipCanvas.drawBitmap(renderedLayer, 0f, 0f, null)
                } else {
                    clipCanvas.drawBitmap(
                        renderedLayer, null, Rect(0, 0, docW, docH),
                        Paint(Paint.FILTER_BITMAP_FLAG)
                    )
                }
                val clipPaint = Paint().apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                }
                clipCanvas.drawBitmap(clipBaseRendered, 0f, 0f, clipPaint)
                renderedLayer = clippedBmp
            }
            renderedLayer = modulateBlendIf(renderedLayer, out, layer.blendIf)
            if (layer.blend.isCustom) {
                blendBitmaps(out, renderedLayer, layer.blend, layer.opacity)
            } else {
                val paint = Paint().apply {
                    alpha = (layer.opacity.coerceIn(0f, 1f) * 255).roundToInt()
                }
                canvas.drawBitmap(renderedLayer, 0f, 0f, paint)
            }
            drawnAny = true
        }
        if (cacheable && snapshot.size > startIndex) {
            putPrefix(snapshot.size)
        }
        return out
    }

    private var lastCloneSyncTick = -1
    fun syncCloneLayers() {
        if (lastCloneSyncTick == tick) return
        lastCloneSyncTick = tick
        val snapshot = layersSnapshot()
        for (layer in snapshot) {
            if (layer.cloneOfId == 0) continue
            val source = snapshot.firstOrNull { it.id == layer.cloneOfId && it !== layer } ?: continue
            if (source.cloneOfId != 0 && source.cloneOfId == layer.id) continue
            val src = source.bitmap
            if (src.isRecycled || layer.bitmap.isRecycled) continue
            ensureWritable(layer)
            val canvas = Canvas(layer.bitmap)
            canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
            canvas.drawBitmap(src, 0f, 0f, null)
            layer.mask = source.mask?.copy(Bitmap.Config.ARGB_8888, true)
        }
    }

    fun cloneLayerLinked(index: Int) {
        if (index !in layers.indices) return
        val source = layers[index]
        if (source.isGroup || source.adjustment != null) return
        pushUndo("Clonar camada vinculada")
        val copy = source.copy()
        copy.id = freshLayerId()
        copy.cloneOfId = source.id
        copy.name = source.name + " (clone)"
        copy.shapeInfo = null; copy.vectorInfo = null; copy.textInfo = null
        copy.smartSource = null; copy.smartMatrix = null
        layers.add(index + 1, copy)
        activeIndex = index + 1
        lastCloneSyncTick = -1
        refresh()
    }

    fun unlinkClone(index: Int) {
        val layer = layers.getOrNull(index) ?: return
        if (layer.cloneOfId == 0) return
        pushUndo("Desvincular clone")
        layer.cloneOfId = 0
        refresh()
    }

    fun composite(): Bitmap =
        psdFallbackTopBitmap()?.copy(Bitmap.Config.ARGB_8888, true)
            ?: renderLayers(null)

    fun detachAllSmartFilters() {
        layersSnapshot().forEach {
            it.smartFilterName = null
            it.smartFilterParams = null
            it.smartFilterSource = null
        }
    }

    fun detachReeditable(layer: Layer) {
        layer.shapeInfo = null
        layer.vectorInfo = null
        layer.cloneOfId = 0
        layer.smartFilterName = null
        layer.smartFilterParams = null
        layer.smartFilterSource = null
    }

    private fun mapLayerGeometry(layer: Layer, matrix: Matrix, strokeScale: Float) {
        layer.shapeInfo?.let { info ->
            val pts = floatArrayOf(info.x1, info.y1, info.x2, info.y2)
            matrix.mapPoints(pts)
            info.x1 = pts[0]; info.y1 = pts[1]; info.x2 = pts[2]; info.y2 = pts[3]
            info.strokeWidth *= strokeScale
        }
        layer.vectorInfo?.let { info ->
            val pts = FloatArray(info.anchors.size * 6)
            info.anchors.forEachIndexed { i, a ->
                pts[i * 6] = a.x; pts[i * 6 + 1] = a.y
                pts[i * 6 + 2] = a.outX; pts[i * 6 + 3] = a.outY
                pts[i * 6 + 4] = a.inX; pts[i * 6 + 5] = a.inY
            }
            matrix.mapPoints(pts)
            val mapped = info.anchors.mapIndexed { i, _ ->
                PenAnchor(
                    pts[i * 6], pts[i * 6 + 1], pts[i * 6 + 2],
                    pts[i * 6 + 3], pts[i * 6 + 4], pts[i * 6 + 5]
                )
            }
            layer.vectorInfo = info.copy(
                anchors = mapped,
                strokeWidth = info.strokeWidth * strokeScale
            )
        }
    }

    fun renderEffectThumb(name: String, baseOverride: Bitmap? = null): Bitmap? {
        val layer = active ?: return null
        val size = 112
        val inset = 18
        val inner = size - inset * 2
        val src = baseOverride ?: layer.bitmap
        val fit = if (baseOverride != null) size else inner
        val scale = min(fit.toFloat() / max(1, src.width), fit.toFloat() / max(1, src.height))
        val w = max(1, (src.width * scale).roundToInt())
        val h = max(1, (src.height * scale).roundToInt())
        val base = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        Canvas(base).drawBitmap(scaled, (size - w) / 2f, (size - h) / 2f, Paint(Paint.FILTER_BITMAP_FLAG))
        val fx = LayerEffects()
        when (name) {
            "Contorno" -> { fx.strokeOn = true; fx.strokeSize = 4f; fx.strokeColor = colorFg }
            "Sombra" -> { fx.shadowOn = true; fx.shadowX = 5f; fx.shadowY = 6f; fx.shadowBlur = 5f }
            "Sombra interna" -> { fx.innerShadowOn = true; fx.innerShadowBlur = 8f }
            "Brilho externo" -> { fx.outerGlowOn = true; fx.glowSize = 9f; fx.glowColor = colorFg }
            "Brilho interno" -> { fx.innerGlowOn = true; fx.glowSize = 14f; fx.glowColor = colorFg }
            "Chanfro" -> {
                fx.bevelOn = true; fx.bevelSize = 6f
                fx.bevelDepth = 220f
            }
            "Cor" -> { fx.colorOverlayOn = true; fx.overlayColor = colorFg; fx.overlayOpacity = 0.55f }
            "Acetinado" -> { fx.satinOn = true; fx.satinSize = 14f; fx.satinOpacity = 0.7f }
            "Padrão xadrez" -> { fx.patternOn = true; fx.patternScale = 14f; fx.patternOpacity = 0.55f; fx.overlayColor = colorFg }
            "Grade" -> { fx.gridOn = true; fx.gridCell = 16f; fx.gridLine = 2f; fx.gridColor = Color.WHITE; fx.gridOpacity = 0.9f }
            "Gradiente" -> { fx.gradientOn = true; fx.overlayColor = colorFg; fx.gradientColor = colorBg }
            else -> { fx.extrusionOn = true; fx.extrusionDepth = 9f; fx.extrusionAngle = 45f }
        }
        return applyLayerEffects(base, fx)
    }

    fun renderWithoutActive(): Bitmap = renderLayers(null, skipActive = true)

    fun renderWithoutLayer(index: Int): Bitmap = renderLayers(null, skipIndex = index)

    fun renderPreview(previewActive: Bitmap?): Bitmap {
        if (previewActive != null) return renderLayers(previewActive)
        psdFallbackTopBitmap()?.let { return it }
        val key = buildList<Any?> {
            add(tick); add(docW); add(docH); add(activeIndex)
            for (layer in layersSnapshot()) {
                add(layer.visible); add(layer.opacity); add(layer.blend); add(layer.clipped)
                add(layer.adjustment?.kind); add(layer.adjustment?.params?.toList())
                add(layer.isGroup); add(layer.groupId)
                add(layer.bitmap); add(layer.mask)
            }
        }
        val cached = previewCache
        if (cached != null && previewCacheKey == key) return cached
        val bmp = renderLayers(null)
        previewCacheOld?.let { if (!it.isRecycled && it !== bmp) it.recycle() }
        previewCacheOld = previewCache
        previewCache = bmp
        previewCacheKey = key
        return bmp
    }

    fun clearMemoryCaches() {
        synchronized(singleLayerCache) { singleLayerCache.clear() }
        synchronized(prefixCache) { prefixCache.clear() }
        previewCacheOld?.let { if (!it.isRecycled) it.recycle() }
        previewCacheOld = null
        scaledPreviewCacheOld?.let { if (!it.isRecycled) it.recycle() }
        scaledPreviewCacheOld = null
        val fb = fallbackOpaqueBitmap
        if (fb != null && fb !== fallbackOpaqueSource && !fb.isRecycled) {
            fb.recycle()
        }
        fallbackOpaqueBitmap = null
        fallbackOpaqueSource = null
        fallbackOpaqueTick = -1
        thumbnailCache.evictAll()
    }

    fun renderPreviewScaled(previewActive: Bitmap?, maxSide: Int): Bitmap {
        val key = if (previewActive == null) {
            listOf<Any?>(tick, docW, docH, maxSide, layers.size, activeIndex)
        } else null
        if (key != null && scaledPreviewKey == key) {
            scaledPreviewCache?.let { if (!it.isRecycled) return it }
        }
        val full = try {
            renderPreview(previewActive)
        } catch (_: OutOfMemoryError) {
            clearMemoryCaches()
            System.gc()
            try {
                renderPreview(previewActive)
            } catch (_: OutOfMemoryError) {
                scaledPreviewCache?.takeIf { !it.isRecycled }
                    ?: previewCache?.takeIf { !it.isRecycled }
                    ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            }
        }
        val largest = max(full.width, full.height)
        val out = if (largest <= maxSide) {
            full
        } else {
            val scale = maxSide.toFloat() / largest
            try {
                Bitmap.createScaledBitmap(
                    full,
                    max(1, (full.width * scale).roundToInt()),
                    max(1, (full.height * scale).roundToInt()),
                    true
                )
            } catch (_: OutOfMemoryError) {
                clearMemoryCaches()
                full
            }
        }
        if (key != null && out !== full) {
            if (scaledPreviewCache !== out) {
                scaledPreviewCacheOld?.let {
                    if (!it.isRecycled && it !== out) it.recycle()
                }
                scaledPreviewCacheOld =
                    scaledPreviewCache?.takeIf { it !== out }
                scaledPreviewCache = out
            }
            scaledPreviewKey = key
        } else if (key != null) {
            scaledPreviewKey = null
        }
        return out
    }

    // ---------- Utilidades de pintura ----------

    private fun clipToSelection(temp: Bitmap) {
        val sel = _selectionMask ?: return
        val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        Canvas(temp).drawBitmap(sel, 0f, 0f, paint)
    }

    private fun compositeTemp(target: Bitmap, temp: Bitmap, alpha: Float = brushOpacity, erase: Boolean = false) {
        clipToSelection(temp)
        if (alphaLock && !erase) {
            val clipPaint = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            Canvas(temp).drawBitmap(target, 0f, 0f, clipPaint)
        }
        val paint = Paint().apply {
            this.alpha = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
            if (erase) xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        }
        Canvas(target).drawBitmap(temp, 0f, 0f, paint)
    }

    private fun brushTip(diameter: Float, color: Int): Bitmap {
        val d = max(1, ceil(diameter).toInt())
        customBrushTip?.let { tip ->
            val out = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val tint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(
                    color, PorterDuff.Mode.SRC_IN
                )
            }
            c.drawBitmap(tip, null, RectF(0f, 0f, d.toFloat(), d.toFloat()), tint)
            return out
        }
        val bmp = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val r = d / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val hardness = brushHardness.coerceIn(0f, 1f)
        if (hardness >= 0.99f) {
            paint.color = color
            canvas.drawCircle(r, r, r, paint)
        } else {
            val edge = Color.argb(0, Color.red(color), Color.green(color), Color.blue(color))
            fun fade(alpha: Float) = Color.argb(
                (Color.alpha(color) * alpha).roundToInt().coerceIn(0, 255),
                Color.red(color), Color.green(color), Color.blue(color)
            )
            val core = hardness * hardness * hardness
            paint.shader = RadialGradient(
                r, r, r,
                intArrayOf(
                    color, fade(0.50f + 0.42f * hardness),
                    fade(0.24f + 0.38f * hardness),
                    fade(0.09f + 0.21f * hardness),
                    fade(0.02f + 0.08f * hardness), edge
                ),
                floatArrayOf(
                    0f, core * 0.55f, core + (1f - core) * 0.35f,
                    core + (1f - core) * 0.62f,
                    core + (1f - core) * 0.85f, 1f
                ),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(r, r, r, paint)
        }
        if (brushTexture > 0.01f) {
            val erasePaint = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            }
            var seed = 1234567
            fun nextRandom(): Float {
                seed = seed * 1103515245 + 12345
                return ((seed ushr 16) and 0x7FFF) / 32767f
            }
            val holes = (brushTexture * d * 2).roundToInt()
            repeat(holes) {
                val hx = nextRandom() * d
                val hy = nextRandom() * d
                val hr = 0.5f + nextRandom() * max(1f, d * 0.06f)
                erasePaint.alpha = (120 + nextRandom() * 135).roundToInt()
                canvas.drawCircle(hx, hy, hr, erasePaint)
            }
        }
        return bmp
    }

    private fun smoothPoints(points: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        if (points.size < 3) return points
        var current = points
        repeat((brushSmoothing.coerceIn(0f, 1f) * 4).roundToInt()) {
            val out = mutableListOf(current.first())
            for (i in 0 until current.size - 1) {
                val a = current[i]
                val b = current[i + 1]
                out.add((a.first * 0.75f + b.first * 0.25f) to (a.second * 0.75f + b.second * 0.25f))
                out.add((a.first * 0.25f + b.first * 0.75f) to (a.second * 0.25f + b.second * 0.75f))
            }
            out.add(current.last())
            current = out
        }
        return current
    }

    private fun stampPositions(rawPoints: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        val points = smoothPoints(rawPoints)
        if (points.isEmpty()) return emptyList()
        val spacing = max(1f, brushSize * brushSpacing.coerceIn(0.05f, 1.5f))
        val out = mutableListOf(points[0])
        var last = points[0]
        var carry = 0f
        for (i in 1 until points.size) {
            var from = points[i - 1]
            val to = points[i]
            var segment = hypot(to.first - from.first, to.second - from.second)
            while (carry + segment >= spacing && segment > 0f) {
                val t = (spacing - carry) / segment
                val nx = from.first + (to.first - from.first) * t
                val ny = from.second + (to.second - from.second) * t
                out.add(nx to ny)
                last = nx to ny
                segment = hypot(to.first - nx, to.second - ny)
                from = nx to ny
                carry = 0f
            }
            carry += segment
        }
        if (out.last() != points.last() && hypot(points.last().first - last.first, points.last().second - last.second) > spacing * 0.5f) {
            out.add(points.last())
        }
        return out
    }

    // ---------- Ferramentas de pintura ----------

    fun commitStroke(points: List<Pair<Float, Float>>, erase: Boolean) {
        val layer = active ?: return
        if (layer.locked) return
        if (points.isEmpty()) return
        val onMask = paintOnMask && layer.mask != null
        pushUndo(when {
            onMask -> "Editar máscara"
            erase -> "Borracha"
            else -> "Pincel"
        })
        // After pushUndo: copy-on-write may have cloned the bitmap.
        val target = if (onMask) layer.mask ?: layer.bitmap else layer.bitmap
        val temp = blankBitmap()
        val canvas = Canvas(temp)
        val tipColor = when {
            erase -> Color.WHITE
            onMask -> Color.WHITE
            else -> colorFg
        }
        val tip = brushTip(brushSize, tipColor)
        val r = brushSize / 2f
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (brushFlow.coerceIn(0f, 1f) * 255).roundToInt()
        }
        val basePositions = stampPositions(points)
        val ax = symmetryAxisX.coerceIn(0f, 1f) * docW
        val ay = symmetryAxisY.coerceIn(0f, 1f) * docH
        val positions = when (brushSymmetry) {
            1 -> basePositions + basePositions.map { (2f * ax - it.first) to it.second }
            2 -> basePositions + basePositions.map { it.first to (2f * ay - it.second) }
            3 -> basePositions +
                basePositions.map { (2f * ax - it.first) to it.second } +
                basePositions.map { it.first to (2f * ay - it.second) } +
                basePositions.map { (2f * ax - it.first) to (2f * ay - it.second) }
            4 -> {
                val count = symmetryRadialCount.coerceIn(2, 24)
                (0 until count).flatMap { k ->
                    val ang = 2.0 * Math.PI * k / count
                    val ca = cos(ang).toFloat(); val sa = sin(ang).toFloat()
                    basePositions.map { pt ->
                        val dx = pt.first - ax; val dy = pt.second - ay
                        (ax + dx * ca - dy * sa) to (ay + dx * sa + dy * ca)
                    }
                }
            }
            else -> basePositions
        }
        var prevPos: Pair<Float, Float>? = null
        val fadeTotal = max(1, basePositions.size)
        for ((posIndex, pos) in positions.withIndex()) {
            val fadeFrac = (posIndex % fadeTotal).toFloat() / fadeTotal
            val taperMin = 1f - brushTaper.coerceIn(0f, 1f) * 0.95f
            fun taperCurve(t: Float): Float {
                val u = t.coerceIn(0f, 1f)
                return taperMin + (1f - taperMin) * u * u * (3f - 2f * u)
            }
            val fadeScale = when {
                brushFadeStart > 0.01f && fadeFrac < brushFadeStart ->
                    taperCurve(fadeFrac / brushFadeStart)
                brushFadeEnd > 0.01f && fadeFrac > 1f - brushFadeEnd ->
                    taperCurve((1f - fadeFrac) / brushFadeEnd)
                else -> 1f
            }
            if (useStylusPressure && stylusPressure in 0.05f..1.5f) {
                val size = brushSize * Math.pow(
                        stylusPressure.coerceIn(0.05f, 1.3f).toDouble(),
                        brushPressureCurve.coerceIn(0.3f, 3f).toDouble()
                    ).toFloat().coerceIn(0.05f, 1.6f) * fadeScale
                canvas.drawBitmap(
                    tip, null,
                    RectF(pos.first - size / 2, pos.second - size / 2,
                        pos.first + size / 2, pos.second + size / 2),
                    paint
                )
            } else if (brushPressureSim && prevPos != null) {
                val dist = hypot(pos.first - prevPos.first, pos.second - prevPos.second)
                val rawScale = (1.15f - dist / max(8f, brushSize))
                    .coerceIn(0.08f, 1.1f)
                val scale = Math.pow(
                    rawScale.toDouble(),
                    brushPressureCurve.coerceIn(0.3f, 3f).toDouble()
                ).toFloat().coerceIn(0.05f, 1.3f)
                val size = brushSize * scale * fadeScale
                canvas.drawBitmap(
                    tip, null,
                    RectF(pos.first - size / 2, pos.second - size / 2,
                        pos.first + size / 2, pos.second + size / 2),
                    paint
                )
            } else if (fadeScale < 0.999f) {
                val size = brushSize * fadeScale
                canvas.drawBitmap(
                    tip, null,
                    RectF(pos.first - size / 2, pos.second - size / 2,
                        pos.first + size / 2, pos.second + size / 2),
                    paint
                )
            } else {
                canvas.drawBitmap(tip, pos.first - r, pos.second - r, paint)
            }
            prevPos = pos
        }
        if (onMask && !erase) {
            clipToSelection(temp)
            val gray = (0.299f * Color.red(colorFg) +
                0.587f * Color.green(colorFg) +
                0.114f * Color.blue(colorFg)).roundToInt().coerceIn(0, 255)
            val maskPixels = IntArray(docW * docH)
            val tempPixels = IntArray(docW * docH)
            target.getPixels(maskPixels, 0, docW, 0, 0, docW, docH)
            temp.getPixels(tempPixels, 0, docW, 0, 0, docW, docH)
            for (i in maskPixels.indices) {
                val t = Color.alpha(tempPixels[i]) / 255f *
                    brushOpacity.coerceIn(0f, 1f)
                if (t <= 0f) continue
                val old = Color.alpha(maskPixels[i])
                val newAlpha = (old + (gray - old) * t)
                    .roundToInt().coerceIn(0, 255)
                maskPixels[i] = Color.argb(newAlpha, 255, 255, 255)
            }
            target.setPixels(maskPixels, 0, docW, 0, 0, docW, docH)
        } else {
            compositeTemp(target, temp, erase = erase)
            detachReeditable(layer)
        }
        refresh()
    }

    fun commitClone(points: List<Pair<Float, Float>>) {
        val layer = active ?: return
        if (layer.locked) return
        val source = cloneSource ?: return
        if (points.isEmpty()) return
        pushUndo("Carimbo")
        val snapshot = composite()
        val offsetX = points[0].first - source.first
        val offsetY = points[0].second - source.second
        val temp = blankBitmap()
        val canvas = Canvas(temp)
        val tip = brushTip(brushSize, Color.WHITE)
        val r = brushSize / 2f
        val samplePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (brushFlow.coerceIn(0f, 1f) * 255).roundToInt()
        }
        val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        for (pos in stampPositions(points)) {
            val dst = RectF(pos.first - r, pos.second - r, pos.first + r, pos.second + r)
            canvas.saveLayer(dst, null)
            canvas.drawBitmap(snapshot, offsetX, offsetY, samplePaint)
            canvas.drawBitmap(tip, dst.left, dst.top, maskPaint)
            canvas.restore()
        }
        compositeTemp(layer.bitmap, temp)
        detachReeditable(layer)
        refresh()
    }

    fun commitSmudge(points: List<Pair<Float, Float>>) {
        val layer = active ?: return
        if (layer.locked) return
        if (points.isEmpty()) return
        pushUndo("Borrão")
        val snapshot = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val temp = blankBitmap()
        val canvas = Canvas(temp)
        val tip = brushTip(brushSize, Color.WHITE)
        val r = brushSize / 2f
        val samplePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (brushFlow.coerceIn(0f, 1f) * 255).roundToInt()
        }
        val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        val positions = stampPositions(points)
        var prev = positions.first()
        for (pos in positions) {
            val dx = pos.first - prev.first
            val dy = pos.second - prev.second
            val len = hypot(dx, dy)
            val back = brushSize * 0.35f
            val sampleX = if (len > 0.01f) pos.first - dx / len * back else pos.first
            val sampleY = if (len > 0.01f) pos.second - dy / len * back else pos.second
            val dst = RectF(pos.first - r, pos.second - r, pos.first + r, pos.second + r)
            canvas.saveLayer(dst, null)
            canvas.drawBitmap(snapshot, pos.first - sampleX, pos.second - sampleY, samplePaint)
            canvas.drawBitmap(tip, dst.left, dst.top, maskPaint)
            canvas.restore()
            prev = pos
        }
        compositeTemp(layer.bitmap, temp)
        detachReeditable(layer)
        refresh()
    }


    fun commitHealing(points: List<Pair<Float, Float>>) {
        val layer = active ?: return
        if (layer.locked || points.isEmpty()) return
        pushUndo("Correção")
        val w = docW; val h = docH
        val pixels = IntArray(w * h)
        layer.bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val original = pixels.copyOf()
        val sel = selectionAllowed()
        val r = max(2f, brushSize / 2f)
        val strength = brushOpacity.coerceIn(0f, 1f)
        for (pos in stampPositions(points)) {
            val cx = pos.first; val cy = pos.second
            var sr = 0.0; var sg = 0.0; var sb = 0.0; var sa = 0.0; var count = 0
            val ringInner = r * 1.05f; val ringOuter = r * 1.55f + 2f
            val x0 = max(0, (cx - ringOuter).toInt()); val x1 = min(w - 1, (cx + ringOuter).toInt())
            val y0 = max(0, (cy - ringOuter).toInt()); val y1 = min(h - 1, (cy + ringOuter).toInt())
            for (y in y0..y1) for (x in x0..x1) {
                val d = hypot(x - cx, y - cy)
                if (d < ringInner || d > ringOuter) continue
                val c = original[y * w + x]
                val a = Color.alpha(c)
                if (a < 8) continue
                sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c); sa += a; count++
            }
            if (count == 0) continue
            val avgR = sr / count; val avgG = sg / count; val avgB = sb / count; val avgA = sa / count
            val bx0 = max(0, (cx - r).toInt()); val bx1 = min(w - 1, (cx + r).toInt())
            val by0 = max(0, (cy - r).toInt()); val by1 = min(h - 1, (cy + r).toInt())
            for (y in by0..by1) for (x in bx0..bx1) {
                val d = hypot(x - cx, y - cy) / r
                if (d > 1f) continue
                val idx = y * w + x
                if (sel != null && !sel[idx]) continue
                val fall = (1f - d * d) * (1f - d * d)
                val t = (fall * strength).coerceIn(0f, 1f)
                if (t <= 0f) continue
                val c = pixels[idx]
                val orig = original[idx]
                val tex = 0.22
                val nr = avgR + (Color.red(orig) - avgR) * tex
                val ng = avgG + (Color.green(orig) - avgG) * tex
                val nb = avgB + (Color.blue(orig) - avgB) * tex
                val na = avgA + (Color.alpha(orig) - avgA) * tex
                pixels[idx] = Color.argb(
                    (Color.alpha(c) + (na - Color.alpha(c)) * t).roundToInt().coerceIn(0, 255),
                    (Color.red(c) + (nr - Color.red(c)) * t).roundToInt().coerceIn(0, 255),
                    (Color.green(c) + (ng - Color.green(c)) * t).roundToInt().coerceIn(0, 255),
                    (Color.blue(c) + (nb - Color.blue(c)) * t).roundToInt().coerceIn(0, 255)
                )
            }
        }
        layer.bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        detachReeditable(layer)
        refresh()
    }

    fun commitLiquify(points: List<Pair<Float, Float>>) {
        val layer = active ?: return
        if (layer.locked || points.size < 2) return
        val r = max(4f, brushSize / 2f)
        val strength = liquifyStrength.coerceIn(0f, 1f)
        if (strength <= 0f) return
        pushUndo("Deformar")
        val w = docW; val h = docH
        val src = IntArray(w * h)
        layer.bitmap.getPixels(src, 0, w, 0, 0, w, h)
        val out = src.copyOf()
        val sel = selectionAllowed()
        val minX = max(0, (points.minOf { it.first } - r).toInt())
        val maxX = min(w - 1, (points.maxOf { it.first } + r).toInt())
        val minY = max(0, (points.minOf { it.second } - r).toInt())
        val maxY = min(h - 1, (points.maxOf { it.second } + r).toInt())
        val bw = maxX - minX + 1; val bh = maxY - minY + 1
        if (bw <= 0 || bh <= 0) return
        val dispX = FloatArray(bw * bh); val dispY = FloatArray(bw * bh)
        for (i in 1 until points.size) {
            val from = points[i - 1]; val to = points[i]
            val dx = to.first - from.first; val dy = to.second - from.second
            if (dx == 0f && dy == 0f) continue
            val x0 = max(minX, (to.first - r).toInt()); val x1 = min(maxX, (to.first + r).toInt())
            val y0 = max(minY, (to.second - r).toInt()); val y1 = min(maxY, (to.second + r).toInt())
            for (y in y0..y1) for (x in x0..x1) {
                val d = hypot(x - to.first, y - to.second) / r
                if (d > 1f) continue
                val fall = (1f - d * d) * (1f - d * d)
                val idx = (y - minY) * bw + (x - minX)
                dispX[idx] -= dx * fall * strength
                dispY[idx] -= dy * fall * strength
            }
        }
        fun sample(sx: Float, sy: Float): Int {
            val x0 = sx.toInt().coerceIn(0, w - 1); val y0 = sy.toInt().coerceIn(0, h - 1)
            val x1 = min(w - 1, x0 + 1); val y1 = min(h - 1, y0 + 1)
            val fx = (sx - x0).coerceIn(0f, 1f); val fy = (sy - y0).coerceIn(0f, 1f)
            val c00 = src[y0 * w + x0]; val c10 = src[y0 * w + x1]
            val c01 = src[y1 * w + x0]; val c11 = src[y1 * w + x1]
            fun mix(shift: Int): Int {
                val v00 = (c00 shr shift) and 0xFF; val v10 = (c10 shr shift) and 0xFF
                val v01 = (c01 shr shift) and 0xFF; val v11 = (c11 shr shift) and 0xFF
                val top = v00 + (v10 - v00) * fx; val bot = v01 + (v11 - v01) * fx
                return (top + (bot - top) * fy).roundToInt().coerceIn(0, 255)
            }
            return Color.argb(mix(24), mix(16), mix(8), mix(0))
        }
        for (y in minY..maxY) for (x in minX..maxX) {
            val idx = (y - minY) * bw + (x - minX)
            if (dispX[idx] == 0f && dispY[idx] == 0f) continue
            val docIdx = y * w + x
            if (sel != null && !sel[docIdx]) continue
            if (alphaLock && Color.alpha(src[docIdx]) == 0) continue
            out[docIdx] = sample(x + dispX[idx], y + dispY[idx])
        }
        layer.bitmap.setPixels(out, 0, w, 0, 0, w, h)
        detachReeditable(layer)
        refresh()
    }

    private fun drawShapeOn(canvas: Canvas, info: ShapeInfo) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = info.color
            style = if (info.filled && info.kind != ShapeKind.LINHA) {
                Paint.Style.FILL
            } else Paint.Style.STROKE
            strokeWidth = info.strokeWidth.coerceAtLeast(1f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val rect = RectF(
            min(info.x1, info.x2), min(info.y1, info.y2),
            max(info.x1, info.x2), max(info.y1, info.y2)
        )
        when (info.kind) {
            ShapeKind.LINHA -> canvas.drawLine(info.x1, info.y1, info.x2, info.y2, paint)
            ShapeKind.RETANGULO -> canvas.drawRect(rect, paint)
            ShapeKind.ELIPSE -> canvas.drawOval(rect, paint)
            ShapeKind.TRIANGULO -> {
                val path = Path().apply {
                    moveTo(rect.centerX(), rect.top)
                    lineTo(rect.right, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                canvas.drawPath(path, paint)
            }
            ShapeKind.ESTRELA, ShapeKind.HEXAGONO -> {
                val path = Path()
                val cx = rect.centerX(); val cy = rect.centerY()
                val rx = rect.width() / 2f; val ry = rect.height() / 2f
                val points = if (info.kind == ShapeKind.ESTRELA) 10 else 6
                for (i in 0 until points) {
                    val angle = -Math.PI / 2 + i * 2 * Math.PI / points
                    val r = if (info.kind == ShapeKind.ESTRELA && i % 2 == 1) 0.45f else 1f
                    val x = cx + (rx * r * cos(angle)).toFloat()
                    val y = cy + (ry * r * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                canvas.drawPath(path, paint)
            }
        }
    }

    fun rerenderShapeLayer(layer: Layer) {
        val info = layer.shapeInfo ?: return
        ensureWritable(layer)
        val canvas = Canvas(layer.bitmap)
        canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        drawShapeOn(canvas, info)
    }

    fun updateShapeLayer(
        index: Int, kind: ShapeKind, filled: Boolean,
        strokeWidth: Float, color: Int, scale: Float = 1f
    ) {
        val layer = layers.getOrNull(index) ?: return
        val info = layer.shapeInfo ?: return
        pushUndo("Editar forma")
        val cx = (info.x1 + info.x2) / 2f; val cy = (info.y1 + info.y2) / 2f
        val sc = scale.coerceIn(0.05f, 10f)
        info.x1 = cx + (info.x1 - cx) * sc; info.x2 = cx + (info.x2 - cx) * sc
        info.y1 = cy + (info.y1 - cy) * sc; info.y2 = cy + (info.y2 - cy) * sc
        info.kind = kind; info.filled = filled
        info.strokeWidth = strokeWidth; info.color = color
        rerenderShapeLayer(layer)
        refresh()
    }

    fun commitShape(start: Pair<Float, Float>, end: Pair<Float, Float>) {
        if (kotlin.math.abs(end.first - start.first) < 2f &&
            kotlin.math.abs(end.second - start.second) < 2f
        ) return
        pushUndo("Forma")
        val info = ShapeInfo(
            shapeKind, start.first, start.second, end.first, end.second,
            shapeFilled, brushSize,
            Color.argb(
                (brushOpacity.coerceIn(0f, 1f) * Color.alpha(colorFg)).roundToInt(),
                Color.red(colorFg), Color.green(colorFg), Color.blue(colorFg)
            )
        )
        val layer = Layer("Forma", blankBitmap())
        layer.shapeInfo = info
        rerenderShapeLayer(layer)
        layers.add(insertIndex(), inheritActiveGroup(layer))
        activeIndex = (activeIndex + 1).coerceIn(0, layers.size - 1)
        refresh()
    }

    private var sortedStopsCache: List<GradientStop>? = null
    private var sortedStopsKey: Int = 0

    private fun sortedGradientStops(): List<GradientStop> {
        var key = gradientStops.size
        for (st in gradientStops) {
            key = key * 31 + st.pos.toBits()
            key = key * 31 + st.color
            key = key * 31 + st.alpha.toBits()
        }
        if (key != sortedStopsKey || sortedStopsCache == null) {
            sortedStopsKey = key
            sortedStopsCache = gradientStops.sortedBy { it.pos }
        }
        return sortedStopsCache ?: emptyList()
    }

    fun gradientColorAt(tRaw: Float): Int {
        var t = tRaw.coerceIn(0f, 1f)
        if (gradientReverse) t = 1f - t
        val mid = gradientMidpoint.coerceIn(0.05f, 0.95f)
        t = if (t < mid) 0.5f * (t / mid) else 0.5f + 0.5f * ((t - mid) / (1f - mid))
        val stops = sortedGradientStops()
        if (stops.isEmpty()) return colorFg
        if (t <= stops.first().pos) {
            val s = stops.first()
            return Color.argb(
                (s.alpha.coerceIn(0f, 1f) * 255).roundToInt(),
                Color.red(s.color), Color.green(s.color), Color.blue(s.color)
            )
        }
        if (t >= stops.last().pos) {
            val s = stops.last()
            return Color.argb(
                (s.alpha.coerceIn(0f, 1f) * 255).roundToInt(),
                Color.red(s.color), Color.green(s.color), Color.blue(s.color)
            )
        }
        for (i in 0 until stops.size - 1) {
            val a = stops[i]; val b = stops[i + 1]
            if (t in a.pos..b.pos) {
                val f = if (b.pos > a.pos) (t - a.pos) / (b.pos - a.pos) else 0f
                fun mix(x: Int, y: Int) = (x + (y - x) * f).roundToInt().coerceIn(0, 255)
                val alpha = a.alpha + (b.alpha - a.alpha) * f
                return Color.argb(
                    (alpha.coerceIn(0f, 1f) * 255).roundToInt(),
                    mix(Color.red(a.color), Color.red(b.color)),
                    mix(Color.green(a.color), Color.green(b.color)),
                    mix(Color.blue(a.color), Color.blue(b.color))
                )
            }
        }
        return colorFg
    }

    fun commitGradient(start: Pair<Float, Float>, end: Pair<Float, Float>) {
        val layer = active ?: return
        if (layer.locked) return
        pushUndo("Gradiente")
        val temp = blankBitmap()
        val dx = end.first - start.first
        val dy = end.second - start.second
        val dist = hypot(dx, dy)
        if (dist < 1f) {
            Canvas(temp).drawColor(gradientColorAt(0f))
            compositeTemp(layer.bitmap, temp)
            refresh()
            return
        }
        val pixels = IntArray(docW * docH)
        val angle0 = atan2(dy, dx)
        for (y in 0 until docH) {
            for (x in 0 until docW) {
                val px = x - start.first
                val py = y - start.second
                val t = when (gradientKind) {
                    GradientKind.LINEAR -> (px * dx + py * dy) / (dist * dist)
                    GradientKind.RADIAL -> hypot(px, py) / dist
                    GradientKind.ANGULAR -> {
                        var a = atan2(py, px) - angle0
                        while (a < 0) a += (2 * Math.PI).toFloat()
                        while (a >= 2 * Math.PI) a -= (2 * Math.PI).toFloat()
                        a / (2 * Math.PI).toFloat()
                    }
                    GradientKind.REFLETIDO -> {
                        val u = (px * dx + py * dy) / (dist * dist)
                        abs(u)
                    }
                    GradientKind.DIAMANTE -> {
                        val cosA = dx / dist; val sinA = dy / dist
                        val u = px * cosA + py * sinA
                        val v = -px * sinA + py * cosA
                        (abs(u) + abs(v)) / dist
                    }
                }
                var color = gradientColorAt(t)
                if (gradientDither) {
                    val n = ((x * 73856093) xor (y * 19349663)) % 3 - 1
                    color = Color.argb(
                        Color.alpha(color),
                        (Color.red(color) + n).coerceIn(0, 255),
                        (Color.green(color) + n).coerceIn(0, 255),
                        (Color.blue(color) + n).coerceIn(0, 255)
                    )
                }
                pixels[y * docW + x] = color
            }
        }
        temp.setPixels(pixels, 0, docW, 0, 0, docW, docH)
        compositeTemp(layer.bitmap, temp)
        detachReeditable(layer)
        refresh()
    }

    private fun floodRegion(
        pixels: IntArray, w: Int, h: Int, sx: Int, sy: Int, tol: Int,
        allowed: BooleanArray?
    ): BooleanArray {
        val visited = BooleanArray(w * h)
        if (sx !in 0 until w || sy !in 0 until h) return visited
        val target = pixels[sy * w + sx]
        val ta = Color.alpha(target); val tr = Color.red(target)
        val tg = Color.green(target); val tb = Color.blue(target)
        fun matches(c: Int): Boolean =
            abs(Color.alpha(c) - ta) <= tol &&
                abs(Color.red(c) - tr) <= tol &&
                abs(Color.green(c) - tg) <= tol &&
                abs(Color.blue(c) - tb) <= tol
        fun ok(i: Int): Boolean =
            !visited[i] && (allowed == null || allowed[i]) && matches(pixels[i])
        if (!ok(sy * w + sx)) return visited
        val stack = ArrayDeque<Int>()
        stack.addLast(sy * w + sx)
        while (stack.isNotEmpty()) {
            val idx = stack.removeLast()
            if (visited[idx]) continue
            val y = idx / w
            val x = idx % w
            var left = x
            while (left > 0 && ok(y * w + left - 1)) left--
            var right = x
            while (right < w - 1 && ok(y * w + right + 1)) right++
            for (i in left..right) visited[y * w + i] = true
            for (row in intArrayOf(y - 1, y + 1)) {
                if (row !in 0 until h) continue
                var inSpan = false
                for (i in left..right) {
                    val n = row * w + i
                    if (ok(n)) {
                        if (!inSpan) { stack.addLast(n); inSpan = true }
                    } else {
                        inSpan = false
                    }
                }
            }
        }
        return visited
    }

    private fun selectionAllowed(): BooleanArray? {
        val sel = _selectionMask ?: return null
        val pixels = IntArray(docW * docH)
        sel.getPixels(pixels, 0, docW, 0, 0, docW, docH)
        return BooleanArray(pixels.size) { Color.alpha(pixels[it]) > 127 }
    }

    fun floodFill(x: Int, y: Int) {
        val layer = active ?: return
        if (layer.locked) return
        if (x !in 0 until docW || y !in 0 until docH) return
        val pixels = IntArray(docW * docH)
        layer.bitmap.getPixels(pixels, 0, docW, 0, 0, docW, docH)
        val region = floodRegion(pixels, docW, docH, x, y, tolerance, selectionAllowed())
        if (region.none { it }) return
        pushUndo("Preencher")
        val fill = Color.rgb(Color.red(colorFg), Color.green(colorFg), Color.blue(colorFg))
        val out = IntArray(docW * docH) { if (region[it]) fill else 0 }
        val temp = blankBitmap()
        temp.setPixels(out, 0, docW, 0, 0, docW, docH)
        compositeTemp(layer.bitmap, temp)
        detachReeditable(layer)
        refresh()
    }

    // Amostra um pixel sem compor o documento inteiro (conta-gotas ao deslizar).
    fun sampleCompositePixel(x: Int, y: Int): Int {
        if (x !in 0 until docW || y !in 0 until docH) return 0
        previewCache?.let { cached ->
            if (!cached.isRecycled && cached.width == docW && cached.height == docH) {
                return cached.getPixel(x, y)
            }
        }
        var outA = 0f; var outR = 0f; var outG = 0f; var outB = 0f
        fun over(color: Int, alphaScale: Float) {
            val a = (Color.alpha(color) / 255f) * alphaScale.coerceIn(0f, 1f)
            if (a <= 0f) return
            val keep = 1f - a
            outR = Color.red(color) * a + outR * keep
            outG = Color.green(color) * a + outG * keep
            outB = Color.blue(color) * a + outB * keep
            outA = a + outA * keep
        }
        for (layer in layers) {
            if (!layer.visible || layer.isGroup) continue
            if (x >= layer.bitmap.width || y >= layer.bitmap.height) continue
            if (layer.blend != BlendKind.NORMAL || layer.adjustment != null || layer.effects.anyOn) {
                return composite().getPixel(x, y)
            }
            var px = layer.bitmap.getPixel(x, y)
            layer.mask?.let { mask ->
                if (x < mask.width && y < mask.height) {
                    val ma = Color.alpha(mask.getPixel(x, y)) / 255f
                    px = Color.argb(
                        (Color.alpha(px) * ma).roundToInt(),
                        Color.red(px), Color.green(px), Color.blue(px)
                    )
                }
            }
            over(px, layer.opacity)
        }
        if (outA <= 0f) return 0
        return Color.argb(
            (outA * 255f).roundToInt(),
            outR.roundToInt().coerceIn(0, 255),
            outG.roundToInt().coerceIn(0, 255),
            outB.roundToInt().coerceIn(0, 255)
        )
    }

    fun pickColor(x: Int, y: Int) {
        if (x !in 0 until docW || y !in 0 until docH) return
        val c = sampleCompositePixel(x, y)
        if (Color.alpha(c) == 0) return
        setColor(Color.rgb(Color.red(c), Color.green(c), Color.blue(c)), editingFg)
        refresh()
    }

    fun setColor(color: Int, foreground: Boolean) {
        val opaque = Color.rgb(Color.red(color), Color.green(color), Color.blue(color))
        if (foreground) colorFg = opaque else colorBg = opaque
        recentColors.remove(opaque)
        recentColors.add(0, opaque)
        while (recentColors.size > 12) recentColors.removeAt(recentColors.size - 1)
    }

    // ---------- Texto ----------

    private fun sanitizeTextInfo(info: TextInfo) {
        if (!info.sizePx.isFinite()) info.sizePx = 72f
        info.sizePx = info.sizePx.coerceIn(1f, 2000f)
        if (!info.x.isFinite()) info.x = docW / 2f
        if (!info.y.isFinite()) info.y = docH / 2f
        if (!info.letterSpacing.isFinite()) info.letterSpacing = 0f
        info.letterSpacing = info.letterSpacing.coerceIn(-0.5f, 2f)
        if (!info.lineHeight.isFinite()) info.lineHeight = 1.25f
        info.lineHeight = info.lineHeight.coerceIn(0.6f, 3f)
        if (!info.strokeWidth.isFinite()) info.strokeWidth = 0f
        info.strokeWidth = info.strokeWidth.coerceIn(0f, 200f)
        if (!info.rotation.isFinite()) info.rotation = 0f
        if (!info.curve.isFinite()) info.curve = 0f
        info.curve = info.curve.coerceIn(-100f, 100f)
        if (!info.scaleX.isFinite()) info.scaleX = 100f
        if (!info.scaleY.isFinite()) info.scaleY = 100f
        info.scaleX = info.scaleX.coerceIn(5f, 1000f)
        info.scaleY = info.scaleY.coerceIn(5f, 1000f)
        if (!info.perspX.isFinite()) info.perspX = 0f
        if (!info.perspY.isFinite()) info.perspY = 0f
        info.perspX = info.perspX.coerceIn(-80f, 80f)
        info.perspY = info.perspY.coerceIn(-80f, 80f)
        if (!info.warpX.isFinite()) info.warpX = 0f
        if (!info.warpY.isFinite()) info.warpY = 0f
        info.warpX = info.warpX.coerceIn(-100f, 100f)
        info.warpY = info.warpY.coerceIn(-100f, 100f)
        info.align = info.align.coerceIn(0, 2)
        if (info.text.length > 4000) info.text = info.text.take(4000)
    }

    private fun renderTextLayer(layer: Layer, info: TextInfo) {
        sanitizeTextInfo(info)
        ensureWritable(layer)
        val current = layer.bitmap
        val bmp = if (!current.isRecycled && current.width == docW &&
            current.height == docH && current.isMutable
        ) {
            current
        } else {
            blankBitmap()
        }
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        drawText(canvas, info)
        layer.bitmap = bmp
    }

    private fun drawText(canvas: Canvas, info: TextInfo, applyWarp: Boolean = true) {
        sanitizeTextInfo(info)
        val style = when {
            info.bold && info.italic -> Typeface.BOLD_ITALIC
            info.bold -> Typeface.BOLD
            info.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val baseTypeface = FontRegistry.get(info.fontName) ?: Typeface.DEFAULT
        val align = when (info.align) {
            0 -> Paint.Align.LEFT
            2 -> Paint.Align.RIGHT
            else -> Paint.Align.CENTER
        }
        fun makePaint(stroke: Boolean): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (stroke) info.strokeColor else info.color
            textSize = info.sizePx
            textAlign = align
            typeface = Typeface.create(baseTypeface, style)
            letterSpacing = info.letterSpacing
            if (stroke) {
                this.style = Paint.Style.STROKE
                strokeWidth = info.strokeWidth
                strokeJoin = Paint.Join.ROUND
            }
            if (info.shadow && !stroke) {
                setShadowLayer(
                    max(2f, info.sizePx * 0.06f),
                    info.sizePx * 0.04f, info.sizePx * 0.04f,
                    Color.argb(160, 0, 0, 0)
                )
            }
        }
        val lines = info.text.split("\n")
        val measurePaint = makePaint(false)
        val blockWidth = lines.maxOfOrNull { measurePaint.measureText(it) } ?: 0f
        val drawX = when (info.align) {
            0 -> info.x - blockWidth / 2f
            2 -> info.x + blockWidth / 2f
            else -> info.x
        }
        val lineHeight = info.sizePx * info.lineHeight.coerceIn(0.6f, 3f)
        if (applyWarp && (info.warpX != 0f || info.warpY != 0f)) {
            val pad = info.sizePx * 1.2f
            val bw = (blockWidth * info.scaleX / 100f + pad * 2f).coerceAtLeast(8f)
            val bh = (lineHeight * lines.size * info.scaleY / 100f + pad * 2f)
                .coerceAtLeast(8f)
            val left = (info.x - bw / 2f).coerceIn(0f, max(0f, docW - 1f))
            val top = (info.y - bh / 2f).coerceIn(0f, max(0f, docH - 1f))
            val right = (left + bw).coerceAtMost(docW.toFloat())
            val bottom = (top + bh).coerceAtMost(docH.toFloat())
            val cw = max(1, (right - left).toInt())
            val ch = max(1, (bottom - top).toInt())
            val full = Bitmap.createBitmap(docW, docH, Bitmap.Config.ARGB_8888)
            drawText(Canvas(full), info, false)
            val crop = Bitmap.createBitmap(full, left.toInt(), top.toInt(), cw, ch)
            full.recycle()
            val meshW = 16
            val meshH = 16
            val verts = FloatArray((meshW + 1) * (meshH + 1) * 2)
            var vi = 0
            for (row in 0..meshH) {
                val v = row / meshH.toFloat()
                for (col in 0..meshW) {
                    val u = col / meshW.toFloat()
                    val bulgeX = kotlin.math.sin(v * Math.PI).toFloat()
                    val bulgeY = kotlin.math.sin(u * Math.PI).toFloat()
                    verts[vi++] = left + u * cw +
                        bulgeX * info.warpX / 100f * cw * 0.22f
                    verts[vi++] = top + v * ch +
                        bulgeY * info.warpY / 100f * ch * 0.22f
                }
            }
            canvas.drawBitmapMesh(
                crop, meshW, meshH, verts, 0, null, 0,
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            crop.recycle()
            return
        }
        canvas.save()
        canvas.translate(info.x, info.y)
        if (info.rotation != 0f) canvas.rotate(info.rotation)
        canvas.scale(
            (if (info.flipH) -1f else 1f) * info.scaleX / 100f,
            (if (info.flipV) -1f else 1f) * info.scaleY / 100f
        )
        if (info.perspX != 0f || info.perspY != 0f) {
            canvas.skew(info.perspX / 100f, info.perspY / 100f)
        }
        canvas.translate(-info.x, -info.y)
        lines.forEachIndexed { i, line ->
            val baseline = info.y + (i - (lines.size - 1) / 2f) * lineHeight +
                info.sizePx * 0.35f
            if (kotlin.math.abs(info.curve) > 1f && line.isNotEmpty()) {
                val paint = makePaint(false)
                val strokePaint = if (info.strokeWidth > 0f) makePaint(true) else null
                val widths = FloatArray(line.length)
                paint.getTextWidths(line, widths)
                val total = widths.sum()
                val bend = info.curve.coerceIn(-100f, 100f) / 100f
                val radius = if (bend == 0f) Float.MAX_VALUE
                    else max(total * 0.6f, total / (kotlin.math.abs(bend) * 2.2f))
                var cursor = -total / 2f
                line.forEachIndexed { ci, ch ->
                    val w = widths[ci]
                    val center = cursor + w / 2f
                    val angle = center / radius
                    val cx = info.x + kotlin.math.sin(angle) * radius *
                        if (bend < 0) -1f else 1f
                    val cy = baseline - (radius - kotlin.math.cos(angle) * radius) *
                        if (bend < 0) -1f else 1f
                    canvas.save()
                    canvas.rotate(
                        Math.toDegrees(angle.toDouble()).toFloat() *
                            if (bend < 0) -1f else 1f, cx, cy
                    )
                    strokePaint?.let {
                        canvas.drawText(ch.toString(), cx - w / 2f, cy, it)
                    }
                    canvas.drawText(ch.toString(), cx - w / 2f, cy, paint)
                    canvas.restore()
                    cursor += w
                }
            } else {
                if (info.strokeWidth > 0f) {
                    canvas.drawText(line, drawX, baseline, makePaint(true))
                }
                canvas.drawText(line, drawX, baseline, makePaint(false))
            }
        }
        canvas.restore()
    }

    fun addTextLayer(
        text: String, sizePx: Float, bold: Boolean, italic: Boolean,
        info: TextInfo? = null
    ) {
        if (text.isBlank()) return
        pushUndo("Texto")
        val finalInfo = info ?: TextInfo(
            text, sizePx, bold, italic, colorFg, docW / 2f, docH / 2f
        )
        val bmp = blankBitmap()
        drawText(Canvas(bmp), finalInfo)
        val layerName = text.lineSequence().firstOrNull()?.trim()
            ?.take(28)?.ifBlank { "Texto" } ?: "Texto"
        layers.add(insertIndex(), inheritActiveGroup(Layer(layerName, bmp, textInfo = finalInfo)))
        activeIndex = (activeIndex + 1).coerceIn(0, layers.size - 1)
        refresh()
    }

    fun liveUpdateText(index: Int, mutate: (TextInfo) -> Unit) {
        val layer = layers.getOrNull(index) ?: return
        val info = layer.textInfo ?: return
        pushUndo("Editar texto")
        mutate(info)
        layer.name = info.text.lineSequence().firstOrNull()?.trim()
            ?.take(28)?.ifBlank { "Texto" } ?: "Texto"
        renderTextLayer(layer, info)
        isDirty = true
        refresh()
    }

    fun moveTextLayer(index: Int, dx: Float, dy: Float, recordUndo: Boolean) {
        val layer = layers.getOrNull(index) ?: return
        val info = layer.textInfo ?: return
        if (recordUndo) pushUndo("Mover texto")
        val oldX = info.x
        val oldY = info.y
        info.x += dx
        info.y += dy
        if (snapEnabled) {
            val centerX = docW / 2f
            val centerY = docH / 2f
            val thX = docW * 0.02f
            val thY = docH * 0.02f
            if (dx != 0f && oldX != centerX &&
                (oldX - centerX) * (info.x - centerX) <= 0f &&
                kotlin.math.abs(info.x - centerX) < thX
            ) info.x = centerX
            if (dy != 0f && oldY != centerY &&
                (oldY - centerY) * (info.y - centerY) <= 0f &&
                kotlin.math.abs(info.y - centerY) < thY
            ) info.y = centerY
        }
        isDirty = true
        textPreviewTick++
    }

    fun textBounds(info: TextInfo): android.graphics.RectF {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = info.sizePx
            letterSpacing = info.letterSpacing
            typeface = Typeface.create(
                FontRegistry.get(info.fontName) ?: Typeface.DEFAULT,
                when {
                    info.bold && info.italic -> Typeface.BOLD_ITALIC
                    info.bold -> Typeface.BOLD
                    info.italic -> Typeface.ITALIC
                    else -> Typeface.NORMAL
                }
            )
        }
        val lines = info.text.split("\n")
        val w = (lines.maxOfOrNull { paint.measureText(it) } ?: 0f)
            .coerceAtLeast(info.sizePx)
        val h = (info.sizePx * info.lineHeight.coerceIn(0.6f, 3f) * lines.size)
            .coerceAtLeast(info.sizePx)
        val pad = info.sizePx * 0.25f
        val hw = w * info.scaleX / 200f + pad
        val hh = h * info.scaleY / 200f + pad
        return android.graphics.RectF(
            info.x - hw, info.y - hh, info.x + hw, info.y + hh
        )
    }

    fun beginTextTransform() {
        pushUndo("Transformar texto")
    }

    fun applyTextTransform(index: Int, mutate: (TextInfo) -> Unit) {
        val layer = layers.getOrNull(index) ?: return
        val info = layer.textInfo ?: return
        mutate(info)
        sanitizeTextInfo(info)
        isDirty = true
        textPreviewTick++
    }

    fun endTextTransform(index: Int) {
        val layer = layers.getOrNull(index) ?: return
        val info = layer.textInfo ?: return
        renderTextLayer(layer, info)
        isDirty = true
        refresh()
    }

    fun drawTextPreview(canvas: Canvas, info: TextInfo) {
        drawText(canvas, info)
    }

    fun updateTextLayer(
        index: Int, text: String, sizePx: Float, bold: Boolean, italic: Boolean,
        color: Int, newInfo: TextInfo? = null
    ) {
        val layer = layers.getOrNull(index) ?: return
        val info = layer.textInfo ?: return
        pushUndo("Editar texto")
        info.text = text
        info.sizePx = sizePx
        info.bold = bold
        info.italic = italic
        info.color = color
        if (newInfo != null) {
            info.fontName = newInfo.fontName
            info.align = newInfo.align
            info.letterSpacing = newInfo.letterSpacing
            info.lineHeight = newInfo.lineHeight
            info.strokeWidth = newInfo.strokeWidth
            info.strokeColor = newInfo.strokeColor
            info.shadow = newInfo.shadow
            info.rotation = newInfo.rotation
            info.curve = newInfo.curve
            info.scaleX = newInfo.scaleX
            info.scaleY = newInfo.scaleY
            info.flipH = newInfo.flipH
            info.flipV = newInfo.flipV
            info.perspX = newInfo.perspX
            info.perspY = newInfo.perspY
            info.warpX = newInfo.warpX
            info.warpY = newInfo.warpY
            info.x = newInfo.x
            info.y = newInfo.y
        }
        layer.name = text.lineSequence().firstOrNull()?.trim()
            ?.take(28)?.ifBlank { "Texto" } ?: "Texto"
        renderTextLayer(layer, info)
        refresh()
    }

    // ---------- Mover / transformar / ajustes ----------

    fun moveActiveLayer(dxIn: Float, dyIn: Float) {
        val layer = active ?: return
        if (layer.locked) return
        val bounds = activeContentBounds()
        val keep = min(32f, min(docW, docH) / 2f)
        val dx = dxIn.coerceIn(
            min(-(bounds.right - keep), docW - bounds.left - keep),
            max(-(bounds.right - keep), docW - bounds.left - keep)
        )
        val dy = dyIn.coerceIn(
            min(-(bounds.bottom - keep), docH - bounds.top - keep),
            max(-(bounds.bottom - keep), docH - bounds.top - keep)
        )
        if (dx == 0f && dy == 0f) return
        pushUndo("Mover camada")
        val moved = blankBitmap()
        Canvas(moved).drawBitmap(layer.bitmap, dx, dy, null)
        layer.bitmap = moved
        layer.mask?.let { mask ->
            val movedMask = blankBitmap()
            Canvas(movedMask).drawBitmap(mask, dx, dy, null)
            layer.mask = movedMask
        }
        layer.textInfo?.let { it.x += dx; it.y += dy }
        mapLayerGeometry(layer, Matrix().apply { postTranslate(dx, dy) }, 1f)
        detachReeditable(layer)
        refresh()
    }

    private fun bitmapHash(bmp: Bitmap): Int {
        if (bmp.isRecycled) return 0
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        var hash = bmp.width * 31 + bmp.height
        var i = 0
        while (i < pixels.size) {
            hash = hash * 31 + pixels[i]
            i += 97
        }
        return hash
    }

    private fun transformPreservingOverflow(layer: Layer, matrix: Matrix) {
        val stored = layer.overflowSource
        val storedMatrix = layer.overflowMatrix
        val valid = stored != null && storedMatrix != null &&
            !stored.isRecycled &&
            bitmapHash(layer.bitmap) == layer.overflowHash
        val cumulative = Matrix()
        if (valid) {
            cumulative.setValues(
                floatArrayOf(
                    storedMatrix[0], storedMatrix[1], storedMatrix[4],
                    storedMatrix[2], storedMatrix[3], storedMatrix[5],
                    0f, 0f, 1f
                )
            )
            cumulative.postConcat(matrix)
        } else {
            layer.overflowSource =
                layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
            cumulative.set(matrix)
        }
        val values = FloatArray(9)
        cumulative.getValues(values)
        layer.overflowMatrix = floatArrayOf(
            values[0], values[1], values[3],
            values[4], values[2], values[5]
        )
        layer.bitmap = transformedBitmap(
            layer.overflowSource ?: layer.bitmap, cumulative
        )
        layer.overflowHash = bitmapHash(layer.bitmap)
    }

    private fun transformedBitmap(src: Bitmap, matrix: Matrix): Bitmap {
        val out = blankBitmap()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        Canvas(out).drawBitmap(src, matrix, paint)
        return out
    }

    private fun transformActiveLayerInternal(
        layer: Layer,
        scaleX: Float, scaleY: Float, rotationDeg: Float, dx: Float, dy: Float
    ) {
        val cx = docW / 2f; val cy = docH / 2f
        val matrix = Matrix().apply {
            postTranslate(-cx, -cy)
            postScale(scaleX, scaleY)
            postRotate(rotationDeg)
            postTranslate(cx + dx, cy + dy)
        }
        val smart = layer.smartSource
        if (smart != null) {
            val current = Matrix()
            layer.smartMatrix?.let { values ->
                current.setValues(
                    floatArrayOf(
                        values[0], values[1], values[4],
                        values[2], values[3], values[5],
                        0f, 0f, 1f
                    )
                )
            }
            current.postConcat(matrix)
            val outValues = FloatArray(9)
            current.getValues(outValues)
            layer.smartMatrix = floatArrayOf(
                outValues[0], outValues[1], outValues[3],
                outValues[4], outValues[2], outValues[5]
            )
            val svg = layer.svgSource
            layer.bitmap = if (svg != null) {
                val rendered = renderSvg(svg, docW, docH)
                if (rendered != null) transformedBitmap(rendered, current)
                else transformedBitmap(smart, current)
            } else {
                transformedBitmap(smart, current)
            }
        } else {
            transformPreservingOverflow(layer, matrix)
        }
        layer.mask?.let { layer.mask = transformedBitmap(it, matrix) }
        layer.textInfo?.let { info ->
            val pts = floatArrayOf(info.x, info.y)
            matrix.mapPoints(pts)
            info.x = pts[0]; info.y = pts[1]
            info.sizePx *= abs(scaleY)
            info.scaleX = (info.scaleX * abs(scaleX) / abs(scaleY).coerceAtLeast(0.001f))
                .coerceIn(5f, 1000f)
            if (scaleX < 0f) info.flipH = !info.flipH
            if (scaleY < 0f) info.flipV = !info.flipV
            info.rotation += rotationDeg
        }
        mapLayerGeometry(layer, matrix, abs(scaleY))
        detachReeditable(layer)
    }

    fun transformActiveLayer(
        scaleX: Float, scaleY: Float, rotationDeg: Float, dx: Float, dy: Float
    ) {
        val layer = active ?: return
        if (layer.locked) return
        if (scaleX == 0f || scaleY == 0f) return
        if (scaleX == 1f && scaleY == 1f && rotationDeg == 0f && dx == 0f && dy == 0f) return
        pushUndo("Transformar")
        transformActiveLayerInternal(layer, scaleX, scaleY, rotationDeg, dx, dy)
        refresh()
    }

    fun perspectiveMatrix(bounds: RectF, perspX: Float, perspY: Float): Matrix {
        val hx = perspX / 100f * bounds.width() / 2f
        val vy = perspY / 100f * bounds.height() / 2f
        val src = floatArrayOf(
            bounds.left, bounds.top, bounds.right, bounds.top,
            bounds.right, bounds.bottom, bounds.left, bounds.bottom
        )
        val dst = floatArrayOf(
            bounds.left + hx, bounds.top + vy,
            bounds.right - hx, bounds.top - vy,
            bounds.right + hx, bounds.bottom - vy,
            bounds.left - hx, bounds.bottom + vy
        )
        val matrix = Matrix()
        matrix.setPolyToPoly(src, 0, dst, 0, 4)
        return matrix
    }

    fun drawLayerWarp(
        canvas: Canvas, bmp: Bitmap, bounds: RectF,
        perspX: Float, perspY: Float,
        warpX: Float, warpY: Float, curve: Float, alpha: Float = 1f
    ) {
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
            this.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        }
        val hasMesh = warpX != 0f || warpY != 0f || curve != 0f
        if (!hasMesh) {
            if (perspX == 0f && perspY == 0f) {
                canvas.drawBitmap(bmp, 0f, 0f, paint)
            } else {
                canvas.drawBitmap(bmp, perspectiveMatrix(bounds, perspX, perspY), paint)
            }
            return
        }
        val cols = 24
        val rows = 24
        val verts = FloatArray((cols + 1) * (rows + 1) * 2)
        var i = 0
        for (row in 0..rows) {
            val v = row / rows.toFloat()
            for (col in 0..cols) {
                val u = col / cols.toFloat()
                var x = u * docW
                var y = v * docH
                x += kotlin.math.sin(v * Math.PI).toFloat() *
                    warpX / 100f * bounds.width() * 0.22f
                y += kotlin.math.sin(u * Math.PI).toFloat() *
                    warpY / 100f * bounds.height() * 0.22f
                val arc = 1f - (2f * u - 1f) * (2f * u - 1f)
                y -= curve / 100f * arc * bounds.height() * 0.30f
                verts[i++] = x
                verts[i++] = y
            }
        }
        if (perspX != 0f || perspY != 0f) {
            perspectiveMatrix(bounds, perspX, perspY).mapPoints(verts)
        }
        canvas.drawBitmapMesh(bmp, cols, rows, verts, 0, null, 0, paint)
    }

    private fun warpedBitmap(
        src: Bitmap, bounds: RectF,
        perspX: Float, perspY: Float,
        warpX: Float, warpY: Float, curve: Float
    ): Bitmap {
        val out = blankBitmap()
        drawLayerWarp(
            Canvas(out), src, bounds, perspX, perspY, warpX, warpY, curve
        )
        return out
    }

    fun applyGeneralTransform(
        scaleX: Float, scaleY: Float, rotationDeg: Float, dx: Float, dy: Float,
        perspX: Float, perspY: Float, warpX: Float, warpY: Float, curve: Float
    ): Boolean {
        val layer = active ?: return false
        if (layer.locked || layer.isGroup || layer.adjustment != null) return false
        if (scaleX == 0f || scaleY == 0f) return false
        val hasWarp = perspX != 0f || perspY != 0f ||
            warpX != 0f || warpY != 0f || curve != 0f
        val hasAffine = scaleX != 1f || scaleY != 1f ||
            rotationDeg != 0f || dx != 0f || dy != 0f
        if (!hasWarp && !hasAffine) return false
        pushUndo("Transformar")
        if (hasWarp) {
            val info = layer.textInfo
            if (info != null) {
                info.perspX = (info.perspX + perspX).coerceIn(-80f, 80f)
                info.perspY = (info.perspY + perspY).coerceIn(-80f, 80f)
                info.warpX = (info.warpX + warpX).coerceIn(-100f, 100f)
                info.warpY = (info.warpY + warpY).coerceIn(-100f, 100f)
                info.curve = (info.curve + curve).coerceIn(-100f, 100f)
                renderTextLayer(layer, info)
            } else {
                val bounds = activeContentBounds()
                layer.bitmap = warpedBitmap(
                    layer.bitmap, bounds, perspX, perspY, warpX, warpY, curve
                )
                layer.mask?.let {
                    layer.mask = warpedBitmap(
                        it, bounds, perspX, perspY, warpX, warpY, curve
                    )
                }
                layer.smartSource = null
                layer.smartMatrix = null
                layer.svgSource = null
                layer.overflowSource = null
                layer.overflowMatrix = null
                layer.overflowHash = 0
                detachReeditable(layer)
            }
        }
        if (hasAffine) {
            transformActiveLayerInternal(
                layer, scaleX, scaleY, rotationDeg, dx, dy
            )
        }
        isDirty = true
        refresh()
        return true
    }

    fun transformActiveLayer(scale: Float, rotationDeg: Float, dx: Float, dy: Float) {
        val layer = active ?: return
        if (layer.locked) return
        if (scale <= 0f) return
        if (scale == 1f && rotationDeg == 0f && dx == 0f && dy == 0f) return
        pushUndo("Transformar")
        val cx = docW / 2f; val cy = docH / 2f
        val matrix = Matrix().apply {
            postTranslate(-cx, -cy)
            postScale(scale, scale)
            postRotate(rotationDeg)
            postTranslate(cx + dx, cy + dy)
        }
        if (layer.smartSource == null) {
            transformPreservingOverflow(layer, matrix)
        } else {
            layer.bitmap = transformedBitmap(layer.bitmap, matrix)
        }
        layer.mask?.let { layer.mask = transformedBitmap(it, matrix) }
        layer.textInfo?.let { info ->
            val pts = floatArrayOf(info.x, info.y)
            matrix.mapPoints(pts)
            info.x = pts[0]; info.y = pts[1]
            info.sizePx *= scale
        }
        mapLayerGeometry(layer, matrix, scale)
        refresh()
    }

    fun applyColorMatrixToActive(matrix: ColorMatrix, label: String = "Ajuste") {
        val layer = active ?: return
        if (layer.locked) return
        pushUndo(label)
        val out = blankBitmap()
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
        Canvas(out).drawBitmap(layer.bitmap, 0f, 0f, paint)
        layer.bitmap = out
        detachReeditable(layer)
        refresh()
    }

    fun applyBitmapToActive(bmp: Bitmap, label: String) {
        val layer = active ?: return
        if (layer.locked) return
        pushUndo(label)
        layer.bitmap = if (bmp.width == docW && bmp.height == docH) {
            bmp.copy(Bitmap.Config.ARGB_8888, true)
        } else {
            val out = blankBitmap()
            Canvas(out).drawBitmap(
                bmp, null, Rect(0, 0, docW, docH), Paint(Paint.FILTER_BITMAP_FLAG)
            )
            out
        }
        detachReeditable(layer)
        refresh()
    }

    fun activeCopy(): Bitmap? = active?.bitmap?.copy(Bitmap.Config.ARGB_8888, true)

    fun activePreviewCopy(maxDim: Int): Pair<Bitmap, Float>? {
        val src = active?.bitmap ?: return null
        if (src.isRecycled) return null
        val largest = max(src.width, src.height)
        if (largest <= maxDim) {
            return src.copy(Bitmap.Config.ARGB_8888, true) to 1f
        }
        val scale = maxDim.toFloat() / largest
        val scaled = Bitmap.createScaledBitmap(
            src,
            max(1, (src.width * scale).roundToInt()),
            max(1, (src.height * scale).roundToInt()),
            true
        )
        return scaled to scale
    }

    fun smartFilterSourceCopy(): Bitmap? =
        active?.smartFilterSource?.copy(Bitmap.Config.ARGB_8888, true)

    fun applySmartFilter(
        bmp: Bitmap,
        name: String,
        params: FloatArray,
        sourceBeforeFilter: Bitmap
    ) {
        val layer = active ?: return
        if (layer.locked) return
        pushUndo(name)
        layer.bitmap = if (bmp.width == docW && bmp.height == docH) {
            bmp.copy(Bitmap.Config.ARGB_8888, true)
        } else {
            val out = blankBitmap()
            Canvas(out).drawBitmap(
                bmp, null, Rect(0, 0, docW, docH),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            out
        }
        layer.shapeInfo = null
        layer.vectorInfo = null
        layer.cloneOfId = 0
        layer.smartFilterName = name
        layer.smartFilterParams = params.copyOf()
        layer.smartFilterSource =
            sourceBeforeFilter.copy(Bitmap.Config.ARGB_8888, true)
        synchronized(sharedBitmaps) {
            layer.smartFilterSource?.let { sharedBitmaps.add(it) }
        }
        isDirty = true
        refresh()
    }

    // ---------- Seleção ----------

    private fun replaceSelection(mask: Bitmap?) {
        _selectionMask = mask
        hasSelection = mask != null
        refresh()
    }

    private fun setSelection(mask: Bitmap?) {
        val existing = _selectionMask
        _selectionMask = if (mask != null && existing != null && selectionMode != 0) {
            val combined = blankBitmap()
            val canvas = Canvas(combined)
            when (selectionMode) {
                1 -> {
                    canvas.drawBitmap(existing, 0f, 0f, null)
                    canvas.drawBitmap(mask, 0f, 0f, null)
                }
                2 -> {
                    canvas.drawBitmap(existing, 0f, 0f, null)
                    val paint = Paint().apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                    }
                    canvas.drawBitmap(mask, 0f, 0f, paint)
                }
                else -> {
                    canvas.drawBitmap(existing, 0f, 0f, null)
                    val paint = Paint().apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    }
                    canvas.drawBitmap(mask, 0f, 0f, paint)
                }
            }
            combined
        } else mask
        hasSelection = _selectionMask != null
        refresh()
    }

    fun penPath(): Path? {
        if (penAnchors.isEmpty()) return null
        val path = Path()
        val first = penAnchors[0]
        path.moveTo(first.x, first.y)
        for (i in 1 until penAnchors.size) {
            val prev = penAnchors[i - 1]
            val current = penAnchors[i]
            path.cubicTo(
                prev.outX, prev.outY, current.inX, current.inY,
                current.x, current.y
            )
        }
        if (penClosed && penAnchors.size > 2) {
            val last = penAnchors.last()
            path.cubicTo(last.outX, last.outY, first.inX, first.inY, first.x, first.y)
            path.close()
        }
        return path
    }

    private fun vectorPath(info: VectorInfo): Path {
        val path = Path()
        if (info.anchors.isEmpty()) return path
        val first = info.anchors[0]
        path.moveTo(first.x, first.y)
        for (i in 1 until info.anchors.size) {
            val prev = info.anchors[i - 1]; val cur = info.anchors[i]
            path.cubicTo(prev.outX, prev.outY, cur.inX, cur.inY, cur.x, cur.y)
        }
        if (info.closed && info.anchors.size > 2) {
            val last = info.anchors.last()
            path.cubicTo(last.outX, last.outY, first.inX, first.inY, first.x, first.y)
            path.close()
        }
        return path
    }

    fun rerenderVectorLayer(layer: Layer) {
        val info = layer.vectorInfo ?: return
        ensureWritable(layer)
        val canvas = Canvas(layer.bitmap)
        canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = info.color
            style = if (info.filled) Paint.Style.FILL else Paint.Style.STROKE
            strokeWidth = info.strokeWidth.coerceAtLeast(1f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(vectorPath(info), paint)
    }

    fun updateVectorLayer(
        index: Int, filled: Boolean, strokeWidth: Float, color: Int
    ) {
        val layer = layers.getOrNull(index) ?: return
        val info = layer.vectorInfo ?: return
        pushUndo("Editar vetor")
        info.filled = filled; info.strokeWidth = strokeWidth; info.color = color
        rerenderVectorLayer(layer)
        refresh()
    }

    fun loadVectorIntoPen(index: Int): Boolean {
        val info = layers.getOrNull(index)?.vectorInfo ?: return false
        penAnchors.clear()
        penAnchors.addAll(info.anchors.map { it.copy() })
        penClosed = info.closed
        editingVectorIndex = index
        activeIndex = index
        tool = Tool.CANETA
        refresh()
        return true
    }

    private fun commitPenAsVector(filled: Boolean) {
        if (penAnchors.isEmpty()) return
        if (editingVectorIndex >= 0 && active?.locked == true) return
        pushUndo(if (filled) "Preencher caminho" else "Traçar caminho")
        val info = VectorInfo(
            penAnchors.map { it.copy() }, penClosed, filled, brushSize,
            Color.argb(
                (brushOpacity.coerceIn(0f, 1f) * Color.alpha(colorFg)).roundToInt(),
                Color.red(colorFg), Color.green(colorFg), Color.blue(colorFg)
            )
        )
        val existing = layers.getOrNull(editingVectorIndex)
            ?.takeIf { it.vectorInfo != null && it === active }
        editingVectorIndex = -1
        if (existing != null) {
            existing.vectorInfo = info
            rerenderVectorLayer(existing)
        } else {
            val layer = Layer("Vetor", blankBitmap())
            layer.vectorInfo = info
            rerenderVectorLayer(layer)
            layers.add(insertIndex(), inheritActiveGroup(layer))
            activeIndex = (activeIndex + 1).coerceIn(0, layers.size - 1)
        }
        refresh()
    }

    fun strokePenPath() = commitPenAsVector(false)

    fun fillPenPath() = commitPenAsVector(true)

    fun penToSelection() {
        val path = penPath() ?: return
        val mask = blankBitmap()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        Canvas(mask).drawPath(path, paint)
        setSelection(mask)
    }

    fun convertActiveToSmart() {
        val layer = active ?: return
        if (layer.isGroup || layer.adjustment != null || layer.locked) return
        if (layer.smartSource != null) return
        pushUndo("Objeto inteligente")
        layer.smartSource = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        layer.smartMatrix = floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)
        refresh()
    }

    fun rasterizeActiveSmart() {
        val layer = active ?: return
        if (layer.smartSource == null && layer.svgSource == null &&
            layer.shapeInfo == null && layer.vectorInfo == null &&
            layer.cloneOfId == 0
        ) return
        pushUndo("Rasterizar objeto")
        layer.smartSource = null
        layer.smartMatrix = null
        layer.svgSource = null
        layer.shapeInfo = null
        layer.vectorInfo = null
        layer.cloneOfId = 0
        refresh()
    }

    fun replaceActiveSmart(source: Bitmap) {
        val layer = active ?: return
        pushUndo("Substituir objeto")
        fun alphaBounds(bitmap: Bitmap): Rect? {
            if (bitmap.width <= 0 || bitmap.height <= 0) return null
            val step = max(1, max(bitmap.width, bitmap.height) / 512)
            var minX = bitmap.width; var minY = bitmap.height
            var maxX = -1; var maxY = -1
            var y = 0
            while (y < bitmap.height) {
                var x = 0
                while (x < bitmap.width) {
                    if (Color.alpha(bitmap.getPixel(x, y)) > 8) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                    x += step
                }
                y += step
            }
            if (maxX < 0) return null
            return Rect(
                max(0, minX - step), max(0, minY - step),
                min(bitmap.width, maxX + step + 1),
                min(bitmap.height, maxY + step + 1)
            )
        }
        val target = layer.mask?.let { alphaBounds(it) }
            ?: alphaBounds(layer.bitmap)
            ?: Rect(0, 0, docW, docH)
        val fitted = blankBitmap()
        val scale = max(
            target.width().toFloat() / source.width,
            target.height().toFloat() / source.height
        )
        val w = max(1, (source.width * scale).roundToInt())
        val h = max(1, (source.height * scale).roundToInt())
        val cx = (target.left + target.right) / 2
        val cy = (target.top + target.bottom) / 2
        val dst = Rect(cx - w / 2, cy - h / 2, cx - w / 2 + w, cy - h / 2 + h)
        Canvas(fitted).apply {
            clipRect(target)
            drawBitmap(source, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        layer.smartSource = fitted
        layer.smartMatrix = floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)
        layer.svgSource = null
        layer.bitmap = fitted.copy(Bitmap.Config.ARGB_8888, true)
        isDirty = true
        refresh()
    }

    fun setSelectionRect(left: Float, top: Float, right: Float, bottom: Float, ellipse: Boolean) {
        val rect = RectF(min(left, right), min(top, bottom), max(left, right), max(top, bottom))
        if (rect.width() < 2f || rect.height() < 2f) {
            clearSelection()
            return
        }
        val mask = blankBitmap()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val canvas = Canvas(mask)
        if (ellipse) canvas.drawOval(rect, paint) else canvas.drawRect(rect, paint)
        setSelection(mask)
    }

    fun setSelectionPolygon(points: List<Pair<Float, Float>>) {
        if (points.size < 3) {
            clearSelection()
            return
        }
        val mask = blankBitmap()
        val path = Path().apply {
            moveTo(points[0].first, points[0].second)
            for (i in 1 until points.size) lineTo(points[i].first, points[i].second)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        Canvas(mask).drawPath(path, paint)
        setSelection(mask)
    }

    fun magicWand(x: Int, y: Int) {
        if (x !in 0 until docW || y !in 0 until docH) return
        val pixels = IntArray(docW * docH)
        composite().getPixels(pixels, 0, docW, 0, 0, docW, docH)
        val region = floodRegion(pixels, docW, docH, x, y, tolerance, null)
        if (region.none { it }) {
            clearSelection()
            return
        }
        val out = IntArray(docW * docH) { if (region[it]) Color.WHITE else 0 }
        val mask = blankBitmap()
        mask.setPixels(out, 0, docW, 0, 0, docW, docH)
        setSelection(mask)
    }

    fun invertSelection() {
        pushUndo("Inverter seleção")
        val mask = blankBitmap()
        val canvas = Canvas(mask)
        canvas.drawColor(Color.WHITE)
        _selectionMask?.let { sel ->
            val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
            canvas.drawBitmap(sel, 0f, 0f, paint)
        }
        replaceSelection(mask)
    }

    fun selectAll() {
        pushUndo("Selecionar tudo")
        val mask = blankBitmap()
        Canvas(mask).drawColor(Color.WHITE)
        replaceSelection(mask)
    }

    fun modifySelection(kind: Int, radius: Int = 8) {
        val sel = _selectionMask ?: return
        val src = IntArray(docW * docH)
        sel.getPixels(src, 0, docW, 0, 0, docW, docH)
        val alpha = IntArray(docW * docH) { Color.alpha(src[it]) }
        val out = IntArray(docW * docH)
        for (y in 0 until docH) {
            for (x in 0 until docW) {
                var v = alpha[y * docW + x]
                when (kind) {
                    0 -> {
                        var sum = 0; var count = 0
                        for (dy in -radius..radius step 2) {
                            for (dx in -radius..radius step 2) {
                                val nx = x + dx; val ny = y + dy
                                if (nx in 0 until docW && ny in 0 until docH) {
                                    sum += alpha[ny * docW + nx]; count++
                                }
                            }
                        }
                        v = if (count > 0) sum / count else v
                    }
                    1 -> {
                        var m = 0
                        for (dy in -radius..radius) {
                            for (dx in -radius..radius) {
                                val nx = x + dx; val ny = y + dy
                                if (nx in 0 until docW && ny in 0 until docH) {
                                    m = max(m, alpha[ny * docW + nx])
                                }
                            }
                        }
                        v = m
                    }
                    else -> {
                        var m = 255
                        for (dy in -radius..radius) {
                            for (dx in -radius..radius) {
                                val nx = x + dx; val ny = y + dy
                                m = if (nx in 0 until docW && ny in 0 until docH) {
                                    min(m, alpha[ny * docW + nx])
                                } else 0
                            }
                        }
                        v = m
                    }
                }
                out[y * docW + x] = Color.argb(v, 255, 255, 255)
            }
        }
        val mask = blankBitmap()
        mask.setPixels(out, 0, docW, 0, 0, docW, docH)
        replaceSelection(mask)
    }

    fun setSelectionFromAlpha(alpha: FloatArray, w: Int, h: Int, invert: Boolean = false) {
        val mask = blankBitmap()
        val px = IntArray(docW * docH)
        for (y in 0 until docH) {
            val sy = (y.toLong() * h / docH).toInt().coerceIn(0, h - 1)
            for (x in 0 until docW) {
                val sx = (x.toLong() * w / docW).toInt().coerceIn(0, w - 1)
                var a = (alpha[sy * w + sx].coerceIn(0f, 1f) * 255).roundToInt()
                if (invert) a = 255 - a
                px[y * docW + x] = Color.argb(a, 255, 255, 255)
            }
        }
        mask.setPixels(px, 0, docW, 0, 0, docW, docH)
        setSelection(mask)
    }

    fun contentAwareFill(): Boolean {
        val layer = active ?: return false
        val sel = _selectionMask ?: return false
        if (layer.locked) return false
        val w = docW; val h = docH
        val px = IntArray(w * h)
        layer.bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val selPx = IntArray(w * h)
        sel.getPixels(selPx, 0, w, 0, 0, w, h)
        val hole = BooleanArray(w * h) { Color.alpha(selPx[it]) > 96 }
        if (hole.none { it }) return false
        pushUndo("Preenchimento inteligente")
        val known = BooleanArray(w * h) { !hole[it] }
        var remaining = hole.count { it }
        var guard = 0
        while (remaining > 0 && guard < max(w, h) * 2) {
            guard++
            val filledNow = mutableListOf<Int>()
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val i = y * w + x
                    if (!hole[i] || known[i]) continue
                    var r = 0; var g = 0; var b = 0; var n = 0
                    val nb = intArrayOf(
                        if (x > 0) i - 1 else -1,
                        if (x < w - 1) i + 1 else -1,
                        if (y > 0) i - w else -1,
                        if (y < h - 1) i + w else -1
                    )
                    for (j in nb) {
                        if (j >= 0 && known[j]) {
                            r += Color.red(px[j]); g += Color.green(px[j])
                            b += Color.blue(px[j]); n++
                        }
                    }
                    if (n > 0) {
                        px[i] = Color.argb(255, r / n, g / n, b / n)
                        filledNow.add(i)
                    }
                }
            }
            if (filledNow.isEmpty()) break
            filledNow.forEach { known[it] = true }
            remaining -= filledNow.size
        }
        val out = blankBitmap()
        out.setPixels(px, 0, w, 0, 0, w, h)
        layer.bitmap = out
        refresh()
        return true
    }

    fun saveLayerStyle(index: Int, name: String): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        savedStyles.add(0, name.ifBlank { "Estilo ${savedStyles.size + 1}" } to
            layer.effects.copy())
        while (savedStyles.size > 24) savedStyles.removeAt(savedStyles.lastIndex)
        return true
    }

    fun applySavedStyle(index: Int, styleIndex: Int): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        val fx = savedStyles.getOrNull(styleIndex)?.second ?: return false
        pushUndo("Aplicar estilo")
        layer.effects = fx.copy()
        refresh()
        return true
    }

    fun rasterizeLayer(index: Int): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        if (layer.locked || layer.isGroup || layer.adjustment != null) return false
        pushUndo("Rasterizar camada")
        val baked = applyLayerEffects(layer.bitmap, layer.effects)
        layer.bitmap = baked
        layer.effects = LayerEffects()
        layer.textInfo = null
        layer.smartSource = null
        layer.smartMatrix = null
        layer.svgSource = null
        layer.shapeInfo = null
        layer.vectorInfo = null
        layer.cloneOfId = 0
        if (!layer.name.endsWith(" (raster)")) layer.name += " (raster)"
        refresh()
        return true
    }

    private var copiedEffects: LayerEffects? = null

    fun copyLayerStyle(index: Int): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        copiedEffects = layer.effects.copy()
        return true
    }

    fun pasteLayerStyle(index: Int): Boolean {
        val fx = copiedEffects ?: return false
        val layer = layers.getOrNull(index) ?: return false
        pushUndo("Colar estilo")
        layer.effects = fx.copy()
        refresh()
        return true
    }

    fun toggleAllEffects(index: Int) {
        val layer = layers.getOrNull(index) ?: return
        pushUndo("Efeitos")
        val fx = layer.effects
        val turnOff = fx.anyOn
        if (turnOff) {
            copiedEffects = fx.copy()
            layer.effects = LayerEffects()
        } else {
            copiedEffects?.let { layer.effects = it.copy() }
        }
        isDirty = true
        refresh()
    }

    fun clearSelection() {
        if (_selectionMask == null) {
            hasSelection = false
            return
        }
        setSelection(null)
    }

    fun fillSelection() {
        val layer = active ?: return
        if (layer.locked) return
        pushUndo("Preencher seleção")
        val temp = blankBitmap()
        Canvas(temp).drawColor(Color.rgb(Color.red(colorFg), Color.green(colorFg), Color.blue(colorFg)))
        compositeTemp(layer.bitmap, temp)
        refresh()
    }

    fun deleteSelection() {
        val layer = active ?: return
        if (layer.locked) return
        pushUndo("Apagar seleção")
        val temp = _selectionMask?.copy(Bitmap.Config.ARGB_8888, true)
            ?: blankBitmap().also { Canvas(it).drawColor(Color.WHITE) }
        val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
        Canvas(layer.bitmap).drawBitmap(temp, 0f, 0f, paint)
        refresh()
    }

    fun copySelection(): Boolean {
        val layer = active ?: return false
        val sel = _selectionMask
        if (sel == null) {
            clipboardBitmap = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
            clipboardBounds = Rect(0, 0, docW, docH)
            return true
        }
        val pixels = IntArray(docW * docH)
        sel.getPixels(pixels, 0, docW, 0, 0, docW, docH)
        var minX = docW; var minY = docH; var maxX = -1; var maxY = -1
        for (y in 0 until docH) {
            for (x in 0 until docW) {
                if (Color.alpha(pixels[y * docW + x]) > 0) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < 0) return false
        val w = maxX - minX + 1
        val h = maxY - minY + 1
        val clip = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(clip)
        canvas.drawBitmap(layer.bitmap, -minX.toFloat(), -minY.toFloat(), null)
        val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        canvas.drawBitmap(sel, -minX.toFloat(), -minY.toFloat(), paint)
        clipboardBitmap = clip
        clipboardBounds = Rect(minX, minY, maxX + 1, maxY + 1)
        return true
    }

    fun pasteClipboard(): Boolean {
        val clip = clipboardBitmap ?: return false
        val bounds = clipboardBounds ?: Rect(0, 0, clip.width, clip.height)
        pushUndo("Colar")
        val bmp = blankBitmap()
        Canvas(bmp).drawBitmap(clip, bounds.left.toFloat(), bounds.top.toFloat(), null)
        layers.add(insertIndex(), inheritActiveGroup(Layer("Colado", bmp)))
        activeIndex = (activeIndex + 1).coerceIn(0, layers.size - 1)
        refresh()
        return true
    }

    // ---------- Máscaras ----------

    fun addMask(index: Int) {
        val layer = layers.getOrNull(index) ?: return
        if (layer.mask != null) return
        pushUndo("Adicionar máscara")
        val mask = blankBitmap()
        Canvas(mask).drawColor(Color.WHITE)
        layer.mask = mask
        refresh()
    }

    fun setActiveMaskFromAlpha(
        alpha: ByteArray, label: String, decontaminate: Boolean = false
    ) {
        val layer = active ?: return
        if (alpha.size != docW * docH) return
        pushUndo(label)
        if (decontaminate && !layer.bitmap.isRecycled &&
            layer.bitmap.width == docW && layer.bitmap.height == docH
        ) {
            val pixels = IntArray(docW * docH)
            layer.bitmap.getPixels(pixels, 0, docW, 0, 0, docW, docH)
            val bgWeight = FloatArray(docW * docH)
            val bgR = FloatArray(docW * docH)
            val bgG = FloatArray(docW * docH)
            val bgB = FloatArray(docW * docH)
            for (i in pixels.indices) {
                if ((alpha[i].toInt() and 0xFF) < 12) {
                    bgWeight[i] = 1f
                    bgR[i] = Color.red(pixels[i]).toFloat()
                    bgG[i] = Color.green(pixels[i]).toFloat()
                    bgB[i] = Color.blue(pixels[i]).toFloat()
                }
            }
            fun blurFloat(src: FloatArray, radius: Int): FloatArray {
                val tmp = FloatArray(docW * docH)
                val out = FloatArray(docW * docH)
                for (y in 0 until docH) {
                    var sum = 0f
                    val base = y * docW
                    for (x in -radius..radius) {
                        sum += src[base + x.coerceIn(0, docW - 1)]
                    }
                    for (x in 0 until docW) {
                        tmp[base + x] = sum / (2 * radius + 1)
                        sum += src[base + (x + radius + 1).coerceIn(0, docW - 1)] -
                            src[base + (x - radius).coerceIn(0, docW - 1)]
                    }
                }
                for (x in 0 until docW) {
                    var sum = 0f
                    for (y in -radius..radius) {
                        sum += tmp[y.coerceIn(0, docH - 1) * docW + x]
                    }
                    for (y in 0 until docH) {
                        out[y * docW + x] = sum / (2 * radius + 1)
                        sum += tmp[min(docH - 1, y + radius + 1) * docW + x] -
                            tmp[max(0, y - radius) * docW + x]
                    }
                }
                return out
            }
            val weightB = blurFloat(bgWeight, 12)
            val rB = blurFloat(bgR, 12)
            val gB = blurFloat(bgG, 12)
            val bB = blurFloat(bgB, 12)
            for (i in pixels.indices) {
                val a = (alpha[i].toInt() and 0xFF) / 255f
                if (a <= 0.02f || a >= 0.985f || weightB[i] < 0.001f) continue
                val c = pixels[i]
                fun unblend(channel: Int, bg: Float): Int =
                    ((channel - (1f - a) * bg) / a)
                        .roundToInt().coerceIn(0, 255)
                pixels[i] = Color.argb(
                    Color.alpha(c),
                    unblend(Color.red(c), rB[i] / weightB[i]),
                    unblend(Color.green(c), gB[i] / weightB[i]),
                    unblend(Color.blue(c), bB[i] / weightB[i])
                )
            }
            layer.bitmap.setPixels(pixels, 0, docW, 0, 0, docW, docH)
        }
        val mask = blankBitmap()
        val pixels = IntArray(docW * docH) {
            Color.argb(alpha[it].toInt() and 0xFF, 255, 255, 255)
        }
        mask.setPixels(pixels, 0, docW, 0, 0, docW, docH)
        layer.mask = mask
        paintOnMask = false
        isDirty = true
        refresh()
    }

    fun deleteMask(index: Int) {
        val layer = layers.getOrNull(index) ?: return
        if (layer.mask == null) return
        pushUndo("Excluir máscara")
        layer.mask = null
        if (index == activeIndex) paintOnMask = false
        refresh()
    }

    fun applyMask(index: Int) {
        val layer = layers.getOrNull(index) ?: return
        val mask = layer.mask ?: return
        pushUndo("Aplicar máscara")
        ensureWritable(layer)
        val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        Canvas(layer.bitmap).drawBitmap(mask, 0f, 0f, paint)
        layer.mask = null
        if (index == activeIndex) paintOnMask = false
        refresh()
    }

    fun invertMask(index: Int) {
        val layer = layers.getOrNull(index) ?: return
        val mask = layer.mask ?: return
        pushUndo("Inverter máscara")
        ensureWritable(layer)
        val mask2 = layer.mask ?: return
        val pixels = IntArray(mask2.width * mask2.height)
        mask2.getPixels(pixels, 0, mask2.width, 0, 0, mask2.width, mask2.height)
        for (i in pixels.indices) {
            val a = 255 - Color.alpha(pixels[i])
            pixels[i] = Color.argb(a, 255, 255, 255)
        }
        mask2.setPixels(pixels, 0, mask2.width, 0, 0, mask2.width, mask2.height)
        refresh()
    }

    fun setMaskProperties(
        index: Int, density: Float, feather: Float, edgeContrast: Float
    ) {
        val layer = layers.getOrNull(index) ?: return
        if (layer.mask == null) return
        pushUndo("Propriedades da máscara")
        layer.maskDensity = density.coerceIn(0f, 1f)
        layer.maskFeather = feather.coerceIn(0f, 24f)
        layer.maskEdgeContrast = edgeContrast.coerceIn(-1f, 1f)
        isDirty = true
        refresh()
    }

    fun selectFromMask(index: Int): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        val mask = layer.mask ?: return false
        pushUndo("Selecionar camada")
        val sel = blankBitmap()
        val canvas = Canvas(sel)
        if (mask.width == docW && mask.height == docH) {
            canvas.drawBitmap(mask, 0f, 0f, null)
        } else {
            canvas.drawBitmap(
                mask, null, Rect(0, 0, docW, docH),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
        }
        setSelection(sel)
        refresh()
        return true
    }

    fun selectFromAlphaBytes(alpha: ByteArray, invert: Boolean = false) {
        if (alpha.size != docW * docH) return
        val sel = blankBitmap()
        val pixels = IntArray(docW * docH) {
            var a = alpha[it].toInt() and 0xFF
            if (invert) a = 255 - a
            Color.argb(a, 255, 255, 255)
        }
        sel.setPixels(pixels, 0, docW, 0, 0, docW, docH)
        setSelection(sel)
        refresh()
    }

    fun selectFromLayerAlpha(index: Int): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        if (layer.adjustment != null) return false
        val rendered = if (layer.isGroup) {
            val children = renderLevel(
                layersSnapshot(), layer.groupId, null, false, null
            )
            renderSingleLayer(layer, children)
        } else {
            if (layer.bitmap.isRecycled) return false
            renderSingleLayer(layer, layer.bitmap)
        }
        if (rendered.isRecycled) return false
        val scaled = if (rendered.width == docW && rendered.height == docH) {
            rendered
        } else Bitmap.createScaledBitmap(rendered, docW, docH, true)
        val pixels = IntArray(docW * docH)
        scaled.getPixels(pixels, 0, docW, 0, 0, docW, docH)
        if (pixels.none { Color.alpha(it) > 0 }) return false
        pushUndo("Selecionar camada")
        val alpha = ByteArray(docW * docH) {
            Color.alpha(pixels[it]).toByte()
        }
        selectFromAlphaBytes(alpha)
        return true
    }

    fun flipLayer(index: Int, horizontal: Boolean): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        if (layer.locked || layer.isGroup || layer.adjustment != null) return false
        pushUndo(if (horizontal) "Espelhar camada" else "Espelhar camada vertical")
        val matrix = Matrix().apply {
            postScale(if (horizontal) -1f else 1f, if (horizontal) 1f else -1f)
        }
        fun flipped(src: Bitmap): Bitmap =
            Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
                .copy(Bitmap.Config.ARGB_8888, true)
        layer.bitmap = flipped(layer.bitmap)
        layer.mask?.let { layer.mask = flipped(it) }
        layer.textInfo?.let { info ->
            if (horizontal) info.x = docW - info.x else info.y = docH - info.y
        }
        detachReeditable(layer)
        refresh()
        return true
    }

    fun rotateLayer90(index: Int, clockwise: Boolean): Boolean {
        val layer = layers.getOrNull(index) ?: return false
        if (layer.locked || layer.isGroup || layer.adjustment != null) return false
        pushUndo("Girar camada 90°")
        val cx = docW / 2f
        val cy = docH / 2f
        val matrix = Matrix().apply {
            postRotate(if (clockwise) 90f else -90f, cx, cy)
        }
        layer.bitmap = transformedBitmap(layer.bitmap, matrix)
        layer.mask?.let { layer.mask = transformedBitmap(it, matrix) }
        layer.textInfo?.let { info ->
            val pts = floatArrayOf(info.x, info.y)
            matrix.mapPoints(pts)
            info.x = pts[0]; info.y = pts[1]
        }
        refresh()
        return true
    }

    // ---------- Documento ----------

    fun crop(rect: Rect) {
        val left = rect.left.coerceIn(0, docW - 1)
        val top = rect.top.coerceIn(0, docH - 1)
        val right = rect.right.coerceIn(left + 1, docW)
        val bottom = rect.bottom.coerceIn(top + 1, docH)
        val w = right - left
        val h = bottom - top
        if (w < 1 || h < 1) return
        if (left == 0 && top == 0 && w == docW && h == docH) return
        pushUndo("Cortar")
        for (layer in layers) {
            layer.bitmap = Bitmap.createBitmap(layer.bitmap, left, top, w, h)
                .copy(Bitmap.Config.ARGB_8888, true)
            layer.mask?.let { mask ->
                layer.mask = Bitmap.createBitmap(mask, left, top, w, h)
                    .copy(Bitmap.Config.ARGB_8888, true)
            }
            layer.textInfo?.let { it.x -= left; it.y -= top }
        }
        docW = w; docH = h
        _selectionMask = null; hasSelection = false
        zoom = 1f; panX = 0f; panY = 0f
        previewCache = null; previewCacheKey = null
        detachAllSmartFilters()
        refresh()
    }

    fun rotateCanvas(clockwise: Boolean) {
        pushUndo("Girar tela")
        val oldW = docW; val oldH = docH
        val matrix = Matrix().apply { postRotate(if (clockwise) 90f else -90f) }
        fun rotated(src: Bitmap): Bitmap =
            Bitmap.createBitmap(src, 0, 0, oldW, oldH, matrix, true)
                .copy(Bitmap.Config.ARGB_8888, true)
        for (layer in layers) {
            layer.bitmap = rotated(layer.bitmap)
            layer.mask?.let { layer.mask = rotated(it) }
            layer.textInfo?.let { info ->
                val nx = if (clockwise) oldH - info.y else info.y
                val ny = if (clockwise) info.x else oldW - info.x
                info.x = nx; info.y = ny
            }
        }
        _selectionMask?.let { _selectionMask = rotated(it) }
        docW = oldH; docH = oldW
        zoom = 1f; panX = 0f; panY = 0f
        previewCache = null; previewCacheKey = null
        refresh()
    }

    fun flipCanvas(horizontal: Boolean) {
        pushUndo(if (horizontal) "Espelhar horizontal" else "Espelhar vertical")
        val matrix = Matrix().apply {
            postScale(if (horizontal) -1f else 1f, if (horizontal) 1f else -1f)
        }
        fun flipped(src: Bitmap): Bitmap =
            Bitmap.createBitmap(src, 0, 0, docW, docH, matrix, true)
                .copy(Bitmap.Config.ARGB_8888, true)
        for (layer in layers) {
            layer.bitmap = flipped(layer.bitmap)
            layer.mask?.let { layer.mask = flipped(it) }
            layer.textInfo?.let { info ->
                if (horizontal) info.x = docW - info.x else info.y = docH - info.y
            }
        }
        _selectionMask?.let { _selectionMask = flipped(it) }
        detachAllSmartFilters()
        refresh()
    }

    fun straighten(degrees: Float) {
        if (degrees == 0f) return
        pushUndo("Endireitar")
        val cx = docW / 2f; val cy = docH / 2f
        val matrix = Matrix().apply { postRotate(degrees, cx, cy) }
        for (layer in layers) {
            layer.bitmap = transformedBitmap(layer.bitmap, matrix)
            layer.mask?.let { layer.mask = transformedBitmap(it, matrix) }
            layer.textInfo?.let { info ->
                val pts = floatArrayOf(info.x, info.y)
                matrix.mapPoints(pts)
                info.x = pts[0]; info.y = pts[1]
            }
        }
        _selectionMask?.let { _selectionMask = transformedBitmap(it, matrix) }
        refresh()
    }

    fun resizeImage(w: Int, h: Int) {
        if (w < 1 || h < 1 || (w == docW && h == docH)) return
        pushUndo("Redimensionar imagem")
        val scaleX = w.toFloat() / docW
        val scaleY = h.toFloat() / docH
        fun scaled(src: Bitmap): Bitmap =
            Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
        for (layer in layers) {
            layer.bitmap = scaled(layer.bitmap)
            layer.mask?.let { layer.mask = scaled(it) }
            layer.textInfo?.let { info ->
                info.x *= scaleX; info.y *= scaleY
                info.sizePx *= (scaleX + scaleY) / 2f
            }
        }
        _selectionMask?.let { _selectionMask = scaled(it) }
        docW = w; docH = h
        previewCache = null; previewCacheKey = null
        detachAllSmartFilters()
        refresh()
    }

    fun upscaleDocument2x(denoise: Float, sharpen: Float): Boolean {
        if (docW * 2 > 8000 || docH * 2 > 8000 ||
            docW.toLong() * docH * 4 > 64_000_000L
        ) return false
        pushUndo("Ampliar 2x")
        for (layer in layersSnapshot()) {
            if (!layer.bitmap.isRecycled) {
                layer.bitmap = upscaleBitmap2x(layer.bitmap, denoise, sharpen)
            }
            layer.mask?.let { mask ->
                layer.mask = Bitmap.createScaledBitmap(
                    mask, mask.width * 2, mask.height * 2, true
                )
            }
            layer.textInfo?.let { info ->
                info.x *= 2f; info.y *= 2f; info.sizePx *= 2f
                info.strokeWidth *= 2f
            }
            layer.shapeInfo?.let { info ->
                info.x1 *= 2f; info.y1 *= 2f
                info.x2 *= 2f; info.y2 *= 2f
                info.strokeWidth *= 2f
            }
            layer.vectorInfo?.let { info ->
                layer.vectorInfo = info.copy(
                    anchors = info.anchors.map { a ->
                        PenAnchor(
                            a.x * 2f, a.y * 2f, a.outX * 2f, a.outY * 2f,
                            a.inX * 2f, a.inY * 2f
                        )
                    },
                    strokeWidth = info.strokeWidth * 2f
                )
            }
        }
        docW *= 2; docH *= 2
        isDirty = true
        refresh()
        return true
    }

    fun resizeCanvas(w: Int, h: Int) {
        if (w < 1 || h < 1 || (w == docW && h == docH)) return
        pushUndo("Tamanho da tela")
        val offsetX = (w - docW) / 2f
        val offsetY = (h - docH) / 2f
        fun placed(src: Bitmap): Bitmap {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(src, offsetX, offsetY, null)
            return out
        }
        for (layer in layers) {
            layer.bitmap = placed(layer.bitmap)
            layer.mask?.let { layer.mask = placed(it) }
            layer.textInfo?.let { it.x += offsetX; it.y += offsetY }
        }
        _selectionMask?.let { _selectionMask = placed(it) }
        docW = w; docH = h
        previewCache = null; previewCacheKey = null
        detachAllSmartFilters()
        refresh()
    }

    fun clearActiveLayer() {
        val layer = active ?: return
        if (layer.locked) return
        pushUndo("Limpar camada")
        if (paintOnMask && layer.mask != null) {
            layer.mask = blankBitmap()
        } else {
            layer.bitmap = blankBitmap()
            layer.textInfo = null
        }
        refresh()
    }

    fun fillActiveLayer() {
        val layer = active ?: return
        if (layer.locked) return
        pushUndo("Preencher camada")
        val alpha = (brushOpacity.coerceIn(0f, 1f) * 255).roundToInt()
        if (paintOnMask && layer.mask != null) {
            layer.mask?.let { Canvas(it).drawColor(Color.argb(alpha, 255, 255, 255)) }
        } else {
            Canvas(layer.bitmap).drawColor(
                Color.argb(alpha, Color.red(colorFg), Color.green(colorFg), Color.blue(colorFg))
            )
        }
        refresh()
    }

    // ---------- Auxiliares de interface ----------

    fun activeContentBounds(): RectF {
        val layer = active ?: return RectF(0f, 0f, docW.toFloat(), docH.toFloat())
        val step = max(1, max(docW, docH) / 256)
        val scanW = min(docW, layer.bitmap.width)
        val scanH = min(docH, layer.bitmap.height)
        if (scanW <= 0 || scanH <= 0) {
            return RectF(0f, 0f, docW.toFloat(), docH.toFloat())
        }
        val row = IntArray(scanW)
        var minX = docW; var minY = docH; var maxX = -1; var maxY = -1
        var y = 0
        while (y < scanH) {
            layer.bitmap.getPixels(row, 0, scanW, 0, y, scanW, 1)
            var x = 0
            while (x < scanW) {
                if (Color.alpha(row[x]) > 8) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x += step
            }
            y += step
        }
        if (maxX < 0) return RectF(0f, 0f, docW.toFloat(), docH.toFloat())
        return RectF(
            max(0, minX - step).toFloat(), max(0, minY - step).toFloat(),
            min(docW, maxX + step + 1).toFloat(), min(docH, maxY + step + 1).toFloat()
        )
    }

    fun transformedActivePreview(
        scaleX: Float, scaleY: Float, rotationDeg: Float, dx: Float, dy: Float
    ): Bitmap? {
        val layer = active ?: return null
        if (scaleX == 1f && scaleY == 1f && rotationDeg == 0f && dx == 0f && dy == 0f) {
            return null
        }
        val cx = docW / 2f; val cy = docH / 2f
        val matrix = Matrix().apply {
            postTranslate(-cx, -cy)
            postScale(scaleX, scaleY)
            postRotate(rotationDeg)
            postTranslate(cx + dx, cy + dy)
        }
        return transformedBitmap(layer.bitmap, matrix)
    }

    fun transformedActivePreview(scale: Float, rotationDeg: Float): Bitmap? =
        transformedActivePreview(scale, scale, rotationDeg, 0f, 0f)

    private var outlineCacheMask: Bitmap? = null
    private var outlineCache: FloatArray = FloatArray(0)

    fun selectionOutlineSegments(): FloatArray {
        val mask = _selectionMask ?: return FloatArray(0)
        if (outlineCacheMask === mask) return outlineCache
        val step = max(1, max(docW, docH) / 720)
        val pixels = IntArray(docW * docH)
        mask.getPixels(pixels, 0, docW, 0, 0, docW, docH)
        fun inside(x: Int, y: Int): Boolean =
            x in 0 until docW && y in 0 until docH &&
                Color.alpha(pixels[y * docW + x]) > 127
        val out = ArrayList<Float>(4096)
        var y = 0
        while (y < docH) {
            var x = 0
            while (x < docW) {
                if (inside(x, y)) {
                    if (!inside(x, y - step)) {
                        out.add(x.toFloat()); out.add(y.toFloat())
                        out.add(min(docW, x + step).toFloat()); out.add(y.toFloat())
                    }
                    if (!inside(x, y + step)) {
                        out.add(x.toFloat()); out.add(min(docH, y + step).toFloat())
                        out.add(min(docW, x + step).toFloat()); out.add(min(docH, y + step).toFloat())
                    }
                    if (!inside(x - step, y)) {
                        out.add(x.toFloat()); out.add(y.toFloat())
                        out.add(x.toFloat()); out.add(min(docH, y + step).toFloat())
                    }
                    if (!inside(x + step, y)) {
                        out.add(min(docW, x + step).toFloat()); out.add(y.toFloat())
                        out.add(min(docW, x + step).toFloat()); out.add(min(docH, y + step).toFloat())
                    }
                }
                x += step
            }
            y += step
        }
        val result = FloatArray(out.size) { out[it] }
        outlineCacheMask = mask
        outlineCache = result
        return result
    }

    fun sampleAverageColor(x: Int, y: Int, radius: Int = 4): Int? {
        if (x !in 0 until docW || y !in 0 until docH) return null
        val bmp = if (sampleActiveLayerOnly) {
            active?.bitmap ?: return null
        } else composite()
        var sumR = 0L; var sumG = 0L; var sumB = 0L; var count = 0L
        for (yy in max(0, y - radius)..min(docH - 1, y + radius)) {
            for (xx in max(0, x - radius)..min(docW - 1, x + radius)) {
                val c = bmp.getPixel(xx, yy)
                if (Color.alpha(c) > 0) {
                    sumR += Color.red(c); sumG += Color.green(c); sumB += Color.blue(c)
                    count++
                }
            }
        }
        if (count == 0L) return null
        return Color.rgb(
            (sumR / count).toInt(), (sumG / count).toInt(), (sumB / count).toInt()
        )
    }
}

// ---------- Ajustes e filtros ----------

fun adjustmentMatrix(brightness: Float, contrast: Float, saturation: Float, hueDegrees: Float): ColorMatrix {
    val result = ColorMatrix()
    val b = brightness * 255f
    val c = contrast
    val translate = (1f - c) * 127.5f + b
    result.postConcat(ColorMatrix(floatArrayOf(
        c, 0f, 0f, 0f, translate,
        0f, c, 0f, 0f, translate,
        0f, 0f, c, 0f, translate,
        0f, 0f, 0f, 1f, 0f
    )))
    val sat = ColorMatrix(); sat.setSaturation(saturation)
    result.postConcat(sat)
    if (hueDegrees != 0f) {
        val rad = Math.toRadians(hueDegrees.toDouble())
        val cosA = cos(rad).toFloat(); val sinA = sin(rad).toFloat()
        val lumR = 0.213f; val lumG = 0.715f; val lumB = 0.072f
        result.postConcat(ColorMatrix(floatArrayOf(
            lumR + cosA * (1 - lumR) - sinA * lumR,
            lumG - cosA * lumG - sinA * lumG,
            lumB - cosA * lumB + sinA * (1 - lumB), 0f, 0f,
            lumR - cosA * lumR + sinA * 0.143f,
            lumG + cosA * (1 - lumG) + sinA * 0.140f,
            lumB - cosA * lumB - sinA * 0.283f, 0f, 0f,
            lumR - cosA * lumR - sinA * (1 - lumR),
            lumG - cosA * lumG + sinA * lumG,
            lumB + cosA * (1 - lumB) + sinA * lumB, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )))
    }
    return result
}

fun filterMatrix(name: String): ColorMatrix {
    val m = ColorMatrix()
    when (name) {
        "Preto e branco" -> m.setSaturation(0f)
        "Sépia" -> m.set(floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f))
        "Inverter" -> m.set(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f))
        "Vívido" -> return adjustmentMatrix(0f, 1.12f, 1.65f, 0f)
        "Quente" -> m.set(floatArrayOf(
            1.15f, 0f, 0f, 0f, 10f,
            0f, 1.02f, 0f, 0f, 0f,
            0f, 0f, 0.85f, 0f, -10f,
            0f, 0f, 0f, 1f, 0f))
        "Frio" -> m.set(floatArrayOf(
            0.88f, 0f, 0f, 0f, -8f,
            0f, 1.0f, 0f, 0f, 0f,
            0f, 0f, 1.18f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f))
        "Desbotado" -> return adjustmentMatrix(0.06f, 0.88f, 0.55f, 0f)
        "Alto contraste" -> return adjustmentMatrix(0f, 1.45f, 1.1f, 0f)
    }
    return m
}

val FILTER_NAMES = listOf(
    "Vívido", "Quente", "Frio", "Desbotado", "Alto contraste"
)

private fun applyLut(src: Bitmap, lut: IntArray): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    for (i in pixels.indices) {
        val c = pixels[i]
        pixels[i] = Color.argb(
            Color.alpha(c),
            lut[Color.red(c)], lut[Color.green(c)], lut[Color.blue(c)]
        )
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

fun levelsBitmap(src: Bitmap, black: Float, white: Float, gamma: Float): Bitmap {
    val range = max(0.001f, white - black)
    val g = max(0.01f, gamma)
    val lut = IntArray(256) { i ->
        var v = (i / 255f - black) / range
        v = v.coerceIn(0f, 1f)
        v = v.toDouble().pow(1.0 / g).toFloat()
        (v * 255f).roundToInt().coerceIn(0, 255)
    }
    return applyLut(src, lut)
}

fun curvesBitmap(src: Bitmap, points: List<Pair<Float, Float>>): Bitmap {
    if (points.isEmpty()) return src.copy(Bitmap.Config.ARGB_8888, true)
    val pts = points.sortedBy { it.first }
    fun valueAt(t: Float): Float {
        if (pts.size == 1) return pts[0].second
        if (t <= pts.first().first) {
            val (x0, y0) = pts[0]; val (x1, y1) = pts[1]
            val slope = if (x1 > x0) (y1 - y0) / (x1 - x0) else 0f
            return y0 + (t - x0) * slope
        }
        if (t >= pts.last().first) {
            val (x0, y0) = pts[pts.size - 2]; val (x1, y1) = pts.last()
            val slope = if (x1 > x0) (y1 - y0) / (x1 - x0) else 0f
            return y1 + (t - x1) * slope
        }
        for (i in 1 until pts.size) {
            if (t <= pts[i].first) {
                val (x0, y0) = pts[i - 1]; val (x1, y1) = pts[i]
                val f = if (x1 > x0) (t - x0) / (x1 - x0) else 0f
                return y0 + (y1 - y0) * f
            }
        }
        return pts.last().second
    }
    val lut = IntArray(256) { i ->
        (valueAt(i / 255f).coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    }
    return applyLut(src, lut)
}


private fun curveLut(points: List<Pair<Float, Float>>): IntArray {
    if (points.isEmpty()) return IntArray(256) { it }
    val pts = points.sortedBy { it.first }
    fun valueAt(t: Float): Float {
        if (pts.size == 1) return pts[0].second
        if (t <= pts.first().first) {
            val (x0, y0) = pts[0]; val (x1, y1) = pts[1]
            val slope = if (x1 > x0) (y1 - y0) / (x1 - x0) else 0f
            return y0 + (t - x0) * slope
        }
        if (t >= pts.last().first) {
            val (x0, y0) = pts[pts.size - 2]; val (x1, y1) = pts.last()
            val slope = if (x1 > x0) (y1 - y0) / (x1 - x0) else 0f
            return y1 + (t - x1) * slope
        }
        for (i in 1 until pts.size) {
            if (t <= pts[i].first) {
                val (x0, y0) = pts[i - 1]; val (x1, y1) = pts[i]
                val f = if (x1 > x0) (t - x0) / (x1 - x0) else 0f
                return y0 + (y1 - y0) * f
            }
        }
        return pts.last().second
    }
    return IntArray(256) { i ->
        (valueAt(i / 255f).coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    }
}

fun curvesChannelsBitmap(
    src: Bitmap,
    rgb: List<Pair<Float, Float>>,
    red: List<Pair<Float, Float>>,
    green: List<Pair<Float, Float>>,
    blue: List<Pair<Float, Float>>
): Bitmap {
    val lutRgb = curveLut(rgb); val lutR = curveLut(red)
    val lutG = curveLut(green); val lutB = curveLut(blue)
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    for (i in pixels.indices) {
        val c = pixels[i]
        pixels[i] = Color.argb(
            Color.alpha(c),
            lutR[lutRgb[Color.red(c)]],
            lutG[lutRgb[Color.green(c)]],
            lutB[lutRgb[Color.blue(c)]]
        )
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

fun exposureBitmap(src: Bitmap, ev: Float): Bitmap {
    val factor = 2.0.pow(ev.toDouble()).toFloat()
    val lut = IntArray(256) { i -> (i * factor).roundToInt().coerceIn(0, 255) }
    return applyLut(src, lut)
}

fun posterizeBitmap(src: Bitmap, levels: Int): Bitmap {
    val lv = levels.coerceIn(2, 255)
    val step = 255f / (lv - 1)
    val lut = IntArray(256) { i ->
        ((i / step).roundToInt() * step).roundToInt().coerceIn(0, 255)
    }
    return applyLut(src, lut)
}

fun thresholdBitmap(src: Bitmap, level: Float): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val limit = level.coerceIn(0f, 1f) * 255f
    for (i in pixels.indices) {
        val c = pixels[i]
        val lum = 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
        val v = if (lum >= limit) 255 else 0
        pixels[i] = Color.argb(Color.alpha(c), v, v, v)
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

private fun boxBlurHorizontal(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
    val dst = IntArray(src.size)
    val window = radius * 2 + 1
    for (y in 0 until h) {
        val row = y * w
        var sum = 0
        for (i in -radius..radius) sum += src[row + i.coerceIn(0, w - 1)]
        for (x in 0 until w) {
            dst[row + x] = sum / window
            sum -= src[row + (x - radius).coerceIn(0, w - 1)]
            sum += src[row + (x + radius + 1).coerceIn(0, w - 1)]
        }
    }
    return dst
}

private fun boxBlurVertical(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
    val dst = IntArray(src.size)
    val window = radius * 2 + 1
    for (x in 0 until w) {
        var sum = 0
        for (i in -radius..radius) sum += src[i.coerceIn(0, h - 1) * w + x]
        for (y in 0 until h) {
            dst[y * w + x] = sum / window
            sum -= src[(y - radius).coerceIn(0, h - 1) * w + x]
            sum += src[(y + radius + 1).coerceIn(0, h - 1) * w + x]
        }
    }
    return dst
}

private fun blurBitmapFull(src: Bitmap, radius: Int): Bitmap {
    val r = radius.coerceIn(1, 120)
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val channels = Array(4) { IntArray(w * h) }
    for (i in pixels.indices) {
        val c = pixels[i]
        val a = Color.alpha(c)
        channels[0][i] = a
        channels[1][i] = Color.red(c) * a / 255
        channels[2][i] = Color.green(c) * a / 255
        channels[3][i] = Color.blue(c) * a / 255
    }
    repeat(3) {
        for (ch in channels.indices) {
            channels[ch] = boxBlurVertical(boxBlurHorizontal(channels[ch], w, h, r), w, h, r)
        }
    }
    for (i in pixels.indices) {
        val a = channels[0][i].coerceIn(0, 255)
        pixels[i] = if (a == 0) 0 else Color.argb(
            a,
            min(255, channels[1][i] * 255 / a),
            min(255, channels[2][i] * 255 / a),
            min(255, channels[3][i] * 255 / a)
        )
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

private fun convolve(src: Bitmap, kernel: FloatArray, offset: Float = 0f, grayscale: Boolean = false): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    fun lum(c: Int): Float =
        0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
    val out = IntArray(w * h)
    for (y in 0 until h) {
        for (x in 0 until w) {
            var sumR = 0f; var sumG = 0f; var sumB = 0f; var sumL = 0f
            var k = 0
            for (dy in -1..1) {
                val yy = (y + dy).coerceIn(0, h - 1)
                for (dx in -1..1) {
                    val xx = (x + dx).coerceIn(0, w - 1)
                    val c = pixels[yy * w + xx]
                    val kv = kernel[k++]
                    if (grayscale) {
                        sumL += lum(c) * kv
                    } else {
                        sumR += Color.red(c) * kv
                        sumG += Color.green(c) * kv
                        sumB += Color.blue(c) * kv
                    }
                }
            }
            val center = pixels[y * w + x]
            out[y * w + x] = if (grayscale) {
                val v = (sumL + offset).roundToInt().coerceIn(0, 255)
                Color.argb(Color.alpha(center), v, v, v)
            } else {
                Color.argb(
                    Color.alpha(center),
                    (sumR + offset).roundToInt().coerceIn(0, 255),
                    (sumG + offset).roundToInt().coerceIn(0, 255),
                    (sumB + offset).roundToInt().coerceIn(0, 255)
                )
            }
        }
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(out, 0, w, 0, 0, w, h)
    return bmp
}

private fun boxBlurBitmapFull(src: Bitmap, radius: Int): Bitmap {
    val r = radius.coerceIn(1, 150)
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val channels = Array(4) { IntArray(w * h) }
    for (i in pixels.indices) {
        val c = pixels[i]; val a = Color.alpha(c)
        channels[0][i] = a
        channels[1][i] = Color.red(c) * a / 255
        channels[2][i] = Color.green(c) * a / 255
        channels[3][i] = Color.blue(c) * a / 255
    }
    for (ch in channels.indices) {
        channels[ch] = boxBlurVertical(boxBlurHorizontal(channels[ch], w, h, r), w, h, r)
    }
    for (i in pixels.indices) {
        val a = channels[0][i].coerceIn(0, 255)
        pixels[i] = if (a == 0) 0 else Color.argb(
            a,
            min(255, channels[1][i] * 255 / a),
            min(255, channels[2][i] * 255 / a),
            min(255, channels[3][i] * 255 / a)
        )
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

private fun blurDownsampled(
    src: Bitmap, radius: Int, full: (Bitmap, Int) -> Bitmap
): Bitmap {
    val pixels = src.width.toLong() * src.height
    var factor = 1
    while (radius / factor > 24 && factor < 8) factor *= 2
    while (pixels / (factor.toLong() * factor) > 4_000_000L &&
        factor < 8
    ) factor *= 2
    if (factor == 1) return full(src, radius)
    val smallW = max(1, src.width / factor)
    val smallH = max(1, src.height / factor)
    val small = Bitmap.createScaledBitmap(src, smallW, smallH, true)
    val blurred = try {
        full(small, max(1, radius / factor))
    } finally {
        if (small !== src && !small.isRecycled) small.recycle()
    }
    val out = Bitmap.createScaledBitmap(
        blurred, src.width, src.height, true
    )
    if (blurred !== out && !blurred.isRecycled) blurred.recycle()
    return out
}

fun blurBitmap(src: Bitmap, radius: Int): Bitmap =
    blurDownsampled(src, radius.coerceIn(1, 120)) { bmp, r ->
        blurBitmapFull(bmp, r)
    }

fun boxBlurBitmap(src: Bitmap, radius: Int): Bitmap =
    blurDownsampled(src, radius.coerceIn(1, 150)) { bmp, r ->
        boxBlurBitmapFull(bmp, r)
    }

private fun sampleAverage(src: Bitmap, transforms: List<Matrix>): Bitmap {
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        alpha = max(1, 255 / max(1, transforms.size))
    }
    transforms.forEach { matrix ->
        canvas.drawBitmap(src, matrix, paint)
    }
    return out
}

fun motionBlurBitmap(src: Bitmap, distance: Float, angleDeg: Float): Bitmap {
    val dist = distance.coerceIn(1f, 300f)
    val rad = Math.toRadians(angleDeg.toDouble())
    val steps = min(32, max(4, dist.roundToInt()))
    val matrices = (0 until steps).map { i ->
        val f = if (steps == 1) 0f else i.toFloat() / (steps - 1) - 0.5f
        Matrix().apply {
            postTranslate((cos(rad) * dist * f).toFloat(), (sin(rad) * dist * f).toFloat())
        }
    }
    return sampleAverage(src, matrices)
}

fun radialBlurBitmap(src: Bitmap, amount: Float): Bitmap {
    val maxAngle = amount.coerceIn(1f, 90f)
    val steps = 24
    val cx = src.width / 2f; val cy = src.height / 2f
    val matrices = (0 until steps).map { i ->
        val f = i.toFloat() / (steps - 1) - 0.5f
        Matrix().apply { postRotate(maxAngle * f, cx, cy) }
    }
    return sampleAverage(src, matrices)
}

fun zoomBlurBitmap(src: Bitmap, amount: Float): Bitmap {
    val maxScale = 1f + amount.coerceIn(1f, 150f) / 100f
    val steps = 24
    val cx = src.width / 2f; val cy = src.height / 2f
    val matrices = (0 until steps).map { i ->
        val f = i.toFloat() / (steps - 1)
        val scale = 1f + (maxScale - 1f) * f
        Matrix().apply { postScale(scale, scale, cx, cy) }
    }
    return sampleAverage(src, matrices)
}

fun surfaceBlurBitmap(src: Bitmap, radius: Int): Bitmap {
    val r = radius.coerceIn(1, 18)
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val out = IntArray(w * h)
    val threshold = 42f
    for (y in 0 until h) {
        for (x in 0 until w) {
            val center = pixels[y * w + x]
            val ca = Color.alpha(center)
            if (ca == 0) {
                out[y * w + x] = center
                continue
            }
            var sumR = 0f; var sumG = 0f; var sumB = 0f; var weight = 0f
            for (dy in -r..r) {
                val yy = (y + dy).coerceIn(0, h - 1)
                for (dx in -r..r) {
                    val xx = (x + dx).coerceIn(0, w - 1)
                    val c = pixels[yy * w + xx]
                    val diff = abs(Color.red(c) - Color.red(center)) +
                        abs(Color.green(c) - Color.green(center)) +
                        abs(Color.blue(c) - Color.blue(center))
                    val spatial = 1f / (1f + dx * dx + dy * dy)
                    val range = max(0f, 1f - diff / (threshold * 3f))
                    val weightHere = spatial * range * Color.alpha(c) / 255f
                    sumR += Color.red(c) * weightHere
                    sumG += Color.green(c) * weightHere
                    sumB += Color.blue(c) * weightHere
                    weight += weightHere
                }
            }
            out[y * w + x] = if (weight <= 0f) center else Color.argb(
                ca,
                (sumR / weight).roundToInt().coerceIn(0, 255),
                (sumG / weight).roundToInt().coerceIn(0, 255),
                (sumB / weight).roundToInt().coerceIn(0, 255)
            )
        }
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(out, 0, w, 0, 0, w, h)
    return bmp
}

fun lensBlurBitmap(src: Bitmap, radius: Int): Bitmap {
    val blurred = boxBlurBitmap(src, radius.coerceIn(1, 120))
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    val blurredPixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    blurred.getPixels(blurredPixels, 0, w, 0, 0, w, h)
    for (i in pixels.indices) {
        val c = pixels[i]
        val lum = 0.299f * Color.red(c) + 0.587f * Color.green(c) +
            0.114f * Color.blue(c)
        val highlight = ((lum - 180f) / 75f).coerceIn(0f, 1f)
        val b = blurredPixels[i]
        pixels[i] = Color.argb(
            Color.alpha(c),
            (Color.red(b) + (255 - Color.red(b)) * highlight * 0.45f)
                .roundToInt().coerceIn(0, 255),
            (Color.green(b) + (255 - Color.green(b)) * highlight * 0.45f)
                .roundToInt().coerceIn(0, 255),
            (Color.blue(b) + (255 - Color.blue(b)) * highlight * 0.45f)
                .roundToInt().coerceIn(0, 255)
        )
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

fun colorizeBitmap(src: Bitmap, hue: Float, saturation: Float, lightness: Float): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val hsv = FloatArray(3)
    for (i in pixels.indices) {
        val c = pixels[i]
        val a = Color.alpha(c)
        if (a == 0) continue
        val lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) +
            0.114f * Color.blue(c)) / 255f
        hsv[0] = ((hue % 360f) + 360f) % 360f
        hsv[1] = saturation.coerceIn(0f, 1f)
        hsv[2] = (lum + lightness).coerceIn(0f, 1f)
        val rgb = Color.HSVToColor(hsv)
        pixels[i] = Color.argb(a, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

fun gradientMapBitmap(src: Bitmap, shadow: Int, mid: Int, highlight: Int): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    fun mix(c1: Int, c2: Int, f: Float): Int = Color.rgb(
        (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * f).roundToInt(),
        (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * f).roundToInt(),
        (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * f).roundToInt()
    )
    for (i in pixels.indices) {
        val c = pixels[i]
        val a = Color.alpha(c)
        if (a == 0) continue
        val lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) +
            0.114f * Color.blue(c)) / 255f
        val mapped = if (lum < 0.5f) mix(shadow, mid, lum * 2f)
            else mix(mid, highlight, (lum - 0.5f) * 2f)
        pixels[i] = Color.argb(
            a, Color.red(mapped), Color.green(mapped), Color.blue(mapped)
        )
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

fun selectiveColorBitmap(src: Bitmap, centerHue: Float, hueShift: Float, satScale: Float): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val hsv = FloatArray(3)
    for (i in pixels.indices) {
        val c = pixels[i]
        val a = Color.alpha(c)
        if (a == 0) continue
        Color.colorToHSV(c, hsv)
        var diff = abs(hsv[0] - centerHue)
        if (diff > 180f) diff = 360f - diff
        if (diff < 60f && hsv[1] > 0.08f) {
            val weight = 1f - diff / 60f
            hsv[0] = ((hsv[0] + hueShift * weight) % 360f + 360f) % 360f
            hsv[1] = (hsv[1] * (1f + (satScale - 1f) * weight)).coerceIn(0f, 1f)
            val rgb = Color.HSVToColor(hsv)
            pixels[i] = Color.argb(a, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
        }
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

fun replaceColorBitmap(src: Bitmap, source: Int, target: Int, tolerance: Float): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val maxDist = tolerance.coerceIn(0f, 1f) * 441f
    for (i in pixels.indices) {
        val c = pixels[i]
        val a = Color.alpha(c)
        if (a == 0) continue
        val dr = Color.red(c) - Color.red(source)
        val dg = Color.green(c) - Color.green(source)
        val db = Color.blue(c) - Color.blue(source)
        val dist = sqrt((dr * dr + dg * dg + db * db).toFloat())
        if (dist <= maxDist) {
            val f = if (maxDist <= 0f) 1f else 1f - dist / maxDist
            pixels[i] = Color.argb(
                a,
                (Color.red(c) + (Color.red(target) - Color.red(c)) * f)
                    .roundToInt().coerceIn(0, 255),
                (Color.green(c) + (Color.green(target) - Color.green(c)) * f)
                    .roundToInt().coerceIn(0, 255),
                (Color.blue(c) + (Color.blue(target) - Color.blue(c)) * f)
                    .roundToInt().coerceIn(0, 255)
            )
        }
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

fun sharpenBitmap(src: Bitmap, amount: Float): Bitmap {
    val a = amount.coerceIn(0f, 4f)
    return convolve(src, floatArrayOf(
        0f, -a, 0f,
        -a, 1f + 4f * a, -a,
        0f, -a, 0f
    ))
}

fun upscaleBitmap2x(
    src: Bitmap, denoise: Float, sharpen: Float
): Bitmap {
    val scaled = Bitmap.createScaledBitmap(
        src, src.width * 2, src.height * 2, true
    )
    val w = scaled.width; val h = scaled.height
    val pixels = IntArray(w * h)
    scaled.getPixels(pixels, 0, w, 0, 0, w, h)
    val den = denoise.coerceIn(0f, 1f)
    if (den > 0.01f) {
        val srcPixels = pixels.copyOf()
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val center = srcPixels[i]
                if (Color.alpha(center) == 0) continue
                var sumW = 0f; var sumR = 0f; var sumG = 0f; var sumB = 0f
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val nx = (x + dx).coerceIn(0, w - 1)
                        val ny = (y + dy).coerceIn(0, h - 1)
                        val c = srcPixels[ny * w + nx]
                        val diff = (kotlin.math.abs(
                            Color.red(c) - Color.red(center)
                        ) + kotlin.math.abs(
                            Color.green(c) - Color.green(center)
                        ) + kotlin.math.abs(
                            Color.blue(c) - Color.blue(center)
                        )) / 765f
                        val weight = 1f / (1f + diff * diff * 60f)
                        sumW += weight
                        sumR += Color.red(c) * weight
                        sumG += Color.green(c) * weight
                        sumB += Color.blue(c) * weight
                    }
                }
                fun mix(original: Int, smooth: Float): Int =
                    (original + (smooth - original) * den)
                        .roundToInt().coerceIn(0, 255)
                pixels[i] = Color.argb(
                    Color.alpha(center),
                    mix(Color.red(center), sumR / sumW),
                    mix(Color.green(center), sumG / sumW),
                    mix(Color.blue(center), sumB / sumW)
                )
            }
        }
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    val sharp = sharpen.coerceIn(0f, 2f)
    return if (sharp > 0.01f) sharpenBitmap(out, sharp * 0.45f) else out
}

fun noiseBitmap(src: Bitmap, amount: Float): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val range = (amount.coerceIn(0f, 1f) * 255f).roundToInt()
    if (range <= 0) return src.copy(Bitmap.Config.ARGB_8888, true)
    for (i in pixels.indices) {
        val c = pixels[i]
        if (Color.alpha(c) == 0) continue
        val delta = Random.nextInt(-range, range + 1)
        pixels[i] = Color.argb(
            Color.alpha(c),
            (Color.red(c) + delta).coerceIn(0, 255),
            (Color.green(c) + delta).coerceIn(0, 255),
            (Color.blue(c) + delta).coerceIn(0, 255)
        )
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

fun pixelateBitmap(src: Bitmap, block: Int): Bitmap {
    val size = max(1, block)
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val out = IntArray(w * h)
    var by = 0
    while (by < h) {
        val yEnd = min(h, by + size)
        var bx = 0
        while (bx < w) {
            val xEnd = min(w, bx + size)
            var sumA = 0L; var sumR = 0L; var sumG = 0L; var sumB = 0L
            for (y in by until yEnd) {
                for (x in bx until xEnd) {
                    val c = pixels[y * w + x]
                    val a = Color.alpha(c)
                    sumA += a
                    sumR += Color.red(c).toLong() * a / 255
                    sumG += Color.green(c).toLong() * a / 255
                    sumB += Color.blue(c).toLong() * a / 255
                }
            }
            val count = ((xEnd - bx) * (yEnd - by)).toLong()
            val avgA = (sumA / count).toInt()
            val avg = if (avgA == 0) 0 else Color.argb(
                avgA,
                min(255, (sumR / count * 255 / avgA).toInt()),
                min(255, (sumG / count * 255 / avgA).toInt()),
                min(255, (sumB / count * 255 / avgA).toInt())
            )
            for (y in by until yEnd) {
                for (x in bx until xEnd) out[y * w + x] = avg
            }
            bx = xEnd
        }
        by = yEnd
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(out, 0, w, 0, 0, w, h)
    return bmp
}

fun embossBitmap(src: Bitmap): Bitmap = convolve(
    src,
    floatArrayOf(-2f, -1f, 0f, -1f, 1f, 1f, 0f, 1f, 2f),
    offset = 128f,
    grayscale = true
)

fun edgeBitmap(src: Bitmap): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val gray = FloatArray(w * h) { i ->
        val c = pixels[i]
        0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
    }
    val gxKernel = floatArrayOf(-1f, 0f, 1f, -2f, 0f, 2f, -1f, 0f, 1f)
    val gyKernel = floatArrayOf(-1f, -2f, -1f, 0f, 0f, 0f, 1f, 2f, 1f)
    val out = IntArray(w * h)
    for (y in 0 until h) {
        for (x in 0 until w) {
            var gx = 0f; var gy = 0f
            var k = 0
            for (dy in -1..1) {
                val yy = (y + dy).coerceIn(0, h - 1)
                for (dx in -1..1) {
                    val xx = (x + dx).coerceIn(0, w - 1)
                    val v = gray[yy * w + xx]
                    gx += v * gxKernel[k]
                    gy += v * gyKernel[k]
                    k++
                }
            }
            val mag = hypot(gx, gy).roundToInt().coerceIn(0, 255)
            out[y * w + x] = Color.argb(Color.alpha(pixels[y * w + x]), mag, mag, mag)
        }
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(out, 0, w, 0, 0, w, h)
    return bmp
}

fun vignetteBitmap(src: Bitmap, amount: Float, midpoint: Float = 0.55f): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val cx = w / 2f; val cy = h / 2f
    val maxDist = hypot(cx, cy).coerceAtLeast(1f)
    val strength = amount.coerceIn(0f, 1f)
    val start = midpoint.coerceIn(0.1f, 0.95f)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val i = y * w + x
            val c = pixels[i]
            val a = Color.alpha(c)
            if (a == 0) continue
            val d = hypot(x - cx, y - cy) / maxDist
            val t = ((d - start) / (1f - start)).coerceIn(0f, 1f)
            val f = 1f - strength * t * t * (3f - 2f * t)
            pixels[i] = Color.argb(
                a,
                (Color.red(c) * f).roundToInt().coerceIn(0, 255),
                (Color.green(c) * f).roundToInt().coerceIn(0, 255),
                (Color.blue(c) * f).roundToInt().coerceIn(0, 255)
            )
        }
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    return bmp
}

fun filmGrainBitmap(src: Bitmap, amount: Float): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val amp = amount.coerceIn(0f, 1f) * 72f
    val random = Random(20261228)
    for (i in pixels.indices) {
        val c = pixels[i]
        val a = Color.alpha(c)
        if (a == 0) continue
        val lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) +
            0.114f * Color.blue(c)) / 255f
        val weight = 1f - abs(lum - 0.5f) * 1.2f
        val n = ((random.nextFloat() + random.nextFloat() - 1f) * amp * weight)
            .roundToInt()
        pixels[i] = Color.argb(
            a,
            (Color.red(c) + n).coerceIn(0, 255),
            (Color.green(c) + n).coerceIn(0, 255),
            (Color.blue(c) + n).coerceIn(0, 255)
        )
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    return bmp
}

fun chromaticAberrationBitmap(src: Bitmap, amount: Float): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val out = IntArray(w * h)
    val cx = w / 2f; val cy = h / 2f
    val maxDist = hypot(cx, cy).coerceAtLeast(1f)
    val shiftMax = amount.coerceIn(0f, 24f)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val i = y * w + x
            val c = pixels[i]
            val dx = (x - cx) / maxDist
            val dy = (y - cy) / maxDist
            val shift = shiftMax * (dx * dx + dy * dy)
            val rx = (x + dx * shift).roundToInt().coerceIn(0, w - 1)
            val ry = (y + dy * shift).roundToInt().coerceIn(0, h - 1)
            val bx = (x - dx * shift).roundToInt().coerceIn(0, w - 1)
            val by = (y - dy * shift).roundToInt().coerceIn(0, h - 1)
            out[i] = Color.argb(
                Color.alpha(c),
                Color.red(pixels[ry * w + rx]),
                Color.green(c),
                Color.blue(pixels[by * w + bx])
            )
        }
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(out, 0, w, 0, 0, w, h)
    return bmp
}

fun tiltShiftBitmap(src: Bitmap, radius: Int, focus: Float = 0.5f): Bitmap {
    val blurred = blurBitmap(src, radius.coerceIn(1, 40))
    val w = src.width; val h = src.height
    val sharp = IntArray(w * h)
    val soft = IntArray(w * h)
    src.getPixels(sharp, 0, w, 0, 0, w, h)
    blurred.getPixels(soft, 0, w, 0, 0, w, h)
    val center = focus.coerceIn(0.1f, 0.9f) * h
    val band = h * 0.16f
    val feather = h * 0.30f
    for (y in 0 until h) {
        val d = abs(y - center)
        val t = ((d - band) / feather).coerceIn(0f, 1f)
        val f = t * t * (3f - 2f * t)
        if (f <= 0f) continue
        for (x in 0 until w) {
            val i = y * w + x
            val s = sharp[i]; val b = soft[i]
            sharp[i] = Color.argb(
                Color.alpha(s),
                (Color.red(s) + (Color.red(b) - Color.red(s)) * f)
                    .roundToInt().coerceIn(0, 255),
                (Color.green(s) + (Color.green(b) - Color.green(s)) * f)
                    .roundToInt().coerceIn(0, 255),
                (Color.blue(s) + (Color.blue(b) - Color.blue(s)) * f)
                    .roundToInt().coerceIn(0, 255)
            )
        }
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(sharp, 0, w, 0, 0, w, h)
    return bmp
}

fun autoToneBitmap(src: Bitmap, perChannel: Boolean): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val hist = Array(3) { IntArray(256) }
    var total = 0L
    for (c in pixels) {
        if (Color.alpha(c) < 16) continue
        hist[0][Color.red(c)]++
        hist[1][Color.green(c)]++
        hist[2][Color.blue(c)]++
        total++
    }
    if (total == 0L) return src.copy(Bitmap.Config.ARGB_8888, true)
    fun percentile(channel: Int, fraction: Float): Int {
        val target = (total * fraction).toLong().coerceAtLeast(1)
        var acc = 0L
        for (v in 0..255) {
            acc += hist[channel][v]
            if (acc >= target) return v
        }
        return 255
    }
    val lows = IntArray(3)
    val highs = IntArray(3)
    if (perChannel) {
        for (ch in 0..2) {
            lows[ch] = percentile(ch, 0.004f)
            highs[ch] = percentile(ch, 0.996f)
        }
    } else {
        val lumHist = IntArray(256)
        for (v in 0..255) {
            lumHist[v] = hist[0][v] + hist[1][v] + hist[2][v]
        }
        fun lumPercentile(fraction: Float): Int {
            val target = (total * 3 * fraction).toLong().coerceAtLeast(1)
            var acc = 0L
            for (v in 0..255) {
                acc += lumHist[v]
                if (acc >= target) return v
            }
            return 255
        }
        val lo = lumPercentile(0.004f)
        val hi = lumPercentile(0.996f)
        for (ch in 0..2) {
            lows[ch] = lo
            highs[ch] = hi
        }
    }
    for (i in pixels.indices) {
        val c = pixels[i]
        val a = Color.alpha(c)
        if (a == 0) continue
        fun map(value: Int, ch: Int): Int {
            val lo = lows[ch]
            val hi = max(highs[ch], lo + 1)
            return ((value - lo) * 255f / (hi - lo)).roundToInt().coerceIn(0, 255)
        }
        pixels[i] = Color.argb(
            a, map(Color.red(c), 0), map(Color.green(c), 1), map(Color.blue(c), 2)
        )
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    return bmp
}

fun clarityBitmap(src: Bitmap, amount: Float): Bitmap {
    val blurred = blurBitmap(src, max(2, max(src.width, src.height) / 64))
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h)
    val soft = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    blurred.getPixels(soft, 0, w, 0, 0, w, h)
    val strength = amount.coerceIn(-1f, 1f)
    for (i in pixels.indices) {
        val c = pixels[i]
        val b = soft[i]
        val lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) +
            0.114f * Color.blue(c)) / 255f
        val midWeight = 1f - abs(lum - 0.5f) * 1.6f
        val f = strength * midWeight.coerceAtLeast(0f)
        fun channel(value: Int, base: Int): Int =
            (value + (value - base) * f).roundToInt().coerceIn(0, 255)
        pixels[i] = Color.argb(
            Color.alpha(c),
            channel(Color.red(c), Color.red(b)),
            channel(Color.green(c), Color.green(b)),
            channel(Color.blue(c), Color.blue(b))
        )
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    return bmp
}

fun dehazeBitmap(src: Bitmap, amount: Float): Bitmap {
    val strength = amount.coerceIn(0f, 1f)
    val contrasted = levelsBitmap(src, 0.08f * strength, 1f - 0.04f * strength, 1f)
    val out = Bitmap.createBitmap(
        contrasted.width, contrasted.height, Bitmap.Config.ARGB_8888
    )
    val paint = Paint().apply {
        colorFilter = ColorMatrixColorFilter(
            adjustmentMatrix(0f, 1f + 0.25f * strength, 1f + 0.35f * strength, 0f)
        )
    }
    Canvas(out).drawBitmap(contrasted, 0f, 0f, paint)
    return out
}

fun histogramOf(src: Bitmap): Array<IntArray> {
    val step = max(1, max(src.width, src.height) / 512)
    val hist = Array(4) { IntArray(256) }
    var y = 0
    while (y < src.height) {
        var x = 0
        while (x < src.width) {
            val c = src.getPixel(x, y)
            if (Color.alpha(c) >= 16) {
                hist[0][Color.red(c)]++
                hist[1][Color.green(c)]++
                hist[2][Color.blue(c)]++
                val lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) +
                    0.114f * Color.blue(c)).roundToInt().coerceIn(0, 255)
                hist[3][lum]++
            }
            x += step
        }
        y += step
    }
    return hist
}

// ---------- Arquivos: abrir, exportar, compartilhar ----------

data class DecodedPhoto(val bitmap: Bitmap, val originalW: Int, val originalH: Int) {
    val downscaled: Boolean get() = bitmap.width < originalW || bitmap.height < originalH
}

fun decodePhoto(context: Context, uri: Uri, maxDim: Int = 0): Bitmap? =
    decodePhotoWithInfo(context, uri, maxDim)?.bitmap

fun decodePhotoWithInfo(context: Context, uri: Uri, maxDimIn: Int = 0): DecodedPhoto? {
    val maxDim = if (maxDimIn > 0) maxDimIn else PerfMode.photoMaxDim
    return try {
        val bytes = context.contentResolver.openInputStream(uri)?.readBytes() ?: return null
        var rotation = 0
        try {
            val exif = ExifInterface(ByteArrayInputStream(bytes))
            rotation = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Exception) { }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        if (max(bmp.width, bmp.height) > maxDim) {
            val scale = maxDim.toFloat() / max(bmp.width, bmp.height)
            bmp = Bitmap.createScaledBitmap(
                bmp,
                max(1, (bmp.width * scale).roundToInt()),
                max(1, (bmp.height * scale).roundToInt()),
                true
            )
        }
        if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        }
        val origW = if (rotation == 90 || rotation == 270) bounds.outHeight else bounds.outWidth
        val origH = if (rotation == 90 || rotation == 270) bounds.outWidth else bounds.outHeight
        DecodedPhoto(bmp.copy(Bitmap.Config.ARGB_8888, true), origW, origH)
    } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
}

private fun sanitizeFileName(name: String, fallback: String): String =
    name.ifBlank { fallback }.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifBlank { fallback }

private data class ExportFormat(val extension: String, val mime: String, val compress: Bitmap.CompressFormat)

private fun exportFormat(format: String): ExportFormat = when (format.lowercase()) {
    "jpg", "jpeg" -> ExportFormat("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG)
    "webp" -> ExportFormat(
        "webp", "image/webp",
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        }
    )
    else -> ExportFormat("png", "image/png", Bitmap.CompressFormat.PNG)
}

private fun flattenOnWhite(bitmap: Bitmap): Bitmap {
    val flat = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(flat)
    canvas.drawColor(Color.WHITE)
    canvas.drawBitmap(bitmap, 0f, 0f, null)
    return flat
}

fun exportToGallery(context: Context, bitmap: Bitmap, name: String, format: String, quality: Int): Boolean {
    return try {
        val fmt = exportFormat(format)
        val fileName = sanitizeFileName(name, "touch-studio") +
            "-" + System.currentTimeMillis() + "." + fmt.extension
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, fmt.mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Eikon")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        val toSave = if (fmt.extension == "png") bitmap else flattenOnWhite(bitmap)
        val q = if (fmt.extension == "png") 100 else quality.coerceIn(1, 100)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            toSave.compress(fmt.compress, q, out)
        } ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
        }
        true
    } catch (_: Exception) { false }
}

fun shareImage(context: Context, bitmap: Bitmap, name: String, format: String, quality: Int): Boolean {
    return try {
        val fmt = exportFormat(format)
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, sanitizeFileName(name, "touch-studio") + "." + fmt.extension)
        val toSave = if (fmt.extension == "png") bitmap else flattenOnWhite(bitmap)
        val q = if (fmt.extension == "png") 100 else quality.coerceIn(1, 100)
        FileOutputStream(file).use { out -> toSave.compress(fmt.compress, q, out) }
        val uri = FileProvider.getUriForFile(context, "app.eikon.editor.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = fmt.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, tr("Compartilhar imagem")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    } catch (_: Exception) { false }
}

fun copyImageToClipboard(context: Context, bitmap: Bitmap): Boolean {
    return try {
        val dir = File(context.cacheDir, "shared/clipboard").apply { mkdirs() }
        val file = File(dir, "touch-studio.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(
            context, "app.eikon.editor.fileprovider", file
        )
        val clip = android.content.ClipData.newUri(
            context.contentResolver, "Eikon", uri
        )
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE)
            as android.content.ClipboardManager
        manager.setPrimaryClip(clip)
        true
    } catch (_: Exception) { false }
}

// ---------- Projetos ----------

fun projectsDir(context: Context): File = File(context.filesDir, "projects").apply { mkdirs() }

fun saveProject(context: Context, editor: EditorState, name: String): Boolean {
    val tickAtSave = editor.tick
    val ok = saveProjectToDir(File(projectsDir(context), sanitizeFileName(name, "Projeto")), editor, name)
    if (ok && editor.tick == tickAtSave) editor.isDirty = false
    return ok
}

private val saveLock = Any()
private val saveSessionToken = java.util.UUID.randomUUID().toString()

private fun saveProjectToDir(dir: File, editor: EditorState, name: String): Boolean {
    // Trava global: autosave e save manual nunca escrevem ao mesmo tempo.
    synchronized(saveLock) {
        val parent = dir.parentFile ?: return false
        parent.mkdirs()
        val stamp = System.nanoTime()
        val tmp = File(parent, ".${dir.name}.tmp-$stamp")
        val backup = File(parent, ".${dir.name}.old-$stamp")
        return try {
            if (!saveProjectToDirInner(tmp, editor, name, dir.takeIf { it.exists() })) {
                tmp.deleteRecursively()
                return false
            }
            // Troca atômica: o projeto anterior só sai depois do novo pronto.
            val hadOld = dir.exists()
            if (hadOld && !dir.renameTo(backup)) {
                tmp.deleteRecursively()
                return false
            }
            if (!tmp.renameTo(dir)) {
                if (hadOld) backup.renameTo(dir)
                tmp.deleteRecursively()
                return false
            }
            backup.deleteRecursively()
            true
        } catch (_: Exception) {
            tmp.deleteRecursively()
            if (!dir.exists() && backup.exists()) backup.renameTo(dir)
            false
        }
    }
}

private fun saveProjectToDirInner(
    dir: File,
    editor: EditorState,
    name: String,
    previousDir: File? = null
): Boolean {
    return try {
        val safe = sanitizeFileName(name, "Projeto")
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        editor.syncCloneLayers()
        val previousLayers = if (previousDir != null) {
            runCatching {
                val meta = JSONObject(
                    File(previousDir, "meta.json").readText()
                )
                if (meta.optString("saveSession") != saveSessionToken) {
                    emptyMap()
                } else {
                    val arr = meta.optJSONArray("layers")
                    buildMap {
                        if (arr != null) for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            put(obj.optInt("id"), obj)
                        }
                    }
                }
            }.getOrDefault(emptyMap())
        } else emptyMap()
        fun reusableFile(
            layer: Layer,
            bitmap: Bitmap?,
            generationKey: String,
            fileKey: String
        ): File? {
            if (previousDir == null || bitmap == null || bitmap.isRecycled) {
                return null
            }
            val prev = previousLayers[layer.id] ?: return null
            if (prev.optInt(generationKey, -1) != bitmap.generationId) {
                return null
            }
            val prevName = prev.optString(fileKey)
            if (prevName.isBlank()) return null
            val prevFile = File(previousDir, prevName)
            return prevFile.takeIf { it.isFile && it.length() > 0L }
        }
        fun linkOrCopy(from: File, to: File): Boolean = runCatching {
            android.system.Os.link(from.absolutePath, to.absolutePath)
            true
        }.getOrElse {
            runCatching {
                from.inputStream().use { input ->
                    FileOutputStream(to).use { input.copyTo(it) }
                }
                true
            }.getOrDefault(false)
        }
        // Cópias rápidas: editar durante o save não corrompe o arquivo.
        val layersCopy = editor.layersSnapshot()
        val reusable = layersCopy.map { layer ->
            Triple(
                reusableFile(layer, layer.bitmap, "bitmapGeneration", "file"),
                reusableFile(
                    layer, layer.smartSource, "smartGeneration", "smartFile"
                ),
                reusableFile(layer, layer.mask, "maskGeneration", "maskFile")
            )
        }
        val bitmapCopies = layersCopy.mapIndexed { i, layer ->
            Triple(
                if (reusable[i].first == null) {
                    layer.bitmap.copy(Bitmap.Config.ARGB_8888, false)
                } else null,
                if (reusable[i].second == null) {
                    layer.smartSource?.copy(Bitmap.Config.ARGB_8888, false)
                } else null,
                if (reusable[i].third == null) {
                    layer.mask?.copy(Bitmap.Config.ARGB_8888, false)
                } else null
            )
        }
        val encodePool = java.util.concurrent.Executors
            .newFixedThreadPool(4)
        try {
            val jobs = mutableListOf<java.util.concurrent.Future<Boolean>>()
            bitmapCopies.forEachIndexed { i, copies ->
                jobs += encodePool.submit<Boolean> {
                    val reuse = reusable[i]
                    val reuseFirst = reuse.first
                    if (reuseFirst == null ||
                        !linkOrCopy(reuseFirst, File(dir, "layer_$i.png"))
                    ) {
                        val bmp = copies.first ?: layersCopy[i].bitmap.copy(
                            Bitmap.Config.ARGB_8888, false
                        )
                        FileOutputStream(File(dir, "layer_$i.png")).use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        if (bmp !== copies.first) bmp.recycle()
                    }
                    if (layersCopy[i].smartSource != null) {
                        val reuseSecond = reuse.second
                        if (reuseSecond == null ||
                            !linkOrCopy(reuseSecond, File(dir, "smart_$i.png"))
                        ) {
                            val bmp = copies.second
                                ?: layersCopy[i].smartSource!!.copy(
                                    Bitmap.Config.ARGB_8888, false
                                )
                            FileOutputStream(File(dir, "smart_$i.png")).use {
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                            if (bmp !== copies.second) bmp.recycle()
                        }
                    }
                    if (layersCopy[i].mask != null) {
                        val reuseThird = reuse.third
                        if (reuseThird == null ||
                            !linkOrCopy(reuseThird, File(dir, "mask_$i.png"))
                        ) {
                            val bmp = copies.third
                                ?: layersCopy[i].mask!!.copy(
                                    Bitmap.Config.ARGB_8888, false
                                )
                            FileOutputStream(File(dir, "mask_$i.png")).use {
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                            if (bmp !== copies.third) bmp.recycle()
                        }
                    }
                    true
                }
            }
            jobs.forEach { it.get() }
        } finally {
            encodePool.shutdown()
        }
        val layersJson = JSONArray()
        layersCopy.forEachIndexed { i, layer ->
            val file = File(dir, "layer_$i.png")
            val obj = JSONObject().apply {
                put("name", layer.name)
                put("visible", layer.visible)
                put("opacity", layer.opacity.toDouble())
                put("blend", layer.blend.name)
                put("locked", layer.locked)
                put("clipped", layer.clipped)
                put("isGroup", layer.isGroup)
                put("id", layer.id)
                put("cloneOfId", layer.cloneOfId)
                put("maskDensity", layer.maskDensity.toDouble())
                put("maskFeather", layer.maskFeather.toDouble())
                put("maskEdgeContrast", layer.maskEdgeContrast.toDouble())
                layer.shapeInfo?.let { si ->
                    put("shapeInfo", JSONObject().apply {
                        put("kind", si.kind.name)
                        put("x1", si.x1.toDouble()); put("y1", si.y1.toDouble())
                        put("x2", si.x2.toDouble()); put("y2", si.y2.toDouble())
                        put("filled", si.filled)
                        put("strokeWidth", si.strokeWidth.toDouble())
                        put("color", si.color)
                    })
                }
                layer.vectorInfo?.let { vi ->
                    put("vectorInfo", JSONObject().apply {
                        put("closed", vi.closed); put("filled", vi.filled)
                        put("strokeWidth", vi.strokeWidth.toDouble())
                        put("color", vi.color)
                        put("anchors", JSONArray().apply {
                            vi.anchors.forEach { a ->
                                put(JSONArray().apply {
                                    put(a.x.toDouble()); put(a.y.toDouble())
                                    put(a.outX.toDouble()); put(a.outY.toDouble())
                                    put(a.inX.toDouble()); put(a.inY.toDouble())
                                })
                            }
                        })
                    })
                }
                put("groupId", layer.groupId)
                put("parentGroupId", layer.parentGroupId)
                put("groupPassThrough", layer.groupPassThrough)
                layer.blendIf?.let { values ->
                    put("blendIf", JSONArray().apply {
                        values.forEach { put(it.toDouble()) }
                    })
                }
                put("groupExpanded", layer.groupExpanded)
                put("isPsdFallback", layer.isPsdFallback)
                put("effectsAlphaFromMask", layer.effectsAlphaFromMask)
                put("fillOpacity", layer.fillOpacity.toDouble())
                layer.adjustment?.let { adj ->
                    put("adjustmentKind", adj.kind.name)
                    put("adjustmentParams", JSONArray().apply {
                        adj.params.forEach { put(it.toDouble()) }
                    })
                }
                put("file", file.name)
                put("bitmapGeneration", layer.bitmap.generationId)
                layer.smartSource?.let {
                    put("smartGeneration", it.generationId)
                }
                layer.mask?.let { put("maskGeneration", it.generationId) }
            }
            if (layer.smartSource != null) {
                obj.put("smartFile", "smart_$i.png")
            }
            layer.smartMatrix?.let { values ->
                obj.put("smartMatrix", JSONArray().apply {
                    values.forEach { put(it.toDouble()) }
                })
            }
            layer.svgSource?.let { obj.put("svgSource", it) }
            layer.smartFilterName?.let { filterName ->
                obj.put("smartFilterName", filterName)
                layer.smartFilterParams?.let { values ->
                    obj.put("smartFilterParams", JSONArray().apply {
                        values.forEach { put(it.toDouble()) }
                    })
                }
                layer.smartFilterSource?.let { source ->
                    val filterFile = File(dir, "filter_$i.png")
                    FileOutputStream(filterFile).use {
                        source.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    obj.put("smartFilterFile", filterFile.name)
                }
            }
            layer.overflowSource?.let { overflow ->
                val overflowFile = File(dir, "overflow_$i.png")
                FileOutputStream(overflowFile).use {
                    overflow.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                obj.put("overflowFile", overflowFile.name)
                obj.put("overflowHash", layer.overflowHash)
                layer.overflowMatrix?.let { values ->
                    obj.put("overflowMatrix", JSONArray().apply {
                        values.forEach { put(it.toDouble()) }
                    })
                }
            }
            obj.put("effects", JSONObject().apply {
                val fx = layer.effects
                put("strokeOn", fx.strokeOn); put("strokeSize", fx.strokeSize.toDouble())
                put("strokeColor", fx.strokeColor); put("strokePos", fx.strokePos)
                put("shadowOn", fx.shadowOn); put("shadowX", fx.shadowX.toDouble())
                put("shadowY", fx.shadowY.toDouble())
                put("shadowBlur", fx.shadowBlur.toDouble())
                put("shadowOpacity", fx.shadowOpacity.toDouble())
                put("shadowColor", fx.shadowColor)
                put("innerShadowOn", fx.innerShadowOn)
                put("innerShadowBlur", fx.innerShadowBlur.toDouble())
                put("outerGlowOn", fx.outerGlowOn)
                put("glowSize", fx.glowSize.toDouble()); put("glowColor", fx.glowColor)
                put("innerGlowOn", fx.innerGlowOn)
                put("bevelOn", fx.bevelOn); put("bevelSize", fx.bevelSize.toDouble())
                put("colorOverlayOn", fx.colorOverlayOn)
                put("overlayColor", fx.overlayColor)
                put("overlayOpacity", fx.overlayOpacity.toDouble())
                put("gradientOn", fx.gradientOn); put("gradientColor", fx.gradientColor)
                put("extrusionOn", fx.extrusionOn)
                put("extrusionDepth", fx.extrusionDepth.toDouble())
                put("extrusionAngle", fx.extrusionAngle.toDouble())
                put("overlayBlend", fx.overlayBlend.name)
                put("gradientColor2", fx.gradientColor2)
                put("gradientOpacity", fx.gradientOpacity.toDouble())
                put("strokeOpacity", fx.strokeOpacity.toDouble())
                put("gradientBlend", fx.gradientBlend.name)
                put("gradientAngle", fx.gradientAngle.toDouble())
                put("gradientReverse", fx.gradientReverse)
                put("gradientScale", fx.gradientScale.toDouble())
                put("gradientStop0", fx.gradientStop0.toDouble())
                put("gradientStop1", fx.gradientStop1.toDouble())
                put("gradientAlpha0", fx.gradientAlpha0.toDouble())
                put("gradientAlpha1", fx.gradientAlpha1.toDouble())
                put("satinOn", fx.satinOn)
                put("satinSize", fx.satinSize.toDouble())
                put("satinOpacity", fx.satinOpacity.toDouble())
                put("patternOn", fx.patternOn)
                put("patternScale", fx.patternScale.toDouble())
                put("patternOpacity", fx.patternOpacity.toDouble())
                put("gridOn", fx.gridOn)
                put("gridCell", fx.gridCell.toDouble())
                put("gridLine", fx.gridLine.toDouble())
                put("gridColor", fx.gridColor)
                put("gridOpacity", fx.gridOpacity.toDouble())
                put("gridAngle", fx.gridAngle.toDouble())
                put("innerGlowColor", fx.innerGlowColor)
                put("innerGlowOpacity", fx.innerGlowOpacity.toDouble())
                put("innerGlowSize", fx.innerGlowSize.toDouble())
                put("innerGlowChoke", fx.innerGlowChoke.toDouble())
                put("innerGlowBlend", fx.innerGlowBlend.name)
                put("innerGlowCenter", fx.innerGlowCenter)
                put("outerGlowOpacity", fx.outerGlowOpacity.toDouble())
                put("outerGlowBlend", fx.outerGlowBlend.name)
                put("outerGlowChoke", fx.outerGlowChoke.toDouble())
                put("bevelHighlightColor", fx.bevelHighlightColor)
                put("bevelHighlightOpacity", fx.bevelHighlightOpacity.toDouble())
                put("bevelHighlightBlend", fx.bevelHighlightBlend.name)
                put("bevelShadowColor", fx.bevelShadowColor)
                put("bevelShadowOpacity", fx.bevelShadowOpacity.toDouble())
                put("bevelShadowBlend", fx.bevelShadowBlend.name)
                put("bevelAngle", fx.bevelAngle.toDouble())
                put("bevelStyle", fx.bevelStyle)
                put("bevelTechnique", fx.bevelTechnique)
                put("bevelDepth", fx.bevelDepth.toDouble())
                put("bevelDirection", fx.bevelDirection)
                put("bevelSoften", fx.bevelSoften.toDouble())
                put("bevelAltitude", fx.bevelAltitude.toDouble())
                put("bevelGlossContour", fx.bevelGlossContour)
                put("extrusionMaterial", fx.extrusionMaterial)
                put("extrusionSideColor", fx.extrusionSideColor)
                put("extrusionLightAngle", fx.extrusionLightAngle.toDouble())
                put("extrusionLight", fx.extrusionLight.toDouble())
                put("extrusionGloss", fx.extrusionGloss.toDouble())
                put("extrusionTaper", fx.extrusionTaper.toDouble())
                put("innerShadowColor", fx.innerShadowColor)
                put("innerShadowOpacity", fx.innerShadowOpacity.toDouble())
                put("innerShadowX", fx.innerShadowX.toDouble())
                put("innerShadowY", fx.innerShadowY.toDouble())
                put("innerShadowBlend", fx.innerShadowBlend.name)
                put("innerShadowChoke", fx.innerShadowChoke.toDouble())
            })
            if (layer.mask != null) {
                obj.put("maskFile", "mask_$i.png")
            }
            layer.textInfo?.let { info ->
                obj.put("textInfo", JSONObject().apply {
                    put("text", info.text)
                    put("sizePx", info.sizePx.toDouble())
                    put("bold", info.bold)
                    put("italic", info.italic)
                    put("color", info.color)
                    put("x", info.x.toDouble())
                    put("y", info.y.toDouble())
                    put("fontName", info.fontName)
                    put("align", info.align)
                    put("letterSpacing", info.letterSpacing.toDouble())
                    put("lineHeight", info.lineHeight.toDouble())
                    put("strokeWidth", info.strokeWidth.toDouble())
                    put("strokeColor", info.strokeColor)
                    put("shadow", info.shadow)
                    put("rotation", info.rotation.toDouble())
                    put("curve", info.curve.toDouble())
                    put("scaleX", info.scaleX.toDouble())
                    put("scaleY", info.scaleY.toDouble())
                    put("flipH", info.flipH)
                    put("flipV", info.flipV)
                    put("perspX", info.perspX.toDouble())
                    put("perspY", info.perspY.toDouble())
                    put("warpX", info.warpX.toDouble())
                    put("warpY", info.warpY.toDouble())
                })
            }
            layersJson.put(obj)
        }
        val meta = JSONObject().apply {
            put("version", 2)
            put("saveSession", saveSessionToken)
            put("name", name.ifBlank { safe })
            put("author", editor.projectAuthor)
            put(
                "created",
                if (editor.projectCreated > 0) editor.projectCreated
                else System.currentTimeMillis()
            )
            put("modified", System.currentTimeMillis())
            put("folder", editor.projectFolder)
            put("width", editor.docW)
            put("dpi", editor.docDpi)
            put("height", editor.docH)
            put("active", editor.activeIndex)
            put("showRulers", editor.showRulers)
            put("showGrid", editor.showGrid)
            put("guidesLocked", editor.guidesLocked)
            put("guideColor", editor.guideColor)
            put("guidesX", org.json.JSONArray(editor.guidesX.toList()))
            put("guidesY", org.json.JSONArray(editor.guidesY.toList()))
            put("gridType", editor.gridType)
            put("gridCols", editor.gridCols)
            put("gridRows", editor.gridRows)
            put("gridGutter", editor.gridGutter.toDouble())
            put("gridMargin", editor.gridMargin.toDouble())
            put("snapEnabled", editor.snapEnabled)
            put("gridSpacing", editor.gridSpacing.toDouble())
            put("gridColor", editor.gridColor)
            put("rulerUnit", editor.rulerUnit)
            put("snapDistance", editor.snapDistance.toDouble())
            put("penClosed", editor.penClosed)
            put("penAnchors", org.json.JSONArray().apply {
                editor.penAnchors.forEach { anchor ->
                    put(org.json.JSONArray().apply {
                        put(anchor.x.toDouble()); put(anchor.y.toDouble())
                        put(anchor.outX.toDouble()); put(anchor.outY.toDouble())
                        put(anchor.inX.toDouble()); put(anchor.inY.toDouble())
                    })
                }
            })
            put("recentColors", org.json.JSONArray(editor.recentColors.toList()))
            put("palettes", org.json.JSONArray().apply {
                editor.palettes.forEach { palette ->
                    put(JSONObject().apply {
                        put("name", palette.name)
                        put("predefined", palette.predefined)
                        put("colors", org.json.JSONArray(palette.colors.toList()))
                    })
                }
            })
            put("layers", layersJson)
        }
        File(dir, "meta.json").writeText(meta.toString())
        try {
            val thumb = editor.renderPreviewScaled(null, 360)
            FileOutputStream(File(dir, "thumb.png")).use {
                thumb.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } catch (_: Exception) { }
        bitmapCopies.forEach { (a, b, c) ->
            a?.let { if (!it.isRecycled) it.recycle() }
            b?.let { if (!it.isRecycled) it.recycle() }
            c?.let { if (!it.isRecycled) it.recycle() }
        }
        true
    } catch (_: Exception) { false }
}

fun listProjects(context: Context): List<String> =
    projectsDir(context).listFiles()
        ?.filter { it.isDirectory && File(it, "meta.json").exists() }
        ?.map { it.name }?.sorted() ?: emptyList()

data class ProjectInfo(
    val name: String,
    val dirName: String = name,
    val modified: Long,
    val width: Int = 0,
    val height: Int = 0,
    val thumbFile: File? = null,
    val author: String = "",
    val created: Long = 0L,
    val folder: String = ""
)

fun updateProjectMeta(
    context: Context, dirName: String,
    name: String? = null, author: String? = null, folder: String? = null
): Boolean {
    return synchronized(saveLock) {
      try {
        val file = File(File(projectsDir(context), dirName), "meta.json")
        val meta = JSONObject(file.readText())
        if (name != null) meta.put("name", name)
        if (author != null) meta.put("author", author)
        if (folder != null) meta.put("folder", folder)
        file.writeText(meta.toString())
        true
      } catch (_: Exception) {
        false
      }
    }
}

fun renameProjectFolder(
    context: Context, oldName: String, newName: String
): Boolean {
    var ok = true
    listProjectInfos(context).filter { it.folder == oldName }.forEach {
        if (!updateProjectMeta(context, it.dirName, folder = newName)) {
            ok = false
        }
    }
    return ok
}

fun listProjectInfos(context: Context): List<ProjectInfo> =
    projectsDir(context).listFiles()
        ?.filter { it.isDirectory && File(it, "meta.json").exists() }
        ?.map { dir ->
            var w = 0; var h = 0; var display = dir.name
            var author = ""; var created = 0L; var folder = ""
            var modified = File(dir, "meta.json").lastModified()
            try {
                val meta = JSONObject(File(dir, "meta.json").readText())
                w = meta.optInt("width", 0)
                h = meta.optInt("height", 0)
                display = meta.optString("name", "").ifBlank { dir.name }.let { if (it == "Sem ttulo") "Sem título" else it }
                author = meta.optString("author", "")
                created = meta.optLong("created", 0L)
                folder = meta.optString("folder", "")
                modified = meta.optLong("modified", modified)
            } catch (_: Exception) { }
            val thumb = File(dir, "thumb.png")
            ProjectInfo(
                display, dir.name, modified, w, h,
                if (thumb.exists()) thumb else null,
                author, created, folder
            )
        }
        ?.sortedByDescending { it.modified } ?: emptyList()

private val thumbnailCache = android.util.LruCache<String, Bitmap>(24)

fun loadProjectThumbnail(file: File?): Bitmap? {
    if (file == null || !file.exists()) return null
    val target = PerfMode.projectThumbTarget
    val key = file.absolutePath + "@" + file.lastModified() + "@" + target
    thumbnailCache.get(key)?.let { if (!it.isRecycled) return it }
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= target &&
            bounds.outHeight / (sample * 2) >= target
        ) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeFile(file.absolutePath, opts)
        if (bmp != null) thumbnailCache.put(key, bmp)
        bmp
    } catch (_: Exception) { null } catch (_: OutOfMemoryError) {
        thumbnailCache.evictAll(); null
    }
}

fun loadProject(context: Context, editor: EditorState, name: String): Boolean =
    loadProjectFromDir(File(projectsDir(context), name), editor)

private fun loadProjectFromDir(dir: File, editor: EditorState): Boolean {
    return try {
        val meta = JSONObject(File(dir, "meta.json").readText())
        val w = meta.getInt("width"); val h = meta.getInt("height")
        val layersJson = meta.getJSONArray("layers")
        meta.optJSONArray("recentColors")?.let { arr ->
            editor.recentColors.clear()
            for (i in 0 until arr.length()) editor.recentColors.add(arr.optInt(i))
        }
        meta.optJSONArray("palettes")?.let { arr ->
            if (arr.length() > 0) {
                editor.palettes.clear()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val colorsArr = obj.optJSONArray("colors")
                    val colors = mutableListOf<Int>()
                    if (colorsArr != null) {
                        for (j in 0 until colorsArr.length()) colors.add(colorsArr.optInt(j))
                    }
                    editor.palettes.add(
                        ColorPalette(
                            obj.optString("name", "Paleta"),
                            colors,
                            obj.optBoolean("predefined", false)
                        )
                    )
                }
            }
        }
        fun decodeSized(fileName: String): Bitmap? {
            val bmp = BitmapFactory.decodeFile(File(dir, fileName).absolutePath) ?: return null
            return if (bmp.width == w && bmp.height == h) {
                bmp.copy(Bitmap.Config.ARGB_8888, true)
            } else {
                Bitmap.createScaledBitmap(bmp, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
            }
        }
        val loaded = mutableListOf<Layer>()
        for (i in 0 until layersJson.length()) {
            val obj = layersJson.getJSONObject(i)
            val bmp = decodeSized(obj.getString("file")) ?: continue
            val blend = try {
                BlendKind.valueOf(obj.optString("blend", BlendKind.NORMAL.name))
            } catch (_: Exception) {
                BlendKind.NORMAL
            }
            val mask = obj.optString("maskFile", "").ifBlank { null }?.let { decodeSized(it) }
            val textInfo = obj.optJSONObject("textInfo")?.let { t ->
                TextInfo(
                    t.optString("text", ""),
                    t.optDouble("sizePx", 48.0).toFloat().takeIf { it.isFinite() } ?: 48f,
                    t.optBoolean("bold", false),
                    t.optBoolean("italic", false),
                    t.optInt("color", Color.BLACK),
                    t.optDouble("x", w / 2.0).toFloat(),
                    t.optDouble("y", h / 2.0).toFloat(),
                    t.optString("fontName", ""),
                    t.optInt("align", 1),
                    t.optDouble("letterSpacing", 0.0).toFloat(),
                    t.optDouble("lineHeight", 1.25).toFloat(),
                    t.optDouble("strokeWidth", 0.0).toFloat(),
                    t.optInt("strokeColor", Color.BLACK),
                    t.optBoolean("shadow", false),
                    t.optDouble("rotation", 0.0).toFloat(),
                    t.optDouble("curve", 0.0).toFloat(),
                    t.optDouble("scaleX", 100.0).toFloat(),
                    t.optDouble("scaleY", 100.0).toFloat(),
                    t.optBoolean("flipH", false),
                    t.optBoolean("flipV", false),
                    t.optDouble("perspX", 0.0).toFloat(),
                    t.optDouble("perspY", 0.0).toFloat(),
                    t.optDouble("warpX", 0.0).toFloat(),
                    t.optDouble("warpY", 0.0).toFloat()
                )
            }
            loaded.add(
                Layer(
                    obj.optString("name", "Camada ${i + 1}"),
                    bmp,
                    obj.optBoolean("visible", true),
                    obj.optDouble("opacity", 1.0).toFloat(),
                    blend,
                    mask,
                    textInfo,
                    obj.optBoolean("locked", false),
                    obj.optBoolean("clipped", false),
                    obj.optJSONObject("effects")?.let { fx ->
                        LayerEffects(
                            fx.optBoolean("strokeOn", false),
                            fx.optDouble("strokeSize", 6.0).toFloat(),
                            fx.optInt("strokeColor", Color.BLACK),
                            fx.optInt("strokePos", 2),
                            fx.optBoolean("shadowOn", false),
                            fx.optDouble("shadowX", 10.0).toFloat(),
                            fx.optDouble("shadowY", 10.0).toFloat(),
                            fx.optDouble("shadowBlur", 14.0).toFloat(),
                            fx.optDouble("shadowOpacity", 0.55).toFloat(),
                            fx.optInt("shadowColor", Color.BLACK),
                            fx.optBoolean("innerShadowOn", false),
                            fx.optDouble("innerShadowBlur", 14.0).toFloat(),
                            fx.optBoolean("outerGlowOn", false),
                            fx.optDouble("glowSize", 18.0).toFloat(),
                            fx.optInt("glowColor", Color.rgb(111, 168, 220)),
                            fx.optBoolean("innerGlowOn", false),
                            fx.optBoolean("bevelOn", false),
                            fx.optDouble("bevelSize", 4.0).toFloat(),
                            fx.optBoolean("colorOverlayOn", false),
                            fx.optInt("overlayColor", Color.rgb(43, 127, 255)),
                            fx.optDouble("overlayOpacity", 0.6).toFloat(),
                            fx.optBoolean("gradientOn", false),
                            fx.optInt("gradientColor", Color.rgb(255, 140, 66)),
                            fx.optBoolean("extrusionOn", false),
                            fx.optDouble("extrusionDepth", 12.0).toFloat(),
                            fx.optDouble("extrusionAngle", 45.0).toFloat(),
                            overlayBlend = try {
                                BlendKind.valueOf(
                                    fx.optString("overlayBlend", "NORMAL")
                                )
                            } catch (_: Exception) {
                                BlendKind.NORMAL
                            },
                            gradientColor2 = fx.optInt(
                                "gradientColor2", Color.rgb(43, 127, 255)
                            ),
                            gradientOpacity = fx.optDouble(
                                "gradientOpacity", 0.8
                            ).toFloat(),
                            strokeOpacity = fx.optDouble(
                                "strokeOpacity", 1.0
                            ).toFloat(),
                            gradientBlend = try {
                                BlendKind.valueOf(
                                    fx.optString("gradientBlend", "NORMAL")
                                )
                            } catch (_: Exception) {
                                BlendKind.NORMAL
                            },
                            gradientAngle = fx.optDouble(
                                "gradientAngle", -45.0
                            ).toFloat(),
                            gradientReverse = fx.optBoolean(
                                "gradientReverse", false
                            ),
                            gradientScale = fx.optDouble(
                                "gradientScale", 1.0
                            ).toFloat(),
                            gradientStop0 = fx.optDouble(
                                "gradientStop0", 0.0
                            ).toFloat(),
                            gradientStop1 = fx.optDouble(
                                "gradientStop1", 1.0
                            ).toFloat(),
                            gradientAlpha0 = fx.optDouble(
                                "gradientAlpha0", 1.0
                            ).toFloat(),
                            gradientAlpha1 = fx.optDouble(
                                "gradientAlpha1", 1.0
                            ).toFloat(),
                            satinOn = fx.optBoolean("satinOn", false),
                            satinSize = fx.optDouble("satinSize", 18.0)
                                .toFloat(),
                            satinOpacity = fx.optDouble(
                                "satinOpacity", 0.5
                            ).toFloat(),
                            patternOn = fx.optBoolean("patternOn", false),
                            patternScale = fx.optDouble(
                                "patternScale", 24.0
                            ).toFloat(),
                            patternOpacity = fx.optDouble(
                                "patternOpacity", 0.35
                            ).toFloat(),
                            gridOn = fx.optBoolean("gridOn", false),
                            gridCell = fx.optDouble("gridCell", 28.0)
                                .toFloat().takeIf { it.isFinite() } ?: 28f,
                            gridLine = fx.optDouble("gridLine", 3.0)
                                .toFloat().takeIf { it.isFinite() } ?: 3f,
                            gridColor = fx.optInt(
                                "gridColor", Color.WHITE
                            ),
                            gridOpacity = fx.optDouble(
                                "gridOpacity", 0.85
                            ).toFloat().takeIf { it.isFinite() } ?: 0.85f,
                            gridAngle = fx.optDouble("gridAngle", 0.0)
                                .toFloat().takeIf { it.isFinite() } ?: 0f,
                            innerGlowColor = fx.optInt("innerGlowColor", 0),
                            innerGlowOpacity = fx.optDouble(
                                "innerGlowOpacity", -1.0
                            ).toFloat(),
                            innerGlowSize = fx.optDouble(
                                "innerGlowSize", 0.0
                            ).toFloat(),
                            innerGlowChoke = fx.optDouble(
                                "innerGlowChoke", 0.0
                            ).toFloat(),
                            innerGlowBlend = try {
                                BlendKind.valueOf(
                                    fx.optString("innerGlowBlend", "NORMAL")
                                )
                            } catch (_: Exception) {
                                BlendKind.NORMAL
                            },
                            innerGlowCenter = fx.optBoolean(
                                "innerGlowCenter", false
                            ),
                            outerGlowOpacity = fx.optDouble(
                                "outerGlowOpacity", -1.0
                            ).toFloat(),
                            outerGlowBlend = try {
                                BlendKind.valueOf(
                                    fx.optString("outerGlowBlend", "NORMAL")
                                )
                            } catch (_: Exception) {
                                BlendKind.NORMAL
                            },
                            outerGlowChoke = fx.optDouble(
                                "outerGlowChoke", 0.0
                            ).toFloat(),
                            bevelHighlightColor = fx.optInt(
                                "bevelHighlightColor", Color.WHITE
                            ),
                            bevelHighlightOpacity = fx.optDouble(
                                "bevelHighlightOpacity", 0.55
                            ).toFloat(),
                            bevelHighlightBlend = try {
                                BlendKind.valueOf(
                                    fx.optString(
                                        "bevelHighlightBlend", "NORMAL"
                                    )
                                )
                            } catch (_: Exception) {
                                BlendKind.NORMAL
                            },
                            bevelShadowColor = fx.optInt(
                                "bevelShadowColor", Color.BLACK
                            ),
                            bevelShadowOpacity = fx.optDouble(
                                "bevelShadowOpacity", 0.55
                            ).toFloat(),
                            bevelShadowBlend = try {
                                BlendKind.valueOf(
                                    fx.optString("bevelShadowBlend", "NORMAL")
                                )
                            } catch (_: Exception) {
                                BlendKind.NORMAL
                            },
                            bevelAngle = fx.optDouble("bevelAngle", 120.0)
                                .toFloat(),
                            innerShadowColor = fx.optInt(
                                "innerShadowColor", Color.BLACK
                            ),
                            innerShadowOpacity = fx.optDouble(
                                "innerShadowOpacity", -1.0
                            ).toFloat(),
                            innerShadowX = fx.optDouble("innerShadowX", 6.0)
                                .toFloat(),
                            innerShadowY = fx.optDouble("innerShadowY", 6.0)
                                .toFloat(),
                            innerShadowBlend = try {
                                BlendKind.valueOf(
                                    fx.optString("innerShadowBlend", "NORMAL")
                                )
                            } catch (_: Exception) {
                                BlendKind.NORMAL
                            },
                            innerShadowChoke = fx.optDouble(
                                "innerShadowChoke", 0.0
                            ).toFloat(),
                            bevelStyle = fx.optInt("bevelStyle", 1)
                                .coerceIn(0, 3),
                            bevelTechnique = fx.optInt(
                                "bevelTechnique", 0
                            ).coerceIn(0, 2),
                            bevelDepth = fx.optDouble(
                                "bevelDepth", 100.0
                            ).toFloat().takeIf { it.isFinite() }
                                ?.coerceIn(0f, 1000f) ?: 100f,
                            bevelDirection = fx.optInt(
                                "bevelDirection", 0
                            ).coerceIn(0, 1),
                            bevelSoften = fx.optDouble(
                                "bevelSoften", 0.0
                            ).toFloat().takeIf { it.isFinite() }
                                ?.coerceIn(0f, 50f) ?: 0f,
                            bevelAltitude = fx.optDouble(
                                "bevelAltitude", 30.0
                            ).toFloat().takeIf { it.isFinite() }
                                ?.coerceIn(0f, 90f) ?: 30f,
                            bevelGlossContour = fx.optInt(
                                "bevelGlossContour", 0
                            ).coerceIn(0, 3),
                            extrusionMaterial = fx.optInt(
                                "extrusionMaterial", 0
                            ).coerceIn(0, 4),
                            extrusionSideColor = fx.optInt(
                                "extrusionSideColor", 0
                            ),
                            extrusionLightAngle = fx.optDouble(
                                "extrusionLightAngle", 120.0
                            ).toFloat().takeIf { it.isFinite() }
                                ?.coerceIn(-180f, 180f) ?: 120f,
                            extrusionLight = fx.optDouble(
                                "extrusionLight", 0.7
                            ).toFloat().takeIf { it.isFinite() }
                                ?.coerceIn(0f, 1f) ?: 0.7f,
                            extrusionGloss = fx.optDouble(
                                "extrusionGloss", 0.35
                            ).toFloat().takeIf { it.isFinite() }
                                ?.coerceIn(0f, 1f) ?: 0.35f,
                            extrusionTaper = fx.optDouble(
                                "extrusionTaper", 0.0
                            ).toFloat().takeIf { it.isFinite() }
                                ?.coerceIn(-0.6f, 0.6f) ?: 0f
                        )
                    } ?: LayerEffects(),
                    obj.optString("smartFile", "").ifBlank { null }
                        ?.let { decodeSized(it) },
                    obj.optJSONArray("smartMatrix")?.let { arr ->
                        FloatArray(arr.length()) { index ->
                            arr.optDouble(index).toFloat()
                        }
                    },
                    obj.optString("svgSource", "").ifBlank { null },
                    obj.optString("adjustmentKind", "").ifBlank { null }?.let { kindName ->
                        try {
                            val arr = obj.optJSONArray("adjustmentParams")
                            AdjustmentData(
                                AdjustmentKind.valueOf(kindName),
                                if (arr != null) List(arr.length()) {
                                    arr.optDouble(it).toFloat()
                                } else listOf(0f, 0f, 0f)
                            )
                        } catch (_: Exception) {
                            null
                        }
                    },
                    obj.optBoolean("isGroup", false),
                    obj.optInt("groupId", 0),
                    obj.optBoolean("groupExpanded", true)
                )
            )
        }
        for (i in loaded.indices) {
            val obj = layersJson.optJSONObject(i) ?: continue
            val layer = loaded[i]
            val savedId = obj.optInt("id", 0)
            if (savedId > 0) {
                layer.id = savedId
                if (nextLayerId <= savedId) nextLayerId = savedId + 1
            }
            layer.cloneOfId = obj.optInt("cloneOfId", 0)
            layer.isPsdFallback = obj.optBoolean("isPsdFallback", false)
            layer.effectsAlphaFromMask =
                obj.optBoolean("effectsAlphaFromMask", false) ||
                (layer.mask != null &&
                    (layer.effects.colorOverlayOn ||
                        layer.effects.gradientOn))
            layer.fillOpacity = obj.optDouble("fillOpacity", 1.0)
                .toFloat().coerceIn(0f, 1f)
            layer.overflowSource =
                obj.optString("overflowFile", "").ifBlank { null }
                    ?.let { decodeSized(it) }
            layer.overflowMatrix =
                obj.optJSONArray("overflowMatrix")?.let { arr ->
                    FloatArray(arr.length()) { index ->
                        arr.optDouble(index).toFloat()
                    }
                }
            layer.overflowHash = obj.optInt("overflowHash", 0)
            layer.parentGroupId = obj.optInt("parentGroupId", 0)
            layer.groupPassThrough = obj.optBoolean("groupPassThrough", false)
            layer.blendIf = obj.optJSONArray("blendIf")?.let { arr ->
                FloatArray(arr.length()) { index ->
                    arr.optDouble(index).toFloat()
                }
            }
            layer.smartFilterName =
                obj.optString("smartFilterName", "").ifBlank { null }
            layer.smartFilterParams =
                obj.optJSONArray("smartFilterParams")?.let { arr ->
                    FloatArray(arr.length()) { index ->
                        arr.optDouble(index).toFloat()
                            .takeIf { it.isFinite() } ?: 0f
                    }
                }
            layer.smartFilterSource =
                obj.optString("smartFilterFile", "").ifBlank { null }
                    ?.let { decodeSized(it) }
            if (layer.smartFilterSource == null) {
                layer.smartFilterName = null
                layer.smartFilterParams = null
            }
            layer.maskDensity = obj.optDouble("maskDensity", 1.0)
                .toFloat().coerceIn(0f, 1f)
            layer.maskFeather = obj.optDouble("maskFeather", 0.0)
                .toFloat().coerceIn(0f, 24f)
            layer.maskEdgeContrast = obj.optDouble("maskEdgeContrast", 0.0)
                .toFloat().coerceIn(-1f, 1f)
            obj.optJSONObject("shapeInfo")?.let { si ->
                layer.shapeInfo = ShapeInfo(
                    try { ShapeKind.valueOf(si.optString("kind", "RETANGULO")) }
                    catch (_: Exception) { ShapeKind.RETANGULO },
                    si.optDouble("x1", 0.0).toFloat(), si.optDouble("y1", 0.0).toFloat(),
                    si.optDouble("x2", 0.0).toFloat(), si.optDouble("y2", 0.0).toFloat(),
                    si.optBoolean("filled", false),
                    si.optDouble("strokeWidth", 8.0).toFloat(),
                    si.optInt("color", Color.BLACK)
                )
            }
            obj.optJSONObject("vectorInfo")?.let { vi ->
                val anchors = mutableListOf<PenAnchor>()
                vi.optJSONArray("anchors")?.let { arr ->
                    for (j in 0 until arr.length()) {
                        val a = arr.optJSONArray(j) ?: continue
                        anchors.add(PenAnchor(
                            a.optDouble(0).toFloat(), a.optDouble(1).toFloat(),
                            a.optDouble(2).toFloat(), a.optDouble(3).toFloat(),
                            a.optDouble(4).toFloat(), a.optDouble(5).toFloat()
                        ))
                    }
                }
                if (anchors.isNotEmpty()) {
                    layer.vectorInfo = VectorInfo(
                        anchors, vi.optBoolean("closed", false),
                        vi.optBoolean("filled", false),
                        vi.optDouble("strokeWidth", 8.0).toFloat(),
                        vi.optInt("color", Color.BLACK)
                    )
                }
            }
        }
        if (loaded.isEmpty()) return false
        // Reparo do fallback de PSD: projetos salvos por versões antigas
        // podem ter a camada de aparência original oculta, com opacidade
        // ou fora do topo. Ela só cumpre o papel visível, opaca, normal,
        // sem máscara/clipping e por cima de tudo.
        val fallbackNames = setOf(
            "Aparência original (PSD)", "Original appearance (PSD)",
            "Apariencia original (PSD)", "Aspect d'origine (PSD)",
            "Originalansicht (PSD)", "Aspetto originale (PSD)",
            "元の見た目 (PSD)", "원본 모습 (PSD)", "原始外观 (PSD)",
            "Исходный вид (PSD)", "المظهر الأصلي (PSD)"
        )
        val fallbackIndex = loaded.indexOfLast {
            it.isPsdFallback || it.name in fallbackNames
        }
        if (fallbackIndex >= 0) {
            val fallback = loaded.removeAt(fallbackIndex)
            // Alfa parcial no bitmap (projeto salvo por versão antiga)
            // deixava a reconstrução errada aparecer através da camada
            // de aparência. Força opaco onde há pixel e visível.
            var repairedAlpha = false
            run {
                val fb = fallback.bitmap
                if (!fb.isRecycled && fb.width == w && fb.height == h) {
                    val px = IntArray(w * h)
                    fb.getPixels(px, 0, w, 0, 0, w, h)
                    for (i in px.indices) {
                        val a = px[i] ushr 24
                        if (a in 1..254) {
                            px[i] = (0xFF shl 24) or (px[i] and 0xFFFFFF)
                            repairedAlpha = true
                        }
                    }
                    if (repairedAlpha) {
                        fb.setPixels(px, 0, w, 0, 0, w, h)
                    }
                }
            }
            // Projeto antigo (sem a flag) ou alfa reparado: força
            // visível. Com a flag e bitmap íntegro, respeita o usuário
            // ter ocultado para editar as camadas.
            if (!fallback.isPsdFallback || repairedAlpha) {
                fallback.visible = true
            }
            fallback.isPsdFallback = true
            fallback.opacity = 1f
            fallback.fillOpacity = 1f
            fallback.blend = BlendKind.NORMAL
            fallback.clipped = false
            fallback.mask = null
            fallback.adjustment = null
            fallback.blendIf = null
            fallback.isGroup = false
            fallback.groupId = 0
            fallback.parentGroupId = 0
            fallback.effects = LayerEffects()
            loaded.add(fallback)
        }
        editor.pushUndo("Abrir projeto")
        editor.docW = w; editor.docH = h
        editor.docDpi = meta.optInt("dpi", 72).coerceIn(36, 1200)
        editor.layers.clear(); editor.layers.addAll(loaded)
        editor.reserveGroupIds(
            loaded.maxOfOrNull { max(it.groupId, it.parentGroupId) } ?: 0
        )
        editor.activeIndex = meta.optInt("active", 0).coerceIn(0, loaded.size - 1)
        editor.showRulers = meta.optBoolean("showRulers", false)
        editor.showGrid = meta.optBoolean("showGrid", false)
        editor.guidesLocked = meta.optBoolean("guidesLocked", false)
        editor.guideColor = meta.optInt("guideColor", Color.rgb(0, 200, 220))
        editor.guidesX.clear()
        meta.optJSONArray("guidesX")?.let { arr ->
            for (i in 0 until arr.length()) editor.guidesX.add(arr.optDouble(i).toFloat())
        }
        editor.guidesY.clear()
        meta.optJSONArray("guidesY")?.let { arr ->
            for (i in 0 until arr.length()) editor.guidesY.add(arr.optDouble(i).toFloat())
        }
        editor.gridType = meta.optInt("gridType", 0)
        editor.gridCols = meta.optInt("gridCols", 3)
        editor.gridRows = meta.optInt("gridRows", 3)
        editor.gridGutter = meta.optDouble("gridGutter", 16.0).toFloat()
        editor.gridMargin = meta.optDouble("gridMargin", 24.0).toFloat()
        editor.snapEnabled = meta.optBoolean("snapEnabled", true)
        editor.gridSpacing = meta.optDouble("gridSpacing", 64.0).toFloat()
        editor.gridColor = meta.optInt("gridColor", Color.rgb(0, 168, 200))
        editor.rulerUnit = meta.optInt("rulerUnit", 0)
        editor.snapDistance = meta.optDouble("snapDistance", 12.0).toFloat()
        editor.penClosed = meta.optBoolean("penClosed", false)
        editor.penAnchors.clear()
        meta.optJSONArray("penAnchors")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONArray(i)?.let { point ->
                    editor.penAnchors.add(
                        PenAnchor(
                            point.optDouble(0).toFloat(), point.optDouble(1).toFloat(),
                            point.optDouble(2).toFloat(), point.optDouble(3).toFloat(),
                            point.optDouble(4).toFloat(), point.optDouble(5).toFloat()
                        )
                    )
                }
            }
        }
        editor.projectName = meta.optString("name", dir.name).let { if (it == "Sem ttulo") "Sem título" else it }
        editor.projectAuthor = meta.optString("author", "")
        editor.projectCreated = meta.optLong("created", 0L)
        editor.projectFolder = meta.optString("folder", "")
        editor.zoom = 1f; editor.panX = 0f; editor.panY = 0f
        editor.paintOnMask = false
        editor.settingCloneSource = false
        editor.cloneSource = null
        editor.clearSelection()
        editor.isDirty = false
        editor.canvasRotation = 0f
        editor.refresh()
        true
    } catch (_: Exception) { false }
}

fun deleteProject(context: Context, name: String) {
    File(projectsDir(context), name).deleteRecursively()
}


// ---------- Rascunho automático ----------

private fun draftDir(context: Context): File = File(context.filesDir, "autosave")

fun saveDraft(context: Context, editor: EditorState): Boolean =
    saveProjectToDir(draftDir(context), editor, editor.projectName)

fun hasDraft(context: Context): Boolean =
    File(draftDir(context), "meta.json").exists()

fun draftModified(context: Context): Long =
    File(draftDir(context), "meta.json").lastModified()

fun draftThumbnail(context: Context): Bitmap? =
    loadProjectThumbnail(File(draftDir(context), "thumb.png"))

fun loadDraft(context: Context, editor: EditorState): Boolean =
    loadProjectFromDir(draftDir(context), editor)

fun clearDraft(context: Context) {
    draftDir(context).deleteRecursively()
}

// ---------- Exportação expandida ----------

fun renderLayerAlone(editor: EditorState): Bitmap? {
    val layer = editor.active ?: return null
    val out = Bitmap.createBitmap(editor.docW, editor.docH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val mask = layer.mask
    if (mask == null) {
        canvas.drawBitmap(layer.bitmap, 0f, 0f, null)
    } else {
        canvas.drawBitmap(layer.bitmap, 0f, 0f, null)
        val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        canvas.drawBitmap(mask, 0f, 0f, paint)
    }
    return out
}

fun prepareExportBitmap(
    source: Bitmap,
    targetWidth: Int,
    backgroundColor: Int?
): Bitmap {
    var bmp = source
    if (targetWidth > 0 && targetWidth != source.width) {
        val targetHeight = max(
            1, (source.height.toFloat() * targetWidth / source.width).roundToInt()
        )
        var current = source
        while (current.width > targetWidth * 2 && current.height > 2) {
            current = Bitmap.createScaledBitmap(
                current,
                max(targetWidth, current.width / 2),
                max(targetHeight, current.height / 2),
                true
            )
        }
        bmp = if (current.width == targetWidth &&
            current.height == targetHeight
        ) current else Bitmap.createScaledBitmap(
            current, targetWidth, targetHeight, true
        )
    }
    if (backgroundColor != null) {
        val flat = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(flat)
        canvas.drawColor(backgroundColor)
        canvas.drawBitmap(bmp, 0f, 0f, null)
        bmp = flat
    }
    return bmp
}

private fun encodeBmp(bitmap: Bitmap): ByteArray {
    val w = bitmap.width
    val h = bitmap.height
    val rowBytes = w * 4
    val imageSize = rowBytes * h
    val fileSize = 54 + imageSize
    val buffer = java.nio.ByteBuffer.allocate(fileSize).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    buffer.put('B'.code.toByte())
    buffer.put('M'.code.toByte())
    buffer.putInt(fileSize)
    buffer.putInt(0)
    buffer.putInt(54)
    buffer.putInt(40)
    buffer.putInt(w)
    buffer.putInt(-h)
    buffer.putShort(1)
    buffer.putShort(32)
    buffer.putInt(0)
    buffer.putInt(imageSize)
    buffer.putInt(2835)
    buffer.putInt(2835)
    buffer.putInt(0)
    buffer.putInt(0)
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    for (c in pixels) {
        buffer.put(Color.blue(c).toByte())
        buffer.put(Color.green(c).toByte())
        buffer.put(Color.red(c).toByte())
        buffer.put(Color.alpha(c).toByte())
    }
    return buffer.array()
}

fun encodeExportBytes(
    bitmap: Bitmap,
    format: String,
    quality: Int,
    webpLossless: Boolean
): ByteArray {
    if (format == "bmp") return encodeBmp(bitmap)
    val compressFormat = when (format) {
        "jpg" -> Bitmap.CompressFormat.JPEG
        "webp" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (webpLossless) Bitmap.CompressFormat.WEBP_LOSSLESS
            else Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        }
        else -> Bitmap.CompressFormat.PNG
    }
    val q = if (format == "png" || (format == "webp" && webpLossless)) 100
    else quality.coerceIn(1, 100)
    val stream = java.io.ByteArrayOutputStream()
    bitmap.compress(compressFormat, q, stream)
    return stream.toByteArray()
}

fun addBasicExif(context: Context, jpegBytes: ByteArray): ByteArray {
    return try {
        val file = File(context.cacheDir, "export-exif.jpg")
        file.writeBytes(jpegBytes)
        val exif = ExifInterface(file.absolutePath)
        exif.setAttribute(ExifInterface.TAG_SOFTWARE, "Eikon")
        val stamp = java.text.SimpleDateFormat(
            "yyyy:MM:dd HH:mm:ss", java.util.Locale.US
        ).format(java.util.Date())
        exif.setAttribute(ExifInterface.TAG_DATETIME, stamp)
        exif.saveAttributes()
        file.readBytes()
    } catch (_: Exception) {
        jpegBytes
    }
}

fun injectDpi(bytes: ByteArray, format: String, dpi: Int): ByteArray {
    val d = dpi.coerceIn(36, 1200)
    return try {
        when (format.lowercase()) {
            "png" -> injectPngDpi(bytes, d)
            "jpg", "jpeg" -> injectJpegDpi(bytes, d)
            else -> bytes
        }
    } catch (_: Exception) { bytes }
}

private fun injectPngDpi(bytes: ByteArray, dpi: Int): ByteArray {
    if (bytes.size < 33) return bytes
    val ppm = (dpi / 0.0254).roundToInt()
    val data = ByteArray(9)
    for (i in 0..3) {
        data[i] = (ppm shr (24 - 8 * i)).toByte()
        data[4 + i] = (ppm shr (24 - 8 * i)).toByte()
    }
    data[8] = 1
    val type = "pHYs".toByteArray(Charsets.US_ASCII)
    val crc = java.util.zip.CRC32().apply { update(type); update(data) }.value
    val chunk = java.io.ByteArrayOutputStream().apply {
        write(byteArrayOf(0, 0, 0, 9)); write(type); write(data)
        for (i in 0..3) write(((crc shr (24 - 8 * i)) and 0xFF).toInt())
    }.toByteArray()
    var pos = 8
    while (pos + 8 <= bytes.size) {
        val len = ((bytes[pos].toInt() and 0xFF) shl 24) or
            ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
            ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
            (bytes[pos + 3].toInt() and 0xFF)
        val name = String(bytes, pos + 4, 4, Charsets.US_ASCII)
        if (name == "pHYs") return bytes
        if (name == "IDAT") {
            return bytes.copyOfRange(0, pos) + chunk + bytes.copyOfRange(pos, bytes.size)
        }
        pos += 12 + len
    }
    return bytes
}

private fun injectJpegDpi(bytes: ByteArray, dpi: Int): ByteArray {
    if (bytes.size < 20 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) {
        return bytes
    }
    var pos = 2
    while (pos + 4 <= bytes.size) {
        if (bytes[pos] != 0xFF.toByte()) break
        val marker = bytes[pos + 1].toInt() and 0xFF
        if (marker == 0xDA) break
        val len = ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
            (bytes[pos + 3].toInt() and 0xFF)
        if (marker == 0xE0 && len >= 16 &&
            String(bytes, pos + 4, 5, Charsets.US_ASCII) == "JFIF\u0000"
        ) {
            val out = bytes.copyOf()
            out[pos + 11] = 1
            out[pos + 12] = (dpi shr 8).toByte(); out[pos + 13] = dpi.toByte()
            out[pos + 14] = (dpi shr 8).toByte(); out[pos + 15] = dpi.toByte()
            return out
        }
        pos += 2 + len
    }
    return bytes
}

fun exportMimeOf(format: String): String = when (format) {
    "jpg" -> "image/jpeg"
    "webp" -> "image/webp"
    "bmp" -> "image/bmp"
    "psd" -> "image/vnd.adobe.photoshop"
    "ico" -> "image/x-icon"
    "svg" -> "image/svg+xml"
    else -> "image/png"
}

fun exportBytesToGallery(
    context: Context,
    bytes: ByteArray,
    name: String,
    format: String,
    album: String
): Boolean {
    return try {
        val fileName = sanitizeFileName(name, "touch-studio") + "." + format
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, exportMimeOf(format))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    if (album.isBlank()) "Pictures" else "Pictures/$album"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ) ?: return false
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
        }
        true
    } catch (_: Exception) { false }
}

fun shareExportBytes(
    context: Context,
    bytes: ByteArray,
    name: String,
    format: String
): Boolean {
    return try {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, sanitizeFileName(name, "touch-studio") + "." + format)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(
            context, "app.eikon.editor.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = exportMimeOf(format)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, tr("Compartilhar")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    } catch (_: Exception) { false }
}

fun writeBytesToUri(context: Context, uri: Uri, bytes: ByteArray): Boolean {
    return try {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } != null
    } catch (_: Exception) { false }
}
