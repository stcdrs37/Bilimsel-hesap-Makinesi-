package com.example.cghesap.engine.pattern

import com.example.cghesap.engine.core.CalcValue
import com.example.cghesap.engine.core.NumberFormatter
import com.example.cghesap.engine.func.SpecialFunctions
import com.example.cghesap.engine.matrix.MatrixEngine
import kotlin.math.*

data class PatternCandidate(
    val typeName: String,
    val formula: String,
    val nextTerms: List<Double>,
    val confidencePercent: Int,
    val complexityScore: Int, // lower is simpler (Occam's razor)
    val recursionRule: String = ""
)

data class PatternSearchResult(
    val input: List<Double>,
    val candidates: List<PatternCandidate>,
    val warning: String?
)

/**
 * Offline, lightweight rule-based + statistical sequence/pattern finder (<= 2s budget).
 * Supports: Arithmetic, Geometric, Polynomial Differences (deg 2..4), Linear Recurrences
 * (Fibonacci/Lucas/Tribonacci/a_n = p*a_{n-1} + q*a_{n-2}), Powers/Factorials, Known Sequences
 * (Primes, Triangular, Square, Cube, Catalan), Alternating Signs, Periodic, Product/Sum of seqs,
 * and Digit-Sum transforms.
 */
object PatternFinder {

    private const val EPS = 1e-7

    fun findPatterns(
        terms: List<Double>,
        nextCount: Int = 5,
        timeoutMs: Long = 2000L
    ): PatternSearchResult {
        if (terms.size < 3) {
            return PatternSearchResult(
                terms,
                emptyList(),
                "En az 3 terim girin (yetersiz veri; tahmin güvenilir değil)."
            )
        }
        val deadline = System.currentTimeMillis() + timeoutMs
        val found = mutableListOf<PatternCandidate>()

        // 1. Constant
        if (terms.all { abs(it - terms[0]) < EPS }) {
            found.add(PatternCandidate("Sabit Dizi", "aₙ = ${fmt(terms[0])}", List(nextCount) { terms[0] }, 99, 1, "aₙ₊₁ = aₙ"))
        }

        // 2. Arithmetic
        detectArithmetic(terms, nextCount)?.let { found.add(it) }

        // 3. Geometric
        detectGeometric(terms, nextCount)?.let { found.add(it) }

        // 4. Alternating sign arithmetic / geometric
        detectAlternating(terms, nextCount)?.let { found.add(it) }

        // 5. Known mathematical sequences (Primes, Factorials, Squares, Cubes, Powers of k, Triangular, Catalan)
        if (System.currentTimeMillis() < deadline) {
            found.addAll(detectKnownSequences(terms, nextCount))
        }

        // 6. Polynomial differences (degree 2, 3, 4)
        if (System.currentTimeMillis() < deadline) {
            detectPolynomialDifferences(terms, nextCount)?.let { found.add(it) }
        }

        // 7. Linear recurrence order 2 (Fibonacci / Lucas / a_n = p*a_{n-1} + q*a_{n-2} + c) & order 3
        if (System.currentTimeMillis() < deadline) {
            detectLinearRecurrence(terms, nextCount)?.let { found.add(it) }
        }

        // 8. Periodic / repeating cycle
        if (System.currentTimeMillis() < deadline) {
            detectPeriodic(terms, nextCount)?.let { found.add(it) }
        }

        // 9. Interleaved (odd/even subsequences)
        if (System.currentTimeMillis() < deadline && terms.size >= 6) {
            detectInterleaved(terms, nextCount)?.let { found.add(it) }
        }

        // 10. Product of two simple progressions (e.g. n * 2^n, n*(n+1))
        if (System.currentTimeMillis() < deadline) {
            detectProductComposite(terms, nextCount)?.let { found.add(it) }
        }

        // 11. Digit-sum transform (a_n = a_{n-1} + digitSum(a_{n-1}))
        if (System.currentTimeMillis() < deadline) {
            detectDigitSum(terms, nextCount)?.let { found.add(it) }
        }

        // Rank by confidence desc, then simplicity (Occam) asc; deduplicate identical nextTerms
        val top3 = found
            .sortedWith(compareByDescending<PatternCandidate> { it.confidencePercent }.thenBy { it.complexityScore })
            .distinctBy { it.typeName + ":" + it.formula }
            .take(3)

        val warn = if (top3.isEmpty()) "Belirgin bir örüntü bulunamadı." else "Not: Bu yalnızca kural tabanlı bir tahmindir."
        return PatternSearchResult(terms, top3, warn)
    }

