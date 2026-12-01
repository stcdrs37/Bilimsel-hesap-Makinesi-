package com.example.cghesap.engine.core

/**
 * Calculator error hierarchy matching standard graphing calculator error names.
 */
sealed class CalcError(
    val code: String,
    val titleTr: String,
    val titleEn: String,
    val hintTr: String,
    val hintEn: String,
    val errorPos: Int = -1
) : Exception("$code: $titleTr") {

    class SyntaxError(detail: String = "Sözdizimi hatası", pos: Int = -1) : CalcError(
        code = "Syntax ERROR",
        titleTr = detail,
        titleEn = "Syntax ERROR",
        hintTr = "[Git] ile hatalı konuma gidin ve parantez/operatörleri kontrol edin.",
        hintEn = "Use [Goto] to jump to the invalid token and check syntax.",
        errorPos = pos
    )

    class MathError(detail: String = "Matematik hatası (0'a bölme veya tanımsız)") : CalcError(
        code = "Math ERROR",
        titleTr = detail,
        titleEn = "Math ERROR",
        hintTr = "Sıfıra bölme, tanımsız logaritma veya geçersiz girişi kontrol edin.",
        hintEn = "Check for division by zero or undefined mathematical operation."
    )

    class OverflowError(detail: String = "Taşma (sonuç aralık dışı)") : CalcError(
        code = "Overflow ERROR",
        titleTr = detail,
        titleEn = "Overflow ERROR",
        hintTr = "Giriş değerlerini küçültün.",
        hintEn = "Reduce input magnitude."
    )

    class UnderflowError(detail: String = "Alt taşma") : CalcError(
        code = "Underflow ERROR",
        titleTr = detail,
        titleEn = "Underflow ERROR",
        hintTr = "Sonuç temsil edilebilir en küçük değerin altında.",
        hintEn = "Result is smaller than minimum representable magnitude."
    )

    class ArgumentError(detail: String = "Geçersiz parametre") : CalcError(
        code = "Argument ERROR",
        titleTr = detail,
        titleEn = "Argument ERROR",
        hintTr = "Fonksiyon parametre sayısını ve aralığını kontrol edin.",
        hintEn = "Check function argument count and range."
    )

    class DimensionError(detail: String = "Boyut uyuşmazlığı") : CalcError(
        code = "Dimension ERROR",
        titleTr = detail,
        titleEn = "Dimension ERROR",
        hintTr = "Matris, vektör veya liste boyutlarını eşleştirin.",
        hintEn = "Match matrix, vector, or list dimensions."
    )

    class MemoryError(detail: String = "Bellek yetersiz") : CalcError(
        code = "Memory ERROR",
        titleTr = detail,
        titleEn = "Memory ERROR",
        hintTr = "Gereksiz değişken veya dosyaları silin.",
        hintEn = "Free memory by removing unused data."
    )

    class TypeError(detail: String = "Tür uyuşmazlığı") : CalcError(
        code = "Type ERROR",
        titleTr = detail,
        titleEn = "Type ERROR",
        hintTr = "Karmaşık/reel mod ayarını veya değer türünü kontrol edin.",
        hintEn = "Check complex/real mode or operand type."
    )

    class ConvergenceError(detail: String = "Çözüm yakınsamadı") : CalcError(
        code = "Convergence ERROR",
        titleTr = detail,
        titleEn = "Convergence ERROR",
        hintTr = "Başlangıç tahminini veya aralığı değiştirin.",
        hintEn = "Try a different initial guess or bracket interval."
    )

    class DomainError(detail: String = "Tanım kümesi dışı") : CalcError(
        code = "Domain ERROR",
        titleTr = detail,
        titleEn = "Domain ERROR",
        hintTr = "Giriş değerinin tanım kümesini gözden geçirin.",
        hintEn = "Verify that input lies inside the function domain."
    )

    class UnitError(detail: String = "Uyumsuz birimler") : CalcError(
        code = "Unit ERROR",
        titleTr = detail,
        titleEn = "Unit ERROR",
        hintTr = "Aynı fiziksel boyuta sahip birimleri kullanın.",
        hintEn = "Use units of the same physical dimension."
    )
}
