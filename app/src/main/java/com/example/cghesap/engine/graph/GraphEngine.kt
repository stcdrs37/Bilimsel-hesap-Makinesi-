package com.example.cghesap.engine.graph

import com.example.cghesap.engine.calculus.CalculusEngine
import com.example.cghesap.engine.core.*
import com.example.cghesap.engine.solver.SolverEngine
import kotlin.math.*

enum class GraphFuncType(val label: String) {
    Y_EQUALS("Y="),
    POLAR("r="),
    PARAMETRIC("Xt,Yt"),
    INEQ_GT("Y>"),
    INEQ_LT("Y<")
}

data class GraphFunction(
    val id: Int,
    val expr: String,
    val expr2: String = "", // Yt for parametric
    val type: GraphFuncType = GraphFuncType.Y_EQUALS,
    val enabled: Boolean = true,
    val colorIndex: Int = 0
)

data class ViewWindow(
    val xMin: Double = -6.3,
    val xMax: Double = 6.3,
    val xScale: Double = 1.0,
    val yMin: Double = -3.1,
    val yMax: Double = 3.1,
    val yScale: Double = 1.0,
    val tMin: Double = 0.0,
    val tMax: Double = 2.0 * PI,
    val tStep: Double = 0.08
) {
    companion object {
        val STANDARD = ViewWindow(-10.0, 10.0, 1.0, -10.0, 10.0, 1.0)
        val TRIG = ViewWindow(-2 * PI, 2 * PI, PI / 2, -2.5, 2.5, 0.5)
        val INITIAL = ViewWindow(-6.3, 6.3, 1.0, -3.1, 3.1, 1.0)
    }

    fun zoom(factor: Double): ViewWindow {
        val cx = (xMin + xMax) / 2.0; val cy = (yMin + yMax) / 2.0
        val hx = (xMax - xMin) * factor / 2.0; val hy = (yMax - yMin) * factor / 2.0
        return copy(xMin = cx - hx, xMax = cx + hx, yMin = cy - hy, yMax = cy + hy)
    }

    fun pan(dxFrac: Double, dyFrac: Double): ViewWindow {
        val dx = (xMax - xMin) * dxFrac; val dy = (yMax - yMin) * dyFrac
        return copy(xMin = xMin + dx, xMax = xMax + dx, yMin = yMin + dy, yMax = yMax + dy)
    }
}

data class GSolveResult(val label: String, val x: Double, val y: Double, val extra: String = "")

data class ConicInfo(
    val kind: String,
    val center: Pair<Double, Double>,
    val foci: List<Pair<Double, Double>>,
    val eccentricity: Double,
    val extra: String
)

object GraphEngine {

    fun sampleY(expr: String, ctx: EvalContext, win: ViewWindow, samples: Int = 240): List<Pair<Double, Double>> {
        val tokens = runCatching { Lexer(expr).tokenize() }.getOrNull() ?: return emptyList()
        val ast = runCatching { Parser(tokens, ctx.settings.implicitMultiplication).parse() }.getOrNull() ?: return emptyList()
        val ev = Evaluator(ctx)
        val dx = (win.xMax - win.xMin) / samples
        val vars = HashMap<String, Double>(4)
        val out = ArrayList<Pair<Double, Double>>(samples + 1)
        for (i in 0..samples) {
            val x = win.xMin + i * dx
            vars["x"] = x
            vars["X"] = x
            val y = runCatching { ev.evaluateAstDouble(ast, vars) }.getOrDefault(Double.NaN)
            out.add(x to y)
        }
        return out
    }

    fun samplePolar(expr: String, ctx: EvalContext, win: ViewWindow, samples: Int = 240): List<Pair<Double, Double>> {
        val tokens = runCatching { Lexer(expr).tokenize() }.getOrNull() ?: return emptyList()
        val ast = runCatching { Parser(tokens, ctx.settings.implicitMultiplication).parse() }.getOrNull() ?: return emptyList()
        val ev = Evaluator(ctx)
        val dt = (win.tMax - win.tMin) / samples
        val vars = HashMap<String, Double>(4)
        val out = ArrayList<Pair<Double, Double>>(samples + 1)
        for (i in 0..samples) {
            val theta = win.tMin + i * dt
            vars["θ"] = theta; vars["t"] = theta; vars["x"] = theta
            val r = runCatching { ev.evaluateAstDouble(ast, vars) }.getOrDefault(Double.NaN)
            val rad = if (ctx.settings.angleUnit == AngleUnit.DEG) Math.toRadians(theta) else theta
            out.add((r * cos(rad)) to (r * sin(rad)))
        }
        return out
    }

