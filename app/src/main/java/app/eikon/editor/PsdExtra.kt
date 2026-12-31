package app.eikon.editor

import android.graphics.Color
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal class DescriptorReader(private val data: ByteArray, start: Int, private val end: Int) {
    var pos = start
    private fun need(n: Int) {
        if (n < 0 || pos > end - n || pos > data.size - n) {
            throw IllegalArgumentException("descriptor truncado")
        }
    }
    fun u8(): Int { need(1); return data[pos++].toInt() and 0xFF }
    fun u16(): Int {
        need(2)
        val v = ((data[pos].toInt() and 0xFF) shl 8) or (data[pos + 1].toInt() and 0xFF)
        pos += 2
        return v
    }
    fun i16(): Int = u16().toShort().toInt()
    fun u32(): Long {
        need(4)
        var v = 0L
        repeat(4) { v = (v shl 8) or (data[pos++].toInt() and 0xFF).toLong() }
        return v
    }
    fun i32(): Int = u32().toInt()
    fun f64(): Double {
        need(8)
        var bits = 0L
        repeat(8) { bits = (bits shl 8) or (data[pos++].toInt() and 0xFF).toLong() }
        return Double.fromBits(bits)
    }
    fun ascii(n: Int): String {
        need(n)
        val s = String(data, pos, n, Charsets.US_ASCII)
        pos += n
        return s
    }
    fun rawBytes(n: Long): ByteArray {
        need(n.toInt())
        val out = data.copyOfRange(pos, pos + n.toInt())
        pos += n.toInt()
        return out
    }
    fun skip(n: Long) {
        if (n < 0 || n > end - pos) throw IllegalArgumentException("descriptor truncado")
        pos += n.toInt()
    }
    fun keyId(): String {
        val len = u32().toInt()
        return if (len == 0) ascii(4) else ascii(len)
    }
    fun unicodeString(): String {
        val count = u32().toInt()
        if (count < 0 || count > 1_000_000) throw IllegalArgumentException("texto inválido")
        val sb = StringBuilder()
        repeat(count) { sb.append(u16().toChar()) }
        return sb.toString()
    }
}

internal fun parseDescriptor(
    data: ByteArray, start: Int, end: Int
): Map<String, Any?>? = try {
    val r = DescriptorReader(data, start, end)
    val version = r.u32()
    if (version != 16L) null else readDescriptorBody(r)
} catch (_: Throwable) {
    null
}

private fun readDescriptorBody(r: DescriptorReader): Map<String, Any?> {
    r.unicodeString()
    r.keyId()
    val count = r.u32().toInt()
    if (count < 0 || count > 512) throw IllegalArgumentException("descriptor inválido")
    val map = LinkedHashMap<String, Any?>()
    repeat(count) {
        val key = r.keyId()
        map[key] = readDescriptorValue(r)
    }
    return map
}

private fun readDescriptorValue(r: DescriptorReader): Any? {
    return when (val type = r.ascii(4)) {
        "Objc", "GlbO" -> readDescriptorBody(r)
        "VlLs" -> {
            val count = r.u32().toInt()
            if (count < 0 || count > 4096) throw IllegalArgumentException("lista inválida")
            List(count) { readDescriptorValue(r) }
        }
        "doub" -> r.f64()
        "UntF" -> { r.ascii(4); r.f64() }
        "TEXT" -> r.unicodeString()
        "enum" -> { r.keyId(); r.keyId() }
        "long" -> r.i32()
        "comp" -> { val hi = r.u32(); val lo = r.u32(); (hi shl 32) or lo }
        "bool" -> r.u8() != 0
        "type", "GlbC" -> { r.unicodeString(); r.keyId() }
        "alis" -> { val len = r.u32(); r.skip(len); null }
        "tdta" -> { val len = r.u32(); r.rawBytes(len) }
        "obj " -> {
            val count = r.u32().toInt()
            if (count < 0 || count > 64) throw IllegalArgumentException("referência inválida")
            repeat(count) {
                when (r.ascii(4)) {
                    "prop" -> { r.unicodeString(); r.keyId(); r.keyId() }
                    "Clss" -> { r.unicodeString(); r.keyId() }
                    "Enmr" -> { r.unicodeString(); r.keyId(); r.keyId(); r.keyId() }
                    "Idnt" -> r.u32()
                    "indx" -> r.u32()
                    "name" -> { r.unicodeString(); r.keyId(); r.unicodeString() }
                    "rele" -> { r.unicodeString(); r.keyId(); r.u32() }
                    else -> throw IllegalArgumentException("referência desconhecida")
                }
            }
            null
        }
        else -> throw IllegalArgumentException("tipo de descriptor desconhecido: $type")
    }
}

@Suppress("UNCHECKED_CAST")
internal fun Map<String, Any?>.obj(key: String): Map<String, Any?>? =
    this[key] as? Map<String, Any?>

@Suppress("UNCHECKED_CAST")
internal fun Map<String, Any?>.list(key: String): List<Any?>? =
    this[key] as? List<Any?>

internal fun Map<String, Any?>.num(key: String): Double? = when (val v = this[key]) {
    is Double -> v
    is Int -> v.toDouble()
    is Long -> v.toDouble()
    else -> null
}

internal fun Map<String, Any?>.flag(key: String, default: Boolean = true): Boolean =
    (this[key] as? Boolean) ?: default

