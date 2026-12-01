package com.example.cghesap.engine.python

import com.example.cghesap.engine.core.*
import com.example.cghesap.engine.program.DrawCommand
import java.math.BigDecimal
import java.util.Random
import kotlin.math.*

data class PythonRunResult(
    val outputLines: List<String>,
    val drawCommands: List<DrawCommand>,
    val errorLine: Int? = null,
    val errorMessage: String? = null
)

/**
 * Lightweight offline MicroPython subset interpreter:
 * Supports variables, if/elif/else, for x in range(...)/list, while, def/return,
 * lists/tuples/dicts, range/len/print/abs/sum/min/max/round, import math/random/time,
 * and turtle/plot drawing commands onto the LCD Canvas.
 */
class MiniPythonInterpreter(private val maxSteps: Int = 25_000) {

    private val output = mutableListOf<String>()
    private val draws = mutableListOf<DrawCommand>()
    private val functions = mutableMapOf<String, PyFunc>()
    private val rng = Random()
    private var steps = 0

    // Turtle state
    private var tx = 0.0; private var ty = 0.0; private var tAngleDeg = 0.0; private var penDown = true

    private data class PyFunc(val params: List<String>, val body: List<Pair<Int, String>>)
    private class ReturnSignal(val value: Any?) : RuntimeException()

    fun run(code: String): PythonRunResult {
        output.clear(); draws.clear(); functions.clear(); steps = 0
        tx = 0.0; ty = 0.0; tAngleDeg = 0.0; penDown = true
        val env = mutableMapOf<String, Any?>(
            "pi" to PI, "e" to E, "True" to true, "False" to false, "None" to null
        )
        val rawLines = code.lines().mapIndexedNotNull { idx, raw ->
            val stripped = stripComment(raw)
            if (stripped.isBlank()) null else (idx + 1) to stripped
        }
        return try {
            execBlock(rawLines, env)
            PythonRunResult(output.toList(), draws.toList())
        } catch (e: ReturnSignal) {
            PythonRunResult(output.toList(), draws.toList())
        } catch (e: Exception) {
            PythonRunResult(output.toList(), draws.toList(), errorMessage = e.message ?: "Python hatası")
        }
    }

    private fun stripComment(line: String): String {
        var inStr = false; var quote = '"'
        for (i in line.indices) {
            val c = line[i]
            if (inStr) { if (c == quote) inStr = false }
            else if (c == '"' || c == '\'') { inStr = true; quote = c }
            else if (c == '#') return line.substring(0, i)
        }
        return line
    }

    private fun indentOf(s: String): Int = s.takeWhile { it == ' ' || it == '\t' }.sumOf { if (it == '\t') 4 else 1 }

    private fun execBlock(lines: List<Pair<Int, String>>, env: MutableMap<String, Any?>) {
        var i = 0
        while (i < lines.size) {
            if (++steps > maxSteps) throw CalcException(CalcErrorType.MEMORY, "Python döngü adımı sınırı aşıldı")
            val (_, fullLine) = lines[i]
            val baseIndent = indentOf(fullLine)
            val stmt = fullLine.trim()

            when {
                stmt.startsWith("import ") || stmt.startsWith("from ") -> i++
                stmt == "pass" -> i++
                stmt.startsWith("def ") -> {
                    val header = stmt.substring(4).removeSuffix(":").trim()
                    val name = header.substringBefore("(").trim()
                    val params = header.substringAfter("(").substringBefore(")")
                        .split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    val (body, nextI) = collectSuite(lines, i + 1, baseIndent)
                    functions[name] = PyFunc(params, body)
                    i = nextI
                }
                stmt.startsWith("if ") -> {
                    var executed = false
                    var curI = i
                    while (curI < lines.size && indentOf(lines[curI].second) == baseIndent) {
                        val s = lines[curI].second.trim()
                        val (suite, afterSuite) = collectSuite(lines, curI + 1, baseIndent)
                        when {
                            s.startsWith("if ") -> {
                                if (isTruthy(evalExpr(s.substring(3).removeSuffix(":"), env))) {
                                    execBlock(suite, env); executed = true
                                }
                                curI = afterSuite
                            }
                            s.startsWith("elif ") -> {
                                if (!executed && isTruthy(evalExpr(s.substring(5).removeSuffix(":"), env))) {
                                    execBlock(suite, env); executed = true
                                }
                                curI = afterSuite
                            }
                            s.startsWith("else:") -> {
                                if (!executed) execBlock(suite, env)
                                curI = afterSuite
                                break
                            }
                            else -> break
                        }
                    }
                    i = curI
                }
                stmt.startsWith("for ") -> {
                    val header = stmt.substring(4).removeSuffix(":").trim()
                    val varName = header.substringBefore(" in ").trim()
                    val iterObj = evalExpr(header.substringAfter(" in ").trim(), env)
                    val (body, nextI) = collectSuite(lines, i + 1, baseIndent)
                    val iterable = when (iterObj) {
                        is List<*> -> iterObj
                        is String -> iterObj.map { it.toString() }
                        else -> emptyList<Any?>()
                    }
                    for (item in iterable) {
                        env[varName] = item
                        execBlock(body, env)
                    }
                    i = nextI
                }
                stmt.startsWith("while ") -> {
                    val condStr = stmt.substring(6).removeSuffix(":").trim()
                    val (body, nextI) = collectSuite(lines, i + 1, baseIndent)
                    while (isTruthy(evalExpr(condStr, env))) {
                        if (++steps > maxSteps) throw CalcException(CalcErrorType.MEMORY, "Sonsuz döngü koruması")
                        execBlock(body, env)
                    }
                    i = nextI
                }
                stmt.startsWith("return") -> {
                    val rest = stmt.removePrefix("return").trim()
                    val v = if (rest.isEmpty()) null else evalExpr(rest, env)
                    throw ReturnSignal(v)
                }
                else -> {
                    execSimple(stmt, env)
                    i++
                }
            }
        }
    }

