package com.example.cghesap.engine.core

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

/**
 * High-precision (55 internal digits) decimal arithmetic & transcendental functions.
 * Guarantees decimal exactness (e.g. 0.1 + 0.2 == 0.3) and exponent range +-10^999.
 */
object BigMath {
    const val INTERNAL_PRECISION = 55
    val MC_INTERNAL = MathContext(INTERNAL_PRECISION, RoundingMode.HALF_UP)
    val MC_WORK = MathContext(INTERNAL_PRECISION + 10, RoundingMode.HALF_UP)

    val ZERO: BigDecimal = BigDecimal.ZERO
    val ONE: BigDecimal = BigDecimal.ONE
    val TWO: BigDecimal = BigDecimal.valueOf(2)
    val HALF: BigDecimal = BigDecimal("0.5")
    val TEN: BigDecimal = BigDecimal.TEN

    // 65-digit high precision mathematical constants
    val PI: BigDecimal = BigDecimal("3.1415926535897932384626433832795028841971693993751058209749445923")
    val TWO_PI: BigDecimal = PI.multiply(TWO, MC_WORK)
    val HALF_PI: BigDecimal = PI.divide(TWO, MC_WORK)
    val E: BigDecimal = BigDecimal("2.7182818284590452353602874713526624977572470936999595749669676277")
    val LN2: BigDecimal = BigDecimal("0.6931471805599453094172321214581765680755001343602552541206800095")
    val LN10: BigDecimal = BigDecimal("2.3025850929940456840179914546843642076011014886287729760333279009")
    val PHI: BigDecimal = BigDecimal("1.6180339887498948482045868343656381177203091798057628621354486227")
    val EULER_GAMMA: BigDecimal = BigDecimal("0.5772156649015328606065120900824024310421593359399235988057672349")

    private val DEG_TO_RAD = PI.divide(BigDecimal("180"), MC_WORK)
    private val GRA_TO_RAD = PI.divide(BigDecimal("200"), MC_WORK)
    private val RAD_TO_DEG = BigDecimal("180").divide(PI, MC_WORK)
    private val RAD_TO_GRA = BigDecimal("200").divide(PI, MC_WORK)

    const val MAX_EXPONENT = 999

    fun checkRange(x: BigDecimal): BigDecimal {
        if (x.compareTo(ZERO) == 0) return ZERO
        val exp = x.precision() - x.scale() - 1
        if (exp > MAX_EXPONENT) throw CalcException(CalcErrorType.OVERFLOW, "Taşma (>10^$MAX_EXPONENT)")
        if (exp < -MAX_EXPONENT) return ZERO
        return x.round(MC_INTERNAL)
    }

    fun toRadians(angle: BigDecimal, unit: AngleUnit): BigDecimal = when (unit) {
        AngleUnit.RAD -> angle
        AngleUnit.DEG -> angle.multiply(DEG_TO_RAD, MC_WORK)
        AngleUnit.GRA -> angle.multiply(GRA_TO_RAD, MC_WORK)
    }

    fun fromRadians(rad: BigDecimal, unit: AngleUnit): BigDecimal = when (unit) {
        AngleUnit.RAD -> rad
        AngleUnit.DEG -> rad.multiply(RAD_TO_DEG, MC_WORK)
        AngleUnit.GRA -> rad.multiply(RAD_TO_GRA, MC_WORK)
    }

    fun sqrt(x: BigDecimal, mc: MathContext = MC_INTERNAL): BigDecimal {
        val cmp = x.compareTo(ZERO)
        if (cmp < 0) throw CalcException(CalcErrorType.DOMAIN, "Negatif sayının reel karekökü yok")
        if (cmp == 0) return ZERO
        val workMc = MathContext(mc.precision + 8, RoundingMode.HALF_UP)
        // Initial guess using Double or scaling
        val exp = (x.precision() - x.scale() - 1)
        val halfExp = exp / 2
        val scaled = x.movePointLeft(halfExp * 2)
        var g = BigDecimal(kotlin.math.sqrt(scaled.toDouble().coerceAtLeast(1e-300)), workMc).movePointRight(halfExp)
        if (g.compareTo(ZERO) <= 0) g = ONE
        val tol = BigDecimal.ONE.movePointLeft(mc.precision + 4)
        for (i in 0 until 80) {
            val next = g.add(x.divide(g, workMc), workMc).multiply(HALF, workMc)
            val diff = next.subtract(g, workMc).abs()
            g = next
            if (diff.compareTo(g.abs().multiply(tol, workMc)) <= 0) break
        }
        return g.round(mc)
    }

