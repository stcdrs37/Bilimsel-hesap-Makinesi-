package com.example.cghesap.engine.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10

object NumberFormatter {

    private val SI_PREFIXES = mapOf(
        -24 to "y", -21 to "z", -18 to "a", -15 to "f", -12 to "p",
        -9 to "n", -6 to "µ", -3 to "m", 0 to "",
        3 to "k", 6 to "M", 9 to "G", 12 to "T", 15 to "P", 18 to "E", 21 to "Z", 24 to "Y"
    )

    fun formatValue(value: CalcValue, settings: CalcSettings, preferExact: Boolean = true): EvalOutput {
        return when (value) {
            is CalcValue.RealVal -> {
                val decStr = formatDecimal(value.value, settings)
                val exactStr = value.exact?.let {
                    if (it is SymbolicValue.Rational && it.r.isInteger) null
                    else it.format(settings.fracFormat)
                }
                val primary = if (preferExact && settings.inputMode == InputMode.MATH && exactStr != null) {
                    exactStr
                } else {
                    decStr
                }
                EvalOutput(value, primary, decStr, exactStr)
            }
            is CalcValue.ComplexVal -> {
                val str = value.value.format(settings)
                EvalOutput(value, str, str, null)
            }
            is CalcValue.MatrixVal -> {
                val s = "Mat(${value.rows}×${value.cols}) " + value.data.take(3).joinToString(";") { row ->
                    "[" + row.take(4).joinToString(",") { formatDoubleShort(it) } + "]"
                }
                EvalOutput(value, s, s)
            }
            is CalcValue.VectorVal -> {
                val s = "⟨" + value.components.joinToString(", ") { formatDoubleShort(it) } + "⟩"
                EvalOutput(value, s, s)
            }
            is CalcValue.ListVal -> {
                val s = "{" + value.elements.take(8).joinToString(", ") { formatDoubleShort(it) } +
                        if (value.elements.size > 8) ", …}" else "}"
                EvalOutput(value, s, s)
            }
            is CalcValue.BoolVal -> {
                val s = if (value.value) "1 (True)" else "0 (False)"
                EvalOutput(value, s, s)
            }
            is CalcValue.TextVal -> EvalOutput(value, value.text, value.text)
            is CalcValue.ShapePreviewVal -> {
                val s = "${value.shapeType}: A=${formatDoubleShort(value.area)} Ç=${formatDoubleShort(value.perimeter)}"
                EvalOutput(value, s, s)
            }
        }
    }

    fun formatDoubleShort(d: Double): String {
        if (d.isNaN()) return "NaN"
        if (d.isInfinite()) return if (d > 0) "∞" else "−∞"
        if (abs(d) < 1e-12) return "0"
        val rounded = kotlin.math.round(d)
        if (abs(d - rounded) < 1e-10 && abs(d) < 1e12) return rounded.toLong().toString()
        val bd = BigDecimal.valueOf(d).round(MathContext(8, RoundingMode.HALF_UP)).stripTrailingZeros()
        return bd.toPlainString()
    }

    fun formatDecimal(bd: BigDecimal, settings: CalcSettings): String {
        if (bd.compareTo(BigDecimal.ZERO) == 0) {
            return if (settings.displayFormat == DisplayFormat.FIX) {
                if (settings.fixDigits <= 0) "0" else "0" + settings.decimalSeparator.char + "0".repeat(settings.fixDigits)
            } else "0"
        }

        val sigDigits = settings.displayDigits.coerceIn(6, 15)
        val rounded = bd.round(MathContext(sigDigits, RoundingMode.HALF_UP)).stripTrailingZeros()
        val absVal = rounded.abs()
        val exp = absVal.precision() - absVal.scale() - 1

        val raw = when (settings.displayFormat) {
            DisplayFormat.NORM1 -> {
                if (exp >= sigDigits || exp <= -3) formatSci(rounded, sigDigits)
                else applySeparators(rounded.toPlainString(), settings)
            }
            DisplayFormat.NORM2 -> {
                if (exp >= sigDigits || exp <= -10) formatSci(rounded, sigDigits)
                else applySeparators(rounded.toPlainString(), settings)
            }
            DisplayFormat.FIX -> {
                val fixed = bd.setScale(settings.fixDigits.coerceIn(0, 12), RoundingMode.HALF_UP)
                applySeparators(fixed.toPlainString(), settings)
            }
            DisplayFormat.SCI -> formatSci(rounded, sigDigits)
            DisplayFormat.ENG -> formatEng(rounded, sigDigits, useSi = false, settings = settings)
            DisplayFormat.ENG_SI -> formatEng(rounded, sigDigits, useSi = true, settings = settings)
        }
        return raw.replace("-", "−")
    }

    private fun formatSci(bd: BigDecimal, sigDigits: Int): String {
        val sign = if (bd.signum() < 0) "-" else ""
        val absVal = bd.abs().round(MathContext(sigDigits, RoundingMode.HALF_UP)).stripTrailingZeros()
        val exp = absVal.precision() - absVal.scale() - 1
        val mantissa = absVal.movePointLeft(exp).stripTrailingZeros().toPlainString()
        return "${sign}${mantissa}×10^$exp"
    }

    private fun formatEng(bd: BigDecimal, sigDigits: Int, useSi: Boolean, settings: CalcSettings): String {
        val sign = if (bd.signum() < 0) "-" else ""
        val absVal = bd.abs().round(MathContext(sigDigits, RoundingMode.HALF_UP)).stripTrailingZeros()
        val exp = absVal.precision() - absVal.scale() - 1
        val engExp = floor(exp / 3.0).toInt() * 3
        val mantissa = applySeparators(absVal.movePointLeft(engExp).stripTrailingZeros().toPlainString(), settings)
        if (useSi) {
            val prefix = SI_PREFIXES[engExp]
            if (prefix != null) return "${sign}${mantissa}${prefix}"
        }
        return if (engExp == 0) "${sign}${mantissa}" else "${sign}${mantissa}×10^$engExp"
    }

    private fun applySeparators(plain: String, settings: CalcSettings): String {
        val neg = plain.startsWith("-")
        val body = if (neg) plain.substring(1) else plain
        val parts = body.split(".")
        var intPart = parts[0]
        val fracPart = if (parts.size > 1) parts[1] else null

        val thChar = settings.thousandSeparator.char
        if (thChar != null && intPart.length > 3) {
            val sb = StringBuilder()
            val rem = intPart.length % 3
            for (i in intPart.indices) {
                if (i > 0 && (i - rem) % 3 == 0) sb.append(thChar)
                sb.append(intPart[i])
            }
            intPart = sb.toString()
        }
        val decChar = settings.decimalSeparator.char
        val joined = if (fracPart != null) "$intPart$decChar$fracPart" else intPart
        return if (neg) "-$joined" else joined
    }

    fun formatDms(decimalDeg: Double): String {
        val sign = if (decimalDeg < 0) "−" else ""
        val absVal = abs(decimalDeg)
        val d = floor(absVal).toInt()
        val mFull = (absVal - d) * 60.0
        val m = floor(mFull).toInt()
        val s = (mFull - m) * 60.0
        val sStr = BigDecimal.valueOf(s).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        return "${sign}${d}°${m}′${sStr}″"
    }
}
