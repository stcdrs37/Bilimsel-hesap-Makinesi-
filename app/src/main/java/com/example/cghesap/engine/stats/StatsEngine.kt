package com.example.cghesap.engine.stats

import com.example.cghesap.engine.calculus.CalculusEngine
import com.example.cghesap.engine.core.*
import com.example.cghesap.engine.func.SpecialFunctions
import com.example.cghesap.engine.matrix.MatrixEngine
import kotlin.math.*

data class OneVarStats(
    val n: Int,
    val sumX: Double,
    val sumX2: Double,
    val mean: Double,
    val median: Double,
    val mode: Double?,
    val min: Double,
    val max: Double,
    val q1: Double,
    val q3: Double,
    val iqr: Double,
    val range: Double,
    val sx: Double,
    val sigmaX: Double,
    val variance: Double,
    val skewness: Double,
    val kurtosis: Double,
    val geoMean: Double?,
    val harmMean: Double?
)

enum class RegressionType(val label: String) {
    LINEAR("ax+b"),
    QUADRATIC("ax²+bx+c"),
    CUBIC("ax³+bx²+cx+d"),
    QUARTIC("ax⁴+…+e"),
    LOGARITHMIC("a+b·ln(x)"),
    EXP_E("a·e^(bx)"),
    EXP_AB("a·b^x"),
    POWER("a·x^b"),
    INVERSE("a+b/x")
}

data class RegressionResult(
    val type: RegressionType,
    val coeffs: List<Double>,
    val r: Double,
    val r2: Double,
    val formulaText: String,
    val predict: (Double) -> Double
)

data class HypothesisTestResult(
    val testName: String,
    val statistic: Double,
    val pValue: Double,
    val ciLow: Double,
    val ciHigh: Double,
    val decision: String
)

object StatsEngine {

    fun oneVar(raw: List<Double>, freqs: List<Double>? = null): OneVarStats {
        if (raw.isEmpty()) throw CalcException(CalcErrorType.ARGUMENT, "Liste boş")
        val data = if (freqs == null) raw else {
            val exp = mutableListOf<Double>()
            raw.indices.forEach { i ->
                val f = freqs.getOrElse(i) { 1.0 }.toInt().coerceAtLeast(0)
                repeat(f) { exp.add(raw[i]) }
            }
            exp
        }
        if (data.isEmpty()) throw CalcException(CalcErrorType.ARGUMENT)
        val n = data.size
        val sorted = data.sorted()
        val sumX = data.sum()
        val sumX2 = data.sumOf { it * it }
        val mean = sumX / n
        val ss = data.sumOf { (it - mean).pow(2) }
        val popVar = ss / n
        val sampleVar = if (n > 1) ss / (n - 1) else 0.0
        val sigmaX = sqrt(popVar)
        val sx = sqrt(sampleVar)

        fun percentile(p: Double): Double {
            val idx = p * (n - 1)
            val lo = floor(idx).toInt(); val hi = ceil(idx).toInt()
            return sorted[lo] + (idx - lo) * (sorted[hi] - sorted[lo])
        }

        val med = percentile(0.5)
        val q1 = percentile(0.25)
        val q3 = percentile(0.75)

        val freqMap = data.groupingBy { it }.eachCount()
        val maxFreq = freqMap.values.maxOrNull() ?: 1
        val mode = if (maxFreq > 1) freqMap.entries.first { it.value == maxFreq }.key else null

        val skew = if (sigmaX > 0 && n > 2) data.sumOf { ((it - mean) / sigmaX).pow(3) } / n else 0.0
        val kurt = if (sigmaX > 0 && n > 3) data.sumOf { ((it - mean) / sigmaX).pow(4) } / n - 3.0 else 0.0
        val geo = if (data.all { it > 0 }) exp(data.sumOf { ln(it) } / n) else null
        val harm = if (data.all { it != 0.0 }) n / data.sumOf { 1.0 / it } else null

        return OneVarStats(
            n, sumX, sumX2, mean, med, mode, sorted.first(), sorted.last(),
            q1, q3, q3 - q1, sorted.last() - sorted.first(),
            sx, sigmaX, sampleVar, skew, kurt, geo, harm
        )
    }

