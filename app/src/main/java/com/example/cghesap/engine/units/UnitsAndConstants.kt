package com.example.cghesap.engine.units

import com.example.cghesap.engine.core.*
import java.math.BigDecimal
import java.math.RoundingMode

data class UnitDef(
    val symbol: String,
    val nameTr: String,
    val category: String,
    val toBase: (Double) -> Double,
    val fromBase: (Double) -> Double
)

data class PhysicalConstant(
    val symbol: String,
    val nameTr: String,
    val category: String,
    val value: Double,
    val unit: String,
    val uncertainty: String
)

data class ChemicalElement(val number: Int, val symbol: String, val nameTr: String, val atomicMass: Double)

object UnitsAndConstants {

    private fun linear(symbol: String, nameTr: String, cat: String, factor: Double) =
        UnitDef(symbol, nameTr, cat, { it * factor }, { it / factor })

    val units: List<UnitDef> = listOf(
        // Length (base: m)
        linear("m", "Metre", "Uzunluk", 1.0),
        linear("km", "Kilometre", "Uzunluk", 1000.0),
        linear("cm", "Santimetre", "Uzunluk", 0.01),
        linear("mm", "Milimetre", "Uzunluk", 0.001),
        linear("µm", "Mikrometre", "Uzunluk", 1e-6),
        linear("nm", "Nanometre", "Uzunluk", 1e-9),
        linear("in", "İnç", "Uzunluk", 0.0254),
        linear("ft", "Fit", "Uzunluk", 0.3048),
        linear("yd", "Yarda", "Uzunluk", 0.9144),
        linear("mi", "Mil", "Uzunluk", 1609.344),
        linear("nmi", "Deniz Mili", "Uzunluk", 1852.0),
        // Area (base: m²)
        linear("m²", "Metrekare", "Alan", 1.0),
        linear("km²", "Kilometrekare", "Alan", 1e6),
        linear("cm²", "Santimetrekare", "Alan", 1e-4),
        linear("ha", "Hektar", "Alan", 1e4),
        linear("ac", "Acre", "Alan", 4046.8564224),
        // Volume (base: L)
        linear("L", "Litre", "Hacim", 1.0),
        linear("mL", "Mililitre", "Hacim", 0.001),
        linear("m³", "Metreküp", "Hacim", 1000.0),
        linear("gal", "Galon (US)", "Hacim", 3.785411784),
        // Mass (base: kg)
        linear("kg", "Kilogram", "Kütle", 1.0),
        linear("g", "Gram", "Kütle", 0.001),
        linear("mg", "Miligram", "Kütle", 1e-6),
        linear("t", "Ton", "Kütle", 1000.0),
        linear("lb", "Pound", "Kütle", 0.45359237),
        linear("oz", "Ons", "Kütle", 0.028349523125),
        // Time (base: s)
        linear("s", "Saniye", "Zaman", 1.0),
        linear("ms", "Milisaniye", "Zaman", 0.001),
        linear("min", "Dakika", "Zaman", 60.0),
        linear("h", "Saat", "Zaman", 3600.0),
        linear("d", "Gün", "Zaman", 86400.0),
        // Temperature (base: K)
        UnitDef("K", "Kelvin", "Sıcaklık", { it }, { it }),
        UnitDef("°C", "Santigrat", "Sıcaklık", { it + 273.15 }, { it - 273.15 }),
        UnitDef("°F", "Fahrenhayt", "Sıcaklık", { (it - 32.0) * 5.0 / 9.0 + 273.15 }, { (it - 273.15) * 9.0 / 5.0 + 32.0 }),
        // Speed (base: m/s)
        linear("m/s", "Metre/sn", "Hız", 1.0),
        linear("km/h", "Km/saat", "Hız", 1.0 / 3.6),
        linear("mph", "Mil/saat", "Hız", 0.44704),
        linear("kn", "Knot", "Hız", 1852.0 / 3600.0),
        // Pressure (base: Pa)
        linear("Pa", "Pascal", "Basınç", 1.0),
        linear("kPa", "Kilopascal", "Basınç", 1000.0),
        linear("bar", "Bar", "Basınç", 1e5),
        linear("atm", "Atmosfer", "Basınç", 101325.0),
        linear("psi", "PSI", "Basınç", 6894.757293),
        linear("mmHg", "mmHg", "Basınç", 133.322387),
        // Energy (base: J)
        linear("J", "Joule", "Enerji", 1.0),
        linear("kJ", "Kilojoule", "Enerji", 1000.0),
        linear("cal", "Kalori", "Enerji", 4.184),
        linear("kcal", "Kilokalori", "Enerji", 4184.0),
        linear("kWh", "Kilovatsaat", "Enerji", 3.6e6),
        linear("eV", "Elektronvolt", "Enerji", 1.602176634e-19),
        // Power (base: W)
        linear("W", "Watt", "Güç", 1.0),
        linear("kW", "Kilowatt", "Güç", 1000.0),
        linear("MW", "Megawatt", "Güç", 1e6),
        linear("hp", "Beygir Gücü", "Güç", 745.699872),
        // Force (base: N)
        linear("N", "Newton", "Kuvvet", 1.0),
        linear("kN", "Kilonewton", "Kuvvet", 1000.0),
        linear("kgf", "Kilogram-kuvvet", "Kuvvet", 9.80665),
        linear("lbf", "Pound-kuvvet", "Kuvvet", 4.4482216),
        // Angle (base: deg)
        linear("deg", "Derece", "Açı", 1.0),
        linear("rad", "Radyan", "Açı", 180.0 / Math.PI),
        linear("grad", "Grad", "Açı", 0.9),
        // Frequency (base: Hz)
        linear("Hz", "Hertz", "Frekans", 1.0),
        linear("kHz", "Kilohertz", "Frekans", 1e3),
        linear("MHz", "Megahertz", "Frekans", 1e6),
        linear("GHz", "Gigahertz", "Frekans", 1e9),
        // Data (base: B)
        linear("bit", "Bit", "Veri", 0.125),
        linear("B", "Bayt", "Veri", 1.0),
        linear("KB", "Kilobayt", "Veri", 1e3),
        linear("MB", "Megabayt", "Veri", 1e6),
        linear("GB", "Gigabayt", "Veri", 1e9),
        linear("TB", "Terabayt", "Veri", 1e12),
        linear("KiB", "Kibibayt", "Veri", 1024.0),
        linear("MiB", "Mebibayt", "Veri", 1048576.0),
        linear("GiB", "Gibibayt", "Veri", 1073741824.0),
        // Electrical (base: A / V)
        linear("A", "Amper", "Elektrik", 1.0),
        linear("mA", "Miliamper", "Elektrik", 1e-3),
        linear("µA", "Mikroamper", "Elektrik", 1e-6),
        // Fuel efficiency (base: km/L)
        UnitDef("km/L", "km/L", "Yakıt", { it }, { it }),
        UnitDef("L/100km", "L/100km", "Yakıt", { if (it == 0.0) 0.0 else 100.0 / it }, { if (it == 0.0) 0.0 else 100.0 / it }),
        linear("mpg", "MPG (US)", "Yakıt", 0.425143707)
    )

