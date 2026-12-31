package app.eikon.editor

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

fun effectsToJson(fx: LayerEffects): JSONObject = JSONObject().apply {
    put("strokeOn", fx.strokeOn); put("strokeSize", fx.strokeSize.toDouble())
    put("strokeColor", fx.strokeColor); put("strokePos", fx.strokePos)
    put("shadowOn", fx.shadowOn); put("shadowX", fx.shadowX.toDouble())
    put("shadowY", fx.shadowY.toDouble()); put("shadowBlur", fx.shadowBlur.toDouble())
    put("shadowOpacity", fx.shadowOpacity.toDouble()); put("shadowColor", fx.shadowColor)
    put("innerShadowOn", fx.innerShadowOn)
    put("innerShadowBlur", fx.innerShadowBlur.toDouble())
    put("outerGlowOn", fx.outerGlowOn); put("glowSize", fx.glowSize.toDouble())
    put("glowColor", fx.glowColor); put("innerGlowOn", fx.innerGlowOn)
    put("bevelOn", fx.bevelOn); put("bevelSize", fx.bevelSize.toDouble())
    put("colorOverlayOn", fx.colorOverlayOn); put("overlayColor", fx.overlayColor)
    put("overlayOpacity", fx.overlayOpacity.toDouble())
    put("gradientOn", fx.gradientOn); put("gradientColor", fx.gradientColor)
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
    put("extrusionOn", fx.extrusionOn)
    put("extrusionDepth", fx.extrusionDepth.toDouble())
    put("extrusionAngle", fx.extrusionAngle.toDouble())
    put("satinOn", fx.satinOn); put("satinSize", fx.satinSize.toDouble())
    put("satinOpacity", fx.satinOpacity.toDouble())
    put("patternOn", fx.patternOn)
    put("patternScale", fx.patternScale.toDouble())
    put("patternOpacity", fx.patternOpacity.toDouble())
    put("gridOn", fx.gridOn); put("gridCell", fx.gridCell.toDouble())
    put("gridLine", fx.gridLine.toDouble()); put("gridColor", fx.gridColor)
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
}

