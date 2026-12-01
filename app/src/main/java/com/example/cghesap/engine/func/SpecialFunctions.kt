package com.example.cghesap.engine.func

import com.example.cghesap.engine.core.*
import java.math.BigDecimal
import java.math.BigInteger
import java.util.Random
import kotlin.math.*

/**
 * Combinatorics, Number Theory, Special Functions, DMS/Polar/Rect, and Random Generators.
 */
object SpecialFunctions {
    private var rng = Random()

    fun setSeed(seed: Long) {
        rng = Random(seed)
    }

    fun ranHash(): Double = rng.nextDouble()
    fun ranInt(a: Long, b: Long): Long {
        val lo = min(a, b); val hi = max(a, b)
        val span = hi - lo + 1
        return lo + (abs(rng.nextLong()) % span)
    }

    fun ranNorm(mu: Double = 0.0, sigma: Double = 1.0): Double = mu + sigma * rng.nextGaussian()

    fun ranBin(n: Int, p: Double): Int {
        if (n < 0 || p < 0.0 || p > 1.0) throw CalcException(CalcErrorType.ARGUMENT)
        var count = 0
        repeat(n) { if (rng.nextDouble() < p) count++ }
        return count
    }

    fun ranList(n: Int): List<Double> {
        if (n !in 1..999) throw CalcException(CalcErrorType.ARGUMENT)
        return List(n) { rng.nextDouble() }
    }

    // --- Bignum Factorial & Double Factorial ---
    fun factorialBigInt(n: Int): BigInteger {
        if (n < 0) throw CalcException(CalcErrorType.DOMAIN, "Negatif tam sayının faktöriyeli tanımsız")
        if (n > 10_000) throw CalcException(CalcErrorType.OVERFLOW, "n! sınırı 10000")
        return productRange(1, n)
    }

    // Binary splitting for fast 1000..10000! computation (< 100ms)
    private fun productRange(lo: Int, hi: Int): BigInteger {
        if (lo > hi) return BigInteger.ONE
        if (lo == hi) return BigInteger.valueOf(lo.toLong())
        if (hi - lo <= 8) {
            var acc = BigInteger.ONE
            for (k in lo..hi) acc = acc.multiply(BigInteger.valueOf(k.toLong()))
            return acc
        }
        val mid = (lo + hi) ushr 1
        return productRange(lo, mid).multiply(productRange(mid + 1, hi))
    }

    fun doubleFactorial(n: Int): BigInteger {
        if (n < -1) throw CalcException(CalcErrorType.DOMAIN)
        if (n > 10_000) throw CalcException(CalcErrorType.OVERFLOW)
        if (n <= 1) return BigInteger.ONE
        var acc = BigInteger.ONE
        var k = n
        while (k > 1) {
            acc = acc.multiply(BigInteger.valueOf(k.toLong()))
            k -= 2
        }
        return acc
    }

    fun factorial(x: BigDecimal): BigDecimal {
        val intVal = try { x.stripTrailingZeros().toBigIntegerExact() } catch (_: ArithmeticException) { null }
        if (intVal != null) {
            if (intVal < BigInteger.ZERO) throw CalcException(CalcErrorType.DOMAIN)
            if (intVal <= BigInteger.valueOf(450)) {
                return BigDecimal(factorialBigInt(intVal.toInt()))
            }
            if (intVal <= BigInteger.valueOf(10_000)) {
                // Return rounded representation if fits in exponent range
                val bi = factorialBigInt(intVal.toInt())
                val digits = bi.toString()
                if (digits.length - 1 > BigMath.MAX_EXPONENT) {
                    throw CalcException(CalcErrorType.OVERFLOW, "${intVal}! = ${digits.take(12)}… (${digits.length} basamak)")
                }
                return BigDecimal(bi)
            }
            throw CalcException(CalcErrorType.OVERFLOW)
        }
        // Real non-integer: Gamma(x + 1)
        return BigDecimal.valueOf(gamma(x.toDouble() + 1.0))
    }

