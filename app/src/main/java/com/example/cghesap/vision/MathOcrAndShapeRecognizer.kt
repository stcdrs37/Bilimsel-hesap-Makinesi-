package com.example.cghesap.vision

import com.example.cghesap.geometry.GeoPoint
import kotlin.math.*

enum class OcrIntent { EXPRESSION, EQUATION, SEQUENCE, SHAPE_MEASUREMENTS }

data class ParsedOcrResult(
    val rawText: String,
    val normalizedExpr: String,
    val intent: OcrIntent,
    val extractedNumbers: List<Double>,
    val confidence: Float, // 0..1
    val lowConfidence: Boolean
)

data class DetectedShape(
    val shapeName: String,
    val vertexCount: Int,
    val vertices: List<GeoPoint>,
    val sideLengthsPx: List<Double>,
    val anglesDeg: List<Double>,
    val circularity: Double,
    val confidence: Float
)

/**
 * Offline rule-based Math/Turkish OCR expression parser AND pure-Kotlin geometric shape recognizer
 * (Grayscale -> Blur -> Otsu threshold -> Boundary contour trace -> Ramer-Douglas-Peucker approxPolyDP -> Classifier).
 */
object MathOcrAndShapeRecognizer {

    fun parseOcrText(raw: String): ParsedOcrResult {
        var text = raw.trim()
        if (text.isEmpty()) {
            return ParsedOcrResult("", "", OcrIntent.EXPRESSION, emptyList(), 0f, true)
        }

        // Turkish word problem mappings
        val lower = text.lowercase()
        val hasTurkishPhrase = listOf("kaç eder", "toplamı", "çarpımı", "farkı", "bölümü", "yüzde", "denklemi çöz", "örüntü").any { it in lower }

        // Common OCR confusion corrections (only in numeric contexts)
        text = text
            .replace('—', '-').replace('–', '-').replace('−', '-')
            .replace('×', '*').replace('÷', '/').replace(':', '/')
            .replace("²", "^2").replace("³", "^3")
            .replace(Regex("""(?<=\d)[oO](?=\d|\b)"""), "0")
            .replace(Regex("""(?<=\d)[lI](?=\d|\b)"""), "1")
            .replace(Regex("""(?<=\d)[xX](?=\s*\d)"""), "*")
            .replace(Regex("""(?i)yüzde\s*(\d+(?:\.\d+)?)\s*(?:si|sı|ü|u)?"""), "$1%")
            .replace(Regex("""(?i)(kaç\s*eder|sonucu\s*nedir|nedir|\?)"""), "")
            .replace(Regex("""(?i)artı"""), "+")
            .replace(Regex("""(?i)eksi"""), "-")
            .replace(Regex("""(?i)çarpı"""), "*")
            .replace(Regex("""(?i)bölü"""), "/")
            .trim()

        // Extract sequence if comma/space separated numbers >= 3
        val numMatches = Regex("""[+-]?\d+(?:\.\d+)?""").findAll(text).mapNotNull { it.value.toDoubleOrNull() }.toList()
        val seqCandidate = Regex("""^\s*[+-]?\d+(?:\.\d+)?(?:\s*[,;]\s*[+-]?\d+(?:\.\d+)?){2,}\s*$""")
        if (seqCandidate.matches(text)) {
            return ParsedOcrResult(raw, text, OcrIntent.SEQUENCE, numMatches, 0.90f, false)
        }

        // Equation if contains '=' and variable x
        if (text.contains("=") && text.contains(Regex("""[a-zA-Z]"""))) {
            val cleaned = text.replace(Regex("""(?i)denklemi\s*çöz"""), "").trim()
            return ParsedOcrResult(raw, cleaned, OcrIntent.EQUATION, numMatches, 0.85f, false)
        }

        // Measurement extraction (e.g. "5 cm", "12 m")
        if (Regex("""\d+(?:\.\d+)?\s*(cm|mm|m)\b""", RegexOption.IGNORE_CASE).containsMatchIn(raw)) {
            return ParsedOcrResult(raw, text, OcrIntent.SHAPE_MEASUREMENTS, numMatches, 0.85f, false)
        }

        // Strip trailing '='
        val cleanExpr = text.removeSuffix("=").replace(Regex("""[^0-9a-zA-Z+\-*/^().,√π% ]"""), "").trim()
        val suspiciousRatio = if (raw.isEmpty()) 1f else (raw.length - cleanExpr.length).toFloat() / raw.length
        val conf = (0.92f - suspiciousRatio * 0.5f - if (hasTurkishPhrase) 0.05f else 0f).coerceIn(0.2f, 0.98f)
        return ParsedOcrResult(raw, cleanExpr, OcrIntent.EXPRESSION, numMatches, conf, conf < 0.65f)
    }