    fun sampleParametric(exprX: String, exprY: String, ctx: EvalContext, win: ViewWindow, samples: Int = 200): List<Pair<Double, Double>> {
        val ax = runCatching { Parser(Lexer(exprX).tokenize(), true).parse() }.getOrNull() ?: return emptyList()
        val ay = runCatching { Parser(Lexer(exprY).tokenize(), true).parse() }.getOrNull() ?: return emptyList()
        val ev = Evaluator(ctx)
        val dt = (win.tMax - win.tMin) / samples
        val vars = HashMap<String, Double>(4)
        val out = ArrayList<Pair<Double, Double>>(samples + 1)
        for (i in 0..samples) {
            val t = win.tMin + i * dt
            vars["t"] = t; vars["T"] = t
            val x = runCatching { ev.evaluateAstDouble(ax, vars) }.getOrDefault(Double.NaN)
            val y = runCatching { ev.evaluateAstDouble(ay, vars) }.getOrDefault(Double.NaN)
            out.add(x to y)
        }
        return out
    }

    // --- G-Solve suite ---
    fun gSolveRoots(expr: String, ctx: EvalContext, win: ViewWindow): List<GSolveResult> {
        val ast = Parser(Lexer(expr).tokenize(), true).parse()
        val ev = Evaluator(ctx)
        val roots = SolverEngine.scanRoots({ x -> ev.evaluateAstDouble(ast, mapOf("x" to x)) }, win.xMin, win.xMax, 180)
        return roots.map { r -> GSolveResult("Root", r, 0.0) }
    }

    fun gSolveMin(expr: String, ctx: EvalContext, win: ViewWindow): GSolveResult {
        val ast = Parser(Lexer(expr).tokenize(), true).parse()
        val ev = Evaluator(ctx)
        val f: (Double) -> Double = { x -> ev.evaluateAstDouble(ast, mapOf("x" to x)) }
        val (x, y) = SolverEngine.minimize(f, win.xMin, win.xMax)
        return GSolveResult("Min", x, y)
    }

    fun gSolveMax(expr: String, ctx: EvalContext, win: ViewWindow): GSolveResult {
        val ast = Parser(Lexer(expr).tokenize(), true).parse()
        val ev = Evaluator(ctx)
        val f: (Double) -> Double = { x -> -ev.evaluateAstDouble(ast, mapOf("x" to x)) }
        val (x, negY) = SolverEngine.minimize(f, win.xMin, win.xMax)
        return GSolveResult("Max", x, -negY)
    }

    fun gSolveYIntercept(expr: String, ctx: EvalContext): GSolveResult {
        val y = Evaluator(ctx).evaluateDouble(expr, "x", 0.0)
        return GSolveResult("Y-Icpt", 0.0, y)
    }

    fun gSolveIntersect(expr1: String, expr2: String, ctx: EvalContext, win: ViewWindow): List<GSolveResult> {
        val a1 = Parser(Lexer(expr1).tokenize(), true).parse()
        val a2 = Parser(Lexer(expr2).tokenize(), true).parse()
        val ev = Evaluator(ctx)
        val roots = SolverEngine.scanRoots({ x ->
            ev.evaluateAstDouble(a1, mapOf("x" to x)) - ev.evaluateAstDouble(a2, mapOf("x" to x))
        }, win.xMin, win.xMax, 180)
        return roots.map { x -> GSolveResult("Isct", x, ev.evaluateAstDouble(a1, mapOf("x" to x))) }
    }

    fun gSolveIntegral(expr: String, ctx: EvalContext, a: Double, b: Double): GSolveResult {
        val ast = Parser(Lexer(expr).tokenize(), true).parse()
        val ev = Evaluator(ctx)
        val area = CalculusEngine.definiteIntegral({ x -> ev.evaluateAstDouble(ast, mapOf("x" to x)) }, a, b)
        return GSolveResult("∫dx", b, area, "[$a, $b]")
    }