internal fun descriptorColor(map: Map<String, Any?>?): Int? {
    if (map == null) return null
    fun ch(v: Double): Int = v.roundToInt().coerceIn(0, 255)
    val r = map.num("Rd  ")
    val g = map.num("Grn ")
    val b = map.num("Bl  ")
    if (r != null && g != null && b != null) {
        return Color.rgb(ch(r), ch(g), ch(b))
    }
    val hue = map.num("H   ")
    val sat = map.num("Strt")
    val bright = map.num("Brgh")
    if (hue != null && sat != null && bright != null) {
        return Color.HSVToColor(
            floatArrayOf(
                hue.toFloat(),
                (sat / 100.0).toFloat().coerceIn(0f, 1f),
                (bright / 100.0).toFloat().coerceIn(0f, 1f)
            )
        )
    }
    val cyan = map.num("Cyn ")
    val magenta = map.num("Mgnt")
    val yellow = map.num("Ylw ")
    val black = map.num("Blck")
    if (cyan != null && magenta != null && yellow != null && black != null) {
        val k = (black / 100.0).coerceIn(0.0, 1.0)
        return Color.rgb(
            ((1.0 - (cyan / 100.0).coerceIn(0.0, 1.0)) * (1.0 - k) * 255.0)
                .roundToInt(),
            ((1.0 - (magenta / 100.0).coerceIn(0.0, 1.0)) * (1.0 - k) * 255.0)
                .roundToInt(),
            ((1.0 - (yellow / 100.0).coerceIn(0.0, 1.0)) * (1.0 - k) * 255.0)
                .roundToInt()
        )
    }
    val lightness = map.num("Lmnc")
    val aAxis = map.num("A   ")
    val bAxis = map.num("B   ")
    if (lightness != null && aAxis != null && bAxis != null) {
        return labColorToRgb(lightness, aAxis, bAxis)
    }
    val gray = map.num("Gry ")
    if (gray != null) {
        val v = ((1.0 - (gray / 100.0).coerceIn(0.0, 1.0)) * 255.0)
            .roundToInt()
        return Color.rgb(v, v, v)
    }
    return null
}

internal fun labColorToRgb(lightness: Double, aAxis: Double, bAxis: Double): Int {
    val fy = (lightness + 16.0) / 116.0
    val fx = fy + aAxis / 500.0
    val fz = fy - bAxis / 200.0
    fun inv(t: Double): Double {
        val d = 6.0 / 29.0
        return if (t > d) t * t * t else 3.0 * d * d * (t - 4.0 / 29.0)
    }
    val x = inv(fx) * 0.96422
    val y = inv(fy)
    val z = inv(fz) * 0.82521
    return xyzToRgb(x, y, z)
}

internal fun xyzToRgb(x: Double, y: Double, z: Double): Int {
    fun enc(v: Double): Int {
        val c = v.coerceIn(0.0, 1.0)
        val s = if (c <= 0.0031308) {
            c * 12.92
        } else {
            1.055 * Math.pow(c, 1.0 / 2.4) - 0.055
        }
        return (s * 255.0 + 0.5).toInt().coerceIn(0, 255)
    }
    return Color.rgb(
        enc(3.1338561 * x - 1.6168667 * y - 0.4906146 * z),
        enc(-0.9787684 * x + 1.9161415 * y + 0.0334540 * z),
        enc(0.0719453 * x - 0.2289914 * y + 1.4052427 * z)
    )
}

internal fun solidFillColor(data: ByteArray, start: Int, end: Int): Int? {
    val desc = parseDescriptor(data, start, end) ?: return null
    return descriptorColor(desc.obj("Clr "))
}

internal class GradientFillData(
    val stops: List<Pair<Float, Int>>,
    val angle: Float,
    val kind: String,
    val alphaStops: List<Pair<Float, Float>> = emptyList(),
    val reversed: Boolean = false,
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)

internal fun gradientFillData(data: ByteArray, start: Int, end: Int): GradientFillData? {
    val desc = parseDescriptor(data, start, end) ?: return null
    val gradient = desc.obj("Grad") ?: return null
    val colors = gradient.list("Clrs") ?: return null
    val stops = mutableListOf<Pair<Float, Int>>()
    for (item in colors) {
        @Suppress("UNCHECKED_CAST")
        val stop = item as? Map<String, Any?> ?: continue
        val color = descriptorColor(stop.obj("Clr ")) ?: continue
        val location = (stop.num("Lctn") ?: 0.0) / 4096.0
        stops.add(location.toFloat().coerceIn(0f, 1f) to color)
    }
    if (stops.isEmpty()) return null
    stops.sortBy { it.first }
    val alphaStops = mutableListOf<Pair<Float, Float>>()
    gradient.list("Trns")?.forEach { item ->
        @Suppress("UNCHECKED_CAST")
        val stop = item as? Map<String, Any?> ?: return@forEach
        val location = ((stop.num("Lctn") ?: 0.0) / 4096.0)
            .toFloat().coerceIn(0f, 1f)
        val opacity = ((stop.num("Opct") ?: 100.0) / 100.0)
            .toFloat().coerceIn(0f, 1f)
        alphaStops.add(location to opacity)
    }
    alphaStops.sortBy { it.first }
    val angle = (desc.num("Angl") ?: 90.0).toFloat()
    val kind = (desc["Type"] as? String) ?: "Lnr "
    val scale = ((desc.num("Scl ") ?: 100.0) / 100.0)
        .toFloat().coerceIn(0.01f, 10f)
    val offset = desc.obj("Ofst")
    val offsetX = ((offset?.num("Hrzn") ?: 0.0) / 100.0).toFloat()
    val offsetY = ((offset?.num("Vrtc") ?: 0.0) / 100.0).toFloat()
    return GradientFillData(
        stops, angle, kind, alphaStops,
        desc.flag("Rvrs", false), scale, offsetX, offsetY
    )
}

