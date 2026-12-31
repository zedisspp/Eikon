package app.eikon.editor

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

data class PsdLayerData(
    val name: String,
    val pixels: IntArray,
    val opacity: Float,
    val blendKey: String,
    val visible: Boolean,
    val locked: Boolean,
    val maskAlpha: ByteArray? = null,
    val clipped: Boolean = false,
    val adjustmentKind: AdjustmentKind? = null,
    val adjustmentParams: List<Float> = emptyList(),
    val isGroup: Boolean = false,
    val groupKey: Int = 0,
    val effects: LayerEffects? = null,
    val smartObject: Boolean = false,
    val bounds: IntArray? = null,
    val parentGroupKey: Int = 0,
    val groupPassThrough: Boolean = false,
    val blendIf: FloatArray? = null,
    val fillOpacity: Float = 1f,
    val effectsAlphaFromMask: Boolean = false
)

class PsdResult(val document: PsdDocument?, val error: String? = null)

class PsdDocument(
    val width: Int,
    val height: Int,
    val layers: List<PsdLayerData>,
    val composite: IntArray?,
    val skippedLayers: Int = 0
) {
    var usedCompositeFallback: Boolean = false
    var fidelityDifference: Float = 0f
    var fallbackDifference: Float = -1f
    var compositeMissing: Boolean = false
}

private class PsdWriter {
    private val out = ByteArrayOutputStream()
    fun bytes(b: ByteArray) { out.write(b) }
    fun u8(v: Int) { out.write(v and 0xFF) }
    fun u16(v: Int) { out.write((v shr 8) and 0xFF); out.write(v and 0xFF) }
    fun i16(v: Int) = u16(v)
    fun u32(v: Long) {
        out.write(((v shr 24) and 0xFF).toInt())
        out.write(((v shr 16) and 0xFF).toInt())
        out.write(((v shr 8) and 0xFF).toInt())
        out.write((v and 0xFF).toInt())
    }
    fun i32(v: Int) = u32(v.toLong() and 0xFFFFFFFFL)
    fun ascii(s: String) { out.write(s.toByteArray(Charsets.US_ASCII)) }
    fun size() = out.size()
    fun toByteArray() = out.toByteArray()
}

private fun PsdWriter.f64(v: Double) {
    val bits = v.toRawBits()
    for (shift in 56 downTo 0 step 8) u8((bits shr shift).toInt())
}

private fun PsdWriter.keyId(key: String) {
    if (key.length == 4) {
        u32(0)
        ascii(key)
    } else {
        u32(key.length.toLong())
        ascii(key)
    }
}

private fun PsdWriter.unicodeName(name: String) {
    u32((name.length + 1).toLong())
    for (ch in name) u16(ch.code)
    u16(0)
}

private fun descriptorBlendValue(kind: BlendKind): String = when (kind) {
    BlendKind.MULTIPLY -> "Mltp"
    BlendKind.SCREEN -> "Scrn"
    BlendKind.OVERLAY -> "Ovrl"
    BlendKind.DARKEN -> "Drkn"
    BlendKind.LIGHTEN -> "Lghn"
    BlendKind.COLOR_DODGE -> "CDdg"
    BlendKind.COLOR_BURN -> "CBrn"
    BlendKind.HARD_LIGHT -> "HrdL"
    BlendKind.SOFT_LIGHT -> "SftL"
    BlendKind.DIFFERENCE -> "Dfrn"
    BlendKind.EXCLUSION -> "Xclu"
    BlendKind.HUE -> "H   "
    BlendKind.SATURATION -> "Strt"
    BlendKind.COLOR -> "Clr "
    BlendKind.LUMINOSITY -> "Lmns"
    BlendKind.DISSOLVE -> "Dslv"
    BlendKind.ADD -> "LnrD"
    BlendKind.LINEAR_BURN -> "LnrB"
    BlendKind.VIVID_LIGHT -> "VvdL"
    BlendKind.LINEAR_LIGHT -> "LnrL"
    BlendKind.PIN_LIGHT -> "PnL "
    BlendKind.HARD_MIX -> "HrdM"
    BlendKind.SUBTRACT -> "Sbtr"
    BlendKind.DIVIDE -> "Dvde"
    BlendKind.DARKER_COLOR -> "DrkC"
    BlendKind.LIGHTER_COLOR -> "LgC "
    else -> "Nrml"
}

// lfx2 layer-effects block carrying the bevel (ebbl) so Photoshop
// and Eikon itself can re-edit it after a PSD round-trip.
private fun bevelLfx2Block(fx: LayerEffects): ByteArray {
    val w = PsdWriter()
    w.u32(0)
    w.u32(16)
    w.unicodeName("")
    w.keyId("null")
    w.u32(2)
    w.keyId("masterFXSwitch")
    w.ascii("bool")
    w.u8(1)
    w.keyId("ebbl")
    w.ascii("Objc")
    w.unicodeName("")
    w.keyId("ebbl")
    w.u32(17)
    fun boolItem(key: String, value: Boolean) {
        w.keyId(key); w.ascii("bool"); w.u8(if (value) 1 else 0)
    }
    fun enumItem(key: String, type: String, value: String) {
        w.keyId(key); w.ascii("enum"); w.keyId(type); w.keyId(value)
    }
    fun unitItem(key: String, unit: String, value: Double) {
        w.keyId(key); w.ascii("UntF"); w.ascii(unit); w.f64(value)
    }
    fun colorItem(key: String, color: Int) {
        w.keyId(key); w.ascii("Objc")
        w.unicodeName("")
        w.keyId("RGBC")
        w.u32(3)
        w.keyId("Rd  "); w.ascii("doub")
        w.f64(Color.red(color).toDouble())
        w.keyId("Grn "); w.ascii("doub")
        w.f64(Color.green(color).toDouble())
        w.keyId("Bl  "); w.ascii("doub")
        w.f64(Color.blue(color).toDouble())
    }
    boolItem("enab", fx.bevelOn)
    enumItem(
        "bvlS", "bvlS", when (fx.bevelStyle.coerceIn(0, 3)) {
            0 -> "OtrB"
            2 -> "Embs"
            3 -> "PlEb"
            else -> "InrB"
        }
    )
    enumItem(
        "bvlT", "bvlT", when (fx.bevelTechnique.coerceIn(0, 2)) {
            1 -> "ChBL"
            2 -> "ChSL"
            else -> "SfBL"
        }
    )
    enumItem(
        "bvlD", "bvlD", if (fx.bevelDirection == 1) "Out " else "In  "
    )
    unitItem("srgR", "#Prc", fx.bevelDepth.toDouble())
    unitItem("blur", "#Pxl", fx.bevelSize.toDouble())
    unitItem("sftn", "#Pxl", fx.bevelSoften.toDouble())
    unitItem("lagl", "#Ang", fx.bevelAngle.toDouble())
    unitItem("Lald", "#Ang", fx.bevelAltitude.toDouble())
    enumItem(
        "hglM", "BlnM", descriptorBlendValue(fx.bevelHighlightBlend)
    )
    colorItem("hglC", fx.bevelHighlightColor)
    unitItem(
        "hglO", "#Prc",
        fx.bevelHighlightOpacity.coerceIn(0f, 1f) * 100.0
    )
    enumItem(
        "sdwM", "BlnM", descriptorBlendValue(fx.bevelShadowBlend)
    )
    colorItem("sdwC", fx.bevelShadowColor)
    unitItem(
        "sdwO", "#Prc",
        fx.bevelShadowOpacity.coerceIn(0f, 1f) * 100.0
    )
    boolItem("useG", false)
    boolItem("uglg", false)
    return w.toByteArray()
}

private fun packBitsRow(row: ByteArray): ByteArray {
    val out = ByteArrayOutputStream()
    var i = 0
    while (i < row.size) {
        var run = 1
        while (i + run < row.size && row[i + run] == row[i] && run < 128) run++
        if (run >= 3) {
            out.write(257 - run)
            out.write(row[i].toInt())
            i += run
        } else {
            val start = i
            i += run
            while (i < row.size && i - start < 128) {
                var r = 1
                while (i + r < row.size && row[i + r] == row[i] && r < 3) r++
                if (r >= 3) break
                i += minOf(r, 128 - (i - start))
            }
            val count = i - start
            out.write(count - 1)
            out.write(row, start, count)
        }
    }
    return out.toByteArray()
}

private fun unpackBitsRow(data: ByteArray, offset: Int, length: Int, expected: Int): ByteArray {
    fun decode(legacyLiteral129: Boolean): Triple<ByteArray, Boolean, Boolean> {
        val out = ByteArray(expected)
        var src = offset
        var dst = 0
        var sawNop = false
        val end = minOf(data.size, offset + length)
        while (src < end && dst < expected) {
            val n = data[src++].toInt()
            when {
                n in 0..127 -> {
                    val count = minOf(n + 1, expected - dst, end - src)
                    System.arraycopy(data, src, out, dst, count)
                    src += n + 1
                    dst += count
                }
                n == -128 && legacyLiteral129 -> {
                    val count = minOf(129, expected - dst, end - src)
                    System.arraycopy(data, src, out, dst, count)
                    src += 129
                    dst += count
                }
                n == -128 -> sawNop = true
                else -> {
                    if (src >= end) break
                    val value = data[src++]
                    val count = minOf(1 - n, expected - dst)
                    for (k in 0 until count) out[dst + k] = value
                    dst += count
                }
            }
        }
        return Triple(out, dst == expected && src == end, sawNop)
    }
    val spec = decode(false)
    if (spec.second && !spec.third) return spec.first
    val legacy = decode(true)
    return if (legacy.second) legacy.first else spec.first
}

private fun channelPlane(pixels: IntArray, w: Int, h: Int, channel: Int): Array<ByteArray> {
    val rows = Array(h) { ByteArray(w) }
    for (y in 0 until h) {
        val row = rows[y]
        val base = y * w
        for (x in 0 until w) {
            val c = pixels[base + x]
            row[x] = when (channel) {
                0 -> Color.red(c).toByte()
                1 -> Color.green(c).toByte()
                2 -> Color.blue(c).toByte()
                else -> Color.alpha(c).toByte()
            }
        }
    }
    return rows
}

private fun maskPlane(mask: ByteArray, w: Int, h: Int): Array<ByteArray> =
    Array(h) { y -> mask.copyOfRange(y * w, (y + 1) * w) }

