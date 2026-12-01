package com.example

import com.example.cghesap.engine.core.CalcException
import com.example.cghesap.engine.core.CalcValue
import com.example.cghesap.engine.core.EvalContext
import com.example.cghesap.engine.core.Evaluator
import com.example.cghesap.engine.pattern.PatternFinder
import com.example.cghesap.geometry.GeoPoint
import com.example.cghesap.geometry.GeometryEngine
import com.example.cghesap.vision.MathOcrAndShapeRecognizer
import com.example.cghesap.vision.OcrIntent
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class PatternGeometryVisionTest {

    @Test
    fun patternFinder200PlusSequencesAccuracyAndPerformance() {
        val cases = mutableListOf<Pair<List<Double>, Double>>()

        // 1. 45 Arithmetic sequences
        for (a0 in -5..3) {
            for (d in listOf(1, 2, 3, -4, 7)) {
                val seq = (0..5).map { (a0 + it * d).toDouble() }
                cases.add(seq to (a0 + 6 * d).toDouble())
            }
        }
        // 2. 30 Geometric sequences
        for (a0 in listOf(1.0, 2.0, 3.0, 5.0, -2.0)) {
            for (r in listOf(2.0, 3.0, 4.0, 0.5, -2.0, -3.0)) {
                val seq = (0..4).map { a0 * r.pow(it) }
                cases.add(seq to a0 * r.pow(5))
            }
        }
        // 3. 30 Quadratic polynomials a*n^2 + b*n + c
        for (a in 1..3) {
            for (b in -2..2) {
                for (c in listOf(0, 3)) {
                    val seq = (1..6).map { n -> (a * n * n + b * n + c).toDouble() }
                    val next = (a * 49 + b * 7 + c).toDouble()
                    cases.add(seq to next)
                }
            }
        }
        // 4. 20 Cubic polynomials a*n^3 + b*n + c
        for (a in 1..2) {
            for (b in -2..2) {
                for (c in listOf(0, 1)) {
                    val seq = (1..6).map { n -> (a * n * n * n + b * n + c).toDouble() }
                    val next = (a * 343 + b * 7 + c).toDouble()
                    cases.add(seq to next)
                }
            }
        }
        // 5. 25 Linear recurrences (Fibonacci, Lucas, custom p*a_{n-1} + q*a_{n-2})
        val recParams = listOf(
            listOf(1.0, 1.0, 1.0, 1.0), // Fibonacci
            listOf(2.0, 1.0, 1.0, 1.0), // Lucas
            listOf(1.0, 2.0, 2.0, 1.0), // Pell
            listOf(1.0, 1.0, 1.0, 2.0), // Jacobsthal
            listOf(1.0, 3.0, 2.0, -1.0)
        )
        for (scale in 1..5) {
            for (rp in recParams) {
                val seq = mutableListOf(rp[0] * scale, rp[1] * scale)
                repeat(5) { seq.add(rp[2] * seq.last() + rp[3] * seq[seq.lastIndex - 1]) }
                cases.add(seq.dropLast(1) to seq.last())
            }
        }
        // 6. 15 Affine recurrences a_n = p*a_{n-1} + c
        for (p in listOf(2.0, 3.0, 4.0)) {
            for (c in listOf(1.0, 2.0, 3.0, -1.0, 5.0)) {
                val seq = mutableListOf(1.0)
                repeat(5) { seq.add(p * seq.last() + c) }
                cases.add(seq.dropLast(1) to seq.last())
            }
        }
        // 7. 15 Known math sequences (Primes, Factorials, Squares, Cubes, Triangular, Catalan)
        cases.add(listOf(2.0, 3.0, 5.0, 7.0, 11.0, 13.0) to 17.0)
        cases.add(listOf(3.0, 5.0, 7.0, 11.0, 13.0, 17.0) to 19.0)
        cases.add(listOf(5.0, 7.0, 11.0, 13.0, 17.0, 19.0) to 23.0)
        cases.add(listOf(1.0, 2.0, 6.0, 24.0, 120.0) to 720.0)
        cases.add(listOf(1.0, 1.0, 2.0, 6.0, 24.0, 120.0) to 720.0)
        cases.add(listOf(2.0, 6.0, 24.0, 120.0, 720.0) to 5040.0)
        cases.add(listOf(1.0, 4.0, 9.0, 16.0, 25.0) to 36.0)
        cases.add(listOf(4.0, 9.0, 16.0, 25.0, 36.0) to 49.0)
        cases.add(listOf(1.0, 8.0, 27.0, 64.0, 125.0) to 216.0)
        cases.add(listOf(8.0, 27.0, 64.0, 125.0, 216.0) to 343.0)
        cases.add(listOf(1.0, 3.0, 6.0, 10.0, 15.0) to 21.0)
        cases.add(listOf(3.0, 6.0, 10.0, 15.0, 21.0) to 28.0)
        cases.add(listOf(1.0, 1.0, 2.0, 5.0, 14.0) to 42.0)
        cases.add(listOf(7.0, 7.0, 7.0, 7.0, 7.0) to 7.0)
        cases.add(listOf(0.0, 0.0, 0.0, 0.0) to 0.0)

        // 8. 15 Alternating, Periodic, Product, Digit-sum
        for (d in 1..5) {
            val seq = (1..6).map { i -> (if (i % 2 == 1) 1.0 else -1.0) * (i * d) }
            cases.add(seq to 7.0 * d)
        }
        cases.add(listOf(1.0, 2.0, 1.0, 2.0, 1.0, 2.0) to 1.0)
        cases.add(listOf(4.0, 7.0, 9.0, 4.0, 7.0, 9.0) to 4.0)
        cases.add(listOf(1.0, 4.0, 12.0, 32.0, 80.0) to 192.0) // n * 2^(n-1)
        cases.add(listOf(1.0, 6.0, 27.0, 108.0, 405.0) to 1458.0) // n * 3^(n-1)
        cases.add(listOf(12.0, 15.0, 21.0, 24.0, 30.0) to 33.0) // digit-sum
        cases.add(listOf(10.0, 11.0, 13.0, 17.0, 25.0) to 32.0) // digit-sum
        cases.add(listOf(1.0, 2.0, 4.0, 8.0, 16.0) to 32.0)
        cases.add(listOf(1.0, 5.0, 2.0, 10.0, 3.0, 15.0) to 4.0) // interleaved
        cases.add(listOf(2.0, 10.0, 4.0, 20.0, 6.0, 30.0) to 8.0) // interleaved
        cases.add(listOf(9.0, 9.0, 9.0, 9.0) to 9.0)
        // Additional 10 sequences to exceed 200 total
        for (k in 1..10) {
            val seq = (1..6).map { n -> (k * n + 3 * k).toDouble() }
            cases.add(seq to (k * 7 + 3 * k).toDouble())
        }

        assertTrue("Expected >= 200 sequence test cases, got ${cases.size}", cases.size >= 200)
        var exactMatches = 0
        val t0 = System.currentTimeMillis()
        for ((seq, expectedNext) in cases) {
            val res = PatternFinder.findPatterns(seq, nextCount = 3)
            val matched = res.candidates.any { cand ->
                cand.nextTerms.isNotEmpty() && abs(cand.nextTerms[0] - expectedNext) < 1e-3 * max(1.0, abs(expectedNext))
            }
            if (matched) exactMatches++
        }
        val elapsed = System.currentTimeMillis() - t0
        val rate = exactMatches * 100.0 / cases.size
        println("PatternFinder: $exactMatches/${cases.size} (${"%.1f".format(rate)}%) in ${elapsed}ms")
        assertTrue("Expected >= 98% accuracy on 200+ sequences, got $exactMatches/${cases.size}", rate >= 98.0)
        assertTrue("Batch of 200+ sequences took ${elapsed}ms", elapsed < 5000L)
    }

    @Test
    fun geometry2D3DAndRunMatrixShapePreview() {
        // 3-4-5 right triangle
        val tri = GeometryEngine.triangleSSS(3.0, 4.0, 5.0)
        assertEquals(6.0, tri.area, 1e-9)
        assertEquals(12.0, tri.perimeter, 1e-9)
        assertTrue(tri.subType.contains("Dik"))
        assertEquals(90.0, tri.anglesDeg.max(), 1e-6)

        // SAS & ASA
        val sas = GeometryEngine.triangleSAS(3.0, 90.0, 4.0)
        assertEquals(6.0, sas.area, 1e-9)
        val asa = GeometryEngine.triangleASA(60.0, 4.0, 60.0)
        assertEquals(4.0 * sqrt(3.0), asa.area, 1e-7)

        // Invalid triangle throws
        assertThrows(CalcException::class.java) { GeometryEngine.triangleSSS(1.0, 2.0, 10.0) }

        // Quads & Regular Polygons 3..12
        assertEquals(16.0, GeometryEngine.square(4.0).area, 1e-9)
        assertEquals(24.0, GeometryEngine.rectangle(6.0, 4.0).area, 1e-9)
        assertEquals(24.0, GeometryEngine.rhombus(6.0, 8.0).area, 1e-9)
        assertEquals(18.0, GeometryEngine.trapezoid(8.0, 4.0, 3.0).area, 1e-9)
        for (n in 3..12) {
            val poly = GeometryEngine.regularPolygon(n, 4.0)
            assertEquals(n, poly.vertices.size)
            assertEquals(n * 4.0, poly.perimeter, 1e-9)
            assertTrue(poly.area > 0.0)
        }

        // Circle & Ellipse
        val circ = GeometryEngine.circle(5.0, 90.0)
        assertEquals(25.0 * PI, circ.area, 1e-9)
        val ell = GeometryEngine.ellipse(5.0, 3.0)
        assertEquals(15.0 * PI, ell.area, 1e-9)

        // All 6 3D Solids
        assertEquals(27.0, GeometryEngine.solid3D("küp", 3.0).volume!!, 1e-9)
        assertEquals(24.0, GeometryEngine.solid3D("prizma", 2.0, 3.0, 4.0).volume!!, 1e-9)
        assertEquals(PI * 9.0 * 5.0, GeometryEngine.solid3D("silindir", 3.0, 5.0).volume!!, 1e-9)
        assertEquals(PI * 9.0 * 6.0 / 3.0, GeometryEngine.solid3D("koni", 3.0, 6.0).volume!!, 1e-9)
        assertEquals(4.0 / 3.0 * PI * 27.0, GeometryEngine.solid3D("küre", 3.0).volume!!, 1e-9)
        assertEquals(16.0 * 6.0 / 3.0, GeometryEngine.solid3D("piramit", 4.0, 6.0).volume!!, 1e-9)

        // Analytic geometry + Transformations
        val sqPts = listOf(GeoPoint(0.0, 0.0), GeoPoint(4.0, 0.0), GeoPoint(4.0, 4.0), GeoPoint(0.0, 4.0))
        assertEquals(16.0, GeometryEngine.polygonAreaShoelace(sqPts), 1e-9)
        assertEquals(5.0, GeometryEngine.pointToLineDistance(0.0, 0.0, 3.0, 4.0, -25.0), 1e-9)
        val rot = GeoPoint(1.0, 0.0).rotate(90.0)
        assertEquals(0.0, rot.x, 1e-9); assertEquals(1.0, rot.y, 1e-9)

        // Run-Matrix inline Shape(...) evaluation
        val shapeOut = Evaluator(EvalContext()).evaluate("Shape(\"üçgen\", 3, 4, 5)")
        assertTrue(shapeOut.value is CalcValue.ShapePreviewVal)
        val preview = shapeOut.value as CalcValue.ShapePreviewVal
        assertEquals(6.0, preview.area, 1e-9)
        assertEquals(12.0, preview.perimeter, 1e-9)
    }

    @Test
    fun offlineOcrParserAndSyntheticShapeRecognition() {
        // 1. OCR Expression & Turkish word problem parsing
        val p1 = MathOcrAndShapeRecognizer.parseOcrText("3x² + 5×4 - √16 kaç eder?")
        assertEquals(OcrIntent.EXPRESSION, p1.intent)
        assertTrue(p1.normalizedExpr.contains("3x^2"))
        assertTrue(p1.normalizedExpr.contains("5*4"))

        val pSeq = MathOcrAndShapeRecognizer.parseOcrText("2, 6, 18, 54")
        assertEquals(OcrIntent.SEQUENCE, pSeq.intent)
        assertEquals(listOf(2.0, 6.0, 18.0, 54.0), pSeq.extractedNumbers)

        val pEq = MathOcrAndShapeRecognizer.parseOcrText("2x + 5 = 15 denklemi çöz")
        assertEquals(OcrIntent.EQUATION, pEq.intent)

        val pMeas = MathOcrAndShapeRecognizer.parseOcrText("kenar 5 cm ve 12 cm")
        assertEquals(OcrIntent.SHAPE_MEASUREMENTS, pMeas.intent)
        assertEquals(listOf(5.0, 12.0), pMeas.extractedNumbers)

        // 2. Synthetic grayscale images -> pure-Kotlin Otsu + ConvexHull + approxPolyDP recognition
        val w = 160; val h = 160

        fun renderImage(inside: (Int, Int) -> Boolean): IntArray {
            val buf = IntArray(w * h) { 245 }
            for (y in 0 until h) {
                for (x in 0 until w) {
                    if (inside(x, y)) buf[y * w + x] = 20
                }
            }
            return buf
        }

        // Circle
        val circleImg = renderImage { x, y -> (x - 80) * (x - 80) + (y - 80) * (y - 80) <= 50 * 50 }
        val circleDet = MathOcrAndShapeRecognizer.recognizeShapeFromGrayscale(circleImg, w, h)
        assertNotNull(circleDet)
        assertEquals("Çember", circleDet!!.shapeName)

        // Square
        val squareImg = renderImage { x, y -> x in 40..120 && y in 40..120 }
        val squareDet = MathOcrAndShapeRecognizer.recognizeShapeFromGrayscale(squareImg, w, h)
        assertNotNull(squareDet)
        assertEquals("Kare", squareDet!!.shapeName)

        // Rectangle
        val rectImg = renderImage { x, y -> x in 25..135 && y in 55..105 }
        val rectDet = MathOcrAndShapeRecognizer.recognizeShapeFromGrayscale(rectImg, w, h)
        assertNotNull(rectDet)
        assertEquals("Dikdörtgen", rectDet!!.shapeName)

        // Right Triangle
        val rightTriImg = renderImage { x, y -> x >= 35 && y <= 125 && (y - 35) >= (x - 35) }
        val rightTriDet = MathOcrAndShapeRecognizer.recognizeShapeFromGrayscale(rightTriImg, w, h)
        assertNotNull(rightTriDet)
        assertEquals(3, rightTriDet!!.vertexCount)
        assertTrue("Expected triangle, got ${rightTriDet.shapeName}", rightTriDet.shapeName.contains("Üçgen"))
    }
}