    fun nPr(n: Int, r: Int): BigInteger {
        if (n < 0 || r < 0 || r > n) throw CalcException(CalcErrorType.DOMAIN, "nPr için 0 ≤ r ≤ n")
        return productRange(n - r + 1, n)
    }

    fun nCr(n: Int, r: Int): BigInteger {
        if (n < 0 || r < 0 || r > n) throw CalcException(CalcErrorType.DOMAIN, "nCr için 0 ≤ r ≤ n")
        val k = min(r, n - r)
        if (k == 0) return BigInteger.ONE
        return productRange(n - k + 1, n).divide(productRange(1, k))
    }

    fun nHr(n: Int, r: Int): BigInteger {
        if (n <= 0 || r < 0) throw CalcException(CalcErrorType.DOMAIN)
        return nCr(n + r - 1, r)
    }

    // --- Gamma, Beta, Erf, Bessel, Legendre, Lambert W, Zeta ---
    fun lnGamma(z: Double): Double {
        if (z <= 0.0 && z == floor(z)) throw CalcException(CalcErrorType.DOMAIN, "Gamma kutbu")
        // Lanczos approximation (g=7, n=9)
        val p = doubleArrayOf(
            0.99999999999980993, 676.5203681218851, -1259.1392167224028,
            771.32342877765313, -176.61502916214059, 12.507343278686905,
            -0.13857109526572012, 9.9843695780195716e-6, 1.5056327351493116e-7
        )
        if (z < 0.5) {
            return ln(PI / abs(sin(PI * z))) - lnGamma(1.0 - z)
        }
        val zm1 = z - 1.0
        var x = p[0]
        for (i in 1 until p.size) x += p[i] / (zm1 + i)
        val t = zm1 + 7.5
        return 0.5 * ln(2.0 * PI) + (zm1 + 0.5) * ln(t) - t + ln(x)
    }

    fun gamma(z: Double): Double {
        if (z <= 0.0 && z == floor(z)) throw CalcException(CalcErrorType.DOMAIN, "Gamma kutbu")
        if (z < 0.5) return PI / (sin(PI * z) * gamma(1.0 - z))
        val lg = lnGamma(z)
        if (lg > 709.0) throw CalcException(CalcErrorType.OVERFLOW)
        return exp(lg)
    }

    fun beta(a: Double, b: Double): Double {
        if (a <= 0.0 || b <= 0.0) throw CalcException(CalcErrorType.DOMAIN)
        return exp(lnGamma(a) + lnGamma(b) - lnGamma(a + b))
    }