    private fun fmt(v: Double): String = NumberFormatter.formatDoubleShort(v)

    private fun detectArithmetic(t: List<Double>, k: Int): PatternCandidate? {
        val d = t[1] - t[0]
        if (abs(d) < EPS) return null
        if ((1 until t.size).all { abs((t[it] - t[it - 1]) - d) < EPS }) {
            val next = (1..k).map { t.last() + d * it }
            val a0 = t[0] - d
            val a0Str = if (abs(a0) < EPS) "" else if (a0 > 0) " + ${fmt(a0)}" else " − ${fmt(-a0)}"
            val formula = "aₙ = ${fmt(d)}n$a0Str"
            val conf = min(98, 78 + t.size * 4)
            return PatternCandidate("Aritmetik Dizi", formula, next, conf, 2, "aₙ₊₁ = aₙ + ${fmt(d)}")
        }
        return null
    }

    private fun detectGeometric(t: List<Double>, k: Int): PatternCandidate? {
        if (t.any { abs(it) < EPS }) return null
        val r = t[1] / t[0]
        if (abs(r - 1.0) < EPS) return null
        if ((1 until t.size).all { abs((t[it] / t[it - 1]) - r) < 1e-6 * max(1.0, abs(r)) }) {
            val next = (1..k).map { t.last() * r.pow(it) }
            val formula = "aₙ = ${fmt(t[0])}·(${fmt(r)})^(n−1)"
            val conf = min(98, 78 + t.size * 4)
            return PatternCandidate("Geometrik Dizi", formula, next, conf, 2, "aₙ₊₁ = ${fmt(r)}·aₙ")
        }
        return null
    }

    private fun detectAlternating(t: List<Double>, k: Int): PatternCandidate? {
        val signsAlt = (1 until t.size).all { t[it] * t[it - 1] < 0 }
        if (!signsAlt) return null
        val mags = t.map { abs(it) }
        val arith = detectArithmetic(mags, k)
        if (arith != null) {
            val startSign = if (t[0] >= 0) 1.0 else -1.0
            val next = arith.nextTerms.mapIndexed { idx, v ->
                val s = startSign * (-1.0).pow(t.size + idx)
                s * v
            }
            val signPrefix = if (t[0] >= 0) "(−1)^(n−1)" else "(−1)^n"
            return PatternCandidate("Alternatif İşaretli Aritmetik", "aₙ = $signPrefix·(${arith.formula.removePrefix("aₙ = ")})", next, min(94, 74 + t.size * 3), 3)
        }
        return null
    }

    private fun detectKnownSequences(t: List<Double>, k: Int): List<PatternCandidate> {
        val out = mutableListOf<PatternCandidate>()
        val ints = t.map { round(it).toLong() }
        val allInt = t.indices.all { abs(t[it] - ints[it]) < EPS }
        if (!allInt) return out

        // Primes
        if (ints.all { it >= 2 && SpecialFunctions.isPrime(java.math.BigInteger.valueOf(it)) }) {
            val consecutive = (0 until ints.size - 1).all {
                SpecialFunctions.nextPrime(java.math.BigInteger.valueOf(ints[it])).toLong() == ints[it + 1]
            }
            if (consecutive) {
                var cur = java.math.BigInteger.valueOf(ints.last())
                val next = (1..k).map { cur = SpecialFunctions.nextPrime(cur); cur.toDouble() }
                out.add(PatternCandidate("Asal Sayılar", "aₙ = pₙ (ardışık asallar)", next, min(97, 80 + t.size * 3), 2))
            }
        }

        // Factorials n! (offset s >= 0)
        for (offset in 0..3) {
            if (ints.indices.all { i -> SpecialFunctions.factorialBigInt(i + offset).toLong() == ints[i] }) {
                val next = (0 until k).map { i -> SpecialFunctions.factorialBigInt(ints.size + offset + i).toDouble() }
                val label = if (offset == 1) "aₙ = n!" else if (offset == 0) "aₙ = (n−1)!" else "aₙ = (n+${offset - 1})!"
                out.add(PatternCandidate("Faktöriyel Dizisi", label, next, min(97, 82 + t.size * 3), 2))
                break
            }
        }

        // Powers: n^2, n^3 (with offset)
        for (p in 2..3) {
            for (offset in 0..3) {
                if (ints.indices.all { i -> (i + offset).toDouble().pow(p).toLong() == ints[i] }) {
                    val next = (0 until k).map { i -> (ints.size + offset + i).toDouble().pow(p) }
                    val nPart = when (offset) { 1 -> "n"; 0 -> "(n−1)"; else -> "(n+${offset - 1})" }
                    val sup = if (p == 2) "²" else "³"
                    out.add(PatternCandidate(if (p == 2) "Kare Sayılar" else "Küp Sayılar", "aₙ = $nPart$sup", next, min(96, 80 + t.size * 3), 2))
                    break
                }
            }
        }

        // Triangular numbers n(n+1)/2
        for (offset in 1..3) {
            if (ints.indices.all { i -> val m = (i + offset).toLong(); m * (m + 1) / 2 == ints[i] }) {
                val next = (0 until k).map { i -> val m = (ints.size + offset + i).toDouble(); m * (m + 1) / 2 }
                out.add(PatternCandidate("Üçgensel Sayılar", "aₙ = n(n+1)/2", next, min(96, 80 + t.size * 3), 2))
                break
            }
        }

        // Catalan numbers
        if (ints.size >= 4 && ints.indices.all { i ->
                val c = SpecialFunctions.catalan(i).toLong()
                c == ints[i]
            }) {
            val next = (0 until k).map { i -> SpecialFunctions.catalan(ints.size + i).toDouble() }
            out.add(PatternCandidate("Catalan Sayıları", "aₙ = C(2n,n)/(n+1)", next, 95, 3))
        }

        return out
    }