internal fun renderGradientFill(
    fill: GradientFillData, w: Int, h: Int
): IntArray {
    val pixels = IntArray(w * h)
    val rad = Math.toRadians(fill.angle.toDouble())
    val dx = cos(rad).toFloat()
    val dy = -sin(rad).toFloat()
    val cx = w / 2f + fill.offsetX * w
    val cy = h / 2f + fill.offsetY * h
    val extent = maxOf(1f, (kotlin.math.abs(dx) * w + kotlin.math.abs(dy) * h) / 2f)
    fun colorAt(t: Float): Int {
        val stops = fill.stops
        if (t <= stops.first().first) return stops.first().second
        if (t >= stops.last().first) return stops.last().second
        for (i in 1 until stops.size) {
            if (t <= stops[i].first) {
                val (p0, c0) = stops[i - 1]
                val (p1, c1) = stops[i]
                val f = if (p1 > p0) (t - p0) / (p1 - p0) else 0f
                fun mix(a: Int, b: Int) = (a + (b - a) * f).roundToInt()
                return Color.rgb(
                    mix(Color.red(c0), Color.red(c1)),
                    mix(Color.green(c0), Color.green(c1)),
                    mix(Color.blue(c0), Color.blue(c1))
                )
            }
        }
        return stops.last().second
    }
    fun alphaAt(t: Float): Float {
        val stops = fill.alphaStops
        if (stops.isEmpty()) return 1f
        if (t <= stops.first().first) return stops.first().second
        if (t >= stops.last().first) return stops.last().second
        for (i in 1 until stops.size) {
            if (t <= stops[i].first) {
                val (p0, a0) = stops[i - 1]
                val (p1, a1) = stops[i]
                val f = if (p1 > p0) (t - p0) / (p1 - p0) else 0f
                return a0 + (a1 - a0) * f
            }
        }
        return stops.last().second
    }
    for (y in 0 until h) {
        for (x in 0 until w) {
            var t = when (fill.kind) {
                "Rdl ", "Dmnd" -> {
                    val ddx = (x - cx) / maxOf(1f, w / 2f)
                    val ddy = (y - cy) / maxOf(1f, h / 2f)
                    kotlin.math.sqrt(ddx * ddx + ddy * ddy)
                }
                "Angl" -> {
                    val a = kotlin.math.atan2(
                        (cy - y).toDouble(), (x - cx).toDouble()
                    )
                    ((a / (2 * Math.PI)) + 1.0).toFloat() % 1f
                }
                "Rflc" -> kotlin.math.abs(
                    ((x - cx) * dx + (y - cy) * dy) / extent
                )
                else -> ((x - cx) * dx + (y - cy) * dy) / (2f * extent) + 0.5f
            }
            t = 0.5f + (t - 0.5f) / fill.scale
            if (fill.reversed) t = 1f - t
            val clamped = t.coerceIn(0f, 1f)
            val alpha = (alphaAt(clamped) * 255f).roundToInt()
                .coerceIn(0, 255)
            pixels[y * w + x] = (alpha shl 24) or
                (colorAt(clamped) and 0xFFFFFF)
        }
    }
    return pixels
}

internal fun descriptorBlendKind(value: String?): BlendKind = when (value) {
    "Mltp" -> BlendKind.MULTIPLY
    "Scrn" -> BlendKind.SCREEN
    "Ovrl" -> BlendKind.OVERLAY
    "Drkn" -> BlendKind.DARKEN
    "Lghn" -> BlendKind.LIGHTEN
    "CDdg" -> BlendKind.COLOR_DODGE
    "CBrn" -> BlendKind.COLOR_BURN
    "HrdL" -> BlendKind.HARD_LIGHT
    "SftL" -> BlendKind.SOFT_LIGHT
    "Dfrn" -> BlendKind.DIFFERENCE
    "Xclu" -> BlendKind.EXCLUSION
    "H   " -> BlendKind.HUE
    "Strt" -> BlendKind.SATURATION
    "Clr " -> BlendKind.COLOR
    "Lmns" -> BlendKind.LUMINOSITY
    "Dslv" -> BlendKind.DISSOLVE
    "LnrD" -> BlendKind.ADD
    "LnrB" -> BlendKind.LINEAR_BURN
    "VvdL" -> BlendKind.VIVID_LIGHT
    "LnrL" -> BlendKind.LINEAR_LIGHT
    "PnL " -> BlendKind.PIN_LIGHT
    "HrdM" -> BlendKind.HARD_MIX
    "Sbtr" -> BlendKind.SUBTRACT
    "Dvde" -> BlendKind.DIVIDE
    "DrkC" -> BlendKind.DARKER_COLOR
    "LgC " -> BlendKind.LIGHTER_COLOR
    else -> BlendKind.NORMAL
}

