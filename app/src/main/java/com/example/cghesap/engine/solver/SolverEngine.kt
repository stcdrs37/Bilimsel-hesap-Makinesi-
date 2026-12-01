package com.example.cghesap.engine.solver

import com.example.cghesap.engine.complex.Complex
import com.example.cghesap.engine.core.*
import com.example.cghesap.engine.matrix.LinearSystemSolution
import com.example.cghesap.engine.matrix.MatrixEngine
import kotlin.math.*

data class SolverResult(
    val root: Double,
    val residual: Double,
    val iterations: Int,
    val method: String
)

data class QuadraticInfo(
    val roots: List<Complex>,
    val discriminant: Double,
    val vertexX: Double,
    val vertexY: Double
)

data class OdePoint(val x: Double, val y: Double)

data class SimplexResult(
    val optimalValue: Double,
    val variables: List<Double>,
    val status: String
)

object SolverEngine {

    /** Linear system 2..6 unknowns via RREF with step trace */
    fun solveLinear(a: List<List<Double>>, b: List<Double>): LinearSystemSolution {
        val m = CalcValue.MatrixVal(a.size, a.first().size, a)
        return MatrixEngine.solveLinearSystem(m, b)
    }

    /** Quadratic details (discriminant, vertex, exact/complex roots) */
    fun solveQuadratic(a: Double, b: Double, c: Double): QuadraticInfo {
        if (abs(a) < 1e-15) throw CalcException(CalcErrorType.ARGUMENT, "a ≠ 0 olmalı")
        val disc = b * b - 4 * a * c
        val vx = -b / (2 * a)
        val vy = a * vx * vx + b * vx + c
        val roots = if (disc >= 0) {
            val s = sqrt(disc)
            listOf(Complex((-b + s) / (2 * a), 0.0), Complex((-b - s) / (2 * a), 0.0))
        } else {
            val s = sqrt(-disc)
            listOf(Complex(-b / (2 * a), s / (2 * a)), Complex(-b / (2 * a), -s / (2 * a)))
        }
        return QuadraticInfo(roots, disc, vx, vy)
    }

    /**
     * Polynomial root finder for degree 1..10 using Durand-Kerner complex iteration.
     * coeffs = [a_n, a_{n-1}, ..., a_0] (highest power first).
     */
    fun solvePolynomial(coeffs: List<Double>): List<Complex> {
        val trimmed = coeffs.dropWhile { abs(it) < 1e-14 }
        val deg = trimmed.size - 1
        if (deg < 1 || deg > 10) throw CalcException(CalcErrorType.ARGUMENT, "Polinom derecesi 1..10 olmalı")
        val lead = trimmed[0]
        val monic = trimmed.map { it / lead }
        if (deg == 1) return listOf(Complex(-monic[1], 0.0))
        if (deg == 2) return solveQuadratic(monic[0], monic[1], monic[2]).roots

        fun evalPoly(z: Complex): Complex {
            var acc = Complex(monic[0], 0.0)
            for (i in 1..deg) acc = acc * z + Complex(monic[i], 0.0)
            return acc
        }

        // Cauchy bound radius for initial circular roots
        val radius = 1.0 + (1..deg).maxOf { abs(monic[it]) }
        val roots = Array(deg) { k ->
            val angle = 2.0 * PI * k / deg + 0.13
            Complex(radius * cos(angle), radius * sin(angle))
        }

        for (iter in 0 until 500) {
            var maxDelta = 0.0
            for (i in 0 until deg) {
                var denom = Complex.ONE
                for (j in 0 until deg) {
                    if (i != j) denom *= (roots[i] - roots[j])
                }
                if (denom.abs < 1e-15) continue
                val delta = evalPoly(roots[i]) / denom
                roots[i] = roots[i] - delta
                maxDelta = max(maxDelta, delta.abs)
            }
            if (maxDelta < 1e-13) break
        }
        return roots.map { r ->
            Complex(if (abs(r.re) < 1e-11) 0.0 else r.re, if (abs(r.im) < 1e-10) 0.0 else r.im)
        }.sortedByDescending { it.re }
    }

