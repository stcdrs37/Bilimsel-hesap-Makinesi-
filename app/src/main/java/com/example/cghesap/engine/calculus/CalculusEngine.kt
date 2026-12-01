package com.example.cghesap.engine.calculus

import com.example.cghesap.engine.complex.Complex
import com.example.cghesap.engine.core.*
import kotlin.math.*

/**
 * Numerical & basic symbolic calculus:
 * Limits, 1st/nth/partial derivatives, Gradient, Adaptive Gauss-Kronrod G7-K15 integration,
 * Simpson/Romberg, Improper integrals, Double integrals, Summation, Product, Taylor, Fourier, FFT.
 */
object CalculusEngine {

    // 15-point Gauss-Kronrod nodes and weights on [-1, 1]
    private val XGK = doubleArrayOf(
        0.9914553711208126, 0.9491079123427585, 0.8648644233597691, 0.7415311855993944,
        0.5860872354676911, 0.4058451513773972, 0.2077849550078985, 0.0
    )
    private val WGK = doubleArrayOf(
        0.02293532201052922, 0.06309209262997855, 0.10479001032225018, 0.14065325971552592,
        0.16900472663926790, 0.19035057806478541, 0.20443294007529889, 0.20948214108472782
    )
    private val WG = doubleArrayOf(
        0.12948496616886970, 0.27970539148927667, 0.38183005050511894, 0.41795918367346939
    )

    /** 5-point Richardson extrapolated numerical derivative */
    fun derivative(f: (Double) -> Double, x: Double, order: Int = 1): Double {
        if (order <= 0) return f(x)
        if (order == 1) {
            val h = max(1e-5, abs(x) * 1e-5)
            val d1 = (-f(x + 2 * h) + 8 * f(x + h) - 8 * f(x - h) + f(x - 2 * h)) / (12 * h)
            val h2 = h / 2.0
            val d2 = (-f(x + 2 * h2) + 8 * f(x + h2) - 8 * f(x - h2) + f(x - 2 * h2)) / (12 * h2)
            return (16 * d2 - d1) / 15.0
        }
        val h = max(1e-4, abs(x) * 1e-4)
        return (derivative(f, x + h, order - 1) - derivative(f, x - h, order - 1)) / (2 * h)
    }

    fun gradient(f: (DoubleArray) -> Double, point: DoubleArray): DoubleArray {
        return DoubleArray(point.size) { i ->
            val h = max(1e-5, abs(point[i]) * 1e-5)
            val plus = point.clone().also { it[i] += h }
            val minus = point.clone().also { it[i] -= h }
            (f(plus) - f(minus)) / (2 * h)
        }
    }

    /** Numerical limit from left (-1), right (+1), or two-sided (0) */
    fun limit(f: (Double) -> Double, x0: Double, direction: Int = 0): Double {
        if (x0.isInfinite() || abs(x0) > 1e100) {
            val sign = if (x0 > 0) 1.0 else -1.0
            val vals = listOf(1e3, 1e4, 1e5, 1e6).mapNotNull { runCatching { f(sign * it) }.getOrNull() }
            if (vals.isEmpty()) throw CalcException(CalcErrorType.CONVERGENCE)
            return vals.last()
        }
        fun approach(sign: Double): Double {
            val hs = doubleArrayOf(1e-2, 1e-3, 1e-4, 1e-5, 1e-6, 1e-7)
            var last = Double.NaN
            for (h in hs) {
                val v = runCatching { f(x0 + sign * h) }.getOrNull()
                if (v != null && v.isFinite()) last = v
            }
            return last
        }
        return when {
            direction < 0 -> approach(-1.0)
            direction > 0 -> approach(1.0)
            else -> {
                val l = approach(-1.0); val r = approach(1.0)
                if (!l.isFinite() || !r.isFinite()) throw CalcException(CalcErrorType.CONVERGENCE, "Limit mevcut değil")
                if (abs(l - r) > 1e-3 * max(1.0, abs(l))) throw CalcException(CalcErrorType.CONVERGENCE, "Sağ/sol limitler farklı")
                (l + r) / 2.0
            }
        }
    }