internal fun parseLayerEffects(
    data: ByteArray, start: Int, end: Int
): LayerEffects? {
    if (end - start < 8) return null
    val r = DescriptorReader(data, start, end)
    val version = try { r.u32() } catch (_: Throwable) { return null }
    if (version != 0L) return null
    val desc = parseDescriptor(data, r.pos, end) ?: return null
    if (!desc.flag("masterFXSwitch", true)) return null
    val fx = LayerEffects()
    var any = false
    fun effectObj(single: String, multi: String): Map<String, Any?>? {
        desc.obj(single)?.let { if (it.flag("enab")) return it }
        val list = desc.list(multi).orEmpty()
        for (item in list) {
            @Suppress("UNCHECKED_CAST")
            val map = item as? Map<String, Any?> ?: continue
            if (map.flag("enab")) return map
        }
        return desc.obj(single)
    }
    effectObj("DrSh", "dropShadowMulti")?.let { sh ->
        if (sh.flag("enab")) {
            any = true
            fx.shadowOn = true
            val distance = (sh.num("Dstn") ?: 5.0).toFloat()
            val angle = Math.toRadians(sh.num("lagl") ?: 120.0)
            fx.shadowX = (-cos(angle) * distance).toFloat()
            fx.shadowY = (sin(angle) * distance).toFloat()
            fx.shadowBlur = (sh.num("blur") ?: 5.0).toFloat().coerceIn(0f, 100f)
            fx.shadowOpacity = ((sh.num("Opct") ?: 75.0) / 100.0)
                .toFloat().coerceIn(0f, 1f)
            fx.shadowColor = descriptorColor(sh.obj("Clr ")) ?: Color.BLACK
        }
    }
    effectObj("IrSh", "innerShadowMulti")?.let { sh ->
        if (sh.flag("enab")) {
            any = true
            fx.innerShadowOn = true
            fx.innerShadowBlur = (sh.num("blur") ?: 5.0).toFloat().coerceIn(0f, 250f)
            fx.innerShadowColor = descriptorColor(sh.obj("Clr "))
                ?: Color.BLACK
            fx.innerShadowOpacity = ((sh.num("Opct") ?: 75.0) / 100.0)
                .toFloat().coerceIn(0f, 1f)
            val distance = (sh.num("Dstn") ?: 5.0).toFloat()
            val angle = Math.toRadians(sh.num("lagl") ?: 120.0)
            fx.innerShadowX = (-cos(angle) * distance).toFloat()
            fx.innerShadowY = (sin(angle) * distance).toFloat()
            fx.innerShadowBlend = descriptorBlendKind(sh["Md  "] as? String)
            fx.innerShadowChoke = ((sh.num("Ckmt") ?: 0.0) / 100.0)
                .toFloat().coerceIn(0f, 1f)
        }
    }
    desc.obj("OrGl")?.let { glow ->
        if (glow.flag("enab")) {
            any = true
            fx.outerGlowOn = true
            fx.glowSize = (glow.num("blur") ?: 10.0).toFloat().coerceIn(1f, 250f)
            fx.glowColor = descriptorColor(glow.obj("Clr ")) ?: fx.glowColor
            fx.outerGlowOpacity = ((glow.num("Opct") ?: 75.0) / 100.0)
                .toFloat().coerceIn(0f, 1f)
            fx.outerGlowBlend = descriptorBlendKind(glow["Md  "] as? String)
            fx.outerGlowChoke = ((glow.num("Ckmt") ?: 0.0) / 100.0)
                .toFloat().coerceIn(0f, 1f)
        }
    }
    desc.obj("IrGl")?.let { glow ->
        if (glow.flag("enab")) {
            any = true
            fx.innerGlowOn = true
            fx.innerGlowColor = descriptorColor(glow.obj("Clr ")) ?: 0
            fx.innerGlowOpacity = ((glow.num("Opct") ?: 75.0) / 100.0)
                .toFloat().coerceIn(0f, 1f)
            fx.innerGlowSize = (glow.num("blur") ?: 10.0).toFloat()
                .coerceIn(0f, 250f)
            fx.innerGlowChoke = ((glow.num("Ckmt") ?: 0.0) / 100.0)
                .toFloat().coerceIn(0f, 1f)
            fx.innerGlowBlend = descriptorBlendKind(glow["Md  "] as? String)
            fx.innerGlowCenter = (glow["glwS"] as? String) == "SrcC"
        }
    }
    desc.obj("ebbl")?.let { bevel ->
        if (bevel.flag("enab")) {
            any = true
            fx.bevelOn = true
            fx.bevelSize = (bevel.num("blur") ?: 5.0).toFloat().coerceIn(1f, 40f)
            fx.bevelHighlightColor = descriptorColor(bevel.obj("hglC"))
                ?: Color.WHITE
            fx.bevelHighlightOpacity = ((bevel.num("hglO") ?: 75.0) / 100.0)
                .toFloat().coerceIn(0f, 1f)
            fx.bevelHighlightBlend = descriptorBlendKind(
                bevel["hglM"] as? String
            )
            fx.bevelShadowColor = descriptorColor(bevel.obj("sdwC"))
                ?: Color.BLACK
            fx.bevelShadowOpacity = ((bevel.num("sdwO") ?: 75.0) / 100.0)
                .toFloat().coerceIn(0f, 1f)
            fx.bevelShadowBlend = descriptorBlendKind(
                bevel["sdwM"] as? String
            )
            fx.bevelAngle = (bevel.num("lagl") ?: 120.0).toFloat()
            fx.bevelStyle = when (bevel["bvlS"] as? String) {
                "OtrB" -> 0
                "Embs" -> 2
                "PlEb" -> 3
                else -> 1
            }
            fx.bevelTechnique = when (bevel["bvlT"] as? String) {
                "ChBL" -> 1
                "ChSL" -> 2
                else -> 0
            }
            fx.bevelDepth = (bevel.num("srgR") ?: 100.0).toFloat()
                .coerceIn(0f, 1000f)
            fx.bevelDirection =
                if ((bevel["bvlD"] as? String) == "Out ") 1 else 0
            fx.bevelSoften = (bevel.num("sftn") ?: 0.0).toFloat()
                .coerceIn(0f, 50f)
            fx.bevelAltitude = (bevel.num("Lald") ?: 30.0).toFloat()
                .coerceIn(0f, 90f)
            fx.bevelSize = (bevel.num("blur") ?: 5.0).toFloat()
                .coerceIn(1f, 100f)
        }
    }
    effectObj("SoFi", "solidFillMulti")?.let { overlay ->
        if (overlay.flag("enab")) {
            any = true
            fx.colorOverlayOn = true
            fx.overlayColor = descriptorColor(overlay.obj("Clr ")) ?: fx.overlayColor
            fx.overlayOpacity = ((overlay.num("Opct") ?: 100.0) / 100.0)
                .toFloat().coerceIn(0f, 1f)
            fx.overlayBlend = descriptorBlendKind(overlay["Md  "] as? String)
        }
    }
    effectObj("GrFl", "gradientFillMulti")?.let { overlay ->
        if (overlay.flag("enab")) {
            val gradient = overlay.obj("Grad")
            val stops = gradient?.list("Clrs").orEmpty().mapNotNull { item ->
                @Suppress("UNCHECKED_CAST")
                val stopMap = item as? Map<String, Any?> ?: return@mapNotNull null
                val color = descriptorColor(stopMap.obj("Clr "))
                    ?: return@mapNotNull null
                val location = ((stopMap.num("Lctn") ?: 0.0) / 4096.0)
                    .toFloat().coerceIn(0f, 1f)
                location to color
            }.sortedBy { it.first }
            if (stops.isNotEmpty()) {
                any = true
                fx.gradientOn = true
                fx.gradientColor = stops.first().second
                fx.gradientColor2 = stops.last().second
                fx.gradientStop0 = stops.first().first
                fx.gradientStop1 = stops.last().first
                fx.gradientOpacity = ((overlay.num("Opct") ?: 100.0) / 100.0)
                    .toFloat().coerceIn(0f, 1f)
                fx.gradientBlend = descriptorBlendKind(
                    overlay["Md  "] as? String
                )
                fx.gradientAngle = (overlay.num("Angl") ?: 90.0).toFloat()
                fx.gradientReverse = overlay.flag("Rvrs", false)
                fx.gradientScale = ((overlay.num("Scl ") ?: 100.0) / 100.0)
                    .toFloat().coerceIn(0.01f, 10f)
                val alphaStops = gradient?.list("Trns").orEmpty()
                    .mapNotNull { item ->
                        @Suppress("UNCHECKED_CAST")
                        val stopMap = item as? Map<String, Any?>
                            ?: return@mapNotNull null
                        val location = ((stopMap.num("Lctn") ?: 0.0) /
                            4096.0).toFloat().coerceIn(0f, 1f)
                        val opacity = ((stopMap.num("Opct") ?: 100.0) /
                            100.0).toFloat().coerceIn(0f, 1f)
                        location to opacity
                    }.sortedBy { it.first }
                if (alphaStops.isNotEmpty()) {
                    fx.gradientAlpha0 = alphaStops.first().second
                    fx.gradientAlpha1 = alphaStops.last().second
                }
            }
        }
    }
    effectObj("FrFX", "frameFXMulti")?.let { stroke ->
        if (stroke.flag("enab")) {
            any = true
            fx.strokeOn = true
            fx.strokeSize = (stroke.num("Sz  ") ?: 3.0).toFloat().coerceIn(1f, 60f)
            fx.strokeColor = descriptorColor(stroke.obj("Clr ")) ?: Color.BLACK
            fx.strokeOpacity = ((stroke.num("Opct") ?: 100.0) / 100.0)
                .toFloat().coerceIn(0f, 1f)
            fx.strokePos = when (stroke["Styl"] as? String) {
                "Inset" -> 0
                "CtrF" -> 1
                else -> 2
            }
        }
    }
    return if (any) fx else null
}