    fun regression(xs: List<Double>, ys: List<Double>, type: RegressionType): RegressionResult {
        if (xs.size != ys.size || xs.size < 2) throw CalcException(CalcErrorType.DIMENSION, "En az 2 (x,y) noktası gerekir")
        val yMean = ys.average()
        val ssTot = ys.sumOf { (it - yMean).pow(2) }

        fun makePoly(deg: Int): RegressionResult {
            if (xs.size <= deg) throw CalcException(CalcErrorType.DIMENSION)
            val m = deg + 1
            val ata = Array(m) { r -> DoubleArray(m) { c -> xs.sumOf { it.pow(r + c) } } }
            val atb = DoubleArray(m) { r -> xs.indices.sumOf { i -> xs[i].pow(r) * ys[i] } }
            val sol = MatrixEngine.solveLinearSystem(
                CalcValue.MatrixVal(m, m, ata.map { it.toList() }),
                atb.toList()
            )
            if (sol.status != "UNIQUE") throw CalcException(CalcErrorType.MATH, "Regresyon çözülemedi")
            // Highest degree first for standard display (a*x^deg + ... + c)
            val cDesc = sol.solution.reversed()
            val pred: (Double) -> Double = { x ->
                var acc = 0.0
                for (coeff in cDesc) acc = acc * x + coeff
                acc
            }
            val ssRes = xs.indices.sumOf { i -> (ys[i] - pred(xs[i])).pow(2) }
            val r2 = if (ssTot == 0.0) 1.0 else (1.0 - ssRes / ssTot).coerceIn(0.0, 1.0)
            val r = if (deg == 1) sign(cDesc[0]) * sqrt(r2) else sqrt(r2)
            val fStr = cDesc.mapIndexed { idx, v ->
                val p = deg - idx
                val s = NumberFormatter.formatDoubleShort(v)
                when (p) { 0 -> s; 1 -> "${s}x"; else -> "${s}x^$p" }
            }.joinToString(" + ")
            return RegressionResult(type, cDesc, r, r2, "y = $fStr", pred)
        }

        return when (type) {
            RegressionType.LINEAR -> makePoly(1)
            RegressionType.QUADRATIC -> makePoly(2)
            RegressionType.CUBIC -> makePoly(3)
            RegressionType.QUARTIC -> makePoly(4)
            RegressionType.LOGARITHMIC -> {
                if (xs.any { it <= 0 }) throw CalcException(CalcErrorType.DOMAIN)
                val lin = regression(xs.map { ln(it) }, ys, RegressionType.LINEAR)
                val b = lin.coeffs[0]; val a = lin.coeffs[1]
                RegressionResult(type, listOf(a, b), lin.r, lin.r2,
                    "y = ${NumberFormatter.formatDoubleShort(a)} + ${NumberFormatter.formatDoubleShort(b)}·ln(x)") { x -> a + b * ln(x) }
            }
            RegressionType.EXP_E -> {
                if (ys.any { it <= 0 }) throw CalcException(CalcErrorType.DOMAIN)
                val lin = regression(xs, ys.map { ln(it) }, RegressionType.LINEAR)
                val b = lin.coeffs[0]; val a = exp(lin.coeffs[1])
                RegressionResult(type, listOf(a, b), lin.r, lin.r2,
                    "y = ${NumberFormatter.formatDoubleShort(a)}·e^(${NumberFormatter.formatDoubleShort(b)}x)") { x -> a * exp(b * x) }
            }
            RegressionType.EXP_AB -> {
                if (ys.any { it <= 0 }) throw CalcException(CalcErrorType.DOMAIN)
                val lin = regression(xs, ys.map { ln(it) }, RegressionType.LINEAR)
                val b = exp(lin.coeffs[0]); val a = exp(lin.coeffs[1])
                RegressionResult(type, listOf(a, b), lin.r, lin.r2,
                    "y = ${NumberFormatter.formatDoubleShort(a)}·${NumberFormatter.formatDoubleShort(b)}^x") { x -> a * b.pow(x) }
            }
            RegressionType.POWER -> {
                if (xs.any { it <= 0 } || ys.any { it <= 0 }) throw CalcException(CalcErrorType.DOMAIN)
                val lin = regression(xs.map { ln(it) }, ys.map { ln(it) }, RegressionType.LINEAR)
                val b = lin.coeffs[0]; val a = exp(lin.coeffs[1])
                RegressionResult(type, listOf(a, b), lin.r, lin.r2,
                    "y = ${NumberFormatter.formatDoubleShort(a)}·x^${NumberFormatter.formatDoubleShort(b)}") { x -> a * x.pow(b) }
            }
            RegressionType.INVERSE -> {
                if (xs.any { it == 0.0 }) throw CalcException(CalcErrorType.DOMAIN)
                val lin = regression(xs.map { 1.0 / it }, ys, RegressionType.LINEAR)
                val b = lin.coeffs[0]; val a = lin.coeffs[1]
                RegressionResult(type, listOf(a, b), lin.r, lin.r2,
                    "y = ${NumberFormatter.formatDoubleShort(a)} + ${NumberFormatter.formatDoubleShort(b)}/x") { x -> a + b / x }
            }
        }
    }