    /** Brent's root finder on bracket [a, b] */
    fun brent(f: (Double) -> Double, aIn: Double, bIn: Double, tol: Double = 1e-12): SolverResult {
        var a = aIn; var b = bIn
        var fa = f(a); var fb = f(b)
        if (fa * fb > 0.0) throw CalcException(CalcErrorType.CONVERGENCE, "Aralıkta işaret değişimi yok")
        if (abs(fa) < abs(fb)) { val t = a; a = b; b = t; val ft = fa; fa = fb; fb = ft }
        var c = a; var fc = fa; var d = b - a; var e = d
        for (iter in 1..200) {
            if (abs(fb) < tol) return SolverResult(b, fb, iter, "Brent")
            if (fa * fb > 0.0) { c = a; fc = fa; d = b - a; e = d }
            if (abs(fc) < abs(fb)) { a = b; b = c; c = a; fa = fb; fb = fc; fc = fa }
            val m = 0.5 * (c - b)
            val tol1 = 2.0 * 1e-15 * abs(b) + 0.5 * tol
            if (abs(m) <= tol1 || fb == 0.0) return SolverResult(b, fb, iter, "Brent")
            if (abs(e) >= tol1 && abs(fa) > abs(fb)) {
                val s = fb / fa
                val p: Double; val q: Double
                if (a == c) {
                    p = 2.0 * m * s; q = 1.0 - s
                } else {
                    val q0 = fa / fc; val r = fb / fc
                    p = s * (2.0 * m * q0 * (q0 - r) - (b - a) * (r - 1.0))
                    q = (q0 - 1.0) * (r - 1.0) * (s - 1.0)
                }
                val pAbs = if (p > 0) p else -p
                val qAdj = if (p > 0) -q else q
                if (2.0 * pAbs < min(3.0 * m * qAdj - abs(tol1 * qAdj), abs(e * qAdj))) {
                    e = d; d = pAbs / qAdj
                } else { d = m; e = m }
            } else { d = m; e = m }
            a = b; fa = fb
            b += if (abs(d) > tol1) d else if (m > 0) tol1 else -tol1
            fb = f(b)
        }
        return SolverResult(b, fb, 200, "Brent")
    }

    /** General SOLVE: tries Newton-Raphson from guess, falls back to bracket scan + Brent */
    fun solveEquation(f: (Double) -> Double, guess: Double = 1.0, lower: Double = -100.0, upper: Double = 100.0): SolverResult {
        // 1. Try Newton-Raphson from guess
        var x = guess
        for (iter in 1..80) {
            val fx = runCatching { f(x) }.getOrNull() ?: break
            if (!fx.isFinite()) break
            if (abs(fx) < 1e-11) return SolverResult(x, fx, iter, "Newton")
            val h = max(1e-6, abs(x) * 1e-6)
            val dfx = runCatching { (f(x + h) - f(x - h)) / (2 * h) }.getOrNull() ?: break
            if (abs(dfx) < 1e-14) break
            val next = x - fx / dfx
            if (abs(next - x) < 1e-12 * max(1.0, abs(next))) {
                val fn = runCatching { f(next) }.getOrDefault(fx)
                if (abs(fn) < 1e-8) return SolverResult(next, fn, iter, "Newton")
            }
            x = next
        }
        // 2. Bracket scan in [lower, upper]
        val roots = scanRoots(f, lower, upper, 200)
        if (roots.isNotEmpty()) {
            val closest = roots.minByOrNull { abs(it - guess) }!!
            return SolverResult(closest, f(closest), 1, "Brent")
        }
        throw CalcException(CalcErrorType.CONVERGENCE, "Kök bulunamadı; tahmin/aralık değiştirin")
    }