    fun cbrt(x: BigDecimal, mc: MathContext = MC_INTERNAL): BigDecimal {
        if (x.compareTo(ZERO) == 0) return ZERO
        val neg = x.signum() < 0
        val a = x.abs()
        val workMc = MathContext(mc.precision + 8, RoundingMode.HALF_UP)
        val exp = (a.precision() - a.scale() - 1)
        val thirdExp = exp / 3
        val scaled = a.movePointLeft(thirdExp * 3)
        var g = BigDecimal(Math.cbrt(scaled.toDouble().coerceAtLeast(1e-300)), workMc).movePointRight(thirdExp)
        if (g.compareTo(ZERO) <= 0) g = ONE
        val three = BigDecimal.valueOf(3)
        val tol = BigDecimal.ONE.movePointLeft(mc.precision + 4)
        for (i in 0 until 80) {
            val g2 = g.multiply(g, workMc)
            val next = TWO.multiply(g, workMc).add(a.divide(g2, workMc), workMc).divide(three, workMc)
            val diff = next.subtract(g, workMc).abs()
            g = next
            if (diff.compareTo(g.abs().multiply(tol, workMc)) <= 0) break
        }
        val res = g.round(mc)
        return if (neg) res.negate() else res
    }

    fun nthRoot(n: BigDecimal, x: BigDecimal): BigDecimal {
        if (n.compareTo(ZERO) == 0) throw CalcException(CalcErrorType.MATH, "0. kök tanımsız")
        if (x.compareTo(ZERO) == 0) {
            if (n.signum() < 0) throw CalcException(CalcErrorType.MATH, "Sıfıra bölme")
            return ZERO
        }
        val nInt = try { n.toBigIntegerExact() } catch (_: ArithmeticException) { null }
        if (x.signum() < 0) {
            if (nInt != null && nInt.abs().mod(BigInteger.TWO) == BigInteger.ONE) {
                val posRoot = pow(x.abs(), ONE.divide(n, MC_WORK))
                return posRoot.negate()
            }
            throw CalcException(CalcErrorType.DOMAIN, "Negatif sayının çift dereceden reel kökü yok")
        }
        if (nInt == BigInteger.TWO) return sqrt(x)
        if (nInt == BigInteger.valueOf(3)) return cbrt(x)
        return pow(x, ONE.divide(n, MC_WORK))
    }

    fun exp(x: BigDecimal, mc: MathContext = MC_INTERNAL): BigDecimal {
        if (x.compareTo(ZERO) == 0) return ONE
        val xd = x.toDouble()
        if (xd > 2302.0) throw CalcException(CalcErrorType.OVERFLOW, "e^x taşma")
        if (xd < -2302.0) return ZERO
        val workMc = MathContext(mc.precision + 10, RoundingMode.HALF_UP)
        // Argument reduction: x = k * ln(2) + r, |r| <= ln(2)/2
        val k = x.divide(LN2, 0, RoundingMode.HALF_UP).toInt()
        val r = x.subtract(LN2.multiply(BigDecimal.valueOf(k.toLong()), workMc), workMc)
        // Taylor series for exp(r)
        var sum = ONE
        var term = ONE
        val tol = BigDecimal.ONE.movePointLeft(mc.precision + 6)
        var i = 1
        while (i < 200) {
            term = term.multiply(r, workMc).divide(BigDecimal.valueOf(i.toLong()), workMc)
            sum = sum.add(term, workMc)
            if (term.abs().compareTo(tol) <= 0) break
            i++
        }
        val pow2 = intPow(TWO, k, workMc)
        return checkRange(sum.multiply(pow2, workMc)).round(mc)
    }