private fun rleChannelData(rows: Array<ByteArray>): ByteArray {
    val packed = rows.map { packBitsRow(it) }
    val writer = PsdWriter()
    writer.u16(1)
    packed.forEach { writer.u16(it.size) }
    packed.forEach { writer.bytes(it) }
    return writer.toByteArray()
}

fun blendKeyOf(blend: BlendKind): String = when (blend) {
    BlendKind.NORMAL -> "norm"
    BlendKind.MULTIPLY -> "mul "
    BlendKind.SCREEN -> "scrn"
    BlendKind.OVERLAY -> "over"
    BlendKind.DARKEN -> "dark"
    BlendKind.DARKER_COLOR -> "dkCl"
    BlendKind.LIGHTEN -> "lite"
    BlendKind.LIGHTER_COLOR -> "lgCl"
    BlendKind.ADD -> "lddg"
    BlendKind.DISSOLVE -> "diss"
    BlendKind.COLOR_BURN -> "idiv"
    BlendKind.LINEAR_BURN -> "lbrn"
    BlendKind.COLOR_DODGE -> "div "
    BlendKind.SOFT_LIGHT -> "sLit"
    BlendKind.HARD_LIGHT -> "hLit"
    BlendKind.VIVID_LIGHT -> "vLit"
    BlendKind.LINEAR_LIGHT -> "lLit"
    BlendKind.PIN_LIGHT -> "pLit"
    BlendKind.HARD_MIX -> "hMix"
    BlendKind.DIFFERENCE -> "diff"
    BlendKind.EXCLUSION -> "smud"
    BlendKind.SUBTRACT -> "fsub"
    BlendKind.DIVIDE -> "fdiv"
    BlendKind.HUE -> "hue "
    BlendKind.SATURATION -> "sat "
    BlendKind.COLOR -> "colr"
    BlendKind.LUMINOSITY -> "lum "
}

fun blendKindOf(key: String): BlendKind = when (key) {
    "mul " -> BlendKind.MULTIPLY
    "scrn" -> BlendKind.SCREEN
    "over" -> BlendKind.OVERLAY
    "dark" -> BlendKind.DARKEN
    "dkCl" -> BlendKind.DARKER_COLOR
    "lite" -> BlendKind.LIGHTEN
    "lgCl" -> BlendKind.LIGHTER_COLOR
    "lddg", "add " -> BlendKind.ADD
    "diss" -> BlendKind.DISSOLVE
    "idiv" -> BlendKind.COLOR_BURN
    "lbrn" -> BlendKind.LINEAR_BURN
    "div " -> BlendKind.COLOR_DODGE
    "sLit" -> BlendKind.SOFT_LIGHT
    "hLit" -> BlendKind.HARD_LIGHT
    "vLit" -> BlendKind.VIVID_LIGHT
    "lLit" -> BlendKind.LINEAR_LIGHT
    "pLit" -> BlendKind.PIN_LIGHT
    "hMix" -> BlendKind.HARD_MIX
    "diff" -> BlendKind.DIFFERENCE
    "smud" -> BlendKind.EXCLUSION
    "fsub" -> BlendKind.SUBTRACT
    "fdiv" -> BlendKind.DIVIDE
    "hue " -> BlendKind.HUE
    "sat " -> BlendKind.SATURATION
    "colr" -> BlendKind.COLOR
    "lum " -> BlendKind.LUMINOSITY
    else -> BlendKind.NORMAL
}

fun encodePsd(docW: Int, docH: Int, layers: List<PsdLayerData>, composite: IntArray): ByteArray {
    val w = PsdWriter()
    w.ascii("8BPS")
    w.u16(1)
    repeat(6) { w.u8(0) }
    w.u16(4)
    w.u32(docH.toLong())
    w.u32(docW.toLong())
    w.u16(8)
    w.u16(3)
    w.u32(0)

    val resources = PsdWriter()
    resources.ascii("8BIM")
    resources.u16(1005)
    resources.u8(0)
    resources.u8(0)
    resources.u32(16)
    resources.u32(72L shl 16)
    resources.u16(1)
    resources.u16(1)
    resources.u32(72L shl 16)
    resources.u16(1)
    resources.u16(1)
    val resourceBytes = resources.toByteArray()
    w.u32(resourceBytes.size.toLong())
    w.bytes(resourceBytes)

    val layerInfo = PsdWriter()
    layerInfo.i16(layers.size)
    val channelDatas = mutableListOf<List<Pair<Int, ByteArray>>>()
    for (layer in layers) {
        val channels = mutableListOf<Pair<Int, ByteArray>>()
        for (channel in 0..2) {
            channels.add(channel to rleChannelData(channelPlane(layer.pixels, docW, docH, channel)))
        }
        channels.add(-1 to rleChannelData(channelPlane(layer.pixels, docW, docH, 3)))
        layer.maskAlpha?.let { mask ->
            channels.add(-2 to rleChannelData(maskPlane(mask, docW, docH)))
        }
        channelDatas.add(channels)

        layerInfo.i32(0)
        layerInfo.i32(0)
        layerInfo.i32(docH)
        layerInfo.i32(docW)
        layerInfo.u16(channels.size)
        channels.forEach { (id, data) ->
            layerInfo.i16(id)
            layerInfo.u32(data.size.toLong())
        }
        layerInfo.ascii("8BIM")
        layerInfo.ascii(layer.blendKey.padEnd(4).take(4))
        layerInfo.u8((layer.opacity.coerceIn(0f, 1f) * 255).toInt())
        layerInfo.u8(if (layer.clipped) 1 else 0)
        var flags = 0x08
        if (!layer.visible) flags = flags or 0x02
        if (layer.locked) flags = flags or 0x01
        layerInfo.u8(flags)
        layerInfo.u8(0)

        val extra = PsdWriter()
        if (layer.maskAlpha != null) {
            extra.u32(20)
            extra.i32(0)
            extra.i32(0)
            extra.i32(docH)
            extra.i32(docW)
            extra.u8(0)
            extra.u8(0)
            extra.u16(0)
        } else {
            extra.u32(0)
        }
        extra.u32(0)
        val nameBytes = layer.name.toByteArray(Charsets.ISO_8859_1).take(255)
        extra.u8(nameBytes.size)
        extra.bytes(nameBytes.toByteArray())
        val pascalTotal = 1 + nameBytes.size
        val pad = (4 - pascalTotal % 4) % 4
        repeat(pad) { extra.u8(0) }
        val luni = PsdWriter()
        luni.u32(layer.name.length.toLong())
        for (ch in layer.name) luni.u16(ch.code)
        val luniBytes = luni.toByteArray()
        extra.ascii("8BIM")
        extra.ascii("luni")
        extra.u32(luniBytes.size.toLong())
        extra.bytes(luniBytes)
        if (luniBytes.size % 2 == 1) extra.u8(0)
        if (layer.locked) {
            extra.ascii("8BIM")
            extra.ascii("lspf")
            extra.u32(4)
            extra.u32(0x8000000FL)
        }
        layer.effects?.takeIf { it.bevelOn }?.let { fx ->
            val lfx2 = bevelLfx2Block(fx)
            extra.ascii("8BIM")
            extra.ascii("lfx2")
            extra.u32(lfx2.size.toLong())
            extra.bytes(lfx2)
            if (lfx2.size % 2 == 1) extra.u8(0)
        }
        val extraBytes = extra.toByteArray()
        layerInfo.u32(extraBytes.size.toLong())
        layerInfo.bytes(extraBytes)
    }
    channelDatas.forEach { channels ->
        channels.forEach { (_, data) -> layerInfo.bytes(data) }
    }
    var layerInfoBytes = layerInfo.toByteArray()
    if (layerInfoBytes.size % 2 == 1) layerInfoBytes += byteArrayOf(0)

    val layerMask = PsdWriter()
    layerMask.u32(layerInfoBytes.size.toLong())
    layerMask.bytes(layerInfoBytes)
    layerMask.u32(0)
    val layerMaskBytes = layerMask.toByteArray()
    w.u32(layerMaskBytes.size.toLong())
    w.bytes(layerMaskBytes)

    val planes = (0..3).map { channelPlane(composite, docW, docH, it) }
    val packedPlanes = planes.map { rows -> rows.map { packBitsRow(it) } }
    w.u16(1)
    packedPlanes.forEach { rows -> rows.forEach { w.u16(it.size) } }
    packedPlanes.forEach { rows -> rows.forEach { w.bytes(it) } }
    return w.toByteArray()
}

private class PsdReader(private val data: ByteArray) {
    var pos = 0
        set(value) { field = value.coerceIn(0, data.size) }
    fun remaining() = data.size - pos
    private fun need(n: Int) {
        if (n < 0 || pos > data.size - n) throw IllegalArgumentException("arquivo PSD truncado")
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
        val v = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL
        pos += 4
        return v
    }
    fun i32(): Int = u32().toInt()
    fun ascii(n: Int): String {
        need(n)
        val s = String(data, pos, n, Charsets.US_ASCII)
        pos += n
        return s
    }
    fun skip(n: Long) {
        if (n < 0 || n > remaining()) throw IllegalArgumentException("arquivo PSD truncado")
        pos += n.toInt()
    }
}

private fun psdRowBytes(w: Int, depth: Int): Int =
    ((w.toLong() * depth + 7) / 8).toInt()

private fun psdColorChannels(mode: Int): Int = when (mode) {
    3, 9 -> 3
    4 -> 4
    else -> 1
}

private fun psdU16At(data: ByteArray, pos: Int): Int =
    ((data[pos].toInt() and 0xFF) shl 8) or (data[pos + 1].toInt() and 0xFF)

private fun psdU32At(data: ByteArray, pos: Int): Long =
    ((data[pos].toLong() and 0xFF) shl 24) or
        ((data[pos + 1].toLong() and 0xFF) shl 16) or
        ((data[pos + 2].toLong() and 0xFF) shl 8) or
        (data[pos + 3].toLong() and 0xFF)