    val categories: List<String> = units.map { it.category }.distinct()

    fun convert(value: Double, fromSym: String, toSym: String): Double {
        val from = units.firstOrNull { it.symbol.equals(fromSym, true) }
            ?: throw CalcException(CalcErrorType.UNIT, "Bilinmeyen birim: $fromSym")
        val to = units.firstOrNull { it.symbol.equals(toSym, true) }
            ?: throw CalcException(CalcErrorType.UNIT, "Bilinmeyen birim: $toSym")
        if (from.category != to.category) {
            throw CalcException(CalcErrorType.UNIT, "Boyut uyumsuz: ${from.category} ≠ ${to.category}")
        }
        return to.fromBase(from.toBase(value))
    }

    /** Evaluates unit expressions like "5 km + 300 m" or "100 km/h -> m/s" */
    fun tryEvaluateUnitExpression(expr: String): String? {
        val convRegex = Regex("""^\s*([+-]?\d+(?:\.\d+)?)\s*([a-zA-Z°µ²³/0-9]+)\s*(?:->|→|to)\s*([a-zA-Z°µ²³/0-9]+)\s*$""")
        convRegex.matchEntire(expr)?.let { m ->
            val v = m.groupValues[1].toDouble()
            val u1 = m.groupValues[2]; val u2 = m.groupValues[3]
            if (units.any { it.symbol.equals(u1, true) } && units.any { it.symbol.equals(u2, true) }) {
                val res = convert(v, u1, u2)
                return "${NumberFormatter.formatDoubleShort(res)} $u2"
            }
        }
        val addRegex = Regex("""^\s*([+-]?\d+(?:\.\d+)?)\s*([a-zA-Z°µ²³]+)\s*([+-])\s*([+-]?\d+(?:\.\d+)?)\s*([a-zA-Z°µ²³]+)\s*$""")
        addRegex.matchEntire(expr)?.let { m ->
            val v1 = m.groupValues[1].toDouble(); val u1 = m.groupValues[2]
            val op = m.groupValues[3]
            val v2 = m.groupValues[4].toDouble(); val u2 = m.groupValues[5]
            val def1 = units.firstOrNull { it.symbol.equals(u1, true) } ?: return null
            val def2 = units.firstOrNull { it.symbol.equals(u2, true) } ?: return null
            if (def1.category != def2.category) {
                throw CalcException(CalcErrorType.UNIT, "Boyut analizi hatası: $u1 (${def1.category}) ve $u2 (${def2.category})")
            }
            val v2InU1 = convert(v2, u2, u1)
            val sum = if (op == "+") v1 + v2InU1 else v1 - v2InU1
            return "${NumberFormatter.formatDoubleShort(sum)} ${def1.symbol}"
        }
        return null
    }