    fun ln(x: BigDecimal, mc: MathContext = MC_INTERNAL): BigDecimal {
        if (x.compareTo(ZERO) <= 0) throw CalcException(CalcErrorType.DOMAIN, "ln(x) için x > 0 olmalıdır")
        if (x.compareTo(ONE) == 0) return ZERO
        val workMc = MathContext(mc.precision + 12, RoundingMode.HALF_UP)
        // Reduce x = m * 10^p with m in [1, 10), then sqrt reduction until m near 1
        val p = x.precision() - x.scale() - 1
        var m = x.movePointLeft(p)
        var sqrts = 0
        while (m.compareTo(BigDecimal("1.2")) > 0 || m.compareTo(BigDecimal("0.8")) < 0) {
            m = sqrt(m, workMc)
            sqrts++
            if (sqrts > 20) break
        }
        // Artanh series: ln(m) = 2 * (y + y^3/3 + y^5/5 + ...), y = (m-1)/(m+1)
        val y = m.subtract(ONE, workMc).divide(m.add(ONE, workMc), workMc)
        val y2 = y.multiply(y, workMc)
        var term = y
        var sum = y
        val tol = BigDecimal.ONE.movePointLeft(mc.precision + 8)
        var k = 3
        while (k < 250) {
            term = term.multiply(y2, workMc)
            val addend = term.divide(BigDecimal.valueOf(k.toLong()), workMc)
            sum = sum.add(addend, workMc)
            if (addend.abs().compareTo(tol) <= 0) break
            k += 2
        }
        var res = sum.multiply(TWO, workMc).multiply(BigDecimal.valueOf(1L shl sqrts), workMc)
        if (p != 0) {
            res = res.add(LN10.multiply(BigDecimal.valueOf(p.toLong()), workMc), workMc)
        }
        return res.round(mc)
    }

    fun log10(x: BigDecimal, mc: MathContext = MC_INTERNAL): BigDecimal =
        ln(x, MathContext(mc.precision + 6, RoundingMode.HALF_UP))
            .divide(LN10, mc)

    fun logBase(base: BigDecimal, x: BigDecimal, mc: MathContext = MC_INTERNAL): BigDecimal {
        if (base.compareTo(ZERO) <= 0 || base.compareTo(ONE) == 0) {
            throw CalcException(CalcErrorType.DOMAIN, "Logaritma tabanı > 0 ve ≠ 1 olmalıdır")
        }
        val workMc = MathContext(mc.precision + 6, RoundingMode.HALF_UP)
        return ln(x, workMc).divide(ln(base, workMc), mc)
    }

    fun expm1(x: BigDecimal): BigDecimal {
        if (x.abs().compareTo(BigDecimal("1e-5")) < 0) {
            var sum = x
            var term = x
            for (i in 2..30) {
                term = term.multiply(x, MC_WORK).divide(BigDecimal.valueOf(i.toLong()), MC_WORK)
                sum = sum.add(term, MC_WORK)
            }
            return sum.round(MC_INTERNAL)
        }
        return exp(x).subtract(ONE, MC_INTERNAL)
    }

    fun log1p(x: BigDecimal): BigDecimal {
        if (x.compareTo(BigDecimal("-1")) <= 0) throw CalcException(CalcErrorType.DOMAIN)
        return ln(ONE.add(x, MC_WORK))
    }

    fun intPow(base: BigDecimal, exp: Int, mc: MathContext = MC_INTERNAL): BigDecimal {
        if (exp == 0) return ONE
        if (exp < 0) {
            if (base.compareTo(ZERO) == 0) throw CalcException(CalcErrorType.MATH, "Sıfıra bölme")
            return ONE.divide(intPow(base, -exp, MathContext(mc.precision + 6, RoundingMode.HALF_UP)), mc)
        }
        var result = ONE
        var b = base
        var e = exp
        val workMc = MathContext(mc.precision + 6, RoundingMode.HALF_UP)
        while (e > 0) {
            if ((e and 1) == 1) result = checkRange(result.multiply(b, workMc))
            e = e shr 1
            if (e > 0) b = checkRange(b.multiply(b, workMc))
        }
        return result.round(mc)
    }