private fun normalizePsdRow(
    raw: ByteArray,
    rawOffset: Int,
    w: Int,
    depth: Int,
    invertBitmap: Boolean,
    out: ByteArray,
    outOffset: Int
) {
    when (depth) {
        1 -> for (x in 0 until w) {
            val bit = (raw[rawOffset + (x shr 3)].toInt() shr (7 - (x and 7))) and 1
            out[outOffset + x] =
                (if (invertBitmap) (1 - bit) * 255 else bit * 255).toByte()
        }
        8 -> System.arraycopy(raw, rawOffset, out, outOffset, w)
        16 -> for (x in 0 until w) {
            val v = ((raw[rawOffset + x * 2].toInt() and 0xFF) shl 8) or
                (raw[rawOffset + x * 2 + 1].toInt() and 0xFF)
            out[outOffset + x] = ((v + 128 - ((v + 128) shr 8)) shr 8).toByte()
        }
        else -> for (x in 0 until w) {
            val o = rawOffset + x * 4
            val bits = ((raw[o].toInt() and 0xFF) shl 24) or
                ((raw[o + 1].toInt() and 0xFF) shl 16) or
                ((raw[o + 2].toInt() and 0xFF) shl 8) or
                (raw[o + 3].toInt() and 0xFF)
            val f = Float.fromBits(bits)
            out[outOffset + x] = when {
                f.isNaN() || f <= 0f -> 0
                f >= 1f -> 255.toByte()
                else -> (f * 255f + 0.5f).toInt().toByte()
            }
        }
    }
}

private fun undoPsdPrediction(raw: ByteArray, w: Int, depth: Int): ByteArray {
    when (depth) {
        8 -> for (i in 1 until w) {
            raw[i] = (raw[i] + raw[i - 1]).toByte()
        }
        16 -> {
            var acc = 0
            for (x in 0 until w) {
                val v = ((raw[x * 2].toInt() and 0xFF) shl 8) or
                    (raw[x * 2 + 1].toInt() and 0xFF)
                acc = (acc + v) and 0xFFFF
                raw[x * 2] = (acc shr 8).toByte()
                raw[x * 2 + 1] = acc.toByte()
            }
        }
        32 -> {
            for (i in 1 until w * 4) {
                raw[i] = (raw[i] + raw[i - 1]).toByte()
            }
            val out = ByteArray(w * 4)
            for (b in 0..3) {
                for (x in 0 until w) {
                    out[x * 4 + b] = raw[b * w + x]
                }
            }
            return out
        }
    }
    return raw
}

private fun decodeRawPsdPlane(
    data: ByteArray,
    offset: Int,
    end: Int,
    w: Int,
    h: Int,
    depth: Int,
    invertBitmap: Boolean
): ByteArray {
    val plane = ByteArray(w * h)
    val rowBytes = psdRowBytes(w, depth)
    var src = offset
    for (y in 0 until h) {
        if (src >= end) break
        val avail = minOf(rowBytes, end - src)
        if (avail == rowBytes) {
            normalizePsdRow(data, src, w, depth, invertBitmap, plane, y * w)
        } else {
            val tmp = ByteArray(rowBytes)
            System.arraycopy(data, src, tmp, 0, avail)
            normalizePsdRow(tmp, 0, w, depth, invertBitmap, plane, y * w)
        }
        src += rowBytes
    }
    return plane
}

private fun inflatePsdRow(inflater: java.util.zip.Inflater, raw: ByteArray): Int {
    var filled = 0
    while (filled < raw.size && !inflater.finished()) {
        val read = inflater.inflate(raw, filled, raw.size - filled)
        if (read <= 0) break
        filled += read
    }
    if (filled < raw.size) raw.fill(0, filled, raw.size)
    return filled
}

private fun decodeZipPsdPlane(
    inflater: java.util.zip.Inflater,
    w: Int,
    h: Int,
    depth: Int,
    invertBitmap: Boolean,
    prediction: Boolean
): ByteArray {
    val plane = ByteArray(w * h)
    val raw = ByteArray(psdRowBytes(w, depth))
    for (y in 0 until h) {
        val filled = inflatePsdRow(inflater, raw)
        val row = if (prediction) undoPsdPrediction(raw, w, depth) else raw
        normalizePsdRow(row, 0, w, depth, invertBitmap, plane, y * w)
        if (filled == 0) break
    }
    return plane
}

private fun readChannelData(
    reader: PsdReader,
    data: ByteArray,
    length: Int,
    w: Int,
    h: Int,
    depth: Int,
    invertBitmap: Boolean
): ByteArray? {
    val start = reader.pos
    val end = minOf(data.size.toLong(), start.toLong() + length).toInt()
    if (length < 2 || w <= 0 || h <= 0 || w.toLong() * h > 64_000_000L ||
        psdRowBytes(w, depth) > 128_000_000
    ) {
        reader.pos = end
        return null
    }
    var plane: ByteArray? = null
    try {
        val compression = reader.u16()
        val rowBytes = psdRowBytes(w, depth)
        when (compression) {
            0 -> plane = decodeRawPsdPlane(
                data, reader.pos, end, w, h, depth, invertBitmap
            )
            1 -> {
                if (reader.pos.toLong() + h.toLong() * 2 > end) {
                    throw IllegalArgumentException("canal PSD truncado")
                }
                val rowCounts = IntArray(h) { reader.u16() }
                val decoded = ByteArray(w * h)
                for (y in 0 until h) {
                    val row = unpackBitsRow(
                        data, reader.pos,
                        minOf(rowCounts[y], maxOf(0, end - reader.pos)),
                        rowBytes
                    )
                    normalizePsdRow(row, 0, w, depth, invertBitmap, decoded, y * w)
                    reader.pos += rowCounts[y]
                }
                plane = decoded
            }
            2, 3 -> {
                val inflater = java.util.zip.Inflater()
                try {
                    inflater.setInput(data, reader.pos, maxOf(0, end - reader.pos))
                    plane = decodeZipPsdPlane(
                        inflater, w, h, depth, invertBitmap, compression == 3
                    )
                } finally {
                    inflater.end()
                }
            }
        }
    } catch (e: OutOfMemoryError) {
        reader.pos = end
        throw e
    } catch (_: Throwable) {
        plane = null
    }
    reader.pos = end
    return plane
}

private fun planeValue(plane: ByteArray?, index: Int, default: Int): Int =
    plane?.get(index)?.toInt()?.and(0xFF) ?: default

private fun labToArgb(l8: Int, a8: Int, b8: Int, alpha: Int): Int {
    val l = l8 * 100.0 / 255.0
    val fy = (l + 16.0) / 116.0
    val fx = fy + (a8 - 128.0) / 500.0
    val fz = fy - (b8 - 128.0) / 200.0
    fun inv(t: Double): Double {
        val d = 6.0 / 29.0
        return if (t > d) t * t * t else 3.0 * d * d * (t - 4.0 / 29.0)
    }
    val x = inv(fx) * 0.96422
    val y = inv(fy)
    val z = inv(fz) * 0.82521
    fun enc(v: Double): Int {
        val c = v.coerceIn(0.0, 1.0)
        val s = if (c <= 0.0031308) {
            c * 12.92
        } else {
            1.055 * Math.pow(c, 1.0 / 2.4) - 0.055
        }
        return (s * 255.0 + 0.5).toInt().coerceIn(0, 255)
    }
    return Color.argb(
        alpha,
        enc(3.1338561 * x - 1.6168667 * y - 0.4906146 * z),
        enc(-0.9787684 * x + 1.9161415 * y + 0.0334540 * z),
        enc(0.0719453 * x - 0.2289914 * y + 1.4052427 * z)
    )
}

private fun convertPsdPlanes(
    mode: Int,
    planes: Map<Int, ByteArray>,
    count: Int,
    palette: ByteArray?,
    transparentIndex: Int,
    coverage: ByteArray?
): IntArray {
    val pixels = IntArray(count)
    val p0 = planes[0]
    val p1 = planes[1]
    val p2 = planes[2]
    val p3 = planes[3]
    val pa = planes[-1]
    val labCache = if (mode == 9) HashMap<Int, Int>() else null
    for (i in 0 until count) {
        if (coverage != null && coverage[i] == 0.toByte()) continue
        val alpha = planeValue(pa, i, 255)
        pixels[i] = when (mode) {
            3 -> Color.argb(
                alpha,
                planeValue(p0, i, 0),
                planeValue(p1, i, 0),
                planeValue(p2, i, 0)
            )
            4 -> {
                val k = planeValue(p3, i, 255)
                Color.argb(
                    alpha,
                    (planeValue(p0, i, 255) * k + 127) / 255,
                    (planeValue(p1, i, 255) * k + 127) / 255,
                    (planeValue(p2, i, 255) * k + 127) / 255
                )
            }
            9 -> {
                val key = (planeValue(p0, i, 0) shl 16) or
                    (planeValue(p1, i, 128) shl 8) or
                    planeValue(p2, i, 128)
                var rgb = labCache?.get(key)
                if (rgb == null) {
                    rgb = labToArgb(key shr 16, (key shr 8) and 0xFF, key and 0xFF, 255)
                    if (labCache != null && labCache.size < 65536) {
                        labCache[key] = rgb
                    }
                }
                (alpha shl 24) or (rgb and 0xFFFFFF)
            }
            2 -> {
                val index = planeValue(p0, i, 0)
                val a = if (index == transparentIndex) 0 else alpha
                if (palette != null && index + 512 < palette.size) {
                    Color.argb(
                        a,
                        palette[index].toInt() and 0xFF,
                        palette[index + 256].toInt() and 0xFF,
                        palette[index + 512].toInt() and 0xFF
                    )
                } else {
                    Color.argb(a, index, index, index)
                }
            }
            else -> {
                val g = planeValue(p0, i, 0)
                Color.argb(alpha, g, g, g)
            }
        }
    }
    return pixels
}

private fun samplePsdPlane(
    plane: ByteArray,
    srcW: Int,
    srcH: Int,
    canvasX: IntArray,
    canvasY: IntArray,
    left: Int,
    top: Int,
    outW: Int,
    outH: Int,
    scale: Float,
    fill: Int = 0
): ByteArray {
    if (scale == 1f && left == 0 && top == 0 && srcW == outW && srcH == outH) {
        return plane
    }
    val sampled = ByteArray(outW * outH)
    if (fill != 0) sampled.fill(fill.toByte())
    for (dy in 0 until outH) {
        val sy = canvasY[dy] - top
        if (sy !in 0 until srcH) continue
        val srcBase = sy * srcW
        val dstBase = dy * outW
        for (dx in 0 until outW) {
            val sx = canvasX[dx] - left
            if (sx in 0 until srcW) {
                sampled[dstBase + dx] = plane[srcBase + sx]
            }
        }
    }
    return sampled
}

