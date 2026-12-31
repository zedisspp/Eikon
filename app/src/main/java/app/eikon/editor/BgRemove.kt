package app.eikon.editor

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class SubjectMaskResult(
    val confidence: FloatArray,
    val width: Int,
    val height: Int,
    val engine: String
)

/**
 * Segmentação de assunto no aparelho.
 * Primário: ML Kit Subject Segmentation (objetos e pessoas; o modelo é
 * baixado pelo Play Services na primeira utilização).
 * Reserva offline: ML Kit Selfie Segmentation (pessoas, modelo embutido).
 */
fun segmentSubject(source: Bitmap): SubjectMaskResult? {
    if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
    // ML Kit não ganha nada acima de ~1024px; reduzir poupa memória e tempo.
    val maxSide = 1536
    val scale = minOf(1f, maxSide.toFloat() / max(source.width, source.height))
    val bitmap = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            source,
            max(1, (source.width * scale).roundToInt()),
            max(1, (source.height * scale).roundToInt()),
            true
        )
    } else source
    val flattened = Bitmap.createBitmap(
        bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888
    )
    val flattenCanvas = android.graphics.Canvas(flattened)
    flattenCanvas.drawColor(android.graphics.Color.WHITE)
    flattenCanvas.drawBitmap(bitmap, 0f, 0f, null)
    try {
        return segmentSubjectInternal(flattened)
    } finally {
        flattened.recycle()
        if (bitmap !== source && !bitmap.isRecycled) bitmap.recycle()
    }
}

private fun segmentSubjectInternal(bitmap: Bitmap): SubjectMaskResult? {
    val image = try { InputImage.fromBitmap(bitmap, 0) } catch (_: Throwable) { return null }
    try {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundConfidenceMask()
            .build()
        val segmenter = SubjectSegmentation.getClient(options)
        try {
            val result = Tasks.await(segmenter.process(image), 60, java.util.concurrent.TimeUnit.SECONDS)
            val mask = result.foregroundConfidenceMask
            if (mask != null) {
                val values = FloatArray(mask.remaining())
                mask.rewind()
                mask.get(values)
                if (values.size == bitmap.width * bitmap.height &&
                    values.any { it > 0.05f }
                ) {
                    return SubjectMaskResult(
                        values, bitmap.width, bitmap.height, "assunto"
                    )
                }
            }
        } finally {
            segmenter.close()
        }
    } catch (_: Throwable) {
        // Modelo indisponível ou sem Play Services: tenta o embutido.
    }
    return try {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        val segmenter = Segmentation.getClient(options)
        try {
            val result = Tasks.await(segmenter.process(image), 60, java.util.concurrent.TimeUnit.SECONDS)
            val mask = result.buffer
            mask.rewind()
            val floatMask = mask.asFloatBuffer()
            val values = FloatArray(floatMask.remaining())
            floatMask.get(values)
            if (values.isEmpty()) {
                null
            } else {
                SubjectMaskResult(values, result.width, result.height, "pessoa")
            }
        } finally {
            segmenter.close()
        }
    } catch (_: Throwable) {
        null
    }
}

/**
 * Converte a confiança em alfa de máscara no tamanho do documento,
 * com sensibilidade (limiar suave) e feather (desfoque de borda).
 */
fun refineSubjectAlpha(
    result: SubjectMaskResult,
    docW: Int,
    docH: Int,
    sensitivity: Float,
    featherPx: Float,
    source: Bitmap? = null
): ByteArray {
    if (docW <= 0 || docH <= 0 || result.width <= 0 || result.height <= 0 ||
        result.confidence.size < result.width.toLong() * result.height ||
        docW.toLong() * docH > 64_000_000L) return ByteArray(maxOf(0, docW) * maxOf(0, docH))
    val safeSensitivity = if (sensitivity.isFinite()) sensitivity else 0.5f
    val safeFeather = if (featherPx.isFinite()) featherPx else 0f
    val threshold = 0.62f - safeSensitivity.coerceIn(0f, 1f) * 0.44f
    val soft = 0.13f
    var alpha = FloatArray(docW * docH)
    fun confidenceAt(x: Int, y: Int): Float {
        val v = result.confidence[y * result.width + x]
        return if (v.isFinite()) v.coerceIn(0f, 1f) else 0f
    }
    for (y in 0 until docH) {
        val fy = ((y + 0.5f) * result.height / docH - 0.5f)
            .coerceIn(0f, (result.height - 1).toFloat())
        val y0 = fy.toInt()
        val y1 = min(result.height - 1, y0 + 1)
        val ty = fy - y0
        for (x in 0 until docW) {
            val fx = ((x + 0.5f) * result.width / docW - 0.5f)
                .coerceIn(0f, (result.width - 1).toFloat())
            val x0 = fx.toInt()
            val x1 = min(result.width - 1, x0 + 1)
            val tx = fx - x0
            val confidence =
                (confidenceAt(x0, y0) * (1f - tx) + confidenceAt(x1, y0) * tx) *
                    (1f - ty) +
                    (confidenceAt(x0, y1) * (1f - tx) +
                        confidenceAt(x1, y1) * tx) * ty
            val t = ((confidence - (threshold - soft)) / (2f * soft))
                .coerceIn(0f, 1f)
            alpha[y * docW + x] = t * t * (3f - 2f * t)
        }
    }
    if (source != null && !source.isRecycled &&
        source.width == docW && source.height == docH
    ) {
        alpha = guidedMatting(alpha, source, docW, docH, safeFeather)
    } else {
        val eroded = FloatArray(docW * docH)
        for (y in 0 until docH) {
            for (x in 0 until docW) {
                var m = 1f
                for (dy in -1..1) {
                    val yy = (y + dy).coerceIn(0, docH - 1)
                    for (dx in -1..1) {
                        val xx = (x + dx).coerceIn(0, docW - 1)
                        val v = alpha[yy * docW + xx]
                        if (v < m) m = v
                    }
                }
                val center = alpha[y * docW + x]
                eroded[y * docW + x] = if (center >= 0.98f) center
                    else minOf(center, m * 1.2f)
            }
        }
        alpha = eroded
    }
    for (i in alpha.indices) {
        if (alpha[i] < 0.035f) alpha[i] = 0f
        else if (alpha[i] > 0.965f) alpha[i] = 1f
    }
    val radius = (safeFeather / 2f).roundToInt().coerceIn(0, 12)
    if (radius > 0) alpha = boxBlurAlpha(alpha, docW, docH, radius)
    return ByteArray(docW * docH) {
        (alpha[it].coerceIn(0f, 1f) * 255f).roundToInt().toByte()
    }
}

