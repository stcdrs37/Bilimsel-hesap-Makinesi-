package com.example.cghesap.engine.core

import com.example.cghesap.engine.complex.Complex
import java.math.BigDecimal

enum class CalcErrorType(val title: String, val suggestionTr: String, val suggestionEn: String) {
    SYNTAX("Syntax ERROR", "İfade sözdizimini ve parantezleri kontrol edin.", "Check expression syntax and parentheses."),
    MATH("Math ERROR", "Sıfıra bölme veya reel tanım dışı işlemi kontrol edin.", "Check division by zero or invalid math operation."),
    OVERFLOW("Overflow ERROR", "Sonuç izin verilen sayı aralığını aştı.", "Result exceeded supported numeric range."),
    UNDERFLOW("Underflow ERROR", "Sonuç sıfıra çok yakın.", "Result is too close to zero."),
    ARGUMENT("Argument ERROR", "Fonksiyon argüman sayısını veya değerini kontrol edin.", "Check function argument count or range."),
    DIMENSION("Dimension ERROR", "Matris/vektör/liste boyutlarını eşleştirin.", "Match matrix/vector/list dimensions."),
    MEMORY("Memory ERROR", "Bellek yetersiz; eski verileri temizleyin.", "Insufficient memory; free unused data."),
    TYPE("Type ERROR", "Beklenen veri türüyle uyumsuz değer.", "Incompatible value type for this operation."),
    CONVERGENCE("Convergence ERROR", "Çözücü yakınsamadı; başlangıç değerini değiştirin.", "Solver did not converge; try another initial guess."),
    DOMAIN("Domain ERROR", "Girdi fonksiyonun tanım kümesi dışında.", "Input is outside the function domain."),
    UNIT("Unit ERROR", "Uyumsuz fiziksel birimler birleştirilemez.", "Incompatible physical units cannot be combined."),
    CANCELLED("Break", "İşlem kullanıcı tarafından durduruldu.", "Operation cancelled by user.")
}

class CalcException(
    val errorType: CalcErrorType,
    override val message: String = errorType.title,
    val position: Int = -1
) : RuntimeException(message)

enum class AngleUnit(val shortLabel: String) {
    DEG("Deg"),
    RAD("Rad"),
    GRA("Gra")
}

enum class DisplayFormat(val shortLabel: String) {
    NORM1("Norm1"),
    NORM2("Norm2"),
    FIX("Fix"),
    SCI("Sci"),
    ENG("Eng"),
    ENG_SI("EngSI")
}

enum class ComplexMode(val shortLabel: String) {
    REAL("Real"),
    RECT("a+bi"),
    POLAR("r∠θ")
}

enum class InputMode(val shortLabel: String) {
    MATH("Math"),
    LINE("Line")
}

enum class FracFormat(val shortLabel: String) {
    AB_C("ab/c"),
    D_C("d/c")
}

enum class BaseMode(val shortLabel: String, val radix: Int) {
    DEC("Dec", 10),
    HEX("Hex", 16),
    BIN("Bin", 2),
    OCT("Oct", 8)
}

enum class DecimalSeparator(val char: Char) {
    DOT('.'),
    COMMA(',')
}

enum class ThousandSeparator(val label: String, val char: Char?) {
    NONE("Yok", null),
    SPACE("Boşluk", ' '),
    COMMA("Virgül", ','),
    DOT("Nokta", '.')
}

enum class DrawType { CONNECTED, PLOT }
enum class DualScreenMode { OFF, GRAPH_GRAPH, GRAPH_TABLE }

data class CalcSettings(
    val inputMode: InputMode = InputMode.MATH,
    val angleUnit: AngleUnit = AngleUnit.DEG,
    val displayFormat: DisplayFormat = DisplayFormat.NORM1,
    val displayDigits: Int = 10,
    val fixDigits: Int = 4,
    val complexMode: ComplexMode = ComplexMode.RECT,
    val fracFormat: FracFormat = FracFormat.D_C,
    val baseMode: BaseMode = BaseMode.DEC,
    val implicitMultiplication: Boolean = true,
    val decimalSeparator: DecimalSeparator = DecimalSeparator.DOT,
    val thousandSeparator: ThousandSeparator = ThousandSeparator.NONE,
    val drawType: DrawType = DrawType.CONNECTED,
    val showGrid: Boolean = true,
    val showAxes: Boolean = true,
    val showLabels: Boolean = true,
    val showCoords: Boolean = true,
    val showDerivative: Boolean = false,
    val dualScreen: DualScreenMode = DualScreenMode.OFF,
    val simulGraph: Boolean = false,
    val autoCalc: Boolean = true,
    val language: String = "tr", // "tr" or "en"
    val highContrastLcd: Boolean = false,
    val colorBlindPalette: Boolean = false,
    val largeKeysMode: Boolean = false,
    val stickyShift: Boolean = false,
    val brightness: Int = 8, // 1..10
    val autoPowerOffMin: Int = 10, // 1..60
    val soundEnabled: Boolean = true,
    val soundVolume: Float = 0.7f,
    val vibrationStrength: Float = 0.5f,
    val beepMask: Int = 0x3FF, // 10 bits for 10 beeps
    val cpuThrottlePercent: Int = 75, // 50, 75, 100
    val examModeActive: Boolean = false,
    val examExitCode: String = "1234",
    val examStartTimeMs: Long = 0L,
    val examDurationMin: Int = 0
)

sealed class CalcValue {
    data class RealVal(val value: BigDecimal, val exact: SymbolicValue? = null) : CalcValue()
    data class ComplexVal(val value: Complex) : CalcValue()
    data class MatrixVal(val rows: Int, val cols: Int, val data: List<List<Double>>) : CalcValue()
    data class VectorVal(val components: List<Double>) : CalcValue()
    data class ListVal(val elements: List<Double>) : CalcValue()
    data class BoolVal(val value: Boolean) : CalcValue()
    data class TextVal(val text: String) : CalcValue()
    data class ShapePreviewVal(
        val shapeType: String,
        val params: List<Double>,
        val summary: String,
        val area: Double,
        val perimeter: Double
    ) : CalcValue()

    fun asDouble(): Double = when (this) {
        is RealVal -> value.toDouble()
        is ComplexVal -> if (kotlin.math.abs(value.im) < 1e-12) value.re else throw CalcException(CalcErrorType.TYPE, "Reel sayı bekleniyor")
        is BoolVal -> if (value) 1.0 else 0.0
        else -> throw CalcException(CalcErrorType.TYPE, "Sayısal değer bekleniyor")
    }

    fun asBigDecimal(): BigDecimal = when (this) {
        is RealVal -> value
        is ComplexVal -> if (kotlin.math.abs(value.im) < 1e-12) BigDecimal.valueOf(value.re) else throw CalcException(CalcErrorType.TYPE)
        is BoolVal -> if (value) BigDecimal.ONE else BigDecimal.ZERO
        else -> throw CalcException(CalcErrorType.TYPE)
    }

    fun asComplex(): Complex = when (this) {
        is RealVal -> Complex(value.toDouble(), 0.0)
        is ComplexVal -> value
        is BoolVal -> Complex(if (value) 1.0 else 0.0, 0.0)
        else -> throw CalcException(CalcErrorType.TYPE)
    }
}

data class EvalOutput(
    val value: CalcValue,
    val formattedPrimary: String,
    val formattedDecimal: String,
    val formattedExact: String? = null,
    val warning: String? = null
)