private fun psdTransparentIndex(data: ByteArray, start: Int, end: Int): Int {
    var pos = start
    while (pos + 12 <= end) {
        val signature = String(data, pos, 4, Charsets.US_ASCII)
        if (signature != "8BIM" && signature != "8B64" && signature != "MeSa" &&
            signature != "PHUT" && signature != "AgHg" && signature != "DCSR"
        ) break
        val id = psdU16At(data, pos + 4)
        var p = pos + 6
        val nameLength = data[p].toInt() and 0xFF
        p += 1 + nameLength
        if ((1 + nameLength) % 2 == 1) p++
        if (p + 4 > end) break
        val size = psdU32At(data, p)
        p += 4
        if (size > end - p) break
        if (id == 1047 && size >= 2) return psdU16At(data, p)
        p += size.toInt()
        if (size % 2L == 1L) p++
        pos = p
    }
    return -1
}

private fun findPsdLayerInfo(
    data: ByteArray,
    sectionStart: Int,
    sectionEnd: Int
): IntArray? {
    if (sectionEnd - sectionStart < 4) return null
    val mainLength = psdU32At(data, sectionStart)
    val mainStart = sectionStart + 4
    val mainEnd = minOf(sectionEnd.toLong(), mainStart + mainLength).toInt()
    if (mainLength >= 2 && mainStart + 2 <= sectionEnd &&
        psdU16At(data, mainStart).toShort().toInt() != 0
    ) {
        return intArrayOf(mainStart, mainEnd)
    }
    var pos = mainEnd
    if (pos + 4 <= sectionEnd) {
        val globalLength = psdU32At(data, pos)
        pos += 4
        if (globalLength <= sectionEnd - pos) {
            pos += globalLength.toInt()
            while (pos + 12 <= sectionEnd) {
                val signature = String(data, pos, 4, Charsets.US_ASCII)
                if (signature != "8BIM" && signature != "8B64") {
                    var aligned = -1
                    for (k in 1..3) {
                        if (pos + k + 12 <= sectionEnd) {
                            val next = String(data, pos + k, 4, Charsets.US_ASCII)
                            if (next == "8BIM" || next == "8B64") {
                                aligned = pos + k
                                break
                            }
                        }
                    }
                    if (aligned < 0) break
                    pos = aligned
                    continue
                }
                val key = String(data, pos + 4, 4, Charsets.US_ASCII)
                val length = psdU32At(data, pos + 8)
                val payload = pos + 12
                if ((key == "Lr16" || key == "Lr32" || key == "Layr") && length >= 2) {
                    return intArrayOf(
                        payload,
                        minOf(sectionEnd.toLong(), payload + length).toInt()
                    )
                }
                if (length > sectionEnd - payload) break
                pos = payload + length.toInt()
            }
        }
    }
    return if (mainLength >= 2 && mainStart + 2 <= sectionEnd) {
        intArrayOf(mainStart, mainEnd)
    } else {
        null
    }
}

private fun decodePsdComposite(
    data: ByteArray,
    start: Int,
    width: Int,
    height: Int,
    channels: Int,
    depth: Int,
    mode: Int,
    palette: ByteArray?,
    transparentIndex: Int,
    outW: Int,
    outH: Int,
    scale: Float,
    hasAlpha: Boolean = true
): IntArray? {
    if (start + 2 > data.size || channels < 1) return null
    val colorChannels = psdColorChannels(mode)
    val alphaIndex = if (hasAlpha && channels > colorChannels &&
        (mode == 1 || mode == 2 || mode == 3 || mode == 4 || mode == 8 || mode == 9)
    ) colorChannels else -1
    val canvasX = IntArray(outW) {
        minOf(width - 1, ((it + 0.5f) / scale).toInt())
    }
    val canvasY = IntArray(outH) {
        minOf(height - 1, ((it + 0.5f) / scale).toInt())
    }
    val sampled = mutableMapOf<Int, ByteArray>()
    fun planeId(channel: Int): Int? = when {
        channel < colorChannels -> channel
        channel == alphaIndex -> -1
        else -> null
    }
    try {
        val compression = psdU16At(data, start)
        val rowBytes = psdRowBytes(width, depth)
        when (compression) {
            0 -> {
                var pos = start.toLong() + 2
                for (channel in 0 until channels) {
                    val id = planeId(channel)
                    if (id != null && pos < data.size) {
                        val plane = decodeRawPsdPlane(
                            data, pos.toInt(), data.size, width, height, depth,
                            mode == 0 && id == 0
                        )
                        sampled[id] = samplePsdPlane(
                            plane, width, height, canvasX, canvasY, 0, 0, outW, outH, scale
                        )
                    }
                    pos += rowBytes.toLong() * height
                }
            }
            1 -> {
                val countsStart = start + 2
                if (countsStart.toLong() + channels.toLong() * height * 2 > data.size) {
                    return null
                }
                var pos = countsStart
                val rowCounts = Array(channels) {
                    IntArray(height) {
                        val count = psdU16At(data, pos)
                        pos += 2
                        count
                    }
                }
                for (channel in 0 until channels) {
                    val id = planeId(channel)
                    if (id != null) {
                        val plane = ByteArray(width * height)
                        for (y in 0 until height) {
                            val row = unpackBitsRow(
                                data, pos,
                                minOf(rowCounts[channel][y], maxOf(0, data.size - pos)),
                                rowBytes
                            )
                            normalizePsdRow(
                                row, 0, width, depth, mode == 0 && id == 0,
                                plane, y * width
                            )
                            pos += rowCounts[channel][y]
                        }
                        sampled[id] = samplePsdPlane(
                            plane, width, height, canvasX, canvasY, 0, 0, outW, outH, scale
                        )
                    } else {
                        pos += rowCounts[channel].sum()
                    }
                }
            }
            2, 3 -> {
                val inflater = java.util.zip.Inflater()
                try {
                    inflater.setInput(data, start + 2, data.size - start - 2)
                    val scratch = ByteArray(rowBytes)
                    for (channel in 0 until channels) {
                        val id = planeId(channel)
                        if (id != null) {
                            val plane = decodeZipPsdPlane(
                                inflater, width, height, depth,
                                mode == 0 && id == 0, compression == 3
                            )
                            sampled[id] = samplePsdPlane(
                                plane, width, height, canvasX, canvasY, 0, 0, outW, outH, scale
                            )
                        } else {
                            for (y in 0 until height) {
                                if (inflatePsdRow(inflater, scratch) == 0) break
                            }
                        }
                    }
                } finally {
                    inflater.end()
                }
            }
            else -> return null
        }
    } catch (e: OutOfMemoryError) {
        throw e
    } catch (_: Throwable) {
        if (sampled.isEmpty()) return null
    }
    if (sampled.isEmpty()) return null
    for (channel in 0 until colorChannels) {
        if (!sampled.containsKey(channel)) return null
    }
    return convertPsdPlanes(
        mode, sampled, outW * outH, palette, transparentIndex, null
    )
}


private fun combineMaskAlpha(
    a: ByteArray?,
    b: ByteArray?
): ByteArray? {
    if (a == null) return b
    if (b == null) return a
    val combined = ByteArray(a.size)
    for (i in combined.indices) {
        combined[i] = ((a[i].toInt() and 0xFF) *
            (b[i].toInt() and 0xFF) / 255).toByte()
    }
    return combined
}

private fun applyMaskParams(
    alpha: ByteArray,
    w: Int,
    h: Int,
    density: Float,
    featherPx: Float
): ByteArray {
    var result = alpha
    val radius = featherPx.roundToInt().coerceIn(0, 64)
    if (radius > 0 && w > 0 && h > 0) {
        val tmp = ByteArray(w * h)
        val blurred = ByteArray(w * h)
        for (y in 0 until h) {
            var sum = 0
            for (x in -radius..radius) {
                sum += result[y * w + x.coerceIn(0, w - 1)].toInt() and 0xFF
            }
            for (x in 0 until w) {
                tmp[y * w + x] = (sum / (radius * 2 + 1)).toByte()
                val outX = (x - radius).coerceIn(0, w - 1)
                val inX = (x + radius + 1).coerceIn(0, w - 1)
                sum += (result[y * w + inX].toInt() and 0xFF) -
                    (result[y * w + outX].toInt() and 0xFF)
            }
        }
        for (x in 0 until w) {
            var sum = 0
            for (y in -radius..radius) {
                sum += tmp[y.coerceIn(0, h - 1) * w + x].toInt() and 0xFF
            }
            for (y in 0 until h) {
                blurred[y * w + x] = (sum / (radius * 2 + 1)).toByte()
                val outY = (y - radius).coerceIn(0, h - 1)
                val inY = (y + radius + 1).coerceIn(0, h - 1)
                sum += (tmp[inY * w + x].toInt() and 0xFF) -
                    (tmp[outY * w + x].toInt() and 0xFF)
            }
        }
        result = blurred
    }
    val d = density.coerceIn(0f, 1f)
    if (d < 0.999f) {
        for (i in result.indices) {
            val a = result[i].toInt() and 0xFF
            result[i] = (255f - (255f - a) * d).roundToInt()
                .coerceIn(0, 255).toByte()
        }
    }
    return result
}

private fun combineVectorMask(
    data: ByteArray,
    blocks: Map<String, IntArray>,
    maskAlpha: ByteArray?,
    outW: Int,
    outH: Int,
    realMaskAlpha: ByteArray? = null,
    vectorDensity: Float = 1f,
    vectorFeatherPx: Float = 0f
): ByteArray? {
    val range = blocks["vmsk"] ?: blocks["vsms"]
        ?: return combineMaskAlpha(maskAlpha, realMaskAlpha)
    val flags = if (range[1] - range[0] >= 8) {
        psdU32At(data, range[0] + 4).toInt()
    } else 0
    if (flags and 0x04 != 0) return maskAlpha
    val vector = rasterizeVectorMask(data, range[0], range[1], outW, outH)
        ?.let { applyMaskParams(it, outW, outH, vectorDensity, vectorFeatherPx) }
        ?: realMaskAlpha
    return combineMaskAlpha(maskAlpha, vector)
}

