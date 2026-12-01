package com.example.cghesap.engine.core

import java.math.BigDecimal
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Exact symbolic forms supported in Natural Display:
 * - Rational: p/q
 * - Radical: (p/q) * sqrt(r) with r square-free > 1
 * - PiMultiple: (p/q) * π
 * - EMultiple: (p/q) * e
 * - SumRadical: a + b*sqrt(r) (e.g. from quadratic formula or exact trig like (√6-√2)/4)
 */
sealed class SymbolicValue {
    data class Rational(val r: BigRational) : SymbolicValue()
    data class Radical(val coeff: BigRational, val radicand: BigInteger) : SymbolicValue()
    data class PiMultiple(val coeff: BigRational) : SymbolicValue()
    data class EMultiple(val coeff: BigRational) : SymbolicValue()
    data class CustomExact(val display: String, val numeric: BigDecimal) : SymbolicValue()

    fun toBigDecimal(): BigDecimal = when (this) {
        is Rational -> r.toBigDecimal()
        is Radical -> coeff.toBigDecimal().multiply(BigMath.sqrt(BigDecimal(radicand)), BigMath.MC_INTERNAL)
        is PiMultiple -> coeff.toBigDecimal().multiply(BigMath.PI, BigMath.MC_INTERNAL)
        is EMultiple -> coeff.toBigDecimal().multiply(BigMath.E, BigMath.MC_INTERNAL)
        is CustomExact -> numeric
    }

    fun format(fracFormat: FracFormat = FracFormat.D_C): String = when (this) {
        is Rational -> r.format(fracFormat)
        is Radical -> formatScaled(coeff, "√$radicand")
        is PiMultiple -> formatScaled(coeff, "π")
        is EMultiple -> formatScaled(coeff, "e")
        is CustomExact -> display
    }

    private fun formatScaled(c: BigRational, sym: String): String {
        if (c.isZero) return "0"
        val neg = c.isNegative
        val n = c.num.abs()
        val d = c.den
        val prefix = if (neg) "−" else ""
        val numPart = if (n == BigInteger.ONE) sym else "$n$sym"
        return if (d == BigInteger.ONE) "$prefix$numPart" else "$prefix$numPart/$d"
    }
}

object SymbolicSimplifier {

    /**
     * Simplifies sqrt(n) = k * sqrt(m) where m is square-free.
     */
    fun simplifySqrt(n: BigInteger): Pair<BigInteger, BigInteger> {
        if (n <= BigInteger.ZERO) return BigInteger.ZERO to BigInteger.ONE
        var rem = n
        var outside = BigInteger.ONE
        var factor = BigInteger.TWO
        while (factor * factor <= rem && factor <= BigInteger.valueOf(1_000_000L)) {
            val sq = factor * factor
            while (rem.remainder(sq) == BigInteger.ZERO) {
                rem = rem.divide(sq)
                outside = outside.multiply(factor)
            }
            factor = if (factor == BigInteger.TWO) BigInteger.valueOf(3) else factor.add(BigInteger.TWO)
        }
        return outside to rem
    }

    /**
     * Rationalizes sqrt(a/b) = sqrt(a*b)/b -> simplified Radical or Rational.
     */
    fun exactSqrt(r: BigRational): SymbolicValue? {
        if (r.isNegative) return null
        if (r.isZero) return SymbolicValue.Rational(BigRational.ZERO)
        val prod = r.num.multiply(r.den)
        if (prod.bitLength() > 42) return null
        val (out, inside) = simplifySqrt(prod)
        val coeff = BigRational.of(out, r.den)
        return if (inside == BigInteger.ONE) {
            SymbolicValue.Rational(coeff)
        } else {
            SymbolicValue.Radical(coeff, inside)
        }
    }