fun effectsFromJson(fx: JSONObject): LayerEffects = LayerEffects(
    fx.optBoolean("strokeOn", false),
    fx.optDouble("strokeSize", 6.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 200f),
    fx.optInt("strokeColor", android.graphics.Color.BLACK),
    fx.optInt("strokePos", 2).coerceIn(0, 2),
    fx.optBoolean("shadowOn", false),
    fx.optDouble("shadowX", 10.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(-200f, 200f),
    fx.optDouble("shadowY", 10.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(-200f, 200f),
    fx.optDouble("shadowBlur", 14.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 200f),
    fx.optDouble("shadowOpacity", 0.55).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f),
    fx.optInt("shadowColor", android.graphics.Color.BLACK),
    fx.optBoolean("innerShadowOn", false),
    fx.optDouble("innerShadowBlur", 14.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 200f),
    fx.optBoolean("outerGlowOn", false),
    fx.optDouble("glowSize", 18.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 200f),
    fx.optInt("glowColor", android.graphics.Color.rgb(111, 168, 220)),
    fx.optBoolean("innerGlowOn", false),
    fx.optBoolean("bevelOn", false),
    fx.optDouble("bevelSize", 4.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 100f),
    fx.optBoolean("colorOverlayOn", false),
    fx.optInt("overlayColor", android.graphics.Color.rgb(43, 127, 255)),
    fx.optDouble("overlayOpacity", 0.6).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f),
    fx.optBoolean("gradientOn", false),
    fx.optInt("gradientColor", android.graphics.Color.rgb(255, 140, 66)),
    fx.optBoolean("extrusionOn", false),
    fx.optDouble("extrusionDepth", 12.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 100f),
    fx.optDouble("extrusionAngle", 45.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 360f),
    satinOn = fx.optBoolean("satinOn", false),
    satinSize = fx.optDouble("satinSize", 18.0).toFloat().coerceIn(0f, 200f),
    satinOpacity = fx.optDouble("satinOpacity", 0.5).toFloat().coerceIn(0f, 1f),
    patternOn = fx.optBoolean("patternOn", false),
    patternScale = fx.optDouble("patternScale", 24.0).toFloat().coerceIn(1f, 200f),
    patternOpacity = fx.optDouble("patternOpacity", 0.35).toFloat().coerceIn(0f, 1f),
    gridOn = fx.optBoolean("gridOn", false),
    gridCell = fx.optDouble("gridCell", 28.0).toFloat().coerceIn(2f, 400f),
    gridLine = fx.optDouble("gridLine", 3.0).toFloat().coerceIn(0.5f, 60f),
    gridColor = fx.optInt("gridColor", android.graphics.Color.WHITE),
    gridOpacity = fx.optDouble("gridOpacity", 0.85).toFloat().coerceIn(0f, 1f),
    gridAngle = fx.optDouble("gridAngle", 0.0).toFloat().coerceIn(-90f, 90f),
    innerGlowColor = fx.optInt("innerGlowColor", 0),
    innerGlowOpacity = fx.optDouble("innerGlowOpacity", -1.0).toFloat()
        .coerceIn(-1f, 1f),
    innerGlowSize = fx.optDouble("innerGlowSize", 0.0).toFloat()
        .coerceIn(0f, 250f),
    innerGlowChoke = fx.optDouble("innerGlowChoke", 0.0).toFloat()
        .coerceIn(0f, 1f),
    innerGlowBlend = try {
        BlendKind.valueOf(fx.optString("innerGlowBlend", "NORMAL"))
    } catch (_: Exception) { BlendKind.NORMAL },
    innerGlowCenter = fx.optBoolean("innerGlowCenter", false),
    outerGlowOpacity = fx.optDouble("outerGlowOpacity", -1.0).toFloat()
        .coerceIn(-1f, 1f),
    outerGlowBlend = try {
        BlendKind.valueOf(fx.optString("outerGlowBlend", "NORMAL"))
    } catch (_: Exception) { BlendKind.NORMAL },
    outerGlowChoke = fx.optDouble("outerGlowChoke", 0.0).toFloat()
        .coerceIn(0f, 1f),
    bevelHighlightColor = fx.optInt(
        "bevelHighlightColor", android.graphics.Color.WHITE
    ),
    bevelHighlightOpacity = fx.optDouble("bevelHighlightOpacity", 0.55)
        .toFloat().coerceIn(0f, 1f),
    bevelHighlightBlend = try {
        BlendKind.valueOf(fx.optString("bevelHighlightBlend", "NORMAL"))
    } catch (_: Exception) { BlendKind.NORMAL },
    bevelShadowColor = fx.optInt(
        "bevelShadowColor", android.graphics.Color.BLACK
    ),
    bevelShadowOpacity = fx.optDouble("bevelShadowOpacity", 0.55)
        .toFloat().coerceIn(0f, 1f),
    bevelShadowBlend = try {
        BlendKind.valueOf(fx.optString("bevelShadowBlend", "NORMAL"))
    } catch (_: Exception) { BlendKind.NORMAL },
    bevelAngle = fx.optDouble("bevelAngle", 120.0).toFloat(),
    innerShadowColor = fx.optInt(
        "innerShadowColor", android.graphics.Color.BLACK
    ),
    innerShadowOpacity = fx.optDouble("innerShadowOpacity", -1.0).toFloat()
        .coerceIn(-1f, 1f),
    innerShadowX = fx.optDouble("innerShadowX", 6.0).toFloat()
        .coerceIn(-200f, 200f),
    innerShadowY = fx.optDouble("innerShadowY", 6.0).toFloat()
        .coerceIn(-200f, 200f),
    innerShadowBlend = try {
        BlendKind.valueOf(fx.optString("innerShadowBlend", "NORMAL"))
    } catch (_: Exception) { BlendKind.NORMAL },
    innerShadowChoke = fx.optDouble("innerShadowChoke", 0.0).toFloat()
        .coerceIn(0f, 1f),
    bevelStyle = fx.optInt("bevelStyle", 1).coerceIn(0, 3),
    bevelTechnique = fx.optInt("bevelTechnique", 0).coerceIn(0, 2),
    bevelDepth = fx.optDouble("bevelDepth", 100.0).toFloat()
        .let { if (it.isFinite()) it else 100f }.coerceIn(0f, 1000f),
    bevelDirection = fx.optInt("bevelDirection", 0).coerceIn(0, 1),
    bevelSoften = fx.optDouble("bevelSoften", 0.0).toFloat()
        .let { if (it.isFinite()) it else 0f }.coerceIn(0f, 50f),
    bevelAltitude = fx.optDouble("bevelAltitude", 30.0).toFloat()
        .let { if (it.isFinite()) it else 30f }.coerceIn(0f, 90f),
    bevelGlossContour = fx.optInt("bevelGlossContour", 0).coerceIn(0, 3),
    extrusionMaterial = fx.optInt("extrusionMaterial", 0).coerceIn(0, 4),
    extrusionSideColor = fx.optInt("extrusionSideColor", 0),
    extrusionLightAngle = fx.optDouble("extrusionLightAngle", 120.0).toFloat()
        .let { if (it.isFinite()) it else 120f }.coerceIn(-180f, 180f),
    extrusionLight = fx.optDouble("extrusionLight", 0.7).toFloat()
        .let { if (it.isFinite()) it else 0.7f }.coerceIn(0f, 1f),
    extrusionGloss = fx.optDouble("extrusionGloss", 0.35).toFloat()
        .let { if (it.isFinite()) it else 0.35f }.coerceIn(0f, 1f),
    extrusionTaper = fx.optDouble("extrusionTaper", 0.0).toFloat()
        .let { if (it.isFinite()) it else 0f }.coerceIn(-0.6f, 0.6f),
    overlayBlend = try {
        BlendKind.valueOf(fx.optString("overlayBlend", "NORMAL"))
    } catch (_: Exception) { BlendKind.NORMAL },
    gradientColor2 = fx.optInt(
        "gradientColor2", android.graphics.Color.rgb(43, 127, 255)
    ),
    gradientOpacity = fx.optDouble("gradientOpacity", 0.8).toFloat()
        .let { if (it.isFinite()) it else 0.8f }.coerceIn(0f, 1f),
    strokeOpacity = fx.optDouble("strokeOpacity", 1.0).toFloat()
        .let { if (it.isFinite()) it else 1f }.coerceIn(0f, 1f),
    gradientBlend = try {
        BlendKind.valueOf(fx.optString("gradientBlend", "NORMAL"))
    } catch (_: Exception) { BlendKind.NORMAL },
    gradientAngle = fx.optDouble("gradientAngle", -45.0).toFloat()
        .let { if (it.isFinite()) it else -45f }.coerceIn(-360f, 360f),
    gradientReverse = fx.optBoolean("gradientReverse", false),
    gradientScale = fx.optDouble("gradientScale", 1.0).toFloat()
        .let { if (it.isFinite()) it else 1f }.coerceIn(0.01f, 10f),
    gradientStop0 = fx.optDouble("gradientStop0", 0.0).toFloat()
        .let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f),
    gradientStop1 = fx.optDouble("gradientStop1", 1.0).toFloat()
        .let { if (it.isFinite()) it else 1f }.coerceIn(0f, 1f),
    gradientAlpha0 = fx.optDouble("gradientAlpha0", 1.0).toFloat()
        .let { if (it.isFinite()) it else 1f }.coerceIn(0f, 1f),
    gradientAlpha1 = fx.optDouble("gradientAlpha1", 1.0).toFloat()
        .let { if (it.isFinite()) it else 1f }.coerceIn(0f, 1f)
)