internal val PSD_ADJUSTMENT_KEYS = setOf(
    "brit", "levl", "curv", "hue ", "hue2", "blnc", "nvrt", "post", "thrs",
    "blwh", "grdm", "selc", "vibA", "expA", "phfl", "mixr", "clrL", "CgEd"
)

private fun gradientStopColor(mode: Int, values: IntArray): Int {
    fun u16(index: Int): Int = values.getOrElse(index) { 0 }
    return when (mode) {
        0 -> Color.rgb(
            (u16(0) * 255 + 32767) / 65535,
            (u16(1) * 255 + 32767) / 65535,
            (u16(2) * 255 + 32767) / 65535
        )
        1 -> Color.HSVToColor(
            floatArrayOf(
                u16(0).toFloat(),
                (u16(1) / 100f).coerceIn(0f, 1f),
                (u16(2) / 100f).coerceIn(0f, 1f)
            )
        )
        2 -> {
            val k = u16(3) / 10000f
            Color.rgb(
                ((1f - u16(0) / 10000f) * (1f - k) * 255f).roundToInt(),
                ((1f - u16(1) / 10000f) * (1f - k) * 255f).roundToInt(),
                ((1f - u16(2) / 10000f) * (1f - k) * 255f).roundToInt()
            )
        }
        7 -> labColorToRgb(
            u16(0) / 100.0,
            u16(1).toShort().toDouble(),
            u16(2).toShort().toDouble()
        )
        8 -> {
            val v = ((10000 - u16(0).coerceIn(0, 10000)) * 255 / 10000)
            Color.rgb(v, v, v)
        }
        else -> Color.rgb(
            (u16(0) * 255 + 32767) / 65535,
            (u16(1) * 255 + 32767) / 65535,
            (u16(2) * 255 + 32767) / 65535
        )
    }
}