    private fun collectSuite(lines: List<Pair<Int, String>>, start: Int, parentIndent: Int): Pair<List<Pair<Int, String>>, Int> {
        val suite = mutableListOf<Pair<Int, String>>()
        var idx = start
        while (idx < lines.size && indentOf(lines[idx].second) > parentIndent) {
            suite.add(lines[idx++])
        }
        return suite to idx
    }

    private fun execSimple(stmt: String, env: MutableMap<String, Any?>) {
        // Augmented assignment +=, -=, *=, /=
        for (op in listOf("+=", "-=", "*=", "/=")) {
            val idx = findTopLevel(stmt, op)
            if (idx > 0) {
                val lhs = stmt.substring(0, idx).trim()
                val rhs = toDouble(evalExpr(stmt.substring(idx + 2).trim(), env))
                val cur = toDouble(env[lhs] ?: 0.0)
                env[lhs] = when (op) { "+=" -> cur + rhs; "-=" -> cur - rhs; "*=" -> cur * rhs; else -> cur / rhs }
                return
            }
        }
        // Regular assignment (not ==, !=, <=, >=)
        val eqIdx = findAssignmentEq(stmt)
        if (eqIdx > 0) {
            val lhs = stmt.substring(0, eqIdx).trim()
            val rhs = evalExpr(stmt.substring(eqIdx + 1).trim(), env)
            env[lhs] = rhs
            return
        }
        evalExpr(stmt, env)
    }