    fun pow(base: BigDecimal, exp: BigDecimal, mc: MathContext = MC_INTERNAL): BigDecimal {
        // 0^0 -> 1 (standard calculator convention, or Math ERROR? fx-CG50 returns Math ERROR for 0^0; wait: let's check edge case requirement!)
        if (base.compareTo(ZERO) == 0) {
            val ec = exp.compareTo(ZERO)
            if (ec == 0) throw CalcException(CalcErrorType.MATH, "0⁰ belirsizdir")
            if (ec < 0) throw CalcException(CalcErrorType.MATH, "0'ın negatif kuvveti")
            return ZERO
        }
        if (exp.compareTo(ZERO) == 0) return ONE
        if (exp.compareTo(ONE) == 0) return base.round(mc)
        // Integer exponent path for exactness and negative bases
        val expInt = try {
            val bi = exp.stripTrailingZeros().toBigIntegerExact()
            if (bi.abs() <= BigInteger.valueOf(100_000)) bi.toInt() else null
        } catch (_: ArithmeticException) {
            null
        }
        if (expInt != null) {
            return intPow(base, expInt, mc)
        }
        if (base.signum() < 0) {
            // Check rational with odd denominator
            val rat = BigRational.approximate(exp.toDouble(), maxDen = 1000)
            if (rat != null && rat.den.mod(BigInteger.TWO) == BigInteger.ONE) {
                val mag = exp(exp.multiply(ln(base.abs(), MC_WORK), MC_WORK), mc)
                return if (rat.num.abs().mod(BigInteger.TWO) == BigInteger.ONE) mag.negate() else mag
            }
            throw CalcException(CalcErrorType.DOMAIN, "Negatif tabanın reel olmayan kuvveti")
        }
        return exp(exp.multiply(ln(base, MC_WORK), MC_WORK), mc)
    }

    private fun reduceRadians(x: BigDecimal): BigDecimal {
        val k = x.divide(TWO_PI, 0, RoundingMode.HALF_UP)
        return x.subtract(k.multiply(TWO_PI, MC_WORK), MC_WORK)
    }

    fun sinRad(x: BigDecimal, mc: MathContext = MC_INTERNAL): BigDecimal {
        val r = reduceRadians(x)
        var sum = r
        var term = r
        val r2 = r.multiply(r, MC_WORK).negate()
        val tol = BigDecimal.ONE.movePointLeft(mc.precision + 6)
        var i = 1
        while (i < 120) {
            val denom = BigDecimal.valueOf((2 * i).toLong() * (2 * i + 1).toLong())
            term = term.multiply(r2, MC_WORK).divide(denom, MC_WORK)
            sum = sum.add(term, MC_WORK)
            if (term.abs().compareTo(tol) <= 0) break
            i++
        }
        if (sum.abs().compareTo(BigDecimal("1e-45")) < 0) return ZERO
        return sum.round(mc)
    }

    fun cosRad(x: BigDecimal, mc: MathContext = MC_INTERNAL): BigDecimal {
        val r = reduceRadians(x)
        var sum = ONE
        var term = ONE
        val r2 = r.multiply(r, MC_WORK).negate()
        val tol = BigDecimal.ONE.movePointLeft(mc.precision + 6)
        var i = 1
        while (i < 120) {
            val denom = BigDecimal.valueOf((2 * i - 1).toLong() * (2 * i).toLong())
            term = term.multiply(r2, MC_WORK).divide(denom, MC_WORK)
            sum = sum.add(term, MC_WORK)
            if (term.abs().compareTo(tol) <= 0) break
            i++
        }
        if (sum.abs().compareTo(BigDecimal("1e-45")) < 0) return ZERO
        return sum.round(mc)
    }