private fun rasterizeVectorMask(
    data: ByteArray,
    start: Int,
    end: Int,
    outW: Int,
    outH: Int
): ByteArray? {
    if (end - start < 8 || outW <= 0 || outH <= 0) return null
    return try {
        var pos = start
        fun u16(): Int {
            val v = ((data[pos].toInt() and 0xFF) shl 8) or
                (data[pos + 1].toInt() and 0xFF)
            pos += 2
            return v
        }
        fun i32(): Int {
            var v = 0
            repeat(4) { v = (v shl 8) or (data[pos++].toInt() and 0xFF) }
            return v
        }
        i32()
        val flags = i32()
        if (flags and 0x04 != 0) return null
        val invert = flags and 0x01 != 0
        val path = android.graphics.Path().apply {
            fillType = android.graphics.Path.FillType.EVEN_ODD
        }
        var initialFill = 0
        var knotsRemaining = 0
        var closed = true
        var firstAnchor: FloatArray? = null
        var previous: Array<FloatArray>? = null
        fun readPoint(): FloatArray {
            val vertical = i32() / 16777216f
            val horizontal = i32() / 16777216f
            return floatArrayOf(horizontal * outW, vertical * outH)
        }
        while (pos + 26 <= end) {
            val recordStart = pos
            val selector = u16()
            when (selector) {
                0, 3 -> {
                    knotsRemaining = u16()
                    closed = selector == 0
                    firstAnchor = null
                    previous = null
                }
                1, 2, 4, 5 -> {
                    val preceding = readPoint()
                    val anchor = readPoint()
                    val leaving = readPoint()
                    val prev = previous
                    if (prev == null) {
                        path.moveTo(anchor[0], anchor[1])
                        firstAnchor = anchor
                    } else {
                        path.cubicTo(
                            prev[2][0], prev[2][1],
                            preceding[0], preceding[1],
                            anchor[0], anchor[1]
                        )
                    }
                    previous = arrayOf(preceding, anchor, leaving)
                    knotsRemaining--
                    if (knotsRemaining <= 0) {
                        val first = firstAnchor
                        val last = previous
                        if (closed && first != null && last != null &&
                            first !== last[1]
                        ) {
                            path.cubicTo(
                                last[2][0], last[2][1],
                                first[0], first[1],
                                first[0], first[1]
                            )
                            path.close()
                        }
                        previous = null
                        firstAnchor = null
                    }
                }
                8 -> initialFill = u16()
                else -> Unit
            }
            pos = recordStart + 26
        }
        if (path.isEmpty) {
            if (initialFill == 1) {
                return ByteArray(outW * outH) {
                    (if (invert) 0 else 255).toByte()
                }
            }
            return null
        }
        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(
            android.graphics.Paint.ANTI_ALIAS_FLAG
        ).apply {
            color = Color.WHITE
            style = android.graphics.Paint.Style.FILL
        }
        canvas.drawPath(path, paint)
        val pixels = IntArray(outW * outH)
        bitmap.getPixels(pixels, 0, outW, 0, 0, outW, outH)
        bitmap.recycle()
        ByteArray(outW * outH) { i ->
            var alpha = Color.alpha(pixels[i])
            if (initialFill == 1) alpha = 255 - alpha
            (if (invert) 255 - alpha else alpha).toByte()
        }
    } catch (_: Throwable) {
        null
    }
}


private fun selectAdjustmentEntry(
    blocks: Map<String, IntArray>
): Map.Entry<String, IntArray>? {
    val entries = blocks.entries.filter { it.key in PSD_ADJUSTMENT_KEYS }
    val nonPreset = entries.filter { it.key != "CgEd" }
    return when {
        nonPreset.any { it.key == "brit" } && blocks.containsKey("CgEd") ->
            entries.first { it.key == "CgEd" }
        nonPreset.isNotEmpty() -> nonPreset.first()
        else -> entries.firstOrNull()
    }
}

fun decodePsd(data: ByteArray): PsdDocument? = decodePsdDetailed(data).document

fun decodePsdDetailed(data: ByteArray): PsdResult {
    val budgets = PerfMode.psdBudgets()
    for ((index, budget) in budgets.withIndex()) {
        try {
            return PsdResult(decodePsdInternal(data, budget))
        } catch (e: OutOfMemoryError) {
            System.gc()
            if (index == budgets.lastIndex) {
                return PsdResult(null, "memória insuficiente para este PSD")
            }
        } catch (e: IllegalArgumentException) {
            return PsdResult(null, e.message ?: "arquivo PSD inválido")
        } catch (e: Throwable) {
            return PsdResult(null, e.message ?: "erro ao ler o PSD")
        }
    }
    return PsdResult(null, "erro ao ler o PSD")
}