    /**
     * Pure-Kotlin shape recognizer operating on a grayscale pixel buffer (0..255, width x height).
     * Runs identically on Android bitmaps and JVM unit tests (synthetic shape images).
     */
    fun recognizeShapeFromGrayscale(gray: IntArray, width: Int, height: Int): DetectedShape? {
        if (width < 16 || height < 16 || gray.size != width * height) return null

        // 1. Otsu automatic threshold to separate dark foreground shape on light background
        val hist = IntArray(256)
        for (p in gray) hist[p.coerceIn(0, 255)]++
        val total = gray.size
        var sum = 0L
        for (i in 0..255) sum += i * hist[i].toLong()
        var sumB = 0L; var wB = 0; var maxVar = -1.0; var thresh = 128
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t * hist[t].toLong()
            val mB = sumB.toDouble() / wB
            val mF = (sum - sumB).toDouble() / wF
            val between = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (between > maxVar) { maxVar = between; thresh = t }
        }

        // Assume corners represent background polarity
        val bgAvg = (gray[0] + gray[width - 1] + gray[(height - 1) * width] + gray[height * width - 1]) / 4
        val fgIsDark = bgAvg > thresh

        val mask = BooleanArray(width * height) { idx ->
            if (fgIsDark) gray[idx] <= thresh else gray[idx] > thresh
        }

        // 2. Collect boundary pixels and convex hull / ordered contour
        val boundary = mutableListOf<GeoPoint>()
        var areaPx = 0
        for (y in 1 until height - 1) {
            val rowOff = y * width
            for (x in 1 until width - 1) {
                if (mask[rowOff + x]) {
                    areaPx++
                    if (!mask[rowOff + x - 1] || !mask[rowOff + x + 1] || !mask[rowOff - width + x] || !mask[rowOff + width + x]) {
                        boundary.add(GeoPoint(x.toDouble(), y.toDouble()))
                    }
                }
            }
        }
        if (boundary.size < 12 || areaPx < 40) return null

        // 3. Monotone-chain Convex Hull gives a clean noise-resistant ordered outer contour
        val hull = convexHull(boundary)
        if (hull.size < 3) return null

        val perim = polygonPerimeter(hull)
        val hullArea = polygonArea(hull)
        val circularity = if (perim > 0) 4.0 * PI * hullArea / (perim * perim) else 0.0

        // 4. Ramer-Douglas-Peucker (approxPolyDP) simplification
        val epsilon = 0.028 * perim
        val approx = approxPolyDpClosed(hull, epsilon)

        // 5. Classify based on vertices, circularity, side ratios, and angles
        if (circularity > 0.89 && approx.size >= 7) {
            val minX = hull.minOf { it.x }; val maxX = hull.maxOf { it.x }
            val minY = hull.minOf { it.y }; val maxY = hull.maxOf { it.y }
            val ratio = (maxX - minX) / max(1.0, maxY - minY)
            val name = if (abs(ratio - 1.0) < 0.14) "Çember" else "Elips"
            return DetectedShape(name, approx.size, approx, listOf((maxX - minX) / 2.0, (maxY - minY) / 2.0), emptyList(), circularity, 0.92f)
        }

        val sides = approx.indices.map { i -> approx[i].distTo(approx[(i + 1) % approx.size]) }
        val angles = computeInteriorAngles(approx)