    // CODATA 2022 Physical Constants
    val constants: List<PhysicalConstant> = listOf(
        PhysicalConstant("c₀", "Işık hızı (vakum)", "Evrensel", 299792458.0, "m/s", "exact"),
        PhysicalConstant("G_N", "Evrensel çekim sabiti", "Evrensel", 6.67430e-11, "m³/(kg·s²)", "±1.5e-15"),
        PhysicalConstant("h_P", "Planck sabiti", "Evrensel", 6.62607015e-34, "J·s", "exact"),
        PhysicalConstant("ħ", "İndirgenmiş Planck", "Evrensel", 1.054571817e-34, "J·s", "exact"),
        PhysicalConstant("e_q", "Temel elektrik yükü", "Elektromanyetik", 1.602176634e-19, "C", "exact"),
        PhysicalConstant("ε₀", "Vakum geçirgenliği", "Elektromanyetik", 8.8541878188e-12, "F/m", "±1.4e-21"),
        PhysicalConstant("μ₀", "Vakum manyetik geçir.", "Elektromanyetik", 1.25663706127e-6, "N/A²", "±2.0e-16"),
        PhysicalConstant("N_A", "Avogadro sayısı", "Fizikokimya", 6.02214076e23, "mol⁻¹", "exact"),
        PhysicalConstant("k_B", "Boltzmann sabiti", "Fizikokimya", 1.380649e-23, "J/K", "exact"),
        PhysicalConstant("R_g", "Molar gaz sabiti", "Fizikokimya", 8.314462618, "J/(mol·K)", "exact"),
        PhysicalConstant("F_c", "Faraday sabiti", "Fizikokimya", 96485.33212, "C/mol", "exact"),
        PhysicalConstant("σ_SB", "Stefan-Boltzmann", "Fizikokimya", 5.670374419e-8, "W/(m²·K⁴)", "exact"),
        PhysicalConstant("m_e", "Elektron kütlesi", "Atomik", 9.1093837139e-31, "kg", "±2.8e-40"),
        PhysicalConstant("m_p", "Proton kütlesi", "Atomik", 1.67262192595e-27, "kg", "±5.2e-37"),
        PhysicalConstant("m_n", "Nötron kütlesi", "Atomik", 1.67492750056e-27, "kg", "±8.5e-37"),
        PhysicalConstant("g_0", "Standart yerçekimi", "Dünya", 9.80665, "m/s²", "exact"),
        PhysicalConstant("AU", "Astronomik birim", "Astronomi", 1.495978707e11, "m", "exact")
    )

    fun findConstant(symbol: String): PhysicalConstant? =
        constants.firstOrNull { it.symbol.equals(symbol, ignoreCase = false) }