internal fun parseAdjustment(
    key: String, data: ByteArray, start: Int, end: Int
): Pair<AdjustmentKind, List<Float>>? {
    fun reader() = DescriptorReader(data, start, end)
    return try {
        when (key) {
            "nvrt" -> AdjustmentKind.INVERT to listOf(0f, 0f, 0f)
            "CgEd" -> {
                var desc = parseDescriptor(data, start, end)
                if (desc == null && end - start > 4) {
                    desc = parseDescriptor(data, start + 4, end)
                }
                if (desc == null) {
                    null
                } else {
                    AdjustmentKind.BRIGHTNESS_CONTRAST to listOf(
                        ((desc.num("Brgh") ?: 0.0) / 150.0).toFloat(),
                        ((desc.num("Cntr") ?: 0.0) / 100.0).toFloat(),
                        0f
                    )
                }
            }
            "brit" -> {
                val r = reader()
                val brightness = r.i16() / 150f
                val contrast = r.i16() / 100f
                AdjustmentKind.BRIGHTNESS_CONTRAST to
                    listOf(brightness, contrast, 0f)
            }
            "levl" -> {
                val r = reader()
                r.u16()
                val records = List(29) {
                    val inputFloor = r.u16() / 255f
                    val inputCeiling = r.u16() / 255f
                    val outputFloor = r.u16() / 255f
                    val outputCeiling = r.u16() / 255f
                    val gamma = r.u16() / 100f
                    floatArrayOf(
                        inputFloor, inputCeiling, gamma,
                        outputFloor, outputCeiling
                    )
                }
                val params = mutableListOf<Float>()
                for (recordIndex in listOf(0, 1, 2, 3)) {
                    val record = records[recordIndex]
                    params.add(record[0])
                    params.add(if (record[1] > 0f) record[1] else 1f)
                    params.add(
                        if (record[2] > 0f) record[2] else 1f
                    )
                    params.add(record[3])
                    params.add(if (record[4] > 0f || record[3] > 0f) {
                        record[4]
                    } else 1f)
                }
                AdjustmentKind.LEVELS to params
            }
            "curv" -> {
                val r = reader()
                val isMap = r.u8() != 0
                val version = r.u16()
                val countMap = r.u32().toInt()
                val count = if (version == 1) {
                    Integer.bitCount(countMap)
                } else countMap
                if (count !in 1..32) {
                    null
                } else {
                    val channelLuts = mutableListOf<IntArray>()
                    val channelIndices = if (version == 1) {
                        (0..30).filter { countMap and (1 shl it) != 0 }
                    } else {
                        (0 until count).toList()
                    }
                    repeat(count) {
                        if (isMap) {
                            channelLuts.add(IntArray(256) { r.u8() })
                        } else {
                            val pointCount = r.u16().coerceIn(0, 64)
                            val points = List(pointCount) {
                                val output = r.u16()
                                val input = r.u16()
                                input to output
                            }.sortedBy { it.first }
                            val lut = IntArray(256) { v ->
                                when {
                                    points.isEmpty() -> v
                                    v <= points.first().first ->
                                        points.first().second
                                    v >= points.last().first ->
                                        points.last().second
                                    else -> {
                                        var result = v
                                        for (i in 1 until points.size) {
                                            if (v <= points[i].first) {
                                                val (x0, y0) = points[i - 1]
                                                val (x1, y1) = points[i]
                                                val f = if (x1 > x0) {
                                                    (v - x0).toFloat() / (x1 - x0)
                                                } else 0f
                                                result = (y0 + (y1 - y0) * f)
                                                    .roundToInt()
                                                break
                                            }
                                        }
                                        result
                                    }
                                }.coerceIn(0, 255)
                            }
                            channelLuts.add(lut)
                        }
                    }
                    val identity = IntArray(256) { it }
                    val params = mutableListOf<Float>()
                    for (channel in 0 until 4) {
                        val lutIndex = channelIndices.indexOf(channel)
                        val lut = if (lutIndex >= 0) {
                            channelLuts.getOrElse(lutIndex) { identity }
                        } else identity
                        for (i in 0..16) {
                            params.add(lut[minOf(255, i * 16)] / 255f)
                        }
                    }
                    AdjustmentKind.CURVES to params
                }
            }
            "hue ", "hue2" -> {
                val r = reader()
                r.u16()
                val colorize = r.u8() != 0
                r.skip(1)
                val colorizeHue = r.i16()
                val colorizeSat = r.i16()
                val colorizeLight = r.i16()
                val masterHue = r.i16()
                val masterSat = r.i16()
                val masterLight = r.i16()
                val params = mutableListOf(
                    masterHue / 180f,
                    masterSat / 100f,
                    masterLight / 100f,
                    if (colorize) 1f else 0f,
                    colorizeHue / 180f,
                    colorizeSat / 100f,
                    colorizeLight / 100f,
                    6f
                )
                repeat(6) {
                    val a = r.i16(); val b = r.i16()
                    val c = r.i16(); val d = r.i16()
                    val hue = r.i16(); val sat = r.i16(); val light = r.i16()
                    params.addAll(
                        listOf(
                            a.toFloat(), b.toFloat(), c.toFloat(), d.toFloat(),
                            hue / 180f, sat / 100f, light / 100f
                        )
                    )
                }
                AdjustmentKind.HUE_SATURATION to params
            }
            "blnc" -> {
                val r = reader()
                val values = List(9) { r.i16() / 100f }
                val preserve = if (r.pos < end) r.u8() else 0
                AdjustmentKind.COLOR_BALANCE to
                    (values + if (preserve != 0) 1f else 0f)
            }
            "post" -> {
                val r = reader()
                AdjustmentKind.POSTERIZE to listOf(r.u16().toFloat(), 0f, 0f)
            }
            "thrs" -> {
                val r = reader()
                AdjustmentKind.THRESHOLD to listOf(r.u16() / 255f, 0f, 0f)
            }
            "blwh" -> {
                val desc = parseDescriptor(data, start, end)
                if (desc == null) {
                    AdjustmentKind.BLACK_WHITE to listOf(0f, 0f, 0f)
                } else {
                    val weights = listOf(
                        "Rd  ", "Yllw", "Grn ", "Cyn ", "Bl  ", "Mgnt"
                    ).map { ((desc.num(it) ?: 0.0) / 100.0).toFloat() }
                    val tintOn = desc.flag("useTint", false)
                    val tint = descriptorColor(desc.obj("TintColor"))
                        ?: Color.rgb(214, 177, 140)
                    AdjustmentKind.BLACK_WHITE to (weights + listOf(
                        if (tintOn) 1f else 0f,
                        Color.red(tint) / 255f,
                        Color.green(tint) / 255f,
                        Color.blue(tint) / 255f
                    ))
                }
            }
            "selc" -> {
                val r = reader()
                r.u16()
                val method = r.u16()
                val values = List(40) { r.i16() / 100f }.drop(4)
                AdjustmentKind.SELECTIVE_COLOR to
                    (listOf(method.toFloat()) + values)
            }
            "vibA" -> {
                val desc = parseDescriptor(data, start, end)
                val vibrance = desc?.num("vibrance") ?: 0.0
                val saturation = desc?.num("Strt") ?: 0.0
                AdjustmentKind.VIBRANCE to listOf(
                    (vibrance / 100.0).toFloat(),
                    (saturation / 100.0).toFloat(),
                    0f
                )
            }
            "expA" -> {
                val r = reader()
                val version = r.u16()
                if (version == 0 || end - start < 14) {
                    val desc = parseDescriptor(data, start, end)
                    AdjustmentKind.EXPOSURE to listOf(
                        (desc?.num("Exps") ?: 0.0).toFloat(),
                        (desc?.num("Ofst") ?: 0.0).toFloat(),
                        (desc?.num("gammaCorrection") ?: 1.0).toFloat()
                    )
                } else {
                    fun f32(): Float {
                        val bits = r.u32().toInt()
                        return Float.fromBits(bits)
                    }
                    AdjustmentKind.EXPOSURE to listOf(f32(), f32(), f32())
                }
            }
            "mixr" -> {
                val r = reader()
                r.u16()
                val monochrome = r.u16() != 0
                val outputs = List(4) { List(5) { r.i16() / 100f } }
                val params = mutableListOf<Float>()
                for (channel in 0 until 3) {
                    val output = outputs[channel]
                    params.add(output[0])
                    params.add(output[1])
                    params.add(output[2])
                    params.add(output[4])
                }
                params.add(if (monochrome) 1f else 0f)
                params.add(outputs[3][0])
                params.add(outputs[3][1])
                params.add(outputs[3][2])
                params.add(outputs[3][4])
                AdjustmentKind.CHANNEL_MIXER to params
            }
            "phfl" -> {
                val firstWord = if (end - start >= 4) {
                    DescriptorReader(data, start, end).u32()
                } else 0L
                if (firstWord == 16L) {
                    val desc = parseDescriptor(data, start, end)
                    val color = descriptorColor(desc?.obj("Clr "))
                        ?: Color.rgb(255, 183, 89)
                    AdjustmentKind.PHOTO_FILTER to listOf(
                        Color.red(color) / 255f,
                        Color.green(color) / 255f,
                        Color.blue(color) / 255f,
                        ((desc?.num("Dnst") ?: 25.0) / 100.0).toFloat(),
                        if (desc?.flag("PrsL", true) != false) 1f else 0f
                    )
                } else {
                    val r = reader()
                    val version = r.u16()
                    val color = when (version) {
                        3 -> {
                            val x = r.u32() / 65536.0
                            val y = r.u32() / 65536.0
                            val z = r.u32() / 65536.0
                            xyzToRgb(x, y, z)
                        }
                        2 -> {
                            val space = r.u16()
                            val components = IntArray(4) { r.u16() }
                            gradientStopColor(space, components)
                        }
                        else -> Color.rgb(255, 183, 89)
                    }
                    val density = r.u32() / 100f
                    val preserve = if (r.pos < end) r.u8() else 1
                    AdjustmentKind.PHOTO_FILTER to listOf(
                        Color.red(color) / 255f,
                        Color.green(color) / 255f,
                        Color.blue(color) / 255f,
                        density.coerceIn(0f, 1f),
                        if (preserve != 0) 1f else 0f
                    )
                }
            }
            "grdm" -> {
                val r = reader()
                val version = r.u16()
                val reversed = r.u8() != 0
                r.u8()
                if (version == 3) r.skip(4)
                r.unicodeString()
                val colorCount = r.u16().coerceIn(0, 64)
                val colorStops = List(colorCount) {
                    val location = r.u32() / 4096f
                    r.u32()
                    val mode = r.u16()
                    val components = IntArray(4) { r.u16() }
                    r.skip(2)
                    location.coerceIn(0f, 1f) to
                        gradientStopColor(mode, components)
                }
                val transparencyCount = if (r.pos + 2 <= end) {
                    r.u16().coerceIn(0, 64)
                } else 0
                val alphaStops = List(transparencyCount) {
                    val location = r.u32() / 4096f
                    r.u32()
                    val opacity = r.u16()
                    location.coerceIn(0f, 1f) to
                        (opacity / 255f).coerceIn(0f, 1f)
                }
                if (colorStops.isEmpty()) {
                    null
                } else {
                    fun alphaAt(t: Float): Float {
                        if (alphaStops.isEmpty()) return 1f
                        val sorted = alphaStops.sortedBy { it.first }
                        if (t <= sorted.first().first) {
                            return sorted.first().second
                        }
                        if (t >= sorted.last().first) {
                            return sorted.last().second
                        }
                        for (i in 1 until sorted.size) {
                            if (t <= sorted[i].first) {
                                val (p0, a0) = sorted[i - 1]
                                val (p1, a1) = sorted[i]
                                val f = if (p1 > p0) {
                                    (t - p0) / (p1 - p0)
                                } else 0f
                                return a0 + (a1 - a0) * f
                            }
                        }
                        return 1f
                    }
                    val params = mutableListOf(
                        if (reversed) 1f else 0f,
                        colorStops.size.toFloat()
                    )
                    colorStops.sortedBy { it.first }.forEach { (pos, color) ->
                        params.add(pos)
                        params.add(Color.red(color) / 255f)
                        params.add(Color.green(color) / 255f)
                        params.add(Color.blue(color) / 255f)
                        params.add(alphaAt(pos))
                    }
                    AdjustmentKind.GRADIENT_MAP to params
                }
            }
            "clrL" -> {
                var desc = if (end - start > 6) {
                    parseDescriptor(data, start + 2, end)
                } else null
                if (desc == null) desc = parseDescriptor(data, start, end)
                val lutBytes = desc?.get("LUT3DFileData") as? ByteArray
                val lut = lutBytes?.let { parseColorLookupLut(it) }
                if (lut == null) {
                    null
                } else {
                    AdjustmentKind.COLOR_LOOKUP to lut
                }
            }
            else -> null
        }
    } catch (_: Throwable) {
        null
    }
}

