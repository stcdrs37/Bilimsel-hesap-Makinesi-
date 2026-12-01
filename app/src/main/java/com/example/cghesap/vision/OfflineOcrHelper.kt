package com.example.cghesap.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.max

data class CameraAnalysisOutcome(
    val ocr: ParsedOcrResult,
    val shape: DetectedShape?
)

/**
 * Offline ML Kit Text Recognition + Shape Recognition helper.
 * Caps image longest edge <= 1280px before processing and recycles bitmaps immediately for 2 GB RAM devices.
 */
object OfflineOcrHelper {

    suspend fun analyzeUri(context: Context, uri: Uri): CameraAnalysisOutcome = withContext(Dispatchers.Default) {
        val bmp = decodeScaledBitmap(context, uri, maxEdge = 1280)
            ?: return@withContext CameraAnalysisOutcome(
                ParsedOcrResult("", "", OcrIntent.EXPRESSION, emptyList(), 0f, true),
                null
            )
        try {
            analyzeBitmap(bmp)
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    suspend fun analyzeBitmap(bitmap: Bitmap): CameraAnalysisOutcome = withContext(Dispatchers.Default) {
        val scaled = scaleIfNeeded(bitmap, 1280)
        try {
            // 1. Offline bundled ML Kit OCR
            val rawText = recognizeTextOffline(scaled)
            val parsedOcr = MathOcrAndShapeRecognizer.parseOcrText(rawText)

            // 2. Pure-Kotlin grayscale contour + RDP shape recognition on downscaled 256px max buffer
            val small = scaleIfNeeded(scaled, 256)
            val shape = try {
                val w = small.width; val h = small.height
                val pixels = IntArray(w * h)
                small.getPixels(pixels, 0, w, 0, 0, w, h)
                val gray = IntArray(w * h) { i ->
                    val px = pixels[i]
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    (299 * r + 587 * g + 114 * b) / 1000
                }
                MathOcrAndShapeRecognizer.recognizeShapeFromGrayscale(gray, w, h)
            } finally {
                if (small !== scaled && !small.isRecycled) small.recycle()
            }

            CameraAnalysisOutcome(parsedOcr, shape)
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
        }
    }

    private suspend fun recognizeTextOffline(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        runCatching {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    recognizer.close()
                    if (cont.isActive) cont.resume(result.text.trim())
                }
                .addOnFailureListener {
                    recognizer.close()
                    if (cont.isActive) cont.resume("")
                }
        }.onFailure {
            if (cont.isActive) cont.resume("")
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        val longest = max(opts.outWidth, opts.outHeight)
        var sample = 1
        while (longest / sample > maxEdge) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
    }

    private fun scaleIfNeeded(src: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= maxEdge) return src
        val ratio = maxEdge.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(src, (src.width * ratio).toInt().coerceAtLeast(1), (src.height * ratio).toInt().coerceAtLeast(1), true)
    }
}