fun exportEikonPack(
    context: Context,
    editor: EditorState,
    uri: Uri,
    packName: String
): Boolean = try {
    val prefs = context.getSharedPreferences(
        "eikon_settings", Context.MODE_PRIVATE
    )
    val out = context.contentResolver.openOutputStream(uri)
        ?: return false
    ZipOutputStream(out).use { zip ->
        fun entry(name: String, content: String) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        entry(
            "manifest.json",
            JSONObject().apply {
                put("format", "eikonpack")
                put("version", 1)
                put("name", packName.ifBlank { "Meu pack" })
                put(
                    "author",
                    prefs.getString("profile_name", "") ?: ""
                )
                put(
                    "contents",
                    JSONArray(
                        listOf("palettes", "styles", "brush", "theme")
                    )
                )
            }.toString(2)
        )
        entry(
            "palettes.json",
            JSONArray().apply {
                editor.palettes.filter { !it.predefined }
                    .forEach { palette ->
                        put(JSONObject().apply {
                            put("name", palette.name)
                            put("colors", JSONArray(palette.colors.toList()))
                        })
                    }
            }.toString(2)
        )
        entry(
            "styles.json",
            JSONArray().apply {
                editor.savedStyles.forEach { (name, fx) ->
                    put(JSONObject().apply {
                        put("name", name)
                        put("effects", effectsToJson(fx))
                    })
                }
            }.toString(2)
        )
        entry(
            "brush.json",
            JSONObject().apply {
                put("size", editor.brushSize.toDouble())
                put("hardness", editor.brushHardness.toDouble())
                put("flow", editor.brushFlow.toDouble())
                put("opacity", editor.brushOpacity.toDouble())
                put("spacing", editor.brushSpacing.toDouble())
                put("texture", editor.brushTexture.toDouble())
                put("smoothing", editor.brushSmoothing.toDouble())
            }.toString(2)
        )
        entry(
            "theme.json",
            JSONObject().apply {
                put("theme", prefs.getString("theme_mode", "system"))
                put("language", prefs.getString("app_language", "system"))
                put("amoled", prefs.getBoolean("amoled", false))
                put("dockLabels", prefs.getBoolean("dock_labels", true))
            }.toString(2)
        )
    }
    true
} catch (_: Exception) {
    false
}