// Retorna [tamanho, r,g,b, r,g,b, ...] com vermelho variando mais rápido,
// reduzido para no máximo 17 pontos por eixo.
internal fun parseColorLookupLut(bytes: ByteArray): List<Float>? {
    return try {
        val text = decodeLutText(bytes) ?: return null
        val trimmed = text.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        when {
            trimmed.contains("LUT_3D_SIZE") -> parseCubeLut(trimmed)
            trimmed.startsWith("<") && trimmed.contains("<size>") ->
                parseLookLut(trimmed)
            else -> parse3dlLut(trimmed)
        }
    } catch (_: Throwable) {
        null
    }
}

private fun decodeLutText(bytes: ByteArray): String? {
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() &&
        bytes[1] == 0xFE.toByte()
    ) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() &&
        bytes[1] == 0xFF.toByte()
    ) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    }
    val sample = bytes.take(512)
    if (sample.any { it == 0.toByte() }) return null
    return String(bytes, Charsets.UTF_8)
}

private fun downsampleLut(
    size: Int,
    value: (Int, Int, Int, Int) -> Float
): List<Float> {
    val outSize = minOf(size, 17)
    val params = mutableListOf(outSize.toFloat())
    for (b in 0 until outSize) {
        val sb = if (outSize == 1) 0 else
            (b.toFloat() * (size - 1) / (outSize - 1)).roundToInt()
        for (g in 0 until outSize) {
            val sg = if (outSize == 1) 0 else
                (g.toFloat() * (size - 1) / (outSize - 1)).roundToInt()
            for (r in 0 until outSize) {
                val sr = if (outSize == 1) 0 else
                    (r.toFloat() * (size - 1) / (outSize - 1)).roundToInt()
                for (channel in 0..2) {
                    val v = value(sr, sg, sb, channel)
                    params.add(
                        if (v.isFinite()) v.coerceIn(0f, 1f) else 0f
                    )
                }
            }
        }
    }
    return params
}

