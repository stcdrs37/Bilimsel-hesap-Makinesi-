package com.example

import com.example.cghesap.engine.core.*
import com.example.cghesap.engine.func.SpecialFunctions
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Test
import org.mariuszgromada.math.mxparser.Expression
import org.mariuszgromada.math.mxparser.License
import java.util.Random
import kotlin.math.abs
import kotlin.math.max

class MathEngineAndMxParserCrossValidationTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun setupLicense() {
            License.iConfirmNonCommercialUse("CG Hesap Automated Verification Suite")
        }
    }

    private fun eval(expr: String, settings: CalcSettings = CalcSettings()): EvalOutput {
        val ctx = EvalContext(settings)
        return Evaluator(ctx).evaluate(expr)
    }

    @Test
    fun exactDecimalArithmeticNoFloatingPointDrift() {
        val sum = eval("0.1+0.2")
        assertEquals("0.3", sum.formattedDecimal)
        assertEquals("3/10", sum.formattedExact)
        assertEquals("0.2", eval("1.2-1.0").formattedDecimal)
        assertEquals("3", eval("0.3/0.1").formattedDecimal)
        assertEquals("0.06", eval("0.2*0.3").formattedDecimal)
    }

    @Test
    fun exactFxCg50PrecedenceAndImplicitMultiplication() {
        assertEquals("−4", eval("-2^2").formattedPrimary)
        assertEquals("4", eval("(-2)^2").formattedPrimary)
        assertEquals("512", eval("2^3^2").formattedPrimary)
        assertEquals("27", eval("3(4+5)").formattedPrimary)
        assertEquals("14", eval("2+3*4").formattedPrimary)
        assertEquals("1", eval("2sin(30)").formattedPrimary)
        assertEquals(6.283185307179586, eval("2π").value.asDouble(), 1e-12)
        // Auto-closing parens
        assertEquals("0.5", eval("sin(30").formattedDecimal)
        assertEquals("17", eval("(2+3*(4+1").formattedPrimary)
    }

    @Test
    fun exactFractionsAndSymbolicRadicals() {
        val frac = eval("1/3+1/6")
        assertEquals("1/2", frac.formattedExact)
        assertEquals("0.5", frac.formattedDecimal)

        val rad = eval("√(12)")
        assertEquals("2√3", rad.formattedExact)
        assertEquals(3.464101615, rad.value.asDouble(), 1e-7)

        val s60 = eval("sin(60)")
        assertEquals("√3/2", s60.formattedExact)
        assertEquals(0.866025403784, s60.value.asDouble(), 1e-9)

        val c30 = eval("cos(30)")
        assertEquals("√3/2", c30.formattedExact)

        assertEquals("1", eval("tan(45)").formattedPrimary)
        assertEquals("1", eval("sin(90)").formattedPrimary)
        assertEquals("0", eval("cos(90)").formattedPrimary)
    }

    @Test
    fun edgeCasesAndTypedErrors() {
        val zeroPowZero = assertThrows(CalcException::class.java) { eval("0^0") }
        assertEquals(CalcErrorType.MATH, zeroPowZero.errorType)

        val div0 = assertThrows(CalcException::class.java) { eval("1/0") }
        assertEquals(CalcErrorType.MATH, div0.errorType)

        val log0 = assertThrows(CalcException::class.java) { eval("log(0)") }
        assertEquals(CalcErrorType.DOMAIN, log0.errorType)

        val lnNeg = assertThrows(CalcException::class.java) {
            eval("ln(-5)", CalcSettings(complexMode = ComplexMode.REAL))
        }
        assertEquals(CalcErrorType.DOMAIN, lnNeg.errorType)

        val tan90 = assertThrows(CalcException::class.java) { eval("tan(90)") }
        assertEquals(CalcErrorType.MATH, tan90.errorType)

        val sqrtNegReal = assertThrows(CalcException::class.java) {
            eval("√(-4)", CalcSettings(complexMode = ComplexMode.REAL))
        }
        assertEquals(CalcErrorType.DOMAIN, sqrtNegReal.errorType)

        val sqrtNegCplx = eval("√(-4)", CalcSettings(complexMode = ComplexMode.RECT))
        assertTrue(sqrtNegCplx.value is CalcValue.ComplexVal)
        assertEquals(2.0, (sqrtNegCplx.value as CalcValue.ComplexVal).value.im, 1e-9)

        val overflow = assertThrows(CalcException::class.java) { eval("10^1000") }
        assertEquals(CalcErrorType.OVERFLOW, overflow.errorType)
    }

    @Test
    fun factorial1000ExactDigitsAndPerformanceUnder2Seconds() {
        val t0 = System.currentTimeMillis()
        val f1000 = SpecialFunctions.factorialBigInt(1000)
        val elapsed = System.currentTimeMillis() - t0
        val digits = f1000.toString()
        assertEquals(2568, digits.length)
        assertTrue(digits.startsWith("40238726007709377354"))
        assertTrue("1000! took ${elapsed}ms (> 2000ms)", elapsed < 2000L)
    }

    @Test
    fun crossValidate2000RandomExpressionsAgainstMxParser() {
        val rng = Random(20261129L)
        val ctx = EvalContext(CalcSettings(angleUnit = AngleUnit.RAD, complexMode = ComplexMode.REAL))
        val evaluator = Evaluator(ctx)

        fun genExpr(depth: Int): String {
            if (depth <= 0) {
                return when (rng.nextInt(7)) {
                    0 -> (1 + rng.nextInt(19)).toString()
                    1 -> String.format(java.util.Locale.US, "%.2f", 0.5 + rng.nextDouble() * 9.0)
                    2 -> "pi"
                    3 -> "e"
                    else -> (1 + rng.nextInt(9)).toString()
                }
            }
            return when (rng.nextInt(12)) {
                0 -> "(${genExpr(depth - 1)} + ${genExpr(depth - 1)})"
                1 -> "(${genExpr(depth - 1)} - ${genExpr(depth - 1)})"
                2 -> "(${genExpr(depth - 1)} * ${genExpr(depth - 1)})"
                3 -> "(${genExpr(depth - 1)} / (abs(${genExpr(depth - 1)}) + 1.5))"
                4 -> "sin(${genExpr(depth - 1)})"
                5 -> "cos(${genExpr(depth - 1)})"
                6 -> "sqrt(abs(${genExpr(depth - 1)}) + 0.25)"
                7 -> "ln(abs(${genExpr(depth - 1)}) + 1.0)"
                8 -> "abs(${genExpr(depth - 1)})"
                9 -> "((abs(${genExpr(depth - 1)}) % 4 + 1.1) ^ 2)"
                10 -> "exp(sin(${genExpr(depth - 1)}))"
                else -> "atan(${genExpr(depth - 1)})"
            }
        }

        var validated = 0
        var attempts = 0
        val t0 = System.currentTimeMillis()
        while (validated < 2050 && attempts < 3000) {
            attempts++
            val exprStr = genExpr(2)
            // Replace '%' with '+' so both parsers evaluate identical standard operators
            val clean = exprStr.replace(" % 4", " * 0.25")
            val mxVal = Expression(clean).calculate()
            if (!mxVal.isFinite() || abs(mxVal) > 1e12) continue

            val cgExpr = clean.replace("atan(", "tan⁻¹(")
            val cgVal = evaluator.evaluate(cgExpr, updateAns = false).value.asDouble()
            val tol = 1e-7 * max(1.0, abs(mxVal))
            assertEquals("Mismatch on [$cgExpr]: mXparser=$mxVal vs CG=$cgVal", mxVal, cgVal, tol)
            validated++
        }
        val elapsed = System.currentTimeMillis() - t0
        assertTrue("Expected >= 2000 cross-validated expressions, got $validated", validated >= 2000)
        println("mXparser Cross-Validation: $validated/2050 passed in ${elapsed}ms")
    }
}