fun importEikonPack(
    context: Context,
    editor: EditorState,
    uri: Uri
): String? {
    return try {
        val input = context.contentResolver.openInputStream(uri)
            ?: return null
        val files = mutableMapOf<String, String>()
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            var total = 0L
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory &&
                    !name.contains("..") &&
                    name in setOf(
                        "manifest.json", "palettes.json", "styles.json",
                        "brush.json", "theme.json"
                    )
                ) {
                    val bytes = zip.readBytes()
                    total += bytes.size
                    if (total > 4L * 1024 * 1024) return null
                    files[name] = bytes.toString(Charsets.UTF_8)
                }
                entry = zip.nextEntry
            }
        }
        val manifest = JSONObject(files["manifest.json"] ?: return null)
        if (manifest.optString("format") !in listOf("eikonpack", "touchpack")) return null
        if (manifest.optInt("version", 0) !in 1..1) return null
        var palettes = 0
        var styles = 0
        files["palettes.json"]?.let { text ->
            val arr = JSONArray(text)
            for (i in 0 until minOf(arr.length(), 64)) {
                val obj = arr.optJSONObject(i) ?: continue
                val colorsArr = obj.optJSONArray("colors") ?: continue
                val colors = (0 until minOf(colorsArr.length(), 256))
                    .map { colorsArr.optInt(it) }
                if (colors.isNotEmpty()) {
                    editor.palettes.add(
                        ColorPalette(
                            obj.optString("name", "Paleta importada")
                                .take(48),
                            colors
                        )
                    )
                    palettes++
                }
            }
        }
        files["styles.json"]?.let { text ->
            val arr = JSONArray(text)
            for (i in 0 until minOf(arr.length(), 64)) {
                val obj = arr.optJSONObject(i) ?: continue
                val fx = obj.optJSONObject("effects") ?: continue
                editor.savedStyles.add(
                    obj.optString("name", "Estilo importado").take(48) to
                        effectsFromJson(fx)
                )
                styles++
            }
        }
        files["brush.json"]?.let { text ->
            val brush = JSONObject(text)
            editor.brushSize =
                brush.optDouble("size", editor.brushSize.toDouble())
                    .toFloat().coerceIn(1f, 300f)
            editor.brushHardness =
                brush.optDouble("hardness", 0.8).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f)
            editor.brushFlow =
                brush.optDouble("flow", 1.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f)
            editor.brushOpacity =
                brush.optDouble("opacity", 1.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f)
            editor.brushSpacing =
                brush.optDouble("spacing", 0.25).toFloat()
                    .coerceIn(0.05f, 1.5f)
            editor.brushTexture =
                brush.optDouble("texture", 0.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f)
            editor.brushSmoothing =
                brush.optDouble("smoothing", 0.3).toFloat()
                    .coerceIn(0f, 1f)
        }
        files["theme.json"]?.let { text ->
            val theme = JSONObject(text)
            val prefs = context.getSharedPreferences(
                "eikon_settings", Context.MODE_PRIVATE
            )
            val themeName = theme.optString("theme", "")
            if (themeName in setOf("system", "light", "dark", "monet", "amoled")) {
                prefs.edit().putString("theme_mode", themeName).apply()
            }
            val language = theme.optString("language", "")
            if (language.isNotBlank() && language.length <= 16) {
                prefs.edit().putString("app_language", language).apply()
            }
            if (theme.has("dockLabels")) {
                prefs.edit().putBoolean(
                    "dock_labels", theme.optBoolean("dockLabels", true)
                ).apply()
            }
        }
        val name = manifest.optString("name", "Pack").take(48)
        "Pack \"$name\" importado: $palettes paleta(s), $styles estilo(s), pincel e tema aplicados"
    } catch (_: Exception) {
        null
    }
}