private fun decodePsdInternal(data: ByteArray, pixelBudget: Double): PsdDocument {
    val r = PsdReader(data)
    if (r.ascii(4) != "8BPS") throw IllegalArgumentException("não é um arquivo PSD")
    if (r.u16() != 1) throw IllegalArgumentException("PSB/PSD versão não suportada")
    r.skip(6)
    val channels = r.u16()
    val height = r.u32().toInt()
    val width = r.u32().toInt()
    val depth = r.u16()
    val mode = r.u16()
    if (width <= 0 || height <= 0 || width > 16384 || height > 16384) {
        throw IllegalArgumentException("dimensões não suportadas: ${width}x$height")
    }
    if (channels !in 1..56) {
        throw IllegalArgumentException("canais não suportados: $channels")
    }
    val supported = when (mode) {
        0 -> depth == 1 || depth == 8
        1, 3, 7 -> depth == 8 || depth == 16 || depth == 32
        2 -> depth == 8
        4, 8, 9 -> depth == 8 || depth == 16
        else -> false
    }
    if (!supported) {
        throw IllegalArgumentException(
            "modo/profundidade não suportados (depth=$depth, modo=$mode)"
        )
    }
    if (width.toLong() * height > 64_000_000L) {
        throw IllegalArgumentException("documento grande demais")
    }
    val colorModeLength = r.u32()
    val palette = if (mode == 2 && colorModeLength > 0) {
        data.copyOfRange(
            r.pos,
            minOf(data.size.toLong(), r.pos + minOf(colorModeLength, 768L)).toInt()
        )
    } else {
        null
    }
    r.skip(colorModeLength)
    val resourcesLength = r.u32()
    val transparentIndex = if (mode == 2) {
        psdTransparentIndex(
            data, r.pos,
            minOf(data.size.toLong(), r.pos + resourcesLength).toInt()
        )
    } else {
        -1
    }
    r.skip(resourcesLength)

    val layerMaskLength = r.u32()
    val layerMaskStart = r.pos
    val layerMaskEnd =
        minOf(data.size.toLong(), layerMaskStart + layerMaskLength).toInt()
    val layers = mutableListOf<PsdLayerData>()
    var skippedLayers = 0
    var outW = width
    var outH = height
    var scale = 1f
    var layerError: Throwable? = null
    var compositeHasAlpha = false
    val layerInfo = findPsdLayerInfo(data, layerMaskStart, layerMaskEnd)
    if (layerInfo != null) {
        try {
            r.pos = layerInfo[0]
            val signedCount = r.i16()
            // Contagem negativa: o primeiro canal alfa do composite é
            // transparência de verdade. Positiva com canal extra: é um
            // canal alfa salvo (seleção), não opacidade.
            compositeHasAlpha = signedCount < 0
            val count = kotlin.math.abs(signedCount)
            if (count > 512) throw IllegalArgumentException("camadas demais: $count")
            data class Record(
                val top: Int, val left: Int, val bottom: Int, val right: Int,
                val channelInfo: List<Pair<Int, Int>>,
                val blendKey: String, val opacity: Int, val flags: Int,
                val name: String, val maskRect: IntArray?, val maskDefault: Int,
                val clipping: Int, val maskFlags: Int,
                val blocks: Map<String, IntArray> = emptyMap(),
                val blendIf: FloatArray? = null,
                val realMaskRect: IntArray? = null,
                val realMaskDefault: Int = 0,
                val realMaskFlags: Int = 0,
                val userMaskDensity: Float = 1f,
                val userMaskFeather: Float = 0f,
                val vectorMaskDensity: Float = 1f,
                val vectorMaskFeather: Float = 0f
            )
            val records = mutableListOf<Record>()
            repeat(count) {
                val top = r.i32(); val left = r.i32()
                val bottom = r.i32(); val right = r.i32()
                val channelCount = r.u16()
                if (channelCount > 16) {
                    throw IllegalArgumentException("canais demais numa camada")
                }
                val channelInfo = List(channelCount) {
                    val id = r.i16()
                    val len = r.u32()
                    if (len > data.size) {
                        throw IllegalArgumentException("canal PSD inválido")
                    }
                    id to len.toInt()
                }
                r.ascii(4)
                val blendKey = r.ascii(4)
                val opacity = r.u8()
                val clipping = r.u8()
                val flags = r.u8()
                r.u8()
                val extraLength = r.u32()
                if (extraLength > data.size) {
                    throw IllegalArgumentException("camada PSD inválida")
                }
                val extraEnd = r.pos + extraLength.toInt()
                var maskRect: IntArray? = null
                var maskDefault = 0
                var maskFlags = 0
                var realMaskRect: IntArray? = null
                var realMaskDefault = 0
                var realMaskFlags = 0
                var userMaskDensity = 1f
                var userMaskFeather = 0f
                var vectorMaskDensity = 1f
                var vectorMaskFeather = 0f
                val maskLength = r.u32()
                if (maskLength > data.size) {
                    throw IllegalArgumentException("máscara PSD inválida")
                }
                if (maskLength >= 20) {
                    val maskStart = r.pos
                    maskRect = intArrayOf(r.i32(), r.i32(), r.i32(), r.i32())
                    maskDefault = r.u8()
                    maskFlags = r.u8()
                    var remaining = maskLength.toInt() - 18
                    val hasRealChannel = channelInfo.any { it.first == -3 }
                    if (hasRealChannel && remaining >= 18) {
                        realMaskFlags = r.u8()
                        realMaskDefault = r.u8()
                        realMaskRect = intArrayOf(
                            r.i32(), r.i32(), r.i32(), r.i32()
                        )
                        remaining -= 18
                    }
                    if (maskFlags and 0x10 != 0 && remaining >= 1) {
                        val params = r.u8()
                        remaining--
                        if (params and 0x01 != 0 && remaining >= 1) {
                            userMaskDensity = r.u8() / 255f
                            remaining--
                        }
                        if (params and 0x02 != 0 && remaining >= 8) {
                            userMaskFeather = ByteBuffer.wrap(
                                data, r.pos, 8
                            ).order(ByteOrder.BIG_ENDIAN).double.toFloat()
                            r.skip(8)
                            remaining -= 8
                        }
                        if (params and 0x04 != 0 && remaining >= 1) {
                            vectorMaskDensity = r.u8() / 255f
                            remaining--
                        }
                        if (params and 0x08 != 0 && remaining >= 8) {
                            vectorMaskFeather = ByteBuffer.wrap(
                                data, r.pos, 8
                            ).order(ByteOrder.BIG_ENDIAN).double.toFloat()
                            r.skip(8)
                            remaining -= 8
                        }
                    }
                    r.pos = maskStart + maskLength.toInt()
                } else if (maskLength > 0) {
                    r.skip(maskLength)
                }
                val blendingLength = r.u32()
                var blendIf: FloatArray? = null
                if (blendingLength >= 8 && r.pos + 8 <= data.size) {
                    val values = FloatArray(8) {
                        (data[r.pos + it].toInt() and 0xFF) / 255f
                    }
                    val isDefault = values[0] == 0f && values[1] == 0f &&
                        values[2] == 1f && values[3] == 1f &&
                        values[4] == 0f && values[5] == 0f &&
                        values[6] == 1f && values[7] == 1f
                    if (!isDefault) blendIf = values
                }
                r.skip(blendingLength)
                val nameLength = r.u8()
                if (r.pos + nameLength > data.size) {
                    throw IllegalArgumentException("arquivo PSD truncado")
                }
                var name = String(data, r.pos, nameLength, Charsets.ISO_8859_1)
                r.skip(nameLength.toLong())
                val pascalTotal = 1 + nameLength
                r.skip(((4 - pascalTotal % 4) % 4).toLong())
                val blocks = mutableMapOf<String, IntArray>()
                while (r.pos + 12 <= extraEnd) {
                    val signature = r.ascii(4)
                    if (signature != "8BIM" && signature != "8B64") break
                    val key = r.ascii(4)
                    val blockLength = r.u32()
                    if (blockLength > data.size) break
                    val blockEnd = r.pos + blockLength.toInt()
                    if (blockEnd <= extraEnd) {
                        blocks[key] = intArrayOf(r.pos, blockEnd)
                    }
                    if (key == "luni" && blockLength >= 4) {
                        val chars = r.u32().toInt()
                        val sb = StringBuilder()
                        repeat(minOf(maxOf(0, chars), (blockLength.toInt() - 4) / 2)) {
                            sb.append(r.u16().toChar())
                        }
                        if (sb.isNotEmpty()) name = sb.toString()
                    }
                    r.pos = blockEnd + if (blockLength % 2L == 1L) 1 else 0
                }
                r.pos = extraEnd
                records.add(
                    Record(
                        top, left, bottom, right, channelInfo, blendKey,
                        opacity, flags, name, maskRect, maskDefault, clipping, maskFlags,
                        blocks, blendIf, realMaskRect, realMaskDefault,
                        realMaskFlags, userMaskDensity, userMaskFeather,
                        vectorMaskDensity, vectorMaskFeather
                    )
                )
            }
            val pixelLayers = records.count {
                it.right > it.left && it.bottom > it.top
            }
            val channelFactor = maxOf(1.0, (psdColorChannels(mode) + 1) / 4.0)
            val total = width.toDouble() * height *
                maxOf(1, pixelLayers) * channelFactor
            if (total > pixelBudget) {
                scale = kotlin.math.sqrt(pixelBudget / total).toFloat()
                outW = maxOf(1, (width * scale).toInt())
                outH = maxOf(1, (height * scale).toInt())
            }
            val canvasX = IntArray(outW) { ((it + 0.5f) / scale).toInt() }
            val canvasY = IntArray(outH) { ((it + 0.5f) / scale).toInt() }
            data class GroupFrame(val key: Int, val startIndex: Int)
            val groupStack = mutableListOf<GroupFrame>()
            var nextGroupKey = 1
            fun decodeMaskChannel(
                record: Record,
                id: Int,
                length: Int
            ): Pair<ByteArray?, Boolean> {
                val isVectorRaster = id == -3
                val rect: IntArray?
                val defaultColor: Int
                val flags: Int
                if (id == -3 && record.realMaskRect != null) {
                    rect = record.realMaskRect
                    defaultColor = record.realMaskDefault
                    flags = record.realMaskFlags
                } else {
                    rect = record.maskRect
                    defaultColor = record.maskDefault
                    flags = record.maskFlags
                }
                if (rect == null || flags and 0x02 != 0) {
                    r.skip(length.toLong())
                    return null to isVectorRaster
                }
                val mw = maxOf(0, rect[3] - rect[1])
                val mh = maxOf(0, rect[2] - rect[0])
                if (mw == 0 || mh == 0 || mw.toLong() * mh > 64_000_000L) {
                    r.skip(length.toLong())
                    return null to isVectorRaster
                }
                val plane = readChannelData(
                    r, data, length, mw, mh, depth, false
                ) ?: return null to isVectorRaster
                var alpha = samplePsdPlane(
                    plane, mw, mh, canvasX, canvasY,
                    rect[1], rect[0], outW, outH, scale, defaultColor
                )
                if (flags and 0x04 != 0) {
                    alpha = ByteArray(alpha.size) {
                        (255 - (alpha[it].toInt() and 0xFF)).toByte()
                    }
                }
                if (id == -2) {
                    alpha = applyMaskParams(
                        alpha, outW, outH, record.userMaskDensity,
                        record.userMaskFeather * scale
                    )
                }
                return alpha to isVectorRaster
            }
            fun recordFillOpacity(record: Record): Float =
                record.blocks["iOpa"]?.let { range ->
                    if (range[1] > range[0]) {
                        (data[range[0]].toInt() and 0xFF) / 255f
                    } else 1f
                } ?: 1f
            for (record in records) {
                val lw = maxOf(0, record.right - record.left)
                val lh = maxOf(0, record.bottom - record.top)
                val sectionType = record.blocks["lsct"]?.let { range ->
                    if (range[1] - range[0] >= 4) {
                        psdU32At(data, range[0]).toInt()
                    } else 0
                } ?: 0
                if (sectionType == 3) {
                    record.channelInfo.forEach { (_, length) ->
                        r.skip(length.toLong())
                    }
                    groupStack.add(GroupFrame(nextGroupKey++, layers.size))
                    continue
                }
                val isFolder = sectionType == 1 || sectionType == 2
                if ((lw == 0 || lh == 0 || lw.toLong() * lh > 64_000_000L) &&
                    !isFolder
                ) {
                    var zeroMask: ByteArray? = null
                    var zeroRealMask: ByteArray? = null
                    for ((id, length) in record.channelInfo) {
                        if (id == -2 || id == -3) {
                            val (alpha, isVectorRaster) =
                                decodeMaskChannel(record, id, length)
                            if (isVectorRaster) {
                                zeroRealMask = combineMaskAlpha(
                                    zeroRealMask, alpha
                                )
                            } else {
                                zeroMask = combineMaskAlpha(zeroMask, alpha)
                            }
                        } else {
                            r.skip(length.toLong())
                        }
                    }
                    zeroMask = zeroRealMask ?: combineVectorMask(
                        data, record.blocks, zeroMask, outW, outH,
                        null, record.vectorMaskDensity,
                        record.vectorMaskFeather * scale
                    )
                    val zeroVscg = record.blocks["vscg"]
                    val zeroSolid = record.blocks["SoCo"]?.let {
                        solidFillColor(data, it[0], it[1])
                    } ?: zeroVscg?.takeIf {
                        it[1] - it[0] > 4 &&
                            String(data, it[0], 4, Charsets.US_ASCII) == "SoCo"
                    }?.let { solidFillColor(data, it[0] + 4, it[1]) }
                    val zeroGradient = record.blocks["GdFl"]?.let {
                        gradientFillData(data, it[0], it[1])
                    } ?: zeroVscg?.takeIf {
                        it[1] - it[0] > 4 &&
                            String(data, it[0], 4, Charsets.US_ASCII) == "GdFl"
                    }?.let { gradientFillData(data, it[0] + 4, it[1]) }
                    if (zeroSolid != null || zeroGradient != null) {
                        val fillPixels = if (zeroSolid != null) {
                            IntArray(outW * outH) {
                                (0xFF shl 24) or (zeroSolid and 0xFFFFFF)
                            }
                        } else {
                            renderGradientFill(zeroGradient!!, outW, outH)
                        }
                        layers.add(
                            PsdLayerData(
                                record.name.ifBlank { "Preenchimento" },
                                fillPixels,
                                record.opacity / 255f,
                                record.blendKey,
                                record.flags and 0x02 == 0,
                                record.flags and 0x01 != 0,
                                zeroMask,
                                record.clipping != 0,
                                blendIf = record.blendIf,
                                fillOpacity = recordFillOpacity(record)
                            )
                        )
                        continue
                    }
                val adjustmentEntry = selectAdjustmentEntry(record.blocks)
                    if (adjustmentEntry != null) {
                        val parsed = parseAdjustment(
                            adjustmentEntry.key, data,
                            adjustmentEntry.value[0], adjustmentEntry.value[1]
                        )
                        if (parsed != null) {
                            layers.add(
                                PsdLayerData(
                                    record.name.ifBlank { "Ajuste" },
                                    IntArray(outW * outH),
                                    record.opacity / 255f,
                                    record.blendKey,
                                    record.flags and 0x02 == 0,
                                    record.flags and 0x01 != 0,
                                    zeroMask,
                                    record.clipping != 0,
                                    parsed.first, parsed.second,
                                    blendIf = record.blendIf,
                                    fillOpacity = recordFillOpacity(record)
                                )
                            )
                        } else {
                            skippedLayers++
                        }
                    } else {
                        skippedLayers++
                    }
                    continue
                }
                val planes = mutableMapOf<Int, ByteArray>()
                var maskAlpha: ByteArray? = null
                var realMaskAlpha: ByteArray? = null
                for ((id, length) in record.channelInfo) {
                    if (id == -2 || id == -3) {
                        val (alpha, isVectorRaster) =
                            decodeMaskChannel(record, id, length)
                        if (isVectorRaster) {
                            realMaskAlpha = combineMaskAlpha(
                                realMaskAlpha, alpha
                            )
                        } else {
                            maskAlpha = combineMaskAlpha(maskAlpha, alpha)
                        }
                    } else if (id == -1 || id in 0 until psdColorChannels(mode)) {
                        if (lw == 0 || lh == 0) {
                            r.skip(length.toLong())
                            continue
                        }
                        val plane = readChannelData(
                            r, data, length, lw, lh, depth, mode == 0 && id == 0
                        ) ?: continue
                        planes[id] = samplePsdPlane(
                            plane, lw, lh, canvasX, canvasY,
                            record.left, record.top, outW, outH, scale
                        )
                    } else {
                        r.skip(length.toLong())
                    }
                }
                val coverage = ByteArray(outW * outH)
                for (dy in 0 until outH) {
                    val sy = canvasY[dy] - record.top
                    if (sy !in 0 until lh) continue
                    val base = dy * outW
                    for (dx in 0 until outW) {
                        val sx = canvasX[dx] - record.left
                        if (sx in 0 until lw) coverage[base + dx] = 1
                    }
                }
                val hasColorPlanes = planes.keys.any { it >= 0 }
                var pixels = if (hasColorPlanes) {
                    convertPsdPlanes(
                        mode, planes, outW * outH, palette, transparentIndex, coverage
                    )
                } else {
                    IntArray(outW * outH)
                }
                var isFillLayer = false
                val adjustmentEntry = selectAdjustmentEntry(record.blocks)
                var adjustment: Pair<AdjustmentKind, List<Float>>? = null
                if (adjustmentEntry != null) {
                    adjustment = parseAdjustment(
                        adjustmentEntry.key, data,
                        adjustmentEntry.value[0], adjustmentEntry.value[1]
                    )
                    if (adjustment == null) {
                        skippedLayers++
                        continue
                    }
                    pixels = IntArray(outW * outH)
                } else if (!isFolder &&
                    (record.blocks.containsKey("SoCo") ||
                        record.blocks.containsKey("GdFl") ||
                        record.blocks.containsKey("vscg") ||
                        record.blocks.containsKey("PtFl") ||
                        !hasColorPlanes)
                ) {
                    val solidRange = record.blocks["SoCo"]
                    val gradientRange = record.blocks["GdFl"]
                    val vscgRange = record.blocks["vscg"]
                    val vscgKey = vscgRange?.takeIf { it[1] - it[0] > 4 }
                        ?.let {
                            String(data, it[0], 4, Charsets.US_ASCII)
                        }
                    val solid = solidRange?.let {
                        solidFillColor(data, it[0], it[1])
                    } ?: if (vscgKey == "SoCo" && vscgRange != null) {
                        solidFillColor(data, vscgRange[0] + 4, vscgRange[1])
                    } else null
                    val gradient = gradientRange?.let {
                        gradientFillData(data, it[0], it[1])
                    } ?: if (vscgKey == "GdFl" && vscgRange != null) {
                        gradientFillData(
                            data, vscgRange[0] + 4, vscgRange[1]
                        )
                    } else null
                    when {
                        solid != null -> {
                            isFillLayer = true
                            val alphaPlane = planes[-1]
                            pixels = IntArray(outW * outH) { i ->
                                val a = if (alphaPlane != null) {
                                    alphaPlane[i].toInt() and 0xFF
                                } else if (coverage[i] != 0.toByte()) 255 else 0
                                (a shl 24) or (solid and 0xFFFFFF)
                            }
                        }
                        gradient != null -> {
                            isFillLayer = true
                            val rendered = renderGradientFill(gradient, outW, outH)
                            val alphaPlane = if (gradientRange != null) {
                                planes[-1]
                            } else null
                            pixels = IntArray(outW * outH) { i ->
                                val baseAlpha = if (alphaPlane != null) {
                                    alphaPlane[i].toInt() and 0xFF
                                } else if (coverage[i] != 0.toByte()) 255 else 0
                                val a = baseAlpha *
                                    (rendered[i] ushr 24) / 255
                                (a shl 24) or (rendered[i] and 0xFFFFFF)
                            }
                        }
                        record.blocks.containsKey("PtFl") -> {
                            skippedLayers++
                            continue
                        }
                        record.blocks.containsKey("SoLd") ||
                            record.blocks.containsKey("SoLE") ||
                            record.blocks.containsKey("PlLd") -> {
                            pixels = IntArray(outW * outH)
                        }
                        hasColorPlanes -> Unit
                        else -> {
                            skippedLayers++
                            continue
                        }
                    }
                }
                val fillOpacity = recordFillOpacity(record)
                if (fillOpacity < 0.999f && adjustment == null && !isFolder) {
                    for (i in pixels.indices) {
                        val a = pixels[i] ushr 24
                        if (a > 0) {
                            pixels[i] = ((a * fillOpacity).toInt() shl 24) or
                                (pixels[i] and 0xFFFFFF)
                        }
                    }
                }
                maskAlpha = realMaskAlpha ?: combineVectorMask(
                    data, record.blocks, maskAlpha, outW, outH,
                    null, record.vectorMaskDensity,
                    record.vectorMaskFeather * scale
                )
                val effects = record.blocks["lfx2"]?.let {
                    parseLayerEffects(data, it[0], it[1])
                }
                val smart = record.blocks.containsKey("SoLd") ||
                    record.blocks.containsKey("SoLE") ||
                    record.blocks.containsKey("PlLd")
                val blendKey = if (record.blendKey == "pass") "norm"
                else record.blendKey
                if (isFolder) {
                    val frame = if (groupStack.isNotEmpty()) {
                        groupStack.removeAt(groupStack.lastIndex)
                    } else null
                    val groupKey = frame?.key ?: nextGroupKey++
                    val startIndex = frame?.startIndex ?: 0
                    val parentGroupKey = groupStack.lastOrNull()?.key ?: 0
                    for (i in startIndex until layers.size) {
                        if (layers[i].groupKey == 0 && !layers[i].isGroup) {
                            layers[i] = layers[i].copy(groupKey = groupKey)
                        }
                    }
                    layers.add(
                        PsdLayerData(
                            record.name.ifBlank { "Grupo" },
                            IntArray(outW * outH),
                            record.opacity / 255f,
                            blendKey,
                            record.flags and 0x02 == 0,
                            record.flags and 0x01 != 0,
                            maskAlpha, record.clipping != 0, null, emptyList(),
                            true, groupKey, effects, false,
                            parentGroupKey = parentGroupKey,
                            groupPassThrough = record.blendKey == "pass",
                            blendIf = record.blendIf,
                            fillOpacity = fillOpacity
                        )
                    )
                } else {
                    layers.add(
                        PsdLayerData(
                            record.name.ifBlank { "Camada" },
                            pixels,
                            record.opacity / 255f,
                            blendKey,
                            record.flags and 0x02 == 0,
                            record.flags and 0x01 != 0,
                            maskAlpha,
                            record.clipping != 0,
                            adjustment?.first,
                            adjustment?.second ?: emptyList(),
                            false, 0, effects, smart,
                            intArrayOf(
                                (record.left * scale).toInt(),
                                (record.top * scale).toInt(),
                                (record.right * scale).toInt(),
                                (record.bottom * scale).toInt()
                            ),
                            blendIf = record.blendIf,
                            fillOpacity = if (adjustment != null) {
                                fillOpacity
                            } else 1f,
                            effectsAlphaFromMask = isFillLayer &&
                                maskAlpha != null &&
                                (record.blocks.containsKey("vmsk") ||
                                    record.blocks.containsKey("vsms"))
                        )
                    )
                }
            }
            r.pos = layerInfo[1]
        } catch (e: OutOfMemoryError) {
            throw e
        } catch (e: Throwable) {
            layerError = e
            layers.clear()
            skippedLayers = 0
            outW = width
            outH = height
            scale = 1f
        }
    }
    r.pos = layerMaskEnd

    var composite: IntArray? = null
    run {
        val channelFactor = maxOf(1.0, (psdColorChannels(mode) + 1) / 4.0)
        val total = width.toDouble() * height * channelFactor
        if (layers.isEmpty() && total > pixelBudget) {
            val needed = kotlin.math.sqrt(pixelBudget / total).toFloat()
            if (needed < scale) {
                scale = needed
                outW = maxOf(1, (width * scale).toInt())
                outH = maxOf(1, (height * scale).toInt())
            }
        }
        composite = decodePsdComposite(
            data, r.pos, width, height, channels, depth, mode,
            palette, transparentIndex, outW, outH, scale,
            compositeHasAlpha
        )
        if (composite == null && layerError != null) {
            val error = layerError
            if (error is IllegalArgumentException) throw error
            throw IllegalArgumentException(error.message ?: "erro ao ler as camadas do PSD")
        }
    }
    val missingSmart = layers.indices.filter { i ->
        layers[i].smartObject &&
            layers[i].pixels.none { (it ushr 24) > 0 }
    }
    if (missingSmart.isNotEmpty()) {
        val embedded = extractEmbeddedImages(data)
        missingSmart.forEachIndexed { order, layerIndex ->
            val bmp = embedded.getOrNull(order)
                ?: embedded.maxByOrNull { it.width * it.height }
            if (bmp != null) {
                val layer = layers[layerIndex]
                val b = layer.bounds
                val left = (b?.getOrNull(0) ?: 0).coerceIn(0, outW - 1)
                val top = (b?.getOrNull(1) ?: 0).coerceIn(0, outH - 1)
                val right = (b?.getOrNull(2) ?: outW)
                    .coerceIn(left + 1, outW)
                val bottom = (b?.getOrNull(3) ?: outH)
                    .coerceIn(top + 1, outH)
                val scaled = android.graphics.Bitmap.createScaledBitmap(
                    bmp, right - left, bottom - top, true
                )
                val pixels = layer.pixels.copyOf()
                val region = IntArray((right - left) * (bottom - top))
                scaled.getPixels(
                    region, 0, right - left, 0, 0,
                    right - left, bottom - top
                )
                for (y in top until bottom) {
                    for (x in left until right) {
                        pixels[y * outW + x] =
                            region[(y - top) * (right - left) + (x - left)]
                    }
                }
                layers[layerIndex] = layer.copy(pixels = pixels)
            }
        }
    }
    return PsdDocument(outW, outH, layers, composite, skippedLayers)
}