    fun scanRoots(f: (Double) -> Double, lower: Double, upper: Double, steps: Int = 200): List<Double> {
        val found = mutableListOf<Double>()
        val dx = (upper - lower) / steps
        var xPrev = lower
        var fPrev = runCatching { f(xPrev) }.getOrDefault(Double.NaN)
        for (i in 1..steps) {
            val xCur = lower + i * dx
            val fCur = runCatching { f(xCur) }.getOrDefault(Double.NaN)
            if (fPrev.isFinite() && fCur.isFinite()) {
                if (abs(fCur) < 1e-11) {
                    if (found.none { abs(it - xCur) < 1e-5 }) found.add(xCur)
                } else if (fPrev * fCur < 0.0) {
                    runCatching { brent(f, xPrev, xCur) }.getOrNull()?.let { res ->
                        if (found.none { abs(it - res.root) < 1e-5 }) found.add(res.root)
                    }
                }
            }
            xPrev = xCur; fPrev = fCur
        }
        return found
    }

    /** Golden-section univariate minimization on [a, b] */
    fun minimize(f: (Double) -> Double, aIn: Double, bIn: Double, tol: Double = 1e-10): Pair<Double, Double> {
        val gr = (sqrt(5.0) - 1.0) / 2.0
        var a = aIn; var b = bIn
        var c = b - gr * (b - a)
        var d = a + gr * (b - a)
        var fc = f(c); var fd = f(d)
        var iter = 0
        while (abs(b - a) > tol && iter++ < 200) {
            if (fc < fd) {
                b = d; d = c; fd = fc; c = b - gr * (b - a); fc = f(c)
            } else {
                a = c; c = d; fc = fd; d = a + gr * (b - a); fd = f(d)
            }
        }
        val x = 0.5 * (a + b)
        return x to f(x)
    }

    /** ODE Solver: dy/dx = f(x, y), y(x0) = y0 using RK4 */
    fun solveOdeRk4(f: (Double, Double) -> Double, x0: Double, y0: Double, xEnd: Double, steps: Int = 50): List<OdePoint> {
        val n = steps.coerceIn(1, 5000)
        val h = (xEnd - x0) / n
        val pts = mutableListOf(OdePoint(x0, y0))
        var x = x0; var y = y0
        for (i in 0 until n) {
            val k1 = f(x, y)
            val k2 = f(x + 0.5 * h, y + 0.5 * h * k1)
            val k3 = f(x + 0.5 * h, y + 0.5 * h * k2)
            val k4 = f(x + h, y + h * k3)
            y += (h / 6.0) * (k1 + 2 * k2 + 2 * k3 + k4)
            x += h
            pts.add(OdePoint(x, y))
        }
        return pts
    }

    /** Standard-form Simplex LP maximizer: max c^T x s.t. Ax <= b, x >= 0 */
    fun simplexMaximize(c: DoubleArray, a: Array<DoubleArray>, b: DoubleArray): SimplexResult {
        val m = b.size; val n = c.size
        val cols = n + m + 1
        val tab = Array(m + 1) { DoubleArray(cols) }
        for (i in 0 until m) {
            for (j in 0 until n) tab[i][j] = a[i][j]
            tab[i][n + i] = 1.0
            tab[i][cols - 1] = b[i]
        }
        for (j in 0 until n) tab[m][j] = -c[j]
        val basis = IntArray(m) { n + it }

        for (iter in 0 until 200) {
            var enter = -1
            var minVal = -1e-9
            for (j in 0 until cols - 1) {
                if (tab[m][j] < minVal) { minVal = tab[m][j]; enter = j }
            }
            if (enter == -1) break
            var leave = -1; var minRatio = Double.POSITIVE_INFINITY
            for (i in 0 until m) {
                if (tab[i][enter] > 1e-10) {
                    val ratio = tab[i][cols - 1] / tab[i][enter]
                    if (ratio < minRatio) { minRatio = ratio; leave = i }
                }
            }
            if (leave == -1) return SimplexResult(Double.POSITIVE_INFINITY, emptyList(), "Sınırsız")
            val piv = tab[leave][enter]
            for (j in 0 until cols) tab[leave][j] /= piv
            for (i in 0..m) {
                if (i == leave) continue
                val f = tab[i][enter]
                for (j in 0 until cols) tab[i][j] -= f * tab[leave][j]
            }
            basis[leave] = enter
        }
        val vars = DoubleArray(n)
        for (i in 0 until m) if (basis[i] < n) vars[basis[i]] = tab[i][cols - 1]
        return SimplexResult(tab[m][cols - 1], vars.toList(), "Optimal")
    }
}