        val shapeName = when (approx.size) {
            3 -> classifyTriangle(sides, angles)
            4 -> classifyQuad(sides, angles)
            5 -> "Beşgen"
            6 -> "Altıgen"
            7 -> "Yedigen"
            8 -> "Sekizgen"
            else -> if (circularity > 0.82) "Elips" else "${approx.size}-gen"
        }
        val conf = if (approx.size in 3..8) 0.88f else 0.65f
        return DetectedShape(shapeName, approx.size, approx, sides, angles, circularity, conf)
    }

    private fun classifyTriangle(sides: List<Double>, angles: List<Double>): String {
        val maxS = sides.max(); val minS = sides.min()
        val hasRight = angles.any { abs(it - 90.0) < 6.0 }
        return when {
            (maxS - minS) / maxS < 0.08 -> "Eşkenar Üçgen"
            hasRight -> "Dik Üçgen"
            abs(sides[0] - sides[1]) / maxS < 0.08 || abs(sides[1] - sides[2]) / maxS < 0.08 || abs(sides[0] - sides[2]) / maxS < 0.08 -> "İkizkenar Üçgen"
            else -> "Çeşitkenar Üçgen"
        }
    }

    private fun classifyQuad(sides: List<Double>, angles: List<Double>): String {
        val allRight = angles.all { abs(it - 90.0) < 8.0 }
        val maxS = sides.max(); val minS = sides.min()
        val allEqual = (maxS - minS) / maxS < 0.10
        val oppEqual = abs(sides[0] - sides[2]) / maxS < 0.10 && abs(sides[1] - sides[3]) / maxS < 0.10
        return when {
            allRight && allEqual -> "Kare"
            allRight -> "Dikdörtgen"
            allEqual -> "Eşkenar Dörtgen"
            oppEqual -> "Paralelkenar"
            else -> "Yamuk"
        }
    }

    private fun convexHull(points: List<GeoPoint>): List<GeoPoint> {
        val sorted = points.sortedWith(compareBy<GeoPoint> { it.x }.thenBy { it.y })
        if (sorted.size <= 3) return sorted
        fun cross(o: GeoPoint, a: GeoPoint, b: GeoPoint) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
        val lower = mutableListOf<GeoPoint>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0) lower.removeAt(lower.lastIndex)
            lower.add(p)
        }
        val upper = mutableListOf<GeoPoint>()
        for (p in sorted.reversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0) upper.removeAt(upper.lastIndex)
            upper.add(p)
        }
        lower.removeAt(lower.lastIndex)
        upper.removeAt(upper.lastIndex)
        return lower + upper
    }

    private fun approxPolyDpClosed(pts: List<GeoPoint>, eps: Double): List<GeoPoint> {
        if (pts.size <= 3) return pts
        // Find two farthest points to split closed loop cleanly
        var p1 = 0; var p2 = pts.size / 2
        var bestD = -1.0
        for (i in pts.indices) {
            val d = pts[0].distTo(pts[i])
            if (d > bestD) { bestD = d; p2 = i }
        }
        val arc1 = rdp(pts.subList(p1, p2 + 1), eps)
        val arc2 = rdp(pts.subList(p2, pts.size) + pts[0], eps)
        val merged = (arc1.dropLast(1) + arc2.dropLast(1)).toMutableList()
        // Prune near-collinear vertices
        var changed = true
        while (changed && merged.size > 3) {
            changed = false
            for (i in merged.indices) {
                val prev = merged[(i - 1 + merged.size) % merged.size]
                val cur = merged[i]
                val next = merged[(i + 1) % merged.size]
                if (perpDistance(cur, prev, next) < eps) {
                    merged.removeAt(i); changed = true; break
                }
            }
        }
        return merged
    }

    private fun rdp(pts: List<GeoPoint>, eps: Double): List<GeoPoint> {
        if (pts.size <= 2) return pts
        var maxD = 0.0; var idx = 0
        for (i in 1 until pts.lastIndex) {
            val d = perpDistance(pts[i], pts.first(), pts.last())
            if (d > maxD) { maxD = d; idx = i }
        }
        return if (maxD > eps) {
            val left = rdp(pts.subList(0, idx + 1), eps)
            val right = rdp(pts.subList(idx, pts.size), eps)
            left.dropLast(1) + right
        } else listOf(pts.first(), pts.last())
    }

    private fun perpDistance(p: GeoPoint, a: GeoPoint, b: GeoPoint): Double {
        val dx = b.x - a.x; val dy = b.y - a.y
        val len = hypot(dx, dy)
        return if (len < 1e-9) p.distTo(a) else abs(dy * p.x - dx * p.y + b.x * a.y - b.y * a.x) / len
    }

    private fun polygonPerimeter(pts: List<GeoPoint>): Double =
        pts.indices.sumOf { i -> pts[i].distTo(pts[(i + 1) % pts.size]) }

    private fun polygonArea(pts: List<GeoPoint>): Double {
        var s = 0.0
        for (i in pts.indices) {
            val j = (i + 1) % pts.size
            s += pts[i].x * pts[j].y - pts[j].x * pts[i].y
        }
        return abs(s) / 2.0
    }

    private fun computeInteriorAngles(pts: List<GeoPoint>): List<Double> {
        val n = pts.size
        return (0 until n).map { i ->
            val prev = pts[(i - 1 + n) % n]; val cur = pts[i]; val next = pts[(i + 1) % n]
            val ux = prev.x - cur.x; val uy = prev.y - cur.y
            val vx = next.x - cur.x; val vy = next.y - cur.y
            val dot = ux * vx + uy * vy
            val mag = hypot(ux, uy) * hypot(vx, vy)
            if (mag < 1e-9) 0.0 else Math.toDegrees(acos((dot / mag).coerceIn(-1.0, 1.0)))
        }
    }
}