    // Periodic Table (core elements + full common chemistry lookup)
    val elements: List<ChemicalElement> = listOf(
        ChemicalElement(1, "H", "Hidrojen", 1.008), ChemicalElement(2, "He", "Helyum", 4.0026),
        ChemicalElement(3, "Li", "Lityum", 6.94), ChemicalElement(4, "Be", "Berilyum", 9.0122),
        ChemicalElement(5, "B", "Bor", 10.81), ChemicalElement(6, "C", "Karbon", 12.011),
        ChemicalElement(7, "N", "Azot", 14.007), ChemicalElement(8, "O", "Oksijen", 15.999),
        ChemicalElement(9, "F", "Flor", 18.998), ChemicalElement(10, "Ne", "Neon", 20.180),
        ChemicalElement(11, "Na", "Sodyum", 22.990), ChemicalElement(12, "Mg", "Magnezyum", 24.305),
        ChemicalElement(13, "Al", "Alüminyum", 26.982), ChemicalElement(14, "Si", "Silisyum", 28.085),
        ChemicalElement(15, "P", "Fosfor", 30.974), ChemicalElement(16, "S", "Kükürt", 32.06),
        ChemicalElement(17, "Cl", "Klor", 35.45), ChemicalElement(18, "Ar", "Argon", 39.948),
        ChemicalElement(19, "K", "Potasyum", 39.098), ChemicalElement(20, "Ca", "Kalsiyum", 40.078),
        ChemicalElement(22, "Ti", "Titanyum", 47.867), ChemicalElement(24, "Cr", "Krom", 51.996),
        ChemicalElement(25, "Mn", "Mangan", 54.938), ChemicalElement(26, "Fe", "Demir", 55.845),
        ChemicalElement(27, "Co", "Kobalt", 58.933), ChemicalElement(28, "Ni", "Nikel", 58.693),
        ChemicalElement(29, "Cu", "Bakır", 63.546), ChemicalElement(30, "Zn", "Çinko", 65.38),
        ChemicalElement(35, "Br", "Brom", 79.904), ChemicalElement(47, "Ag", "Gümüş", 107.868),
        ChemicalElement(50, "Sn", "Kalay", 118.71), ChemicalElement(53, "I", "İyot", 126.904),
        ChemicalElement(56, "Ba", "Baryum", 137.327), ChemicalElement(78, "Pt", "Platin", 195.084),
        ChemicalElement(79, "Au", "Altın", 196.967), ChemicalElement(80, "Hg", "Cıva", 200.592),
        ChemicalElement(82, "Pb", "Kurşun", 207.2), ChemicalElement(92, "U", "Uranyum", 238.029)
    )

    /** Molar mass calculator e.g. "H2SO4" -> 98.079 g/mol, "Ca(OH)2" -> 74.093 g/mol */
    fun molarMass(formula: String): Double {
        val elMap = elements.associate { it.symbol to it.atomicMass }
        val stack = ArrayDeque<Double>()
        stack.addLast(0.0)
        var i = 0
        while (i < formula.length) {
            when (val ch = formula[i]) {
                '(' -> { stack.addLast(0.0); i++ }
                ')' -> {
                    i++
                    var count = 0
                    while (i < formula.length && formula[i].isDigit()) { count = count * 10 + (formula[i++] - '0') }
                    val mult = if (count == 0) 1 else count
                    val group = stack.removeLast() * mult
                    stack[stack.lastIndex] = stack.last() + group
                }
                in 'A'..'Z' -> {
                    val start = i++
                    if (i < formula.length && formula[i] in 'a'..'z') i++
                    val sym = formula.substring(start, i)
                    val mass = elMap[sym] ?: throw CalcException(CalcErrorType.ARGUMENT, "Bilinmeyen element: $sym")
                    var count = 0
                    while (i < formula.length && formula[i].isDigit()) { count = count * 10 + (formula[i++] - '0') }
                    val mult = if (count == 0) 1 else count
                    stack[stack.lastIndex] = stack.last() + mass * mult
                }
                else -> i++
            }
        }
        return BigDecimal.valueOf(stack.last()).setScale(3, RoundingMode.HALF_UP).toDouble()
    }

    val engineeringFormulas: List<Pair<String, String>> = listOf(
        "Mekanik - Newton 2." to "F = m·a",
        "Mekanik - Kinetik Enerji" to "E_k = ½·m·v²",
        "Elektrik - Ohm Yasası" to "V = I·R, P = V·I",
        "Termodinamik - İdeal Gaz" to "P·V = n·R·T",
        "Akışkanlar - Bernoulli" to "P + ½ρv² + ρgh = sabit",
        "Optik - İnce Mercek" to "1/f = 1/d_o + 1/d_i",
        "Trigonometri - Kosinüs" to "c² = a² + b² − 2ab·cos(C)",
        "Geometri - Heron" to "A = √(s(s−a)(s−b)(s−c))"
    )
}