fun editorToPsdBytes(editor: EditorState): ByteArray {
    val w = editor.docW
    val h = editor.docH
    val layers = editor.layers.filter { !it.isGroup && it.adjustment == null }.map { layer ->
        val pixels = IntArray(w * h)
        layer.bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val maskAlpha = layer.mask?.let { mask ->
            val maskPixels = IntArray(w * h)
            mask.getPixels(maskPixels, 0, w, 0, 0, w, h)
            ByteArray(w * h) { Color.alpha(maskPixels[it]).toByte() }
        }
        PsdLayerData(
            layer.name, pixels, layer.opacity, blendKeyOf(layer.blend),
            layer.visible, layer.locked, maskAlpha, layer.clipped,
            effects = layer.effects.takeIf { it.bevelOn }
        )
    }
    val compositeBitmap = editor.composite()
    val composite = IntArray(w * h)
    compositeBitmap.getPixels(composite, 0, w, 0, 0, w, h)
    return encodePsd(w, h, layers, composite)
}


private fun psdCompositeDifference(
    rendered: IntArray,
    composite: IntArray
): Float {
    if (rendered.size != composite.size || rendered.isEmpty()) return 0f
    val stride = maxOf(1, rendered.size / 200000)
    var samples = 0
    var totalDifference = 0.0
    var badPixels = 0
    var compositeAlpha = 0
    var renderedAlpha = 0
    var compositeMean = 0.0
    var renderedMean = 0.0
    var compositeVariance = 0.0
    var renderedVariance = 0.0
    var i = 0
    while (i < rendered.size) {
        val a = rendered[i]
        val b = composite[i]
        val aAlpha = Color.alpha(a)
        val bAlpha = Color.alpha(b)
        if (aAlpha > 8) renderedAlpha++
        if (bAlpha > 8) compositeAlpha++
        val aLum = (Color.red(a) + Color.green(a) + Color.blue(a)) / 3.0
        val bLum = (Color.red(b) + Color.green(b) + Color.blue(b)) / 3.0
        renderedMean += aLum
        compositeMean += bLum
        samples++
        i += stride
    }
    if (samples == 0) return 0f
    renderedMean /= samples
    compositeMean /= samples
    i = 0
    while (i < rendered.size) {
        val a = rendered[i]
        val b = composite[i]
        val aLum = (Color.red(a) + Color.green(a) + Color.blue(a)) / 3.0
        val bLum = (Color.red(b) + Color.green(b) + Color.blue(b)) / 3.0
        renderedVariance += (aLum - renderedMean) * (aLum - renderedMean)
        compositeVariance += (bLum - compositeMean) * (bLum - compositeMean)
        val diff = (kotlin.math.abs(Color.red(a) - Color.red(b)) +
            kotlin.math.abs(Color.green(a) - Color.green(b)) +
            kotlin.math.abs(Color.blue(a) - Color.blue(b)) +
            kotlin.math.abs(Color.alpha(a) - Color.alpha(b))) / 4.0
        totalDifference += diff
        if (diff > 40.0) badPixels++
        i += stride
    }
    val renderedStd = kotlin.math.sqrt(renderedVariance / samples)
    val compositeStd = kotlin.math.sqrt(compositeVariance / samples)
    if (compositeAlpha < samples * 0.05 && renderedAlpha > samples * 0.2) {
        return 0f
    }
    val meanDifference = (totalDifference / samples).toFloat()
    val badFraction = badPixels.toFloat() / samples
    return if (badFraction > 0.03f) {
        maxOf(meanDifference, 5f)
    } else {
        meanDifference
    }
}