    private fun evalExpr(raw: String, env: MutableMap<String, Any?>): Any? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) {
            return s.substring(1, s.length - 1)
        }
        if (s.startsWith("[") && s.endsWith("]")) {
            val inner = s.substring(1, s.length - 1).trim()
            if (inner.isEmpty()) return mutableListOf<Any?>()
            return splitTopLevel(inner, ',').map { evalExpr(it, env) }.toMutableList()
        }
        if (s.startsWith("{") && s.endsWith("}")) {
            val inner = s.substring(1, s.length - 1).trim()
            val map = linkedMapOf<Any?, Any?>()
            if (inner.isNotEmpty()) {
                for (pair in splitTopLevel(inner, ',')) {
                    val kv = splitTopLevel(pair, ':')
                    if (kv.size == 2) map[evalExpr(kv[0], env)] = evalExpr(kv[1], env)
                }
            }
            return map
        }

        // Function / method calls e.g. print(...), math.sin(...), range(...), forward(...)
        val callMatch = Regex("""^([a-zA-Z_][a-zA-Z0-9_.]*)\((.*)\)$""", RegexOption.DOT_MATCHES_ALL).matchEntire(s)
        if (callMatch != null && isBalanced(callMatch.groupValues[2])) {
            val fn = callMatch.groupValues[1]
            val argStr = callMatch.groupValues[2].trim()
            val args = if (argStr.isEmpty()) emptyList() else splitTopLevel(argStr, ',').map { evalExpr(it, env) }
            return invokeFunction(fn, args, env)
        }

        // List/dict indexing e.g. a[0]
        val idxMatch = Regex("""^([a-zA-Z_]\w*)\[(.+)]$""").matchEntire(s)
        if (idxMatch != null) {
            val target = env[idxMatch.groupValues[1]]
            val key = evalExpr(idxMatch.groupValues[2], env)
            return when (target) {
                is List<*> -> target.getOrNull(toDouble(key).toInt())
                is Map<*, *> -> target[key]
                else -> null
            }
        }

        // Direct variable lookup
        if (env.containsKey(s)) return env[s]

        // Fallback: evaluate arithmetic / boolean expression via Calc Evaluator
        val calcCtx = EvalContext()
        env.forEach { (k, v) ->
            when (v) {
                is Number -> calcCtx.setVariable(k, CalcValue.RealVal(BigDecimal.valueOf(v.toDouble())))
                is Boolean -> calcCtx.setVariable(k, CalcValue.BoolVal(v))
            }
        }
        val normalized = s
            .replace("==", "=")
            .replace("!=", "≠")
            .replace("<=", "≤")
            .replace(">=", "≥")
            .replace("%", " mod ")
            .replace("//", "/")
            .replace("**", "^")
            .replace("math.", "")
        val res = Evaluator(calcCtx).evaluate(normalized, false).value
        return when (res) {
            is CalcValue.BoolVal -> res.value
            is CalcValue.RealVal -> res.value.toDouble()
            is CalcValue.TextVal -> res.text
            else -> res.asDouble()
        }
    }

    private fun invokeFunction(name: String, args: List<Any?>, env: MutableMap<String, Any?>): Any? {
        // User-defined def
        functions[name]?.let { fn ->
            val local = env.toMutableMap()
            fn.params.forEachIndexed { i, p -> local[p] = args.getOrNull(i) }
            return try {
                execBlock(fn.body, local)
                null
            } catch (ret: ReturnSignal) { ret.value }
        }
        val short = name.substringAfterLast(".")
        return when (short) {
            "print" -> {
                output.add(args.joinToString(" ") { formatPyVal(it) })
                null
            }
            "range" -> {
                val (start, stop, step) = when (args.size) {
                    1 -> Triple(0, toDouble(args[0]).toInt(), 1)
                    2 -> Triple(toDouble(args[0]).toInt(), toDouble(args[1]).toInt(), 1)
                    else -> Triple(toDouble(args[0]).toInt(), toDouble(args[1]).toInt(), toDouble(args[2]).toInt())
                }
                val out = mutableListOf<Double>()
                var k = start
                while ((step > 0 && k < stop) || (step < 0 && k > stop)) {
                    out.add(k.toDouble()); k += step
                    if (out.size > 5000) break
                }
                out
            }
            "len" -> when (val a = args.firstOrNull()) {
                is List<*> -> a.size.toDouble()
                is Map<*, *> -> a.size.toDouble()
                is String -> a.length.toDouble()
                else -> 0.0
            }
            "sum" -> (args.firstOrNull() as? List<*>)?.sumOf { toDouble(it) } ?: 0.0
            "min" -> if (args.size == 1 && args[0] is List<*>) (args[0] as List<*>).minOf { toDouble(it) } else args.minOf { toDouble(it) }
            "max" -> if (args.size == 1 && args[0] is List<*>) (args[0] as List<*>).maxOf { toDouble(it) } else args.maxOf { toDouble(it) }
            "abs" -> abs(toDouble(args[0]))
            "int" -> toDouble(args[0]).toInt().toDouble()
            "float" -> toDouble(args[0])
            "str" -> formatPyVal(args.firstOrNull())
            "round" -> round(toDouble(args[0]))
            "sqrt" -> sqrt(toDouble(args[0]))
            "sin" -> sin(toDouble(args[0]))
            "cos" -> cos(toDouble(args[0]))
            "tan" -> tan(toDouble(args[0]))
            "log" -> ln(toDouble(args[0]))
            "exp" -> exp(toDouble(args[0]))
            "random" -> rng.nextDouble()
            "randint" -> (toDouble(args[0]).toInt() + rng.nextInt((toDouble(args[1]).toInt() - toDouble(args[0]).toInt() + 1).coerceAtLeast(1))).toDouble()
            "time" -> System.currentTimeMillis() / 1000.0
            // Turtle & Plot commands
            "forward", "fd" -> {
                val dist = toDouble(args[0])
                val rad = Math.toRadians(tAngleDeg)
                val nx = tx + dist * cos(rad); val ny = ty + dist * sin(rad)
                if (penDown) draws.add(DrawCommand.DrawLine(tx, ty, nx, ny))
                tx = nx; ty = ny; null
            }
            "right", "rt" -> { tAngleDeg -= toDouble(args[0]); null }
            "left", "lt" -> { tAngleDeg += toDouble(args[0]); null }
            "penup", "pu" -> { penDown = false; null }
            "pendown", "pd" -> { penDown = true; null }
            "plot" -> {
                val xs = (args.getOrNull(0) as? List<*>)?.map { toDouble(it) } ?: emptyList()
                val ys = (args.getOrNull(1) as? List<*>)?.map { toDouble(it) } ?: emptyList()
                for (k in 0 until min(xs.size, ys.size) - 1) {
                    draws.add(DrawCommand.DrawLine(xs[k], ys[k], xs[k + 1], ys[k + 1]))
                }
                null
            }
            "scatter" -> {
                val xs = (args.getOrNull(0) as? List<*>)?.map { toDouble(it) } ?: emptyList()
                val ys = (args.getOrNull(1) as? List<*>)?.map { toDouble(it) } ?: emptyList()
                for (k in 0 until min(xs.size, ys.size)) draws.add(DrawCommand.PlotPoint(xs[k], ys[k]))
                null
            }
            "show" -> null
            else -> throw CalcException(CalcErrorType.SYNTAX, "Bilinmeyen Python fonksiyonu: $name")
        }
    }

    private fun toDouble(v: Any?): Double = when (v) {
        is Number -> v.toDouble()
        is Boolean -> if (v) 1.0 else 0.0
        is String -> v.toDoubleOrNull() ?: 0.0
        else -> 0.0
    }

    private fun isTruthy(v: Any?): Boolean = when (v) {
        null -> false
        is Boolean -> v
        is Number -> v.toDouble() != 0.0
        is String -> v.isNotEmpty()
        is List<*> -> v.isNotEmpty()
        else -> true
    }

    private fun formatPyVal(v: Any?): String = when (v) {
        null -> "None"
        is Double -> NumberFormatter.formatDoubleShort(v)
        is List<*> -> "[" + v.joinToString(", ") { formatPyVal(it) } + "]"
        else -> v.toString()
    }

    private fun splitTopLevel(s: String, delim: Char): List<String> {
        val out = mutableListOf<String>()
        var depth = 0; var inStr = false; var quote = '"'; var start = 0
        for (i in s.indices) {
            val c = s[i]
            if (inStr) { if (c == quote) inStr = false }
            else when (c) {
                '"', '\'' -> { inStr = true; quote = c }
                '(', '[', '{' -> depth++
                ')', ']', '}' -> depth--
                delim -> if (depth == 0) { out.add(s.substring(start, i).trim()); start = i + 1 }
            }
        }
        out.add(s.substring(start).trim())
        return out
    }

    private fun isBalanced(s: String): Boolean {
        var d = 0
        for (c in s) { if (c == '(') d++; else if (c == ')') { d--; if (d < 0) return false } }
        return d == 0
    }

    private fun findTopLevel(s: String, sub: String): Int {
        var d = 0
        for (i in 0..s.length - sub.length) {
            when (s[i]) { '(' -> d++; ')' -> d-- }
            if (d == 0 && s.startsWith(sub, i)) return i
        }
        return -1
    }

    private fun findAssignmentEq(s: String): Int {
        var d = 0
        for (i in s.indices) {
            when (s[i]) { '(' -> d++; ')' -> d-- }
            if (d == 0 && s[i] == '=' && s.getOrNull(i - 1) !in setOf('=', '!', '<', '>') && s.getOrNull(i + 1) != '=') {
                return i
            }
        }
        return -1
    }

    companion object {
        val SAMPLE_SCRIPT = """
            import math
            def fib(n):
                a = 0
                b = 1
                res = []
                for i in range(n):
                    res = res
                    print(a)
                    c = a + b
                    a = b
                    b = c
            fib(8)
        """.trimIndent()
    }
}