    fun erf(x: Double): Double {
        // Abramowitz & Stegun 7.1.26 (max err 1.5e-7) refined with series for small x
        val sign = if (x < 0) -1.0 else 1.0
        val a = abs(x)
        if (a > 6.0) return sign
        if (a < 1.5) {
            var sum = a
            var term = a
            val a2 = a * a
            for (k in 1..40) {
                term *= -a2 / k
                val add = term / (2 * k + 1)
                sum += add
                if (abs(add) < 1e-16) break
            }
            return sign * (2.0 / sqrt(PI)) * sum
        }
        val t = 1.0 / (1.0 + 0.3275911 * a)
        val poly = t * (0.254829592 + t * (-0.284496736 + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429))))
        return sign * (1.0 - poly * exp(-a * a))
    }

    fun erfc(x: Double): Double = 1.0 - erf(x)

    fun besselJ(n: Int, x: Double): Double {
        // Power series for moderate |x|, asymptotic for large |x|
        val sign = if (n < 0 && (-n) % 2 == 1) -1.0 else 1.0
        val ord = abs(n)
        if (abs(x) > 35.0) {
            val phase = abs(x) - (ord * 0.5 + 0.25) * PI
            val res = sqrt(2.0 / (PI * abs(x))) * cos(phase)
            return if (x < 0 && ord % 2 == 1) -sign * res else sign * res
        }
        val halfX = x / 2.0
        val halfX2 = halfX * halfX
        var term = halfX.pow(ord) / gamma(ord + 1.0)
        var sum = term
        for (k in 1..120) {
            term *= -halfX2 / (k.toDouble() * (k + ord).toDouble())
            sum += term
            if (abs(term) < 1e-15 * max(1.0, abs(sum))) break
        }
        return sign * sum
    }

    fun besselY(n: Int, x: Double): Double {
        if (x <= 0.0) throw CalcException(CalcErrorType.DOMAIN, "Bessel Y için x > 0")
        // Numerical integral / recurrence for Y0, Y1, Yn
        val y0 = (2.0 / PI) * (besselJ(0, x) * (ln(x / 2.0) + 0.5772156649015329) - run {
            var sum = 0.0
            var h = 0.0
            var fact = 1.0
            val hx2 = (x * x) / 4.0
            var pow = 1.0
            for (k in 1..40) {
                h += 1.0 / k
                fact *= k
                pow *= -hx2
                val term = pow * h / (fact * fact)
                sum += term
                if (abs(term) < 1e-15) break
            }
            sum
        })
        if (n == 0) return y0
        val y1 = (besselJ(1, x) * y0 - 2.0 / (PI * x)) / besselJ(0, x).let { if (abs(it) < 1e-9) 1e-9 else it }
        if (n == 1) return y1
        var ym1 = y0; var ym = y1
        for (k in 1 until abs(n)) {
            val yp = (2.0 * k / x) * ym - ym1
            ym1 = ym; ym = yp
        }
        return if (n < 0 && (-n) % 2 == 1) -ym else ym
    }

    fun legendreP(n: Int, x: Double): Double {
        if (n < 0) throw CalcException(CalcErrorType.ARGUMENT)
        if (n == 0) return 1.0
        if (n == 1) return x
        var p0 = 1.0; var p1 = x
        for (k in 2..n) {
            val pk = ((2 * k - 1) * x * p1 - (k - 1) * p0) / k
            p0 = p1; p1 = pk
        }
        return p1
    }

    fun lambertW(x: Double): Double {
        val minVal = -1.0 / E
        if (x < minVal - 1e-12) throw CalcException(CalcErrorType.DOMAIN, "Lambert W için x ≥ -1/e")
        if (abs(x) < 1e-15) return 0.0
        var w = if (x > 1.0) ln(x) - ln(ln(x)) else x
        for (i in 0 until 60) {
            val ew = exp(w)
            val wew = w * ew
            val diff = wew - x
            val denom = ew * (w + 1.0) - (w + 2.0) * diff / (2.0 * w + 2.0)
            val delta = diff / denom
            w -= delta
            if (abs(delta) < 1e-14 * max(1.0, abs(w))) break
        }
        return w
    }

    fun riemannZeta(s: Double): Double {
        if (abs(s - 1.0) < 1e-12) throw CalcException(CalcErrorType.DOMAIN, "ζ(1) ıraksaktır")
        if (s > 1.0) {
            // Euler-Maclaurin accelerated zeta for s > 1
            var sum = 0.0
            val n = 20
            for (k in 1 until n) sum += (k.toDouble()).pow(-s)
            sum += (n.toDouble()).pow(1.0 - s) / (s - 1.0) + 0.5 * (n.toDouble()).pow(-s)
            val b2 = 1.0 / 6.0; val b4 = -1.0 / 30.0; val b6 = 1.0 / 42.0
            sum += b2 / 2.0 * s * (n.toDouble()).pow(-s - 1.0)
            sum += b4 / 24.0 * s * (s + 1) * (s + 2) * (n.toDouble()).pow(-s - 3.0)
            sum += b6 / 720.0 * s * (s + 1) * (s + 2) * (s + 3) * (s + 4) * (n.toDouble()).pow(-s - 5.0)
            return sum
        }
        // Reflection formula for s < 1
        return 2.0.pow(s) * PI.pow(s - 1.0) * sin(PI * s / 2.0) * gamma(1.0 - s) * riemannZeta(1.0 - s)
    }

    fun sinc(x: Double): Double = if (abs(x) < 1e-12) 1.0 else sin(x) / x
    fun heaviside(x: Double): Double = when { x < 0.0 -> 0.0; x == 0.0 -> 0.5; else -> 1.0 }
    fun rect(x: Double): Double = when { abs(x) < 0.5 -> 1.0; abs(x) == 0.5 -> 0.5; else -> 0.0 }
    fun tri(x: Double): Double = max(0.0, 1.0 - abs(x))

    // --- Number Theory ---
    fun gcd(a: BigInteger, b: BigInteger): BigInteger = a.abs().gcd(b.abs())
    fun lcm(a: BigInteger, b: BigInteger): BigInteger {
        if (a == BigInteger.ZERO || b == BigInteger.ZERO) return BigInteger.ZERO
        return a.abs().multiply(b.abs()).divide(gcd(a, b))
    }

    fun isPrime(n: BigInteger): Boolean {
        if (n < BigInteger.TWO) return false
        return n.isProbablePrime(40)
    }

    fun nextPrime(n: BigInteger): BigInteger {
        var cur = if (n < BigInteger.TWO) BigInteger.TWO else n.add(BigInteger.ONE)
        if (cur == BigInteger.TWO) return cur
        if (cur.mod(BigInteger.TWO) == BigInteger.ZERO) cur = cur.add(BigInteger.ONE)
        while (!cur.isProbablePrime(30)) cur = cur.add(BigInteger.TWO)
        return cur
    }

    fun prevPrime(n: BigInteger): BigInteger {
        if (n <= BigInteger.TWO) throw CalcException(CalcErrorType.DOMAIN, "2'den küçük asal yok")
        var cur = n.subtract(BigInteger.ONE)
        if (cur == BigInteger.TWO) return cur
        if (cur.mod(BigInteger.TWO) == BigInteger.ZERO) cur = cur.subtract(BigInteger.ONE)
        while (cur > BigInteger.TWO && !cur.isProbablePrime(30)) cur = cur.subtract(BigInteger.TWO)
        return cur
    }

    fun factorize(nInput: Long): List<Pair<Long, Int>> {
        if (nInput < 2) return emptyList()
        var n = nInput
        val result = mutableListOf<Pair<Long, Int>>()
        var d = 2L
        while (d * d <= n) {
            var count = 0
            while (n % d == 0L) {
                n /= d
                count++
            }
            if (count > 0) result.add(d to count)
            d = if (d == 2L) 3L else d + 2L
        }
        if (n > 1) result.add(n to 1)
        return result
    }

    fun formatFactors(n: Long): String {
        if (n < 2) return n.toString()
        val f = factorize(n)
        return f.joinToString("×") { (p, e) -> if (e == 1) "$p" else "$p^$e" }
    }

    fun divisors(n: Long): List<Long> {
        if (n <= 0) throw CalcException(CalcErrorType.DOMAIN)
        val lo = mutableListOf<Long>()
        val hi = mutableListOf<Long>()
        var d = 1L
        while (d * d <= n) {
            if (n % d == 0L) {
                lo.add(d)
                if (d != n / d) hi.add(n / d)
            }
            d++
        }
        return lo + hi.reversed()
    }

    fun eulerPhi(n: Long): Long {
        if (n <= 0) throw CalcException(CalcErrorType.DOMAIN)
        var res = n
        for ((p, _) in factorize(n)) res = res / p * (p - 1)
        return res
    }

    fun powMod(base: BigInteger, exp: BigInteger, mod: BigInteger): BigInteger {
        if (mod <= BigInteger.ZERO) throw CalcException(CalcErrorType.DOMAIN)
        return base.modPow(exp, mod)
    }

    fun modInv(a: BigInteger, mod: BigInteger): BigInteger {
        if (mod <= BigInteger.ZERO) throw CalcException(CalcErrorType.DOMAIN)
        return try { a.modInverse(mod) } catch (_: ArithmeticException) {
            throw CalcException(CalcErrorType.MATH, "Modüler ters mevcut değil")
        }
    }

    /** Chinese Remainder Theorem for congruences x ≡ r_i (mod m_i) */
    fun crt(remainders: List<Long>, moduli: List<Long>): Pair<Long, Long> {
        if (remainders.size != moduli.size || remainders.isEmpty()) throw CalcException(CalcErrorType.ARGUMENT)
        var r = remainders[0]
        var m = moduli[0]
        for (i in 1 until remainders.size) {
            val r2 = remainders[i]; val m2 = moduli[i]
            val g = gcd(BigInteger.valueOf(m), BigInteger.valueOf(m2)).toLong()
            if ((r2 - r) % g != 0L) throw CalcException(CalcErrorType.MATH, "ÇKT çözümü yok")
            val m1g = m / g; val m2g = m2 / g
            val inv = modInv(BigInteger.valueOf(m1g), BigInteger.valueOf(m2g)).toLong()
            val lcmVal = m1g * m2
            val step = (((r2 - r) / g % m2g + m2g) % m2g) * inv % m2g
            r = (r + m * step) % lcmVal
            if (r < 0) r += lcmVal
            m = lcmVal
        }
        return r to m
    }

    fun fibonacci(n: Int): BigInteger {
        if (n < 0 || n > 10_000) throw CalcException(CalcErrorType.DOMAIN)
        var a = BigInteger.ZERO; var b = BigInteger.ONE
        repeat(n) { val t = a + b; a = b; b = t }
        return a
    }

    fun lucas(n: Int): BigInteger {
        if (n < 0 || n > 10_000) throw CalcException(CalcErrorType.DOMAIN)
        if (n == 0) return BigInteger.TWO
        var a = BigInteger.TWO; var b = BigInteger.ONE
        repeat(n - 1) { val t = a + b; a = b; b = t }
        return b
    }

    fun catalan(n: Int): BigInteger {
        if (n < 0 || n > 500) throw CalcException(CalcErrorType.DOMAIN)
        return nCr(2 * n, n).divide(BigInteger.valueOf((n + 1).toLong()))
    }

    fun bernoulli(n: Int): BigRational {
        if (n < 0 || n > 40) throw CalcException(CalcErrorType.DOMAIN)
        val a = Array(n + 1) { BigRational.ZERO }
        for (m in 0..n) {
            a[m] = BigRational.of(1L, (m + 1).toLong())
            for (j in m downTo 1) {
                a[j - 1] = BigRational.of(j.toLong()) * (a[j - 1] - a[j])
            }
        }
        return a[0]
    }

    fun isPerfect(n: Long): Boolean {
        if (n < 2) return false
        return divisors(n).sum() - n == n
    }

    fun isArmstrong(n: Long): Boolean {
        if (n < 0) return false
        val s = n.toString()
        val p = s.length
        return s.sumOf { ch -> (ch - '0').toDouble().pow(p).toLong() } == n
    }

    // --- Polar / Rect & DMS ---
    fun pol(x: Double, y: Double, unit: AngleUnit): Pair<Double, Double> {
        val r = hypot(x, y)
        val rad = atan2(y, x)
        val theta = when (unit) {
            AngleUnit.DEG -> rad * 180.0 / PI
            AngleUnit.RAD -> rad
            AngleUnit.GRA -> rad * 200.0 / PI
        }
        return r to theta
    }

    fun rec(r: Double, theta: Double, unit: AngleUnit): Pair<Double, Double> {
        val rad = when (unit) {
            AngleUnit.DEG -> theta * PI / 180.0
            AngleUnit.RAD -> theta
            AngleUnit.GRA -> theta * PI / 200.0
        }
        return (r * cos(rad)) to (r * sin(rad))
    }

    fun dmsToDecimal(d: Double, m: Double, s: Double): Double {
        val sign = if (d < 0) -1.0 else 1.0
        return sign * (abs(d) + abs(m) / 60.0 + abs(s) / 3600.0)
    }
}