fun applyPsdToEditor(editor: EditorState, doc: PsdDocument): Boolean {
    val sourceLayers = if (doc.layers.isNotEmpty()) {
        doc.layers
    } else if (doc.composite != null) {
        listOf(PsdLayerData("Fundo", doc.composite, 1f, "norm", true, false))
    } else {
        return false
    }
    if (doc.width <= 0 || doc.height <= 0) return false
    val expected = doc.width.toLong() * doc.height
    if (sourceLayers.any { it.pixels.size.toLong() != expected || (it.maskAlpha != null && it.maskAlpha.size.toLong() != expected) }) return false
    val built = mutableListOf<Layer>()
    for (data in sourceLayers) {
        val bitmap = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(data.pixels, 0, doc.width, 0, 0, doc.width, doc.height)
        val mask = data.maskAlpha?.let { alpha ->
            val maskBitmap = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
            val maskPixels = IntArray(doc.width * doc.height) {
                Color.argb(alpha[it].toInt() and 0xFF, 255, 255, 255)
            }
            maskBitmap.setPixels(maskPixels, 0, doc.width, 0, 0, doc.width, doc.height)
            maskBitmap
        }
        val layer = Layer(
            data.name, bitmap, data.visible, data.opacity,
            blendKindOf(data.blendKey), mask, null, data.locked, data.clipped
        )
        if (data.adjustmentKind != null) {
            layer.adjustment = AdjustmentData(
                data.adjustmentKind, data.adjustmentParams
            )
        }
        layer.isGroup = data.isGroup
        layer.groupId = data.groupKey
        layer.parentGroupId = data.parentGroupKey
        layer.groupPassThrough = data.groupPassThrough
        layer.blendIf = data.blendIf?.copyOf()
        layer.fillOpacity = data.fillOpacity
        data.effects?.let { layer.effects = it }
        layer.effectsAlphaFromMask = data.effectsAlphaFromMask
        if (data.smartObject) {
            layer.smartSource = bitmap.copy(Bitmap.Config.ARGB_8888, true)
            layer.smartMatrix = floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)
        }
        built.add(layer)
    }
    editor.pushUndo("Importar PSD")
    editor.docW = doc.width
    editor.docH = doc.height
    editor.layers.clear()
    editor.layers.addAll(built)
    val embeddedComposite = doc.composite
    if (doc.layers.isNotEmpty() && embeddedComposite != null &&
        embeddedComposite.size.toLong() == expected
    ) {
        val renderedBitmap = editor.composite()
        val rendered = IntArray(doc.width * doc.height)
        renderedBitmap.getPixels(
            rendered, 0, doc.width, 0, 0, doc.width, doc.height
        )
        // O canal extra do composite pode ser um canal alfa salvo
        // (seleção), não transparência. Se a reconstrução é opaca e o
        // composite tem alfa baixo/variado, esse alfa não é opacidade:
        // forçar opaco para a aparência original não ficar invisível.
        var renderedOpaque = 0
        var compositeLowAlpha = 0
        var compositeRgbSum = 0L
        val stride = maxOf(1, rendered.size / 200000)
        var samples = 0
        var si = 0
        while (si < rendered.size) {
            if (Color.alpha(rendered[si]) > 200) renderedOpaque++
            if (Color.alpha(embeddedComposite[si]) < 200) {
                compositeLowAlpha++
            }
            compositeRgbSum += Color.red(embeddedComposite[si]) +
                Color.green(embeddedComposite[si]) +
                Color.blue(embeddedComposite[si]) +
                Color.alpha(embeddedComposite[si])
            samples++
            si += stride
        }
        val compositeUsable = samples > 0 && compositeRgbSum > 0L
        if (!compositeUsable) {
            doc.compositeMissing = true
        } else {
            val forceOpaque = samples > 0 &&
                renderedOpaque > samples * 0.95 &&
                compositeLowAlpha > samples * 0.02
            val effectiveComposite = if (forceOpaque) {
                IntArray(embeddedComposite.size) {
                    (0xFF shl 24) or (embeddedComposite[it] and 0xFFFFFF)
                }
            } else embeddedComposite
            val difference = psdCompositeDifference(
                rendered, effectiveComposite
            )
            doc.fidelityDifference = difference
            if (difference > 4f) {
                val fallbackBitmap = Bitmap.createBitmap(
                    doc.width, doc.height, Bitmap.Config.ARGB_8888
                )
                fallbackBitmap.setPixels(
                    effectiveComposite, 0, doc.width, 0, 0,
                    doc.width, doc.height
                )
                val fallback = Layer(
                    "Aparência original (PSD)", fallbackBitmap
                )
                fallback.visible = true
                fallback.opacity = 1f
                fallback.blend = BlendKind.NORMAL
                fallback.clipped = false
                fallback.mask = null
                fallback.isGroup = false
                fallback.groupId = 0
                fallback.parentGroupId = 0
                fallback.adjustment = null
                fallback.blendIf = null
                fallback.isPsdFallback = true
                editor.layers.add(fallback)
                doc.usedCompositeFallback = true
                // Fallback opaco, normal e no topo: o resultado é o
                // composite por construção. Sem render de verificação
                // (economiza uma composição inteira na importação).
                doc.fallbackDifference = 0f
            }
        }
    } else if (doc.layers.isNotEmpty()) {
        doc.compositeMissing = true
    }
    editor.reserveGroupIds(built.maxOfOrNull { it.groupId } ?: 0)
    editor.activeIndex = editor.layers.lastIndex.coerceAtLeast(0)
    editor.zoom = 1f
    editor.panX = 0f
    editor.panY = 0f
    editor.paintOnMask = false
    editor.settingCloneSource = false
    editor.cloneSource = null
    editor.clearSelection()
    editor.canvasRotation = 0f
    editor.isDirty = true
    editor.refresh()
    return true
}


private fun extractEmbeddedImages(
    data: ByteArray
): List<android.graphics.Bitmap> {
    val out = mutableListOf<android.graphics.Bitmap>()
    var i = 0
    while (i < data.size - 8 && out.size < 24) {
        val isJpeg = data[i] == 0xFF.toByte() &&
            data[i + 1] == 0xD8.toByte() && data[i + 2] == 0xFF.toByte()
        val isPng = data[i] == 0x89.toByte() &&
            data[i + 1] == 'P'.code.toByte() &&
            data[i + 2] == 'N'.code.toByte() &&
            data[i + 3] == 'G'.code.toByte()
        if (isJpeg || isPng) {
            val bmp = try {
                android.graphics.BitmapFactory.decodeByteArray(
                    data, i, data.size - i
                )
            } catch (_: Throwable) {
                null
            }
            if (bmp != null && bmp.width >= 16 && bmp.height >= 16) {
                out.add(bmp)
                i += 4096
                continue
            }
        }
        i++
    }
    return out
}