    fun sin(angle: BigDecimal, unit: AngleUnit): BigDecimal {
        // Exact multiples for DEG and GRA to avoid rounding drift at 180°, 90°, etc.
        if (unit == AngleUnit.DEG) {
            val norm = angle.remainder(BigDecimal("360"))
            val deg = if (norm.signum() < 0) norm.add(BigDecimal("360")) else norm
            if (deg.compareTo(ZERO) == 0 || deg.compareTo(BigDecimal("180")) == 0) return ZERO
            if (deg.compareTo(BigDecimal("90")) == 0) return ONE
            if (deg.compareTo(BigDecimal("270")) == 0) return ONE.negate()
            if (deg.compareTo(BigDecimal("30")) == 0 || deg.compareTo(BigDecimal("150")) == 0) return HALF
            if (deg.compareTo(BigDecimal("210")) == 0 || deg.compareTo(BigDecimal("330")) == 0) return HALF.negate()
        }
        return sinRad(toRadians(angle, unit))
    }

    fun cos(angle: BigDecimal, unit: AngleUnit): BigDecimal {
        if (unit == AngleUnit.DEG) {
            val norm = angle.remainder(BigDecimal("360"))
            val deg = if (norm.signum() < 0) norm.add(BigDecimal("360")) else norm
            if (deg.compareTo(BigDecimal("90")) == 0 || deg.compareTo(BigDecimal("270")) == 0) return ZERO
            if (deg.compareTo(ZERO) == 0) return ONE
            if (deg.compareTo(BigDecimal("180")) == 0) return ONE.negate()
            if (deg.compareTo(BigDecimal("60")) == 0 || deg.compareTo(BigDecimal("300")) == 0) return HALF
            if (deg.compareTo(BigDecimal("120")) == 0 || deg.compareTo(BigDecimal("240")) == 0) return HALF.negate()
        }
        return cosRad(toRadians(angle, unit))
    }

    fun tan(angle: BigDecimal, unit: AngleUnit): BigDecimal {
        val c = cos(angle, unit)
        if (c.abs().compareTo(BigDecimal("1e-40")) < 0) {
            throw CalcException(CalcErrorType.MATH, "tan tanımsız (cos = 0)")
        }
        val s = sin(angle, unit)
        return s.divide(c, MC_INTERNAL)
    }

    fun asin(x: BigDecimal, unit: AngleUnit): BigDecimal {
        if (x.abs().compareTo(ONE) > 0) throw CalcException(CalcErrorType.DOMAIN, "asin için |x| ≤ 1")
        if (x.compareTo(ONE) == 0) return fromRadians(HALF_PI, unit).round(MC_INTERNAL)
        if (x.compareTo(ONE.negate()) == 0) return fromRadians(HALF_PI.negate(), unit).round(MC_INTERNAL)
        val denom = sqrt(ONE.subtract(x.multiply(x, MC_WORK), MC_WORK), MC_WORK)
        return fromRadians(atanRad(x.divide(denom, MC_WORK)), unit).round(MC_INTERNAL)
    }

    fun acos(x: BigDecimal, unit: AngleUnit): BigDecimal {
        if (x.abs().compareTo(ONE) > 0) throw CalcException(CalcErrorType.DOMAIN, "acos için |x| ≤ 1")
        val rad = HALF_PI.subtract(toRadians(asin(x, AngleUnit.RAD), AngleUnit.RAD), MC_WORK)
        return fromRadians(rad, unit).round(MC_INTERNAL)
    }

    fun atan(x: BigDecimal, unit: AngleUnit): BigDecimal =
        fromRadians(atanRad(x), unit).round(MC_INTERNAL)