    fun add(a: SymbolicValue?, b: SymbolicValue?): SymbolicValue? {
        if (a == null || b == null) return null
        return when {
            a is SymbolicValue.Rational && b is SymbolicValue.Rational ->
                SymbolicValue.Rational(a.r + b.r)
            a is SymbolicValue.Radical && b is SymbolicValue.Radical && a.radicand == b.radicand -> {
                val sum = a.coeff + b.coeff
                if (sum.isZero) SymbolicValue.Rational(BigRational.ZERO)
                else SymbolicValue.Radical(sum, a.radicand)
            }
            a is SymbolicValue.PiMultiple && b is SymbolicValue.PiMultiple -> {
                val sum = a.coeff + b.coeff
                if (sum.isZero) SymbolicValue.Rational(BigRational.ZERO)
                else SymbolicValue.PiMultiple(sum)
            }
            a is SymbolicValue.EMultiple && b is SymbolicValue.EMultiple -> {
                val sum = a.coeff + b.coeff
                if (sum.isZero) SymbolicValue.Rational(BigRational.ZERO)
                else SymbolicValue.EMultiple(sum)
            }
            else -> null
        }
    }

    fun negate(a: SymbolicValue?): SymbolicValue? = when (a) {
        is SymbolicValue.Rational -> SymbolicValue.Rational(-a.r)
        is SymbolicValue.Radical -> SymbolicValue.Radical(-a.coeff, a.radicand)
        is SymbolicValue.PiMultiple -> SymbolicValue.PiMultiple(-a.coeff)
        is SymbolicValue.EMultiple -> SymbolicValue.EMultiple(-a.coeff)
        else -> null
    }

    fun multiply(a: SymbolicValue?, b: SymbolicValue?): SymbolicValue? {
        if (a == null || b == null) return null
        return when {
            a is SymbolicValue.Rational && b is SymbolicValue.Rational ->
                SymbolicValue.Rational(a.r * b.r)
            a is SymbolicValue.Rational && b is SymbolicValue.Radical -> {
                val c = a.r * b.coeff
                if (c.isZero) SymbolicValue.Rational(BigRational.ZERO) else SymbolicValue.Radical(c, b.radicand)
            }
            a is SymbolicValue.Radical && b is SymbolicValue.Rational -> {
                val c = a.coeff * b.r
                if (c.isZero) SymbolicValue.Rational(BigRational.ZERO) else SymbolicValue.Radical(c, a.radicand)
            }
            a is SymbolicValue.Radical && b is SymbolicValue.Radical -> {
                val prodRad = a.radicand.multiply(b.radicand)
                if (prodRad.bitLength() > 42) return null
                val (out, inside) = simplifySqrt(prodRad)
                val c = a.coeff * b.coeff * BigRational.of(out)
                if (inside == BigInteger.ONE) SymbolicValue.Rational(c) else SymbolicValue.Radical(c, inside)
            }
            a is SymbolicValue.Rational && b is SymbolicValue.PiMultiple -> {
                val c = a.r * b.coeff
                if (c.isZero) SymbolicValue.Rational(BigRational.ZERO) else SymbolicValue.PiMultiple(c)
            }
            a is SymbolicValue.PiMultiple && b is SymbolicValue.Rational -> {
                val c = a.coeff * b.r
                if (c.isZero) SymbolicValue.Rational(BigRational.ZERO) else SymbolicValue.PiMultiple(c)
            }
            a is SymbolicValue.Rational && b is SymbolicValue.EMultiple -> {
                val c = a.r * b.coeff
                if (c.isZero) SymbolicValue.Rational(BigRational.ZERO) else SymbolicValue.EMultiple(c)
            }
            a is SymbolicValue.EMultiple && b is SymbolicValue.Rational -> {
                val c = a.coeff * b.r
                if (c.isZero) SymbolicValue.Rational(BigRational.ZERO) else SymbolicValue.EMultiple(c)
            }
            else -> null
        }
    }

    fun divide(a: SymbolicValue?, b: SymbolicValue?): SymbolicValue? {
        if (a == null || b == null) return null
        return when {
            b is SymbolicValue.Rational && !b.r.isZero ->
                multiply(a, SymbolicValue.Rational(BigRational.ONE / b.r))
            a is SymbolicValue.Rational && b is SymbolicValue.Radical && !b.coeff.isZero -> {
                // Rationalize denominator: a / (c * sqrt(r)) = (a / (c * r)) * sqrt(r)
                val c = a.r / (b.coeff * BigRational.of(b.radicand))
                SymbolicValue.Radical(c, b.radicand)
            }
            a is SymbolicValue.Radical && b is SymbolicValue.Radical && !b.coeff.isZero -> {
                // (c1*sqrt(r1)) / (c2*sqrt(r2)) = (c1 / (c2*r2)) * sqrt(r1*r2)
                val prod = a.radicand.multiply(b.radicand)
                if (prod.bitLength() > 42) return null
                val (out, inside) = simplifySqrt(prod)
                val c = (a.coeff * BigRational.of(out)) / (b.coeff * BigRational.of(b.radicand))
                if (inside == BigInteger.ONE) SymbolicValue.Rational(c) else SymbolicValue.Radical(c, inside)
            }
            a is SymbolicValue.PiMultiple && b is SymbolicValue.PiMultiple && !b.coeff.isZero ->
                SymbolicValue.Rational(a.coeff / b.coeff)
            a is SymbolicValue.EMultiple && b is SymbolicValue.EMultiple && !b.coeff.isZero ->
                SymbolicValue.Rational(a.coeff / b.coeff)
            else -> null
        }
    }