    // --- Probability Distributions ---
    fun normalPdf(x: Double, mu: Double = 0.0, sigma: Double = 1.0): Double {
        if (sigma <= 0) throw CalcException(CalcErrorType.DOMAIN)
        val z = (x - mu) / sigma
        return exp(-0.5 * z * z) / (sigma * sqrt(2.0 * PI))
    }

    fun normalCdf(x: Double, mu: Double = 0.0, sigma: Double = 1.0): Double {
        if (sigma <= 0) throw CalcException(CalcErrorType.DOMAIN)
        return 0.5 * (1.0 + SpecialFunctions.erf((x - mu) / (sigma * sqrt(2.0))))
    }

    fun normalCdfRange(a: Double, b: Double, mu: Double = 0.0, sigma: Double = 1.0): Double =
        normalCdf(b, mu, sigma) - normalCdf(a, mu, sigma)

    /** Acklam's rational approximation for inverse standard normal CDF (accuracy < 1.15e-9) */
    fun normalInvCdf(p: Double, mu: Double = 0.0, sigma: Double = 1.0): Double {
        if (p <= 0.0 || p >= 1.0 || sigma <= 0.0) throw CalcException(CalcErrorType.DOMAIN)
        val a = doubleArrayOf(-3.969683028665376e1, 2.209460984245205e2, -2.759285104469687e2, 1.383577518672690e2, -3.066479806614716e1, 2.506628277459239)
        val b = doubleArrayOf(-5.447609879822406e1, 1.615858368580409e2, -1.556989798598866e2, 6.680131188771972e1, -1.328068155288572e1)
        val c = doubleArrayOf(-7.784894002430293e-3, -3.223964580411365e-1, -2.400758277161838, -2.549732539343734, 4.374664141464968, 2.938163982698783)
        val d = doubleArrayOf(7.784695709041462e-3, 3.224671290700398e-1, 2.445134137142996, 3.754408661907416)
        val pLow = 0.02425; val pHigh = 1.0 - pLow
        val z = when {
            p < pLow -> {
                val q = sqrt(-2.0 * ln(p))
                (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) /
                        ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1.0)
            }
            p <= pHigh -> {
                val q = p - 0.5; val r = q * q
                (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q /
                        (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1.0)
            }
            else -> {
                val q = sqrt(-2.0 * ln(1.0 - p))
                -(((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) /
                        ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1.0)
            }
        }
        return mu + sigma * z
    }

    fun studentTPdf(t: Double, df: Double): Double {
        if (df <= 0) throw CalcException(CalcErrorType.DOMAIN)
        return exp(SpecialFunctions.lnGamma((df + 1) / 2) - SpecialFunctions.lnGamma(df / 2)) /
                sqrt(df * PI) * (1.0 + t * t / df).pow(-(df + 1) / 2)
    }

    fun studentTCdf(t: Double, df: Double): Double {
        if (t == 0.0) return 0.5
        val area = CalculusEngine.definiteIntegral({ x -> studentTPdf(x, df) }, 0.0, abs(t), 1e-8)
        return if (t > 0) (0.5 + area).coerceAtMost(1.0) else (0.5 - area).coerceAtLeast(0.0)
    }

    fun chiSquarePdf(x: Double, df: Double): Double {
        if (df <= 0) throw CalcException(CalcErrorType.DOMAIN)
        if (x <= 0.0) return 0.0
        val k2 = df / 2.0
        return exp((k2 - 1.0) * ln(x) - x / 2.0 - k2 * ln(2.0) - SpecialFunctions.lnGamma(k2))
    }

    fun chiSquareCdf(x: Double, df: Double): Double {
        if (x <= 0.0) return 0.0
        return CalculusEngine.definiteIntegral({ t -> chiSquarePdf(t, df) }, 1e-9, x, 1e-7).coerceIn(0.0, 1.0)
    }

    fun binomialPmf(k: Int, n: Int, p: Double): Double {
        if (k !in 0..n || p !in 0.0..1.0) return 0.0
        val comb = SpecialFunctions.nCr(n, k).toDouble()
        return comb * p.pow(k) * (1.0 - p).pow(n - k)
    }

    fun binomialCdf(k: Int, n: Int, p: Double): Double =
        (0..min(k, n)).sumOf { binomialPmf(it, n, p) }.coerceIn(0.0, 1.0)

    fun poissonPmf(k: Int, lambda: Double): Double {
        if (k < 0 || lambda <= 0) throw CalcException(CalcErrorType.DOMAIN)
        return exp(k * ln(lambda) - lambda - SpecialFunctions.lnGamma(k + 1.0))
    }

    fun poissonCdf(k: Int, lambda: Double): Double =
        (0..k).sumOf { poissonPmf(it, lambda) }.coerceIn(0.0, 1.0)

    fun exponentialCdf(x: Double, lambda: Double): Double =
        if (x <= 0.0) 0.0 else 1.0 - exp(-lambda * x)

    fun geometricPmf(k: Int, p: Double): Double =
        if (k < 1 || p !in 0.0..1.0) 0.0 else (1.0 - p).pow(k - 1) * p

    // --- Hypothesis Tests ---
    fun oneSampleZTest(mean: Double, mu0: Double, sigma: Double, n: Int, alpha: Double = 0.05): HypothesisTestResult {
        val se = sigma / sqrt(n.toDouble())
        val z = (mean - mu0) / se
        val pVal = 2.0 * (1.0 - normalCdf(abs(z)))
        val zCrit = normalInvCdf(1.0 - alpha / 2.0)
        val dec = if (pVal < alpha) "H₀ Red (p < $alpha)" else "H₀ Kabul (p ≥ $alpha)"
        return HypothesisTestResult("1-Sample Z-Test", z, pVal, mean - zCrit * se, mean + zCrit * se, dec)
    }

    fun oneSampleTTest(sample: List<Double>, mu0: Double, alpha: Double = 0.05): HypothesisTestResult {
        val st = oneVar(sample)
        val se = st.sx / sqrt(st.n.toDouble())
        val t = (st.mean - mu0) / se
        val df = (st.n - 1).toDouble()
        val pVal = 2.0 * (1.0 - studentTCdf(abs(t), df))
        val zApprox = normalInvCdf(1.0 - alpha / 2.0)
        val dec = if (pVal < alpha) "H₀ Red (p < $alpha)" else "H₀ Kabul (p ≥ $alpha)"
        return HypothesisTestResult("1-Sample t-Test (df=${df.toInt()})", t, pVal, st.mean - zApprox * se, st.mean + zApprox * se, dec)
    }

    fun chiSquareGofTest(observed: List<Double>, expected: List<Double>, alpha: Double = 0.05): HypothesisTestResult {
        if (observed.size != expected.size || observed.size < 2) throw CalcException(CalcErrorType.DIMENSION)
        val chi2 = observed.zip(expected) { o, e -> (o - e).pow(2) / e }.sum()
        val df = (observed.size - 1).toDouble()
        val pVal = (1.0 - chiSquareCdf(chi2, df)).coerceIn(0.0, 1.0)
        val dec = if (pVal < alpha) "H₀ Red" else "H₀ Kabul"
        return HypothesisTestResult("Ki-Kare Uyum (df=${df.toInt()})", chi2, pVal, 0.0, chi2, dec)
    }
}
