package com.example.cghesap.ui.screens

import androidx.compose.ui.graphics.Color

/**
 * Exact OS 3.80 Main Menu application catalog (23 official apps, shortcuts 1–9 and A–N).
 * Zero non-existent extra apps (Camera OCR / PatternFinder removed).
 */
enum class CalcAppId(
    val shortcut: String,
    val titleEn: String,
    val subtitleTr: String,
    val accent: Color,
    val blockedInExam: Boolean = false
) {
    MAIN_MENU("", "MAIN MENU", "Ana Menü", Color(0xFF1D56C8), false),
    RUN_MATRIX("1", "Run-Matrix", "Temel & Matris", Color(0xFF1D4ED8), false),
    STATISTICS("2", "Statistics", "İstatistik", Color(0xFF059669), false),
    E_ACTIVITY("3", "eActivity", "Not Defteri", Color(0xFF0284C7), true),
    SPREADSHEET("4", "Spreadsheet", "Tablo (A1)", Color(0xFF16A34A), false),
    GRAPH("5", "Graph", "2B Grafik", Color(0xFFDC2626), false),
    DYNAMIC_GRAPH("6", "Dyna Graph", "Dinamik Grafik", Color(0xFFEA580C), false),
    TABLE("7", "Table", "Değer Tablosu", Color(0xFF7C3AED), false),
    RECURSION("8", "Recursion", "Özyineleme", Color(0xFF9333EA), false),
    CONIC_GRAPH("9", "Conic Graphs", "Konikler", Color(0xFFD97706), false),
    EQUATION("A", "Equation", "Denklem", Color(0xFF0D9488), false),
    PROGRAM("B", "Program", "BASIC Program", Color(0xFF4F46E5), true),
    FINANCIAL("C", "Financial", "Finans", Color(0xFF15803D), false),
    E_CON4("D", "E-CON4", "Veri Analizi", Color(0xFF0369A1), false),
    LINK("E", "Link", "Veri Aktarımı", Color(0xFF475569), true),
    MEMORY("F", "Memory", "Bellek", Color(0xFF64748B), false),
    SYSTEM("G", "System", "Sistem", Color(0xFF334155), false),
    PYTHON("H", "Python", "MicroPython", Color(0xFFCA8A04), true),
    GEOMETRY("I", "Geometry", "Geometri", Color(0xFFE11D48), false),
    PICTURE_PLOT("J", "Picture Plot", "Görsel Grafik", Color(0xFF0891B2), true),
    GRAPH_3D("K", "3D Graph", "3B Grafik", Color(0xFF6D28D9), false),
    PROB_SIM("L", "Prob Sim", "Olasılık Sim.", Color(0xFFBE123C), false),
    CONVERSION("M", "Conversion", "Birim Çevirici", Color(0xFF047857), false),
    DISTRIBUTION("N", "Distribution", "Dağılımlar", Color(0xFF2563EB), false);

    companion object {
        val menuApps: List<CalcAppId> = entries.filter { it != MAIN_MENU }
        fun byShortcut(s: String): CalcAppId? = menuApps.firstOrNull { it.shortcut.equals(s, true) }
    }
}