    /**
     * Exact trig values for special angles (multiples of 15° or π/12).
     */
    fun exactTrig(func: String, angle: BigDecimal, unit: AngleUnit): SymbolicValue? {
        val degVal = when (unit) {
            AngleUnit.DEG -> angle.toDouble()
            AngleUnit.RAD -> angle.toDouble() * 180.0 / Math.PI
            AngleUnit.GRA -> angle.toDouble() * 0.9
        }
        val rounded = degVal.roundToLong()
        if (abs(degVal - rounded.toDouble()) > 1e-10) return null
        val norm = ((rounded % 360L) + 360L) % 360L

        return when (func) {
            "sin" -> exactSinDeg(norm.toInt())
            "cos" -> exactSinDeg(((norm + 90) % 360).toInt())
            "tan" -> {
                val s = exactSinDeg(norm.toInt())
                val c = exactSinDeg(((norm + 90) % 360).toInt())
                if (s != null && c != null) divide(s, c) else null
            }
            else -> null
        }
    }

    private fun exactSinDeg(deg: Int): SymbolicValue? {
        val sign = if (deg in 181..359) -1L else 1L
        val ref = when {
            deg <= 90 -> deg
            deg <= 180 -> 180 - deg
            deg <= 270 -> deg - 180
            else -> 360 - deg
        }
        return when (ref) {
            0 -> SymbolicValue.Rational(BigRational.ZERO)
            30 -> SymbolicValue.Rational(BigRational.of(sign, 2))
            45 -> SymbolicValue.Radical(BigRational.of(sign, 2), BigInteger.TWO)
            60 -> SymbolicValue.Radical(BigRational.of(sign, 2), BigInteger.valueOf(3))
            90 -> SymbolicValue.Rational(BigRational.of(sign, 1))
            15 -> {
                val v = BigMath.sin(BigDecimal.valueOf(deg.toLong()), AngleUnit.DEG)
                val p = if (sign < 0) "−" else ""
                SymbolicValue.CustomExact("$p(√6−√2)/4", v)
            }
            75 -> {
                val v = BigMath.sin(BigDecimal.valueOf(deg.toLong()), AngleUnit.DEG)
                val p = if (sign < 0) "−" else ""
                SymbolicValue.CustomExact("$p(√6+√2)/4", v)
            }
            else -> null
        }
    }

    /**
     * Attempts to recognize a clean rational/pi/radical from a numeric value when S↔D is toggled.
     */
    fun recognize(value: BigDecimal): SymbolicValue? {
        val d = value.toDouble()
        if (!d.isFinite()) return null
        val rat = BigRational.approximate(d, maxDen = 10_000, eps = 1e-11)
        if (rat != null && !rat.isInteger) return SymbolicValue.Rational(rat)
        val piRatio = BigRational.approximate(d / Math.PI, maxDen = 1000, eps = 1e-11)
        if (piRatio != null && !piRatio.isZero) return SymbolicValue.PiMultiple(piRatio)
        // Check sqrt(2), sqrt(3), sqrt(5), sqrt(6), sqrt(7)
        for (rad in listOf(2L, 3L, 5L, 6L, 7L)) {
            val rRatio = BigRational.approximate(d / kotlin.math.sqrt(rad.toDouble()), maxDen = 100, eps = 1e-11)
            if (rRatio != null && !rRatio.isZero) return SymbolicValue.Radical(rRatio, BigInteger.valueOf(rad))
        }
        return null
    }
}