    private fun detectPolynomialDifferences(t: List<Double>, k: Int): PatternCandidate? {
        val maxDeg = min(4, t.size - 2)
        if (maxDeg < 2) return null
        val rows = mutableListOf(t.toMutableList())
        for (deg in 1..maxDeg) {
            val prev = rows.last()
            val diff = MutableList(prev.size - 1) { i -> prev[i + 1] - prev[i] }
            rows.add(diff)
            if (deg >= 2 && diff.size >= 2 && diff.all { abs(it - diff[0]) < 1e-5 } && abs(diff[0]) > EPS) {
                // Extend table forward k times
                val extRows = rows.map { it.toMutableList() }
                repeat(k) {
                    extRows[deg].add(diff[0])
                    for (r in deg - 1 downTo 0) {
                        extRows[r].add(extRows[r].last() + extRows[r + 1].last())
                    }
                }
                val next = extRows[0].takeLast(k)
                // Fit exact polynomial coefficients using Vandermonde
                val m = deg + 1
                val mat = List(m) { r -> List(m) { c -> (r + 1).toDouble().pow(deg - c) } }
                val rhs = t.take(m)
                val sol = MatrixEngine.solveLinearSystem(CalcValue.MatrixVal(m, m, mat), rhs)
                val formula = if (sol.status == "UNIQUE") {
                    "aₙ = " + sol.solution.mapIndexedNotNull { idx, c ->
                        if (abs(c) < 1e-8) null else {
                            val p = deg - idx
                            when (p) { 0 -> fmt(c); 1 -> "${fmt(c)}n"; else -> "${fmt(c)}n^$p" }
                        }
                    }.joinToString(" + ").replace("+ −", "− ")
                } else "$deg. Derece Polinom Dizi"
                val conf = min(94, 70 + (t.size - deg) * 5)
                return PatternCandidate("$deg. Derece Polinom Fark", formula, next, conf, deg + 2)
            }
        }
        return null
    }