    fun atanRad(x: BigDecimal, mc: MathContext = MC_INTERNAL): BigDecimal {
        if (x.compareTo(ZERO) == 0) return ZERO
        val neg = x.signum() < 0
        var a = x.abs()
        val workMc = MathContext(mc.precision + 10, RoundingMode.HALF_UP)
        // If a > 1, atan(a) = pi/2 - atan(1/a)
        val inverted = a.compareTo(ONE) > 0
        if (inverted) a = ONE.divide(a, workMc)
        // Half-angle reduction: atan(a) = 2 * atan(a / (1 + sqrt(1 + a^2)))
        var reductions = 0
        while (a.compareTo(BigDecimal("0.2")) > 0) {
            val denom = ONE.add(sqrt(ONE.add(a.multiply(a, workMc), workMc), workMc), workMc)
            a = a.divide(denom, workMc)
            reductions++
        }
        // Series: atan(a) = a - a^3/3 + a^5/5 - ...
        var sum = a
        var term = a
        val a2 = a.multiply(a, workMc).negate()
        val tol = BigDecimal.ONE.movePointLeft(mc.precision + 6)
        var k = 3
        while (k < 250) {
            term = term.multiply(a2, workMc)
            val addend = term.divide(BigDecimal.valueOf(k.toLong()), workMc)
            sum = sum.add(addend, workMc)
            if (addend.abs().compareTo(tol) <= 0) break
            k += 2
        }
        var res = sum.multiply(BigDecimal.valueOf(1L shl reductions), workMc)
        if (inverted) res = HALF_PI.subtract(res, workMc)
        if (neg) res = res.negate()
        return res.round(mc)
    }

    fun atan2(y: BigDecimal, x: BigDecimal, unit: AngleUnit): BigDecimal {
        val xc = x.compareTo(ZERO)
        val yc = y.compareTo(ZERO)
        val rad = when {
            xc > 0 -> atanRad(y.divide(x, MC_WORK))
            xc < 0 && yc >= 0 -> atanRad(y.divide(x, MC_WORK)).add(PI, MC_WORK)
            xc < 0 && yc < 0 -> atanRad(y.divide(x, MC_WORK)).subtract(PI, MC_WORK)
            xc == 0 && yc > 0 -> HALF_PI
            xc == 0 && yc < 0 -> HALF_PI.negate()
            else -> ZERO
        }
        return fromRadians(rad, unit).round(MC_INTERNAL)
    }

    fun sinh(x: BigDecimal): BigDecimal {
        val ex = exp(x, MC_WORK)
        val emx = ONE.divide(ex, MC_WORK)
        return ex.subtract(emx, MC_WORK).multiply(HALF, MC_INTERNAL)
    }

    fun cosh(x: BigDecimal): BigDecimal {
        val ex = exp(x, MC_WORK)
        val emx = ONE.divide(ex, MC_WORK)
        return ex.add(emx, MC_WORK).multiply(HALF, MC_INTERNAL)
    }

    fun tanh(x: BigDecimal): BigDecimal {
        val xd = x.toDouble()
        if (xd > 40.0) return ONE
        if (xd < -40.0) return ONE.negate()
        val e2x = exp(x.multiply(TWO, MC_WORK), MC_WORK)
        return e2x.subtract(ONE, MC_WORK).divide(e2x.add(ONE, MC_WORK), MC_INTERNAL)
    }

    fun asinh(x: BigDecimal): BigDecimal =
        ln(x.add(sqrt(x.multiply(x, MC_WORK).add(ONE, MC_WORK), MC_WORK), MC_WORK))

    fun acosh(x: BigDecimal): BigDecimal {
        if (x.compareTo(ONE) < 0) throw CalcException(CalcErrorType.DOMAIN, "acosh için x ≥ 1")
        return ln(x.add(sqrt(x.multiply(x, MC_WORK).subtract(ONE, MC_WORK), MC_WORK), MC_WORK))
    }

    fun atanh(x: BigDecimal): BigDecimal {
        if (x.abs().compareTo(ONE) >= 0) throw CalcException(CalcErrorType.DOMAIN, "atanh için |x| < 1")
        return ln(ONE.add(x, MC_WORK).divide(ONE.subtract(x, MC_WORK), MC_WORK)).multiply(HALF, MC_INTERNAL)
    }
}
