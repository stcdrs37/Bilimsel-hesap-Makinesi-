package com.example.cghesap.engine.core

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/**
 * Exact arbitrary-precision rational number with automatic GCD simplification.
 */
class BigRational private constructor(
    val num: BigInteger,
    val den: BigInteger
) : Comparable<BigRational> {

    companion object {
        val ZERO = BigRational(BigInteger.ZERO, BigInteger.ONE)
        val ONE = BigRational(BigInteger.ONE, BigInteger.ONE)
        val NEG_ONE = BigRational(BigInteger.valueOf(-1), BigInteger.ONE)
        val HALF = BigRational(BigInteger.ONE, BigInteger.valueOf(2))

        fun of(num: BigInteger, den: BigInteger = BigInteger.ONE): BigRational {
            if (den == BigInteger.ZERO) throw CalcException(CalcErrorType.MATH, "Sıfıra bölme")
            if (num == BigInteger.ZERO) return ZERO
            val sign = if (den < BigInteger.ZERO) -1 else 1
            val n = if (sign < 0) num.negate() else num
            val d = if (sign < 0) den.negate() else den
            val g = n.abs().gcd(d)
            return BigRational(n.divide(g), d.divide(g))
        }

        fun of(num: Long, den: Long = 1L): BigRational =
            of(BigInteger.valueOf(num), BigInteger.valueOf(den))

        fun fromBigDecimal(bd: BigDecimal): BigRational {
            val stripped = bd.stripTrailingZeros()
            val scale = stripped.scale()
            return if (scale <= 0) {
                of(stripped.toBigIntegerExact(), BigInteger.ONE)
            } else {
                val den = BigInteger.TEN.pow(scale)
                of(stripped.unscaledValue(), den)
            }
        }

        /**
         * Continued-fraction best rational approximation within maxDenominator and tolerance.
         */
        fun approximate(value: Double, maxDen: Long = 10_000L, eps: Double = 1e-11): BigRational? {
            if (!value.isFinite()) return null
            val sign = if (value < 0) -1L else 1L
            val x0 = kotlin.math.abs(value)
            var h1 = 1L; var h2 = 0L
            var k1 = 0L; var k2 = 1L
            var b = x0
            var iter = 0
            while (iter < 64) {
                val a = kotlin.math.floor(b).toLong()
                val h = a * h1 + h2
                val k = a * k1 + k2
                if (k > maxDen || k <= 0) break
                h2 = h1; h1 = h
                k2 = k1; k1 = k
                if (kotlin.math.abs(x0 - h1.toDouble() / k1.toDouble()) <= eps * kotlin.math.max(1.0, x0)) {
                    return of(sign * h1, k1)
                }
                val rem = b - a
                if (rem < 1e-15) break
                b = 1.0 / rem
                iter++
            }
            return if (k1 > 0 && kotlin.math.abs(x0 - h1.toDouble() / k1.toDouble()) <= eps * kotlin.math.max(1.0, x0)) {
                of(sign * h1, k1)
            } else null
        }
    }

    val isInteger: Boolean get() = den == BigInteger.ONE
    val isZero: Boolean get() = num == BigInteger.ZERO
    val isNegative: Boolean get() = num < BigInteger.ZERO

    operator fun plus(other: BigRational): BigRational =
        of(num * other.den + other.num * den, den * other.den)

    operator fun minus(other: BigRational): BigRational =
        of(num * other.den - other.num * den, den * other.den)

    operator fun times(other: BigRational): BigRational =
        of(num * other.num, den * other.den)

    operator fun div(other: BigRational): BigRational {
        if (other.isZero) throw CalcException(CalcErrorType.MATH, "Sıfıra bölme")
        return of(num * other.den, den * other.num)
    }

    operator fun unaryMinus(): BigRational = BigRational(num.negate(), den)

    fun abs(): BigRational = if (isNegative) unaryMinus() else this

    fun pow(exp: Int): BigRational {
        if (exp == 0) return ONE
        if (exp < 0) {
            if (isZero) throw CalcException(CalcErrorType.MATH, "0'ın negatif kuvveti")
            val pos = -exp
            return of(den.pow(pos), num.pow(pos))
        }
        return of(num.pow(exp), den.pow(exp))
    }

    fun toBigDecimal(mc: MathContext = BigMath.MC_INTERNAL): BigDecimal =
        BigDecimal(num).divide(BigDecimal(den), mc)

    fun toDouble(): Double = toBigDecimal(MathContext.DECIMAL128).toDouble()

    fun format(format: FracFormat = FracFormat.D_C): String {
        if (isInteger) return num.toString()
        if (format == FracFormat.AB_C && num.abs() > den) {
            val whole = num.divide(den)
            val rem = num.abs().remainder(den)
            return "${whole}⌟${rem}⌟${den}"
        }
        return "${num}/${den}"
    }

    override fun compareTo(other: BigRational): Int = (num * other.den).compareTo(other.num * den)

    override fun equals(other: Any?): Boolean =
        other is BigRational && num == other.num && den == other.den

    override fun hashCode(): Int = 31 * num.hashCode() + den.hashCode()

    override fun toString(): String = format(FracFormat.D_C)
}