    fun gSolveArcLength(expr: String, ctx: EvalContext, a: Double, b: Double): Double {
        val ast = Parser(Lexer(expr).tokenize(), true).parse()
        val ev = Evaluator(ctx)
        val f: (Double) -> Double = { x -> ev.evaluateAstDouble(ast, mapOf("x" to x)) }
        return CalculusEngine.definiteIntegral({ x ->
            val dy = CalculusEngine.derivative(f, x)
            sqrt(1.0 + dy * dy)
        }, a, b, 1e-6)
    }

    // --- Table & Recursion ---
    fun buildTable(exprs: List<String>, ctx: EvalContext, start: Double, end: Double, step: Double): List<Pair<Double, List<Double>>> {
        if (step == 0.0) return emptyList()
        val asts = exprs.mapNotNull { e -> if (e.isBlank()) null else runCatching { Parser(Lexer(e).tokenize(), true).parse() }.getOrNull() }
        val ev = Evaluator(ctx)
        val rows = mutableListOf<Pair<Double, List<Double>>>()
        var x = start
        var count = 0
        while (((step > 0 && x <= end + 1e-9) || (step < 0 && x >= end - 1e-9)) && count++ < 500) {
            val ys = asts.map { ast -> runCatching { ev.evaluateAstDouble(ast, mapOf("x" to x)) }.getOrDefault(Double.NaN) }
            rows.add(x to ys)
            x += step
        }
        return rows
    }

    fun buildRecursion(ruleExpr: String, a0: Double, nStart: Int, nEnd: Int, ctx: EvalContext): List<Pair<Int, Double>> {
        val ast = Parser(Lexer(ruleExpr).tokenize(), true).parse()
        val ev = Evaluator(ctx)
        val out = mutableListOf<Pair<Int, Double>>()
        var cur = a0
        out.add(nStart to cur)
        for (n in nStart until min(nEnd, nStart + 200)) {
            cur = ev.evaluateAstDouble(ast, mapOf("an" to cur, "a" to cur, "n" to n.toDouble(), "x" to cur))
            out.add((n + 1) to cur)
        }
        return out
    }

    // --- Conics ---
    fun analyzeConic(kind: String, h: Double, k: Double, a: Double, b: Double): ConicInfo = when (kind) {
        "Çember" -> ConicInfo("Çember", h to k, listOf(h to k), 0.0, "r = ${NumberFormatter.formatDoubleShort(a)}, (x−$h)²+(y−$k)²=${a * a}")
        "Parabol" -> {
            val p = 1.0 / (4.0 * a)
            ConicInfo("Parabol", h to k, listOf(h to (k + p)), 1.0, "Doğrultman: y = ${NumberFormatter.formatDoubleShort(k - p)}")
        }
        "Elips" -> {
            val major = max(abs(a), abs(b)); val minor = min(abs(a), abs(b))
            val c = sqrt(max(0.0, major * major - minor * minor))
            val e = if (major == 0.0) 0.0 else c / major
            val foci = if (abs(a) >= abs(b)) listOf((h - c) to k, (h + c) to k) else listOf(h to (k - c), h to (k + c))
            ConicInfo("Elips", h to k, foci, e, "a=${NumberFormatter.formatDoubleShort(a)}, b=${NumberFormatter.formatDoubleShort(b)}")
        }
        else -> {
            val c = sqrt(a * a + b * b)
            val e = if (a == 0.0) 1.0 else c / abs(a)
            ConicInfo("Hiperbol", h to k, listOf((h - c) to k, (h + c) to k), e, "Asimptot: y = $k ± ${NumberFormatter.formatDoubleShort(b / a)}(x−$h)")
        }
    }

    // --- 3D Surface Grid z = f(x,y) ---
    fun sampleSurface3D(expr: String, ctx: EvalContext, gridN: Int = 18, range: Double = 3.0): Array<DoubleArray> {
        val n = gridN.coerceIn(8, 28)
        val ast = runCatching { Parser(Lexer(expr).tokenize(), true).parse() }.getOrNull()
            ?: return Array(n) { DoubleArray(n) }
        val ev = Evaluator(ctx)
        val step = (2.0 * range) / (n - 1)
        val vars = HashMap<String, Double>(4)
        return Array(n) { i ->
            val x = -range + i * step
            vars["x"] = x
            DoubleArray(n) { j ->
                val y = -range + j * step
                vars["y"] = y
                val z = runCatching { ev.evaluateAstDouble(ast, vars) }.getOrDefault(0.0)
                if (z.isFinite()) z.coerceIn(-10.0, 10.0) else 0.0
            }
        }
    }
}