    /** Adaptive Gauss-Kronrod G7-K15 definite integral (supports improper infinite bounds) */
    fun definiteIntegral(f: (Double) -> Double, a: Double, b: Double, tol: Double = 1e-9): Double {
        if (a == b) return 0.0
        if (a > b) return -definiteIntegral(f, b, a, tol)
        val infThreshold = 1e90
        return when {
            a < -infThreshold && b > infThreshold ->
                definiteIntegral({ t ->
                    val s = tan(t)
                    val sec2 = 1.0 / (cos(t) * cos(t))
                    f(s) * sec2
                }, -PI / 2 + 1e-6, PI / 2 - 1e-6, tol)
            b > infThreshold ->
                definiteIntegral({ t ->
                    val x = a + (1.0 - t) / t
                    f(x) / (t * t)
                }, 1e-6, 1.0, tol)
            a < -infThreshold ->
                definiteIntegral({ t ->
                    val x = b - (1.0 - t) / t
                    f(x) / (t * t)
                }, 1e-6, 1.0, tol)
            else -> adaptiveGK(f, a, b, tol, 0)
        }
    }

    private fun gk15(f: (Double) -> Double, a: Double, b: Double): Pair<Double, Double> {
        val mid = 0.5 * (a + b)
        val half = 0.5 * (b - a)
        val fCenter = f(mid)
        var resK = WGK[7] * fCenter
        var resG = WG[3] * fCenter
        for (j in 0 until 7) {
            val dx = half * XGK[j]
            val fSum = f(mid - dx) + f(mid + dx)
            resK += WGK[j] * fSum
            if (j % 2 == 1) resG += WG[j / 2] * fSum
        }
        return (resK * half) to abs((resK - resG) * half)
    }

    private fun adaptiveGK(f: (Double) -> Double, a: Double, b: Double, tol: Double, depth: Int): Double {
        val (est, err) = gk15(f, a, b)
        if (err <= tol || depth >= 14 || abs(b - a) < 1e-12) return est
        val mid = 0.5 * (a + b)
        return adaptiveGK(f, a, mid, tol / 2.0, depth + 1) + adaptiveGK(f, mid, b, tol / 2.0, depth + 1)
    }

    fun doubleIntegral(f: (Double, Double) -> Double, ax: Double, bx: Double, ay: Double, by: Double): Double =
        definiteIntegral({ x -> definiteIntegral({ y -> f(x, y) }, ay, by, 1e-6) }, ax, bx, 1e-6)

    fun summation(f: (Int) -> Double, a: Int, b: Int): Double {
        if (b - a > 100_000) throw CalcException(CalcErrorType.MEMORY, "Toplam sınırı 100000 terim")
        var s = 0.0
        for (k in a..b) s += f(k)
        return s
    }

    fun product(f: (Int) -> Double, a: Int, b: Int): Double {
        if (b - a > 100_000) throw CalcException(CalcErrorType.MEMORY)
        var p = 1.0
        for (k in a..b) p *= f(k)
        return p
    }

    /** Symbolic derivative of basic elementary AST expressions */
    fun symbolicDerivative(exprStr: String, variable: String = "x"): String {
        val ast = Parser(Lexer(exprStr).tokenize(), true).parse()
        return exprToString(diffAst(ast, variable))
    }

    private fun diffAst(e: Expr, v: String): Expr = when (e) {
        is Expr.NumberLit -> Expr.NumberLit("0", 0)
        is Expr.VarRef -> if (e.name.equals(v, true)) Expr.NumberLit("1", 0) else Expr.NumberLit("0", 0)
        is Expr.UnaryOp -> if (e.op == "-") Expr.UnaryOp("-", diffAst(e.operand, v), 0) else Expr.NumberLit("0", 0)
        is Expr.BinaryOp -> when (e.op) {
            "+", "-" -> Expr.BinaryOp(e.op, diffAst(e.left, v), diffAst(e.right, v), 0)
            "*" -> Expr.BinaryOp("+",
                Expr.BinaryOp("*", diffAst(e.left, v), e.right, 0),
                Expr.BinaryOp("*", e.left, diffAst(e.right, v), 0), 0)
            "/" -> Expr.BinaryOp("/",
                Expr.BinaryOp("-",
                    Expr.BinaryOp("*", diffAst(e.left, v), e.right, 0),
                    Expr.BinaryOp("*", e.left, diffAst(e.right, v), 0), 0),
                Expr.BinaryOp("^", e.right, Expr.NumberLit("2", 0), 0), 0)
            "^" -> {
                if (e.right is Expr.NumberLit) {
                    val n = e.right.raw.toDoubleOrNull() ?: 1.0
                    val nm1 = NumberFormatter.formatDoubleShort(n - 1.0)
                    Expr.BinaryOp("*",
                        Expr.BinaryOp("*", e.right, Expr.BinaryOp("^", e.left, Expr.NumberLit(nm1, 0), 0), 0),
                        diffAst(e.left, v), 0)
                } else {
                    Expr.BinaryOp("*", e, diffAst(Expr.BinaryOp("*", e.right, Expr.Call("ln", listOf(e.left), 0), 0), v), 0)
                }
            }
            else -> Expr.NumberLit("0", 0)
        }
        is Expr.Call -> {
            val u = e.args.firstOrNull() ?: return Expr.NumberLit("0", 0)
            val du = diffAst(u, v)
            val outer = when (e.name.lowercase()) {
                "sin" -> Expr.Call("cos", listOf(u), 0)
                "cos" -> Expr.UnaryOp("-", Expr.Call("sin", listOf(u), 0), 0)
                "tan" -> Expr.BinaryOp("/", Expr.NumberLit("1", 0), Expr.BinaryOp("^", Expr.Call("cos", listOf(u), 0), Expr.NumberLit("2", 0), 0), 0)
                "exp" -> Expr.Call("exp", listOf(u), 0)
                "ln" -> Expr.BinaryOp("/", Expr.NumberLit("1", 0), u, 0)
                "sqrt" -> Expr.BinaryOp("/", Expr.NumberLit("1", 0), Expr.BinaryOp("*", Expr.NumberLit("2", 0), Expr.Call("sqrt", listOf(u), 0), 0), 0)
                else -> Expr.NumberLit("0", 0)
            }
            Expr.BinaryOp("*", outer, du, 0)
        }
        else -> Expr.NumberLit("0", 0)
    }

