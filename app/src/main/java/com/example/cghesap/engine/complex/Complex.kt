package com.example.cghesap.engine.complex

import com.example.cghesap.engine.core.*
import java.math.BigDecimal
import kotlin.math.*

data class Complex(val re: Double, val im: Double = 0.0) {

    companion object {
        val ZERO = Complex(0.0, 0.0)
        val ONE = Complex(1.0, 0.0)
        val I = Complex(0.0, 1.0)

        fun fromPolar(r: Double, thetaRad: Double): Complex =
            Complex(r * cos(thetaRad), r * sin(thetaRad))
    }

    val abs: Double get() = hypot(re, im)
    val argRad: Double get() = atan2(im, re)
    fun conj(): Complex = Complex(re, -im)
    val isReal: Boolean get() = abs(im) < 1e-12

    operator fun plus(o: Complex) = Complex(re + o.re, im + o.im)
    operator fun minus(o: Complex) = Complex(re - o.re, im - o.im)
    operator fun unaryMinus() = Complex(-re, -im)
    operator fun times(o: Complex) = Complex(re * o.re - im * o.im, re * o.im + im * o.re)

    operator fun div(o: Complex): Complex {
        val denom = o.re * o.re + o.im * o.im
        if (denom == 0.0) throw CalcException(CalcErrorType.MATH, "Karmaşık sıfıra bölme")
        return Complex((re * o.re + im * o.im) / denom, (im * o.re - re * o.im) / denom)
    }

    fun exp(): Complex {
        val er = kotlin.math.exp(re)
        return Complex(er * cos(im), er * sin(im))
    }

    fun ln(): Complex {
        if (abs == 0.0) throw CalcException(CalcErrorType.DOMAIN, "ln(0) tanımsız")
        return Complex(kotlin.math.ln(abs), argRad)
    }

    fun sqrt(): Complex {
        val r = kotlin.math.sqrt(abs)
        val halfArg = argRad / 2.0
        return Complex(r * cos(halfArg), r * sin(halfArg))
    }

    fun pow(w: Complex): Complex {
        if (re == 0.0 && im == 0.0) {
            if (w.re == 0.0 && w.im == 0.0) throw CalcException(CalcErrorType.MATH, "0⁰ belirsizdir")
            if (w.re < 0.0) throw CalcException(CalcErrorType.MATH)
            return ZERO
        }
        return (w * this.ln()).exp()
    }

    fun nthRoots(n: Int): List<Complex> {
        if (n <= 0) throw CalcException(CalcErrorType.ARGUMENT, "n > 0 olmalı")
        val r = abs.pow(1.0 / n)
        val theta = argRad
        return (0 until n).map { k ->
            val angle = (theta + 2.0 * PI * k) / n
            Complex(r * cos(angle), r * sin(angle))
        }
    }

    fun sin(): Complex = Complex(kotlin.math.sin(re) * kotlin.math.cosh(im), kotlin.math.cos(re) * kotlin.math.sinh(im))
    fun cos(): Complex = Complex(kotlin.math.cos(re) * kotlin.math.cosh(im), -kotlin.math.sin(re) * kotlin.math.sinh(im))
    fun tan(): Complex = sin() / cos()
    fun sinh(): Complex = Complex(kotlin.math.sinh(re) * kotlin.math.cos(im), kotlin.math.cosh(re) * kotlin.math.sin(im))
    fun cosh(): Complex = Complex(kotlin.math.cosh(re) * kotlin.math.cos(im), kotlin.math.sinh(re) * kotlin.math.sin(im))
    fun tanh(): Complex = sinh() / cosh()

    fun format(settings: CalcSettings): String {
        val cleanRe = if (abs(re) < 1e-12) 0.0 else re
        val cleanIm = if (abs(im) < 1e-12) 0.0 else im
        if (cleanIm == 0.0) {
            return NumberFormatter.formatDecimal(BigDecimal.valueOf(cleanRe), settings)
        }
        if (settings.complexMode == ComplexMode.POLAR) {
            val rStr = NumberFormatter.formatDecimal(BigDecimal.valueOf(abs), settings)
            val angVal = when (settings.angleUnit) {
                AngleUnit.DEG -> argRad * 180.0 / PI
                AngleUnit.RAD -> argRad
                AngleUnit.GRA -> argRad * 200.0 / PI
            }
            val angStr = NumberFormatter.formatDecimal(BigDecimal.valueOf(angVal), settings)
            return "${rStr}∠${angStr}"
        }
        val reStr = if (cleanRe == 0.0) "" else NumberFormatter.formatDecimal(BigDecimal.valueOf(cleanRe), settings)
        val absIm = abs(cleanIm)
        val imMag = if (abs(absIm - 1.0) < 1e-12) "" else NumberFormatter.formatDecimal(BigDecimal.valueOf(absIm), settings)
        return when {
            reStr.isEmpty() -> if (cleanIm < 0) "−${imMag}i" else "${imMag}i"
            cleanIm < 0 -> "$reStr−${imMag}i"
            else -> "$reStr+${imMag}i"
        }
    }
}