fun importAbrBrushTip(bytes: ByteArray): android.graphics.Bitmap? {
    if (bytes.size < 16) return null
    fun u32(off: Int): Long =
        ((bytes[off].toInt() and 0xFF).toLong() shl 24) or
            ((bytes[off + 1].toInt() and 0xFF).toLong() shl 16) or
            ((bytes[off + 2].toInt() and 0xFF).toLong() shl 8) or
            (bytes[off + 3].toInt() and 0xFF).toLong()
    fun u16(off: Int): Int =
        ((bytes[off].toInt() and 0xFF) shl 8) or
            (bytes[off + 1].toInt() and 0xFF)
    val version = u16(0)
    if (version !in 1..10) return null
    var best: android.graphics.Bitmap? = null
    var i = 0
    while (i + 12 < bytes.size) {
        if (bytes[i] == '8'.code.toByte() &&
            bytes[i + 1] == 'B'.code.toByte() &&
            bytes[i + 2] == 'I'.code.toByte() &&
            bytes[i + 3] == 'M'.code.toByte() &&
            bytes[i + 4] == 's'.code.toByte() &&
            bytes[i + 5] == 'a'.code.toByte() &&
            bytes[i + 6] == 'm'.code.toByte() &&
            bytes[i + 7] == 'p'.code.toByte()
        ) {
            val blockLenLong = u32(i + 8)
            if (blockLenLong < 0 || blockLenLong > bytes.size - i - 12) { i++; continue }
            val blockLen = blockLenLong.toInt()
            val blockEnd = i + 12 + blockLen
            var p = i + 12
            while (p + 4 < blockEnd) {
                val itemLen = u32(p).toInt()
                if (itemLen <= 0 || p + 4 + itemLen > blockEnd + 4) break
                val itemEnd = minOf(blockEnd, p + 4 + itemLen)
                var q = p + 4
                if (q + 37 < itemEnd) {
                    q += 37
                    if (q + 10 <= itemEnd) {
                        val top = u32(q).toInt()
                        val left = u32(q + 4).toInt()
                        val bottom = u32(q + 8).toInt()
                        val right = if (q + 16 <= itemEnd) {
                            u32(q + 12).toInt()
                        } else left
                        val depth = if (q + 18 <= itemEnd) u16(q + 16) else 8
                        val compression =
                            if (q + 19 <= itemEnd) bytes[q + 18].toInt() else 0
                        val w = right - left
                        val h = bottom - top
                        if (w in 1..2048 && h in 1..2048 && depth == 8 &&
                            compression == 0
                        ) {
                            val dataStart = q + 19
                            if (dataStart + w * h <= itemEnd) {
                                val px = IntArray(w * h)
                                for (k in 0 until w * h) {
                                    val v = bytes[dataStart + k].toInt() and 0xFF
                                    px[k] = android.graphics.Color.argb(
                                        v, 255, 255, 255
                                    )
                                }
                                val bmp = android.graphics.Bitmap.createBitmap(
                                    w, h,
                                    android.graphics.Bitmap.Config.ARGB_8888
                                )
                                bmp.setPixels(px, 0, w, 0, 0, w, h)
                                if (best == null ||
                                    w * h > best.width * best.height
                                ) best = bmp
                            }
                        }
                    }
                }
                p += 4 + itemLen
                if (itemLen % 2 == 1) p++
            }
            i = blockEnd
        } else {
            i++
        }
    }
    return best
}
