package com.example.cghesap.engine.core

import com.example.cghesap.engine.calculus.CalculusEngine
import com.example.cghesap.engine.complex.Complex
import com.example.cghesap.engine.func.SpecialFunctions
import com.example.cghesap.engine.matrix.MatrixEngine
import com.example.cghesap.engine.matrix.VectorEngine
import com.example.cghesap.engine.pattern.PatternFinder
import com.example.cghesap.engine.stats.StatsEngine
import com.example.cghesap.engine.units.UnitsAndConstants
import com.example.cghesap.geometry.GeometryEngine
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import kotlin.math.*

class Evaluator(private val ctx: EvalContext) {

    fun evaluate(input: String, updateAns: Boolean = true): EvalOutput {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) throw CalcException(CalcErrorType.SYNTAX, "Boş ifade")

        // Check unit-expression shortcut (e.g. "5 km + 300 m")
        UnitsAndConstants.tryEvaluateUnitExpression(trimmed)?.let { unitResult ->
            val out = EvalOutput(CalcValue.TextVal(unitResult), unitResult, unitResult)
            return out
        }

        val tokens = Lexer(trimmed).tokenize()
        val ast = Parser(tokens, ctx.settings.implicitMultiplication).parse()
        val value = eval(ast, depth = 0)
        if (updateAns) ctx.updateAns(value)
        return NumberFormatter.formatValue(value, ctx.settings)
    }

    fun evaluateDouble(input: String, xVar: String = "x", xVal: Double): Double {
        val child = ctx.cloneWithLocals(
            mapOf(
                xVar to CalcValue.RealVal(BigDecimal.valueOf(xVal)),
                xVar.uppercase() to CalcValue.RealVal(BigDecimal.valueOf(xVal)),
                xVar.lowercase() to CalcValue.RealVal(BigDecimal.valueOf(xVal))
            )
        )
        val tokens = Lexer(input).tokenize()
        val ast = Parser(tokens, ctx.settings.implicitMultiplication).parse()
        return Evaluator(child).eval(ast, 0).asDouble()
    }

    fun evaluateAstDouble(ast: Expr, locals: Map<String, Double>): Double {
        val map = mutableMapOf<String, CalcValue>()
        locals.forEach { (k, v) ->
            val rv = CalcValue.RealVal(BigDecimal.valueOf(v))
            map[k] = rv; map[k.lowercase()] = rv; map[k.uppercase()] = rv
        }
        return Evaluator(ctx.cloneWithLocals(map)).eval(ast, 0).asDouble()
    }

    fun eval(expr: Expr, depth: Int): CalcValue {
        if (depth > 64) throw CalcException(CalcErrorType.MEMORY, "Çok derin özyineleme")
        return when (expr) {
            is Expr.NumberLit -> {
                val bd = try { BigDecimal(expr.raw) } catch (_: NumberFormatException) {
                    throw CalcException(CalcErrorType.SYNTAX, "Geçersiz sayı: ${expr.raw}", expr.pos)
                }
                val sym = if (!expr.raw.contains('E', true) && expr.raw.length <= 16) {
                    SymbolicValue.Rational(BigRational.fromBigDecimal(bd))
                } else null
                CalcValue.RealVal(BigMath.checkRange(bd), sym)
            }
            is Expr.StringLit -> CalcValue.TextVal(expr.value)
            is Expr.VarRef -> resolveVar(expr.name, expr.pos)
            is Expr.ListLit -> CalcValue.ListVal(expr.elements.map { eval(it, depth + 1).asDouble() })
            is Expr.MatrixLit -> {
                val data = expr.rows.map { row -> row.map { eval(it, depth + 1).asDouble() } }
                val cols = data.firstOrNull()?.size ?: 0
                if (data.any { it.size != cols }) throw CalcException(CalcErrorType.DIMENSION, "Matris satır boyutları eşit değil")
                CalcValue.MatrixVal(data.size, cols, data)
            }
            is Expr.Store -> {
                val v = eval(expr.value, depth + 1)
                ctx.setVariable(expr.target, v)
                v
            }
            is Expr.FuncDef -> {
                ctx.userFunctions[expr.name.lowercase()] = UserFunction(expr.name, expr.params, expr.body)
                CalcValue.TextVal("${expr.name}(${expr.params.joinToString(",")}) tanımlandı")
            }
            is Expr.MultiStmt -> {
                var last: CalcValue = CalcValue.RealVal(BigDecimal.ZERO)
                for (s in expr.statements) last = eval(s, depth + 1)
                last
            }
            is Expr.UnaryOp -> evalUnary(expr, depth + 1)
            is Expr.PostfixOp -> evalPostfix(expr, depth + 1)
            is Expr.BinaryOp -> evalBinary(expr, depth + 1)
            is Expr.Call -> evalCall(expr, depth + 1)
        }
    }

    private fun resolveVar(name: String, pos: Int): CalcValue {
        // Constants first
        when (name) {
            "π", "pi", "PI" -> return CalcValue.RealVal(BigMath.PI, SymbolicValue.PiMultiple(BigRational.ONE))
            "e" -> return CalcValue.RealVal(BigMath.E, SymbolicValue.EMultiple(BigRational.ONE))
            "i" -> return CalcValue.ComplexVal(Complex.I)
            "φ", "phi" -> return CalcValue.RealVal(BigMath.PHI)
            "γ", "gamma" -> return CalcValue.RealVal(BigMath.EULER_GAMMA)
            "∞", "inf", "Inf" -> return CalcValue.RealVal(BigDecimal("1e999"))
            "True", "true" -> return CalcValue.BoolVal(true)
            "False", "false" -> return CalcValue.BoolVal(false)
            "Ran#" -> return CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.ranHash()))
        }
        // Check variables (exact match then uppercase)
        ctx.getVariable(name)?.let { return it }
        ctx.getVariable(name.uppercase())?.let { return it }
        // Physical constants by symbol if uppercase/prefixed
        UnitsAndConstants.findConstant(name)?.let { c ->
            return CalcValue.RealVal(BigDecimal.valueOf(c.value))
        }
        // Single-letter unassigned calculator variable defaults to 0 (fx-CG50 convention)
        if (name.length == 1 && (name[0] in 'A'..'Z' || name[0] in 'a'..'z' || name == "θ")) {
            return CalcValue.RealVal(BigDecimal.ZERO, SymbolicValue.Rational(BigRational.ZERO))
        }
        throw CalcException(CalcErrorType.SYNTAX, "Tanımsız sembol: '$name'", pos)
    }

    private fun evalUnary(expr: Expr.UnaryOp, depth: Int): CalcValue {
        val v = eval(expr.operand, depth)
        return when (expr.op) {
            "-" -> when (v) {
                is CalcValue.RealVal -> CalcValue.RealVal(v.value.negate(), SymbolicSimplifier.negate(v.exact))
                is CalcValue.ComplexVal -> CalcValue.ComplexVal(-v.value)
                is CalcValue.MatrixVal -> CalcValue.MatrixVal(v.rows, v.cols, v.data.map { r -> r.map { -it } })
                is CalcValue.VectorVal -> CalcValue.VectorVal(v.components.map { -it })
                is CalcValue.ListVal -> CalcValue.ListVal(v.elements.map { -it })
                else -> throw CalcException(CalcErrorType.TYPE)
            }
            "not" -> CalcValue.BoolVal(v.asDouble() == 0.0)
            else -> throw CalcException(CalcErrorType.SYNTAX)
        }
    }

    private fun evalPostfix(expr: Expr.PostfixOp, depth: Int): CalcValue {
        val v = eval(expr.operand, depth)
        return when (expr.op) {
            "!" -> {
                val bd = v.asBigDecimal()
                val res = SpecialFunctions.factorial(bd)
                val exact = try { SymbolicValue.Rational(BigRational.of(res.toBigIntegerExact())) } catch (_: Exception) { null }
                CalcValue.RealVal(BigMath.checkRange(res), exact)
            }
            "!!" -> {
                val n = v.asBigDecimal().toInt()
                val bi = SpecialFunctions.doubleFactorial(n)
                CalcValue.RealVal(BigMath.checkRange(BigDecimal(bi)), SymbolicValue.Rational(BigRational.of(bi)))
            }
            "%" -> {
                val bd = v.asBigDecimal().divide(BigDecimal("100"), BigMath.MC_INTERNAL)
                val sym = (v as? CalcValue.RealVal)?.exact?.let {
                    SymbolicSimplifier.divide(it, SymbolicValue.Rational(BigRational.of(100)))
                }
                CalcValue.RealVal(bd, sym)
            }
            "°" -> {
                val deg = v.asBigDecimal()
                val converted = when (ctx.settings.angleUnit) {
                    AngleUnit.DEG -> deg
                    AngleUnit.RAD -> BigMath.toRadians(deg, AngleUnit.DEG)
                    AngleUnit.GRA -> deg.multiply(BigDecimal("200"), BigMath.MC_WORK).divide(BigDecimal("180"), BigMath.MC_INTERNAL)
                }
                CalcValue.RealVal(converted)
            }
            "ʳ" -> {
                val rad = v.asBigDecimal()
                CalcValue.RealVal(BigMath.fromRadians(rad, ctx.settings.angleUnit))
            }
            "ᵍ" -> {
                val gra = v.asBigDecimal()
                val rad = BigMath.toRadians(gra, AngleUnit.GRA)
                CalcValue.RealVal(BigMath.fromRadians(rad, ctx.settings.angleUnit))
            }
            else -> throw CalcException(CalcErrorType.SYNTAX)
        }
    }

    private fun evalBinary(expr: Expr.BinaryOp, depth: Int): CalcValue {
        val l = eval(expr.left, depth)
        val r = eval(expr.right, depth)

        // Polar angle operator r ∠ θ
        if (expr.op == "∠") {
            val mag = l.asDouble()
            val ang = r.asDouble()
            val rad = when (ctx.settings.angleUnit) {
                AngleUnit.DEG -> ang * PI / 180.0
                AngleUnit.RAD -> ang
                AngleUnit.GRA -> ang * PI / 200.0
            }
            return CalcValue.ComplexVal(Complex.fromPolar(mag, rad))
        }

        // Matrix / Vector / List operations
        if (l is CalcValue.MatrixVal || r is CalcValue.MatrixVal) {
            return evalMatrixBinary(expr.op, l, r)
        }
        if (l is CalcValue.VectorVal || r is CalcValue.VectorVal) {
            return evalVectorBinary(expr.op, l, r)
        }
        if (l is CalcValue.ListVal || r is CalcValue.ListVal) {
            return evalListBinary(expr.op, l, r)
        }

        // Complex promotion
        if (l is CalcValue.ComplexVal || r is CalcValue.ComplexVal) {
            val cl = l.asComplex(); val cr = r.asComplex()
            val res = when (expr.op) {
                "+" -> cl + cr
                "-" -> cl - cr
                "*" -> cl * cr
                "/" -> cl / cr
                "^" -> cl.pow(cr)
                "=" -> return CalcValue.BoolVal(abs(cl.re - cr.re) < 1e-10 && abs(cl.im - cr.im) < 1e-10)
                "≠" -> return CalcValue.BoolVal(abs(cl.re - cr.re) >= 1e-10 || abs(cl.im - cr.im) >= 1e-10)
                else -> throw CalcException(CalcErrorType.TYPE, "Karmaşık sayılarda '${expr.op}' desteklenmiyor")
            }
            return if (res.isReal) CalcValue.RealVal(BigDecimal.valueOf(res.re)) else CalcValue.ComplexVal(res)
        }

        val bl = l.asBigDecimal()
        val br = r.asBigDecimal()
        val sl = (l as? CalcValue.RealVal)?.exact
        val sr = (r as? CalcValue.RealVal)?.exact

        return when (expr.op) {
            "+" -> CalcValue.RealVal(BigMath.checkRange(bl.add(br, BigMath.MC_INTERNAL)), SymbolicSimplifier.add(sl, sr))
            "-" -> CalcValue.RealVal(BigMath.checkRange(bl.subtract(br, BigMath.MC_INTERNAL)), SymbolicSimplifier.add(sl, SymbolicSimplifier.negate(sr)))
            "*" -> CalcValue.RealVal(BigMath.checkRange(bl.multiply(br, BigMath.MC_INTERNAL)), SymbolicSimplifier.multiply(sl, sr))
            "/" -> {
                if (br.compareTo(BigDecimal.ZERO) == 0) throw CalcException(CalcErrorType.MATH, "Sıfıra bölme")
                CalcValue.RealVal(BigMath.checkRange(bl.divide(br, BigMath.MC_INTERNAL)), SymbolicSimplifier.divide(sl, sr))
            }
            "^" -> {
                if (bl.signum() < 0 && ctx.settings.complexMode != ComplexMode.REAL) {
                    val isInt = try { br.stripTrailingZeros().toBigIntegerExact(); true } catch (_: Exception) { false }
                    if (!isInt) {
                        val c = Complex(bl.toDouble(), 0.0).pow(Complex(br.toDouble(), 0.0))
                        return if (c.isReal) CalcValue.RealVal(BigDecimal.valueOf(c.re)) else CalcValue.ComplexVal(c)
                    }
                }
                val numRes = BigMath.pow(bl, br)
                val symRes = if (sl is SymbolicValue.Rational && sr is SymbolicValue.Rational && sr.r.isInteger) {
                    val eInt = sr.r.num.toInt()
                    if (abs(eInt) <= 20) SymbolicValue.Rational(sl.r.pow(eInt)) else null
                } else null
                CalcValue.RealVal(BigMath.checkRange(numRes), symRes)
            }
            "mod" -> {
                if (br.compareTo(BigDecimal.ZERO) == 0) throw CalcException(CalcErrorType.MATH)
                val rem = bl.remainder(br)
                val posRem = if (rem.signum() < 0) rem.add(br.abs()) else rem
                CalcValue.RealVal(posRem)
            }
            "÷R" -> {
                if (br.compareTo(BigDecimal.ZERO) == 0) throw CalcException(CalcErrorType.MATH)
                val q = bl.divideToIntegralValue(br)
                val rem = bl.remainder(br)
                CalcValue.TextVal("Q=${q.toPlainString()}, R=${rem.toPlainString()}")
            }
            "=" -> CalcValue.BoolVal(bl.subtract(br).abs() < BigDecimal("1e-12"))
            "≠" -> CalcValue.BoolVal(bl.subtract(br).abs() >= BigDecimal("1e-12"))
            "<" -> CalcValue.BoolVal(bl < br)
            "≤" -> CalcValue.BoolVal(bl <= br)
            ">" -> CalcValue.BoolVal(bl > br)
            "≥" -> CalcValue.BoolVal(bl >= br)
            "and" -> CalcValue.BoolVal(bl.compareTo(BigDecimal.ZERO) != 0 && br.compareTo(BigDecimal.ZERO) != 0)
            "or" -> CalcValue.BoolVal(bl.compareTo(BigDecimal.ZERO) != 0 || br.compareTo(BigDecimal.ZERO) != 0)
            "xor" -> CalcValue.BoolVal((bl.compareTo(BigDecimal.ZERO) != 0) xor (br.compareTo(BigDecimal.ZERO) != 0))
            else -> throw CalcException(CalcErrorType.SYNTAX, "Bilinmeyen operatör: ${expr.op}", expr.pos)
        }
    }

    private fun evalMatrixBinary(op: String, l: CalcValue, r: CalcValue): CalcValue {
        return when {
            l is CalcValue.MatrixVal && r is CalcValue.MatrixVal -> when (op) {
                "+" -> MatrixEngine.add(l, r)
                "-" -> MatrixEngine.subtract(l, r)
                "*" -> MatrixEngine.multiply(l, r)
                else -> throw CalcException(CalcErrorType.TYPE)
            }
            l is CalcValue.MatrixVal && r is CalcValue.RealVal -> when (op) {
                "*" -> MatrixEngine.scale(l, r.asDouble())
                "/" -> MatrixEngine.scale(l, 1.0 / r.asDouble())
                "^" -> MatrixEngine.power(l, r.asDouble().toInt())
                else -> throw CalcException(CalcErrorType.TYPE)
            }
            l is CalcValue.RealVal && r is CalcValue.MatrixVal && op == "*" -> MatrixEngine.scale(r, l.asDouble())
            else -> throw CalcException(CalcErrorType.TYPE)
        }
    }

    private fun evalVectorBinary(op: String, l: CalcValue, r: CalcValue): CalcValue {
        return when {
            l is CalcValue.VectorVal && r is CalcValue.VectorVal -> when (op) {
                "+" -> VectorEngine.add(l, r)
                "-" -> VectorEngine.subtract(l, r)
                "*" -> CalcValue.RealVal(BigDecimal.valueOf(VectorEngine.dot(l, r)))
                else -> throw CalcException(CalcErrorType.TYPE)
            }
            l is CalcValue.VectorVal && r is CalcValue.RealVal && op == "*" -> VectorEngine.scale(l, r.asDouble())
            l is CalcValue.RealVal && r is CalcValue.VectorVal && op == "*" -> VectorEngine.scale(r, l.asDouble())
            else -> throw CalcException(CalcErrorType.TYPE)
        }
    }

    private fun evalListBinary(op: String, l: CalcValue, r: CalcValue): CalcValue {
        val la = if (l is CalcValue.ListVal) l.elements else List((r as CalcValue.ListVal).elements.size) { l.asDouble() }
        val rb = if (r is CalcValue.ListVal) r.elements else List(la.size) { r.asDouble() }
        if (la.size != rb.size) throw CalcException(CalcErrorType.DIMENSION, "Liste boyutları eşit değil")
        val res = la.indices.map { idx ->
            when (op) {
                "+" -> la[idx] + rb[idx]
                "-" -> la[idx] - rb[idx]
                "*" -> la[idx] * rb[idx]
                "/" -> if (rb[idx] == 0.0) throw CalcException(CalcErrorType.MATH) else la[idx] / rb[idx]
                "^" -> la[idx].pow(rb[idx])
                else -> throw CalcException(CalcErrorType.TYPE)
            }
        }
        return CalcValue.ListVal(res)
    }

    private fun evalCall(call: Expr.Call, depth: Int): CalcValue {
        val fn = call.name.lowercase()
        val unit = ctx.settings.angleUnit

        // Higher-order symbolic/numerical calculus & sequence functions (do NOT eagerly eval expr arg)
        when (fn) {
            "d/dx", "diff", "deriv" -> {
                if (call.args.size < 2) throw CalcException(CalcErrorType.ARGUMENT, "d/dx(ifade, x0) veya d/dx(ifade, x, x0)")
                val varName = if (call.args.size >= 3 && call.args[1] is Expr.VarRef) (call.args[1] as Expr.VarRef).name else "x"
                val x0 = eval(call.args.last(), depth + 1).asDouble()
                val res = CalculusEngine.derivative({ x -> evaluateAstDouble(call.args[0], mapOf(varName to x)) }, x0)
                return CalcValue.RealVal(BigDecimal.valueOf(res))
            }
            "∫", "int", "integrate" -> {
                if (call.args.size !in 3..4) throw CalcException(CalcErrorType.ARGUMENT, "∫(ifade, a, b)")
                val varName = if (call.args.size == 4 && call.args[1] is Expr.VarRef) (call.args[1] as Expr.VarRef).name else "x"
                val a = eval(call.args[call.args.size - 2], depth + 1).asDouble()
                val b = eval(call.args[call.args.size - 1], depth + 1).asDouble()
                val res = CalculusEngine.definiteIntegral({ x -> evaluateAstDouble(call.args[0], mapOf(varName to x)) }, a, b)
                return CalcValue.RealVal(BigDecimal.valueOf(res))
            }
            "σ", "Σ", "sum", "sigma" -> {
                if (call.args.size == 1) {
                    val list = eval(call.args[0], depth + 1)
                    if (list is CalcValue.ListVal) return CalcValue.RealVal(BigDecimal.valueOf(list.elements.sum()))
                }
                if (call.args.size != 4) throw CalcException(CalcErrorType.ARGUMENT, "Σ(ifade, k, a, b)")
                val varName = (call.args[1] as? Expr.VarRef)?.name ?: "k"
                val a = eval(call.args[2], depth + 1).asDouble().toInt()
                val b = eval(call.args[3], depth + 1).asDouble().toInt()
                val res = CalculusEngine.summation({ k -> evaluateAstDouble(call.args[0], mapOf(varName to k.toDouble())) }, a, b)
                return CalcValue.RealVal(BigDecimal.valueOf(res))
            }
            "π", "Π", "prod", "product" -> {
                if (call.args.size != 4) throw CalcException(CalcErrorType.ARGUMENT, "Π(ifade, k, a, b)")
                val varName = (call.args[1] as? Expr.VarRef)?.name ?: "k"
                val a = eval(call.args[2], depth + 1).asDouble().toInt()
                val b = eval(call.args[3], depth + 1).asDouble().toInt()
                val res = CalculusEngine.product({ k -> evaluateAstDouble(call.args[0], mapOf(varName to k.toDouble())) }, a, b)
                return CalcValue.RealVal(BigDecimal.valueOf(res))
            }
            "lim", "limit" -> {
                if (call.args.size < 2) throw CalcException(CalcErrorType.ARGUMENT, "lim(ifade, x0)")
                val varName = if (call.args.size >= 3 && call.args[1] is Expr.VarRef) (call.args[1] as Expr.VarRef).name else "x"
                val x0 = eval(call.args.last(), depth + 1).asDouble()
                val res = CalculusEngine.limit({ x -> evaluateAstDouble(call.args[0], mapOf(varName to x)) }, x0)
                return CalcValue.RealVal(BigDecimal.valueOf(res))
            }
            "seq" -> {
                if (call.args.size !in 4..5) throw CalcException(CalcErrorType.ARGUMENT, "seq(ifade, n, a, b[, adım])")
                val varName = (call.args[1] as? Expr.VarRef)?.name ?: "n"
                val a = eval(call.args[2], depth + 1).asDouble()
                val b = eval(call.args[3], depth + 1).asDouble()
                val step = if (call.args.size == 5) eval(call.args[4], depth + 1).asDouble() else 1.0
                if (step == 0.0) throw CalcException(CalcErrorType.ARGUMENT)
                val out = mutableListOf<Double>()
                var cur = a
                var guard = 0
                while ((step > 0 && cur <= b + 1e-12) || (step < 0 && cur >= b - 1e-12)) {
                    out.add(evaluateAstDouble(call.args[0], mapOf(varName to cur)))
                    cur += step
                    if (++guard > 1000) break
                }
                return CalcValue.ListVal(out)
            }
        }

        // User-defined function
        ctx.userFunctions[fn]?.let { uf ->
            if (call.args.size != uf.params.size) throw CalcException(CalcErrorType.ARGUMENT)
            val evaluated = call.args.map { eval(it, depth + 1) }
            val locals = uf.params.zip(evaluated).toMap()
            return Evaluator(ctx.cloneWithLocals(locals)).eval(uf.body, depth + 1)
        }

        val args = call.args.map { eval(it, depth + 1) }
        fun arg1(): CalcValue = args.getOrNull(0) ?: throw CalcException(CalcErrorType.ARGUMENT)
        fun arg2(): Pair<CalcValue, CalcValue> {
            if (args.size < 2) throw CalcException(CalcErrorType.ARGUMENT)
            return args[0] to args[1]
        }

        return when (fn) {
            // Roots & powers
            "sqrt", "√" -> {
                val a = arg1()
                if (a is CalcValue.ComplexVal) return CalcValue.ComplexVal(a.value.sqrt())
                val bd = a.asBigDecimal()
                if (bd.signum() < 0) {
                    if (ctx.settings.complexMode == ComplexMode.REAL) throw CalcException(CalcErrorType.DOMAIN, "Negatif sayının reel karekökü yok")
                    return CalcValue.ComplexVal(Complex(0.0, sqrt(-bd.toDouble())))
                }
                val sym = (a as? CalcValue.RealVal)?.exact?.let {
                    if (it is SymbolicValue.Rational) SymbolicSimplifier.exactSqrt(it.r) else null
                }
                CalcValue.RealVal(BigMath.sqrt(bd), sym)
            }
            "cbrt", "∛" -> CalcValue.RealVal(BigMath.cbrt(arg1().asBigDecimal()))
            "nthroot" -> {
                val (n, x) = arg2()
                CalcValue.RealVal(BigMath.nthRoot(n.asBigDecimal(), x.asBigDecimal()))
            }
            "mixedfrac" -> {
                if (args.size != 3) throw CalcException(CalcErrorType.ARGUMENT)
                val whole = args[0].asBigDecimal().toBigInteger()
                val num = args[1].asBigDecimal().toBigInteger()
                val den = args[2].asBigDecimal().toBigInteger()
                val sign = if (whole < BigInteger.ZERO) BigInteger.valueOf(-1) else BigInteger.ONE
                val r = BigRational.of(sign * (whole.abs() * den + num), den)
                CalcValue.RealVal(r.toBigDecimal(), SymbolicValue.Rational(r))
            }
            "exp" -> {
                val a = arg1()
                if (a is CalcValue.ComplexVal) CalcValue.ComplexVal(a.value.exp())
                else CalcValue.RealVal(BigMath.exp(a.asBigDecimal()))
            }
            "expm1" -> CalcValue.RealVal(BigMath.expm1(arg1().asBigDecimal()))
            "ln" -> {
                val a = arg1()
                if (a is CalcValue.ComplexVal) return CalcValue.ComplexVal(a.value.ln())
                val bd = a.asBigDecimal()
                if (bd.signum() < 0 && ctx.settings.complexMode != ComplexMode.REAL) {
                    return CalcValue.ComplexVal(Complex(bd.toDouble(), 0.0).ln())
                }
                CalcValue.RealVal(BigMath.ln(bd))
            }
            "log", "log10" -> {
                if (args.size == 2) CalcValue.RealVal(BigMath.logBase(args[0].asBigDecimal(), args[1].asBigDecimal()))
                else CalcValue.RealVal(BigMath.log10(arg1().asBigDecimal()))
            }
            "logab" -> {
                val (b, x) = arg2()
                CalcValue.RealVal(BigMath.logBase(b.asBigDecimal(), x.asBigDecimal()))
            }
            "lb", "log2" -> CalcValue.RealVal(BigMath.logBase(BigMath.TWO, arg1().asBigDecimal()))
            "log1p" -> CalcValue.RealVal(BigMath.log1p(arg1().asBigDecimal()))

            // Trigonometry (with exact special angles)
            "sin" -> {
                val a = arg1()
                if (a is CalcValue.ComplexVal) return CalcValue.ComplexVal(a.value.sin())
                val bd = a.asBigDecimal()
                val exact = SymbolicSimplifier.exactTrig("sin", bd, unit)
                CalcValue.RealVal(BigMath.sin(bd, unit), exact)
            }
            "cos" -> {
                val a = arg1()
                if (a is CalcValue.ComplexVal) return CalcValue.ComplexVal(a.value.cos())
                val bd = a.asBigDecimal()
                val exact = SymbolicSimplifier.exactTrig("cos", bd, unit)
                CalcValue.RealVal(BigMath.cos(bd, unit), exact)
            }
            "tan" -> {
                val a = arg1()
                if (a is CalcValue.ComplexVal) return CalcValue.ComplexVal(a.value.tan())
                val bd = a.asBigDecimal()
                val exact = SymbolicSimplifier.exactTrig("tan", bd, unit)
                CalcValue.RealVal(BigMath.tan(bd, unit), exact)
            }
            "sec" -> CalcValue.RealVal(BigMath.ONE.divide(BigMath.cos(arg1().asBigDecimal(), unit), BigMath.MC_INTERNAL))
            "csc", "cosec" -> CalcValue.RealVal(BigMath.ONE.divide(BigMath.sin(arg1().asBigDecimal(), unit), BigMath.MC_INTERNAL))
            "cot" -> CalcValue.RealVal(BigMath.ONE.divide(BigMath.tan(arg1().asBigDecimal(), unit), BigMath.MC_INTERNAL))
            "asin", "sin⁻¹", "arcsin" -> CalcValue.RealVal(BigMath.asin(arg1().asBigDecimal(), unit))
            "acos", "cos⁻¹", "arccos" -> CalcValue.RealVal(BigMath.acos(arg1().asBigDecimal(), unit))
            "atan", "tan⁻¹", "arctan" -> CalcValue.RealVal(BigMath.atan(arg1().asBigDecimal(), unit))
            "asec" -> CalcValue.RealVal(BigMath.acos(BigMath.ONE.divide(arg1().asBigDecimal(), BigMath.MC_WORK), unit))
            "acsc" -> CalcValue.RealVal(BigMath.asin(BigMath.ONE.divide(arg1().asBigDecimal(), BigMath.MC_WORK), unit))
            "acot" -> CalcValue.RealVal(BigMath.atan(BigMath.ONE.divide(arg1().asBigDecimal(), BigMath.MC_WORK), unit))
            "atan2" -> {
                val (y, x) = arg2()
                CalcValue.RealVal(BigMath.atan2(y.asBigDecimal(), x.asBigDecimal(), unit))
            }

            // Hyperbolic
            "sinh" -> {
                val a = arg1()
                if (a is CalcValue.ComplexVal) CalcValue.ComplexVal(a.value.sinh()) else CalcValue.RealVal(BigMath.sinh(a.asBigDecimal()))
            }
            "cosh" -> {
                val a = arg1()
                if (a is CalcValue.ComplexVal) CalcValue.ComplexVal(a.value.cosh()) else CalcValue.RealVal(BigMath.cosh(a.asBigDecimal()))
            }
            "tanh" -> {
                val a = arg1()
                if (a is CalcValue.ComplexVal) CalcValue.ComplexVal(a.value.tanh()) else CalcValue.RealVal(BigMath.tanh(a.asBigDecimal()))
            }
            "sech" -> CalcValue.RealVal(BigMath.ONE.divide(BigMath.cosh(arg1().asBigDecimal()), BigMath.MC_INTERNAL))
            "csch" -> CalcValue.RealVal(BigMath.ONE.divide(BigMath.sinh(arg1().asBigDecimal()), BigMath.MC_INTERNAL))
            "coth" -> CalcValue.RealVal(BigMath.ONE.divide(BigMath.tanh(arg1().asBigDecimal()), BigMath.MC_INTERNAL))
            "asinh", "sinh⁻¹" -> CalcValue.RealVal(BigMath.asinh(arg1().asBigDecimal()))
            "acosh", "cosh⁻¹" -> CalcValue.RealVal(BigMath.acosh(arg1().asBigDecimal()))
            "atanh", "tanh⁻¹" -> CalcValue.RealVal(BigMath.atanh(arg1().asBigDecimal()))

            // Rounding & Numeric
            "abs" -> {
                val a = arg1()
                if (a is CalcValue.ComplexVal) CalcValue.RealVal(BigDecimal.valueOf(a.value.abs))
                else CalcValue.RealVal(a.asBigDecimal().abs())
            }
            "sign", "sgn", "signum" -> CalcValue.RealVal(BigDecimal.valueOf(arg1().asBigDecimal().signum().toLong()))
            "floor", "intg" -> CalcValue.RealVal(arg1().asBigDecimal().setScale(0, RoundingMode.FLOOR))
            "ceil" -> CalcValue.RealVal(arg1().asBigDecimal().setScale(0, RoundingMode.CEILING))
            "trunc", "int" -> CalcValue.RealVal(arg1().asBigDecimal().setScale(0, RoundingMode.DOWN))
            "frac" -> {
                val v = arg1().asBigDecimal()
                CalcValue.RealVal(v.subtract(v.setScale(0, RoundingMode.DOWN)))
            }
            "rnd", "round" -> {
                val bd = arg1().asBigDecimal()
                val scale = if (args.size >= 2) args[1].asDouble().toInt() else ctx.settings.fixDigits
                CalcValue.RealVal(bd.setScale(scale.coerceIn(0, 15), RoundingMode.HALF_UP))
            }
            "min" -> {
                val vals = flattenDoubles(args)
                if (vals.isEmpty()) throw CalcException(CalcErrorType.ARGUMENT)
                CalcValue.RealVal(BigDecimal.valueOf(vals.min()))
            }
            "max" -> {
                val vals = flattenDoubles(args)
                if (vals.isEmpty()) throw CalcException(CalcErrorType.ARGUMENT)
                CalcValue.RealVal(BigDecimal.valueOf(vals.max()))
            }

            // Complex helpers
            "conj", "conjg" -> CalcValue.ComplexVal(arg1().asComplex().conj())
            "re", "rep" -> CalcValue.RealVal(BigDecimal.valueOf(arg1().asComplex().re))
            "im", "imp" -> CalcValue.RealVal(BigDecimal.valueOf(arg1().asComplex().im))
            "arg" -> {
                val rad = arg1().asComplex().argRad
                CalcValue.RealVal(BigMath.fromRadians(BigDecimal.valueOf(rad), unit))
            }
            "pol" -> {
                val (x, y) = arg2()
                val (r, t) = SpecialFunctions.pol(x.asDouble(), y.asDouble(), unit)
                CalcValue.ListVal(listOf(r, t))
            }
            "rec" -> {
                val (r, t) = arg2()
                val (x, y) = SpecialFunctions.rec(r.asDouble(), t.asDouble(), unit)
                CalcValue.ListVal(listOf(x, y))
            }
            "dms" -> {
                val d = args.getOrNull(0)?.asDouble() ?: 0.0
                val m = args.getOrNull(1)?.asDouble() ?: 0.0
                val s = args.getOrNull(2)?.asDouble() ?: 0.0
                CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.dmsToDecimal(d, m, s)))
            }

            // Combinatorics & Special functions
            "npr" -> {
                val (n, r) = arg2()
                val bi = SpecialFunctions.nPr(n.asDouble().toInt(), r.asDouble().toInt())
                CalcValue.RealVal(BigDecimal(bi), SymbolicValue.Rational(BigRational.of(bi)))
            }
            "ncr" -> {
                val (n, r) = arg2()
                val bi = SpecialFunctions.nCr(n.asDouble().toInt(), r.asDouble().toInt())
                CalcValue.RealVal(BigDecimal(bi), SymbolicValue.Rational(BigRational.of(bi)))
            }
            "nhr" -> {
                val (n, r) = arg2()
                val bi = SpecialFunctions.nHr(n.asDouble().toInt(), r.asDouble().toInt())
                CalcValue.RealVal(BigDecimal(bi), SymbolicValue.Rational(BigRational.of(bi)))
            }
            "gamma", "γ", "Γ" -> CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.gamma(arg1().asDouble())))
            "beta" -> {
                val (a, b) = arg2()
                CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.beta(a.asDouble(), b.asDouble())))
            }
            "erf" -> CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.erf(arg1().asDouble())))
            "erfc" -> CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.erfc(arg1().asDouble())))
            "besselj" -> {
                val (n, x) = arg2()
                CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.besselJ(n.asDouble().toInt(), x.asDouble())))
            }
            "bessely" -> {
                val (n, x) = arg2()
                CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.besselY(n.asDouble().toInt(), x.asDouble())))
            }
            "legendre" -> {
                val (n, x) = arg2()
                CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.legendreP(n.asDouble().toInt(), x.asDouble())))
            }
            "lambertw" -> CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.lambertW(arg1().asDouble())))
            "zeta" -> CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.riemannZeta(arg1().asDouble())))
            "sinc" -> CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.sinc(arg1().asDouble())))
            "heaviside" -> CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.heaviside(arg1().asDouble())))
            "rect" -> CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.rect(arg1().asDouble())))
            "tri" -> CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.tri(arg1().asDouble())))

            // Number Theory
            "gcd", "ebob" -> {
                val (a, b) = arg2()
                val g = SpecialFunctions.gcd(a.asBigDecimal().toBigInteger(), b.asBigDecimal().toBigInteger())
                CalcValue.RealVal(BigDecimal(g), SymbolicValue.Rational(BigRational.of(g)))
            }
            "lcm", "ekok" -> {
                val (a, b) = arg2()
                val l = SpecialFunctions.lcm(a.asBigDecimal().toBigInteger(), b.asBigDecimal().toBigInteger())
                CalcValue.RealVal(BigDecimal(l), SymbolicValue.Rational(BigRational.of(l)))
            }
            "fact", "factor" -> CalcValue.TextVal(SpecialFunctions.formatFactors(arg1().asDouble().toLong()))
            "isprime" -> CalcValue.BoolVal(SpecialFunctions.isPrime(arg1().asBigDecimal().toBigInteger()))
            "nextprime" -> CalcValue.RealVal(BigDecimal(SpecialFunctions.nextPrime(arg1().asBigDecimal().toBigInteger())))
            "prevprime" -> CalcValue.RealVal(BigDecimal(SpecialFunctions.prevPrime(arg1().asBigDecimal().toBigInteger())))
            "divisors" -> CalcValue.ListVal(SpecialFunctions.divisors(arg1().asDouble().toLong()).map { it.toDouble() })
            "eulerphi", "totient" -> CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.eulerPhi(arg1().asDouble().toLong())))
            "powmod" -> {
                if (args.size != 3) throw CalcException(CalcErrorType.ARGUMENT)
                val r = SpecialFunctions.powMod(
                    args[0].asBigDecimal().toBigInteger(),
                    args[1].asBigDecimal().toBigInteger(),
                    args[2].asBigDecimal().toBigInteger()
                )
                CalcValue.RealVal(BigDecimal(r))
            }
            "modinv" -> {
                val (a, m) = arg2()
                val r = SpecialFunctions.modInv(a.asBigDecimal().toBigInteger(), m.asBigDecimal().toBigInteger())
                CalcValue.RealVal(BigDecimal(r))
            }
            "fib", "fibonacci" -> CalcValue.RealVal(BigDecimal(SpecialFunctions.fibonacci(arg1().asDouble().toInt())))
            "lucas" -> CalcValue.RealVal(BigDecimal(SpecialFunctions.lucas(arg1().asDouble().toInt())))
            "catalan" -> CalcValue.RealVal(BigDecimal(SpecialFunctions.catalan(arg1().asDouble().toInt())))
            "bernoulli" -> {
                val b = SpecialFunctions.bernoulli(arg1().asDouble().toInt())
                CalcValue.RealVal(b.toBigDecimal(), SymbolicValue.Rational(b))
            }
            "isperfect" -> CalcValue.BoolVal(SpecialFunctions.isPerfect(arg1().asDouble().toLong()))
            "isarmstrong" -> CalcValue.BoolVal(SpecialFunctions.isArmstrong(arg1().asDouble().toLong()))

            // Random
            "ran#", "rand" -> CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.ranHash()))
            "ranint#", "randint" -> {
                val (a, b) = arg2()
                CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.ranInt(a.asDouble().toLong(), b.asDouble().toLong())))
            }
            "rannorm#" -> {
                val mu = args.getOrNull(0)?.asDouble() ?: 0.0
                val sd = args.getOrNull(1)?.asDouble() ?: 1.0
                CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.ranNorm(mu, sd)))
            }
            "ranbin#" -> {
                val (n, p) = arg2()
                CalcValue.RealVal(BigDecimal.valueOf(SpecialFunctions.ranBin(n.asDouble().toInt(), p.asDouble()).toLong()))
            }
            "ranlist#" -> CalcValue.ListVal(SpecialFunctions.ranList(arg1().asDouble().toInt()))

            // Stats & Distributions directly callable in Run-Matrix
            "mean" -> CalcValue.RealVal(BigDecimal.valueOf(StatsEngine.oneVar(flattenDoubles(args)).mean))
            "median" -> CalcValue.RealVal(BigDecimal.valueOf(StatsEngine.oneVar(flattenDoubles(args)).median))
            "std", "sx" -> CalcValue.RealVal(BigDecimal.valueOf(StatsEngine.oneVar(flattenDoubles(args)).sx))
            "normpdf" -> {
                val x = args[0].asDouble()
                val mu = args.getOrNull(1)?.asDouble() ?: 0.0
                val sd = args.getOrNull(2)?.asDouble() ?: 1.0
                CalcValue.RealVal(BigDecimal.valueOf(StatsEngine.normalPdf(x, mu, sd)))
            }
            "normcdf" -> {
                if (args.size < 2) throw CalcException(CalcErrorType.ARGUMENT, "normCDF(a, b[, μ, σ])")
                val a = args[0].asDouble()
                val b = args[1].asDouble()
                val mu = args.getOrNull(2)?.asDouble() ?: 0.0
                val sd = args.getOrNull(3)?.asDouble() ?: 1.0
                CalcValue.RealVal(BigDecimal.valueOf(StatsEngine.normalCdfRange(a, b, mu, sd)))
            }
            "invnorm" -> {
                val p = args[0].asDouble()
                val mu = args.getOrNull(1)?.asDouble() ?: 0.0
                val sd = args.getOrNull(2)?.asDouble() ?: 1.0
                CalcValue.RealVal(BigDecimal.valueOf(StatsEngine.normalInvCdf(p, mu, sd)))
            }

            // Matrix & Vector helpers
            "vector" -> CalcValue.VectorVal(args.map { it.asDouble() })
            "det" -> {
                val m = arg1() as? CalcValue.MatrixVal ?: throw CalcException(CalcErrorType.TYPE)
                CalcValue.RealVal(BigDecimal.valueOf(MatrixEngine.determinant(m)))
            }
            "inv", "inverse" -> {
                val m = arg1() as? CalcValue.MatrixVal ?: throw CalcException(CalcErrorType.TYPE)
                MatrixEngine.inverse(m)
            }
            "trn", "transpose" -> {
                val m = arg1() as? CalcValue.MatrixVal ?: throw CalcException(CalcErrorType.TYPE)
                MatrixEngine.transpose(m)
            }
            "trace", "tr" -> {
                val m = arg1() as? CalcValue.MatrixVal ?: throw CalcException(CalcErrorType.TYPE)
                CalcValue.RealVal(BigDecimal.valueOf(MatrixEngine.trace(m)))
            }
            "rank" -> {
                val m = arg1() as? CalcValue.MatrixVal ?: throw CalcException(CalcErrorType.TYPE)
                CalcValue.RealVal(BigDecimal.valueOf(MatrixEngine.rank(m).toLong()))
            }
            "rref" -> {
                val m = arg1() as? CalcValue.MatrixVal ?: throw CalcException(CalcErrorType.TYPE)
                MatrixEngine.rrefWithSteps(m).first
            }
            "identity", "eye" -> MatrixEngine.identity(arg1().asDouble().toInt())
            "dotp", "dot" -> {
                val (a, b) = arg2()
                if (a !is CalcValue.VectorVal || b !is CalcValue.VectorVal) throw CalcException(CalcErrorType.TYPE)
                CalcValue.RealVal(BigDecimal.valueOf(VectorEngine.dot(a, b)))
            }
            "crossp", "cross" -> {
                val (a, b) = arg2()
                if (a !is CalcValue.VectorVal || b !is CalcValue.VectorVal) throw CalcException(CalcErrorType.TYPE)
                VectorEngine.cross(a, b)
            }
            "norm" -> {
                when (val a = arg1()) {
                    is CalcValue.VectorVal -> CalcValue.RealVal(BigDecimal.valueOf(VectorEngine.norm(a)))
                    is CalcValue.MatrixVal -> CalcValue.RealVal(BigDecimal.valueOf(MatrixEngine.frobeniusNorm(a)))
                    else -> CalcValue.RealVal(a.asBigDecimal().abs())
                }
            }

            // Pattern Finder integration in Run-Matrix (Section 8.7)
            "findpattern" -> {
                val seq = flattenDoubles(args)
                val res = PatternFinder.findPatterns(seq)
                val top = res.candidates.firstOrNull()
                if (top == null) CalcValue.TextVal("Örüntü bulunamadı")
                else CalcValue.TextVal("${top.typeName}: ${top.formula} (${top.confidencePercent}%) → ${top.nextTerms.take(3).joinToString(",") { NumberFormatter.formatDoubleShort(it) }}")
            }
            "nextterms" -> {
                val listVal = args.firstOrNull() as? CalcValue.ListVal ?: throw CalcException(CalcErrorType.ARGUMENT, "nextTerms({dizi}, n)")
                val count = args.getOrNull(1)?.asDouble()?.toInt() ?: 5
                val res = PatternFinder.findPatterns(listVal.elements, nextCount = count)
                val top = res.candidates.firstOrNull() ?: throw CalcException(CalcErrorType.CONVERGENCE, "Örüntü bulunamadı")
                CalcValue.ListVal(top.nextTerms)
            }

            // Geometry Shape preview in Run-Matrix (Section 10.2)
            "shape", "şekil" -> {
                val nameArg = (args.firstOrNull() as? CalcValue.TextVal)?.text
                    ?: throw CalcException(CalcErrorType.ARGUMENT, "Shape(\"üçgen\", 3, 4, 5)")
                val params = args.drop(1).map { it.asDouble() }
                GeometryEngine.createPreview(nameArg, params)
            }

            else -> throw CalcException(CalcErrorType.SYNTAX, "Bilinmeyen fonksiyon: '${call.name}'", call.pos)
        }
    }

    private fun flattenDoubles(args: List<CalcValue>): List<Double> {
        val out = mutableListOf<Double>()
        for (a in args) {
            when (a) {
                is CalcValue.ListVal -> out.addAll(a.elements)
                is CalcValue.VectorVal -> out.addAll(a.components)
                else -> out.add(a.asDouble())
            }
        }
        return out
    }
}