private fun parseCubeLut(text: String): List<Float>? {
    var size = 0
    val values = mutableListOf<Float>()
    for (line in text.lineSequence()) {
        val clean = line.substringBefore('#').trim()
        if (clean.isEmpty()) continue
        val parts = clean.split(Regex("\\s+"))
        when {
            parts[0].equals("LUT_3D_SIZE", true) ->
                size = parts.getOrNull(1)?.toIntOrNull() ?: 0
            parts[0].equals("LUT_1D_SIZE", true) -> Unit
            parts.size >= 3 -> {
                val nums = parts.take(3).map { it.toFloatOrNull() }
                if (nums.all { it != null }) {
                    values.addAll(nums.filterNotNull())
                }
            }
        }
    }
    if (size < 2 || size > 64 || values.size < size * size * size * 3) {
        return null
    }
    return downsampleLut(size) { r, g, b, channel ->
        values[((b * size + g) * size + r) * 3 + channel]
    }
}

private fun parse3dlLut(text: String): List<Float>? {
    val lines = text.lineSequence().map { it.trim() }
        .filter {
            it.isNotEmpty() && !it.startsWith("#") &&
                !it.startsWith("3DMESH", true) &&
                !it.startsWith("Mesh", true)
        }.toList()
    if (lines.isEmpty()) return null
    val mesh = lines.first().split(Regex("\\s+"))
        .mapNotNull { it.toIntOrNull() }
    if (mesh.size < 2) return null
    val size = mesh.size
    if (size < 2 || size > 64) return null
    val raw = mutableListOf<Float>()
    for (line in lines.drop(1)) {
        val parts = line.split(Regex("\\s+"))
        if (parts.size < 3) continue
        val nums = parts.take(3).map { it.toFloatOrNull() }
        if (nums.all { it != null }) {
            raw.addAll(nums.filterNotNull())
        }
        if (raw.size >= size * size * size * 3) break
    }
    val dataMax = raw.maxOrNull() ?: 0f
    val maxValue = when {
        dataMax <= 1f -> 1f
        dataMax <= 255f -> 255f
        dataMax <= 1023f -> 1023f
        dataMax <= 4095f -> 4095f
        else -> 65535f
    }
    val values = raw.map { it / maxValue }
    if (values.size < size * size * size * 3) return null
    // No 3DL o azul varia mais rápido.
    return downsampleLut(size) { r, g, b, channel ->
        values[((r * size + g) * size + b) * 3 + channel]
    }
}

private fun parseLookLut(text: String): List<Float>? {
    val size = Regex("<size>\\s*(\\d+)\\s*</size>")
        .find(text)?.groupValues?.get(1)?.toIntOrNull() ?: return null
    if (size < 2 || size > 64) return null
    val hex = Regex("<data>([0-9a-fA-F\\s]+)</data>")
        .find(text)?.groupValues?.get(1)
        ?.replace(Regex("\\s+"), "") ?: return null
    val count = size * size * size * 3
    if (hex.length < count * 8) return null
    val values = FloatArray(count)
    for (i in 0 until count) {
        var bits = 0
        for (k in 0 until 4) {
            val byte = hex.substring(i * 8 + k * 2, i * 8 + k * 2 + 2)
                .toInt(16)
            bits = bits or (byte shl (k * 8))
        }
        values[i] = Float.fromBits(bits)
    }
    return downsampleLut(size) { r, g, b, channel ->
        values[((b * size + g) * size + r) * 3 + channel]
    }
}