    private fun exprToString(e: Expr): String = when (e) {
        is Expr.NumberLit -> e.raw
        is Expr.VarRef -> e.name
        is Expr.UnaryOp -> "(-${exprToString(e.operand)})"
        is Expr.BinaryOp -> {
            val l = exprToString(e.left); val r = exprToString(e.right)
            when {
                e.op == "*" && (l == "0" || r == "0") -> "0"
                e.op == "*" && l == "1" -> r
                e.op == "*" && r == "1" -> l
                e.op == "+" && l == "0" -> r
                e.op == "+" && r == "0" -> l
                e.op == "-" && r == "0" -> l
                e.op == "^" && r == "1" -> l
                e.op == "^" && r == "0" -> "1"
                else -> "($l${e.op}$r)"
            }
        }
        is Expr.Call -> "${e.name}(${e.args.joinToString(",") { exprToString(it) }})"
        else -> ""
    }

    /** Taylor polynomial coefficients around x0 up to degree n */
    fun taylorCoefficients(f: (Double) -> Double, x0: Double, degree: Int): List<Double> {
        var fact = 1.0
        return (0..degree.coerceIn(0, 6)).map { k ->
            if (k > 1) fact *= k
            derivative(f, x0, k) / fact
        }
    }

    /** Cooley-Tukey Radix-2 FFT (zero-pads to power of 2) */
    fun fft(input: List<Complex>): List<Complex> {
        val n0 = input.size
        if (n0 <= 1) return input
        var n = 1
        while (n < n0) n = n shl 1
        val a = Array(n) { if (it < n0) input[it] else Complex.ZERO }
        return fftRecursive(a).toList()
    }

    private fun fftRecursive(a: Array<Complex>): Array<Complex> {
        val n = a.size
        if (n == 1) return a
        val even = fftRecursive(Array(n / 2) { a[2 * it] })
        val odd = fftRecursive(Array(n / 2) { a[2 * it + 1] })
        val out = Array(n) { Complex.ZERO }
        for (k in 0 until n / 2) {
            val angle = -2.0 * PI * k / n
            val wk = Complex(cos(angle), sin(angle)) * odd[k]
            out[k] = even[k] + wk
            out[k + n / 2] = even[k] - wk
        }
        return out
    }

    /** Common Laplace transforms table */
    val laplaceTable: List<Pair<String, String>> = listOf(
        "1" to "1/s",
        "tⁿ" to "n! / s^(n+1)",
        "e^(at)" to "1 / (s − a)",
        "sin(ωt)" to "ω / (s² + ω²)",
        "cos(ωt)" to "s / (s² + ω²)",
        "sinh(at)" to "a / (s² − a²)",
        "cosh(at)" to "s / (s² − a²)",
        "e^(at)·sin(ωt)" to "ω / ((s−a)² + ω²)",
        "e^(at)·cos(ωt)" to "(s−a) / ((s−a)² + ω²)",
        "δ(t − a)" to "e^(−as)"
    )
}