    private fun detectLinearRecurrence(t: List<Double>, k: Int): PatternCandidate? {
        // Order 2: a_n = p*a_{n-1} + q*a_{n-2} (requires >= 4 terms)
        if (t.size >= 4) {
            val aMat = CalcValue.MatrixVal(2, 2, listOf(listOf(t[1], t[0]), listOf(t[2], t[1])))
            val sol = MatrixEngine.solveLinearSystem(aMat, listOf(t[2], t[3]))
            if (sol.status == "UNIQUE") {
                val p = sol.solution[0]; val q = sol.solution[1]
                val ok = (2 until t.size).all { i -> abs(p * t[i - 1] + q * t[i - 2] - t[i]) < 1e-5 * max(1.0, abs(t[i])) }
                if (ok && abs(q) > 1e-6) {
                    val seq = t.toMutableList()
                    repeat(k) { seq.add(p * seq[seq.lastIndex] + q * seq[seq.lastIndex - 1]) }
                    val name = if (abs(p - 1.0) < EPS && abs(q - 1.0) < EPS) "Fibonacci Türevi" else "Doğrusal Özyinelemeli (2. Der.)"
                    val rec = "aₙ = ${fmt(p)}·aₙ₋₁ + ${fmt(q)}·aₙ₋₂"
                    return PatternCandidate(name, rec, seq.takeLast(k), min(96, 76 + t.size * 3), 3, rec)
                }
            }
        }
        // Order 1 affine: a_n = p*a_{n-1} + c
        if (t.size >= 4) {
            val aMat = CalcValue.MatrixVal(2, 2, listOf(listOf(t[0], 1.0), listOf(t[1], 1.0)))
            val sol = MatrixEngine.solveLinearSystem(aMat, listOf(t[1], t[2]))
            if (sol.status == "UNIQUE") {
                val p = sol.solution[0]; val c = sol.solution[1]
                if (abs(p - 1.0) > EPS && abs(c) > EPS && (1 until t.size).all { i -> abs(p * t[i - 1] + c - t[i]) < 1e-5 }) {
                    val seq = t.toMutableList()
                    repeat(k) { seq.add(p * seq.last() + c) }
                    val rec = "aₙ = ${fmt(p)}·aₙ₋₁ + ${fmt(c)}"
                    return PatternCandidate("Afin Özyinelemeli Dizi", rec, seq.takeLast(k), min(94, 72 + t.size * 3), 3, rec)
                }
            }
        }
        return null
    }

    private fun detectPeriodic(t: List<Double>, k: Int): PatternCandidate? {
        for (period in 2..(t.size / 2)) {
            if (t.indices.all { i -> abs(t[i] - t[i % period]) < EPS }) {
                val next = (0 until k).map { i -> t[(t.size + i) % period] }
                return PatternCandidate("Periyodik Dizi (T=$period)", "aₙ = a_(n mod $period)", next, min(92, 70 + t.size * 3), 3)
            }
        }
        return null
    }

    private fun detectInterleaved(t: List<Double>, k: Int): PatternCandidate? {
        val odd = t.filterIndexed { i, _ -> i % 2 == 0 }
        val even = t.filterIndexed { i, _ -> i % 2 == 1 }
        val pOdd = detectArithmetic(odd, k) ?: detectGeometric(odd, k) ?: return null
        val pEven = detectArithmetic(even, k) ?: detectGeometric(even, k) ?: return null
        val next = mutableListOf<Double>()
        var oi = 0; var ei = 0
        for (i in t.size until t.size + k) {
            if (i % 2 == 0) next.add(pOdd.nextTerms[oi++]) else next.add(pEven.nextTerms[ei++])
        }
        return PatternCandidate("İç İçe İki Dizi", "Tek: ${pOdd.formula}; Çift: ${pEven.formula}", next, 85, 5)
    }

    private fun detectProductComposite(t: List<Double>, k: Int): PatternCandidate? {
        // Test n * r^(n-1)
        val divN = t.mapIndexed { i, v -> v / (i + 1) }
        val g = detectGeometric(divN, k)
        if (g != null) {
            val next = g.nextTerms.mapIndexed { idx, v -> v * (t.size + idx + 1) }
            return PatternCandidate("Çarpım Dizisi (n·Geometrik)", "aₙ = n·(${g.formula.removePrefix("aₙ = ")})", next, 90, 4)
        }
        return null
    }

    private fun detectDigitSum(t: List<Double>, k: Int): PatternCandidate? {
        val ints = t.map { round(it).toLong() }
        if (!t.indices.all { abs(t[it] - ints[it]) < EPS } || ints.any { it < 0 }) return null
        fun dSum(x: Long): Long = x.toString().sumOf { (it - '0').toLong() }
        if ((1 until ints.size).all { ints[it] == ints[it - 1] + dSum(ints[it - 1]) }) {
            val next = mutableListOf<Double>()
            var cur = ints.last()
            repeat(k) { cur += dSum(cur); next.add(cur.toDouble()) }
            return PatternCandidate("Rakam Toplamı Dizisi", "aₙ = aₙ₋₁ + rakamToplamı(aₙ₋₁)", next, 88, 4)
        }
        return null
    }
}