private fun guidedMatting(
    initial: FloatArray, source: Bitmap, w: Int, h: Int, featherPx: Float
): FloatArray {
    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)
    val fgW = FloatArray(w * h)
    val bgW = FloatArray(w * h)
    val fgR = FloatArray(w * h); val fgG = FloatArray(w * h)
    val fgB = FloatArray(w * h)
    val bgR = FloatArray(w * h); val bgG = FloatArray(w * h)
    val bgB = FloatArray(w * h)
    for (i in pixels.indices) {
        val a = initial[i]
        val srcA = android.graphics.Color.alpha(pixels[i]) / 255f
        val r = android.graphics.Color.red(pixels[i]).toFloat()
        val g = android.graphics.Color.green(pixels[i]).toFloat()
        val b = android.graphics.Color.blue(pixels[i]).toFloat()
        if (a > 0.95f && srcA > 0.5f) {
            fgW[i] = 1f; fgR[i] = r; fgG[i] = g; fgB[i] = b
        } else if (a < 0.05f) {
            bgW[i] = 1f; bgR[i] = r; bgG[i] = g; bgB[i] = b
        }
    }
    val radius = (featherPx.roundToInt() * 2 + 6).coerceIn(6, 28)
    val fgWb = boxBlurAlpha(fgW, w, h, radius)
    val bgWb = boxBlurAlpha(bgW, w, h, radius)
    val fgRb = boxBlurAlpha(fgR, w, h, radius)
    val fgGb = boxBlurAlpha(fgG, w, h, radius)
    val fgBb = boxBlurAlpha(fgB, w, h, radius)
    val bgRb = boxBlurAlpha(bgR, w, h, radius)
    val bgGb = boxBlurAlpha(bgG, w, h, radius)
    val bgBb = boxBlurAlpha(bgB, w, h, radius)
    val band = boxBlurAlpha(initial, w, h, 3)
    val out = initial.copyOf()
    for (i in pixels.indices) {
        val a0 = initial[i]
        if (a0 >= 0.995f || a0 <= 0.005f) continue
        if (fgWb[i] < 0.001f || bgWb[i] < 0.001f) continue
        val fr = fgRb[i] / fgWb[i]; val fg = fgGb[i] / fgWb[i]
        val fb = fgBb[i] / fgWb[i]
        val br = bgRb[i] / bgWb[i]; val bg = bgGb[i] / bgWb[i]
        val bb = bgBb[i] / bgWb[i]
        val dr = fr - br; val dg = fg - bg; val db = fb - bb
        val denom = dr * dr + dg * dg + db * db
        if (denom < 900f) continue
        val cr = android.graphics.Color.red(pixels[i]).toFloat()
        val cg = android.graphics.Color.green(pixels[i]).toFloat()
        val cb = android.graphics.Color.blue(pixels[i]).toFloat()
        val solved = (((cr - br) * dr + (cg - bg) * dg + (cb - bb) * db) / denom)
            .coerceIn(0f, 1f)
        val bandWeight = (1f - kotlin.math.abs(band[i] - 0.5f) * 2f)
            .coerceIn(0f, 1f)
        val weight = 0.35f + 0.65f * bandWeight
        out[i] = a0 + (solved - a0) * weight
    }
    return out
}

private fun boxBlurAlpha(
    src: FloatArray, w: Int, h: Int, radius: Int
): FloatArray {
    val tmp = FloatArray(w * h)
    val out = FloatArray(w * h)
    for (y in 0 until h) {
        var sum = 0f
        val base = y * w
        for (x in -radius..radius) {
            sum += src[base + x.coerceIn(0, w - 1)]
        }
        for (x in 0 until w) {
            tmp[base + x] = sum / (2 * radius + 1)
            val remove = src[base + (x - radius).coerceIn(0, w - 1)]
            val add = src[base + (x + radius + 1).coerceIn(0, w - 1)]
            sum += add - remove
        }
    }
    for (x in 0 until w) {
        var sum = 0f
        for (y in -radius..radius) {
            sum += tmp[y.coerceIn(0, h - 1) * w + x]
        }
        for (y in 0 until h) {
            out[y * w + x] = sum / (2 * radius + 1)
            val remove = tmp[max(0, y - radius) * w + x]
            val add = tmp[min(h - 1, y + radius + 1) * w + x]
            sum += add - remove
        }
    }
    return out
}
