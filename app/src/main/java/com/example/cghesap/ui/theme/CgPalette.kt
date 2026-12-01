package com.example.cghesap.ui.theme

import androidx.compose.ui.graphics.Color

object CgPalette {
    // Hardware body (anthracite matte plastic with silver trim edge)
    val BodyOuterTrim = Color(0xFFDDE3EC)
    val BodyDark = Color(0xFF1E222A)
    val BodyCarbon = Color(0xFF282D37)
    val BezelInner = Color(0xFF0E1015)

    // Key surfaces matching physical graphing calculator layout
    val KeyBlackTop = Color(0xFF2D323C)
    val KeyBlackBottom = Color(0xFF1A1D24)
    val KeyBlackBorder = Color(0xFF434A59)

    val KeyControlTop = Color(0xFF313847)
    val KeyControlBottom = Color(0xFF1F2430)

    val KeyWhiteTop = Color(0xFFFDFEFF)
    val KeyWhiteBottom = Color(0xFFE5EAF2)
    val KeyWhiteBorder = Color(0xFFBDC6D4)

    val KeyBlueTop = Color(0xFF5A71E8)
    val KeyBlueBottom = Color(0xFF3C50BD)
    val KeyBlueBorder = Color(0xFF7D91F5)

    val KeySoftTop = Color(0xFF393F4D)
    val KeySoftBottom = Color(0xFF222630)

    // Legend colors
    val ShiftGold = Color(0xFFF5C542)
    val AlphaCrimson = Color(0xFFFF5C8A)
    val ExeBlueText = Color(0xFF2B49C8)
    val KeyWhiteText = Color(0xFFF8FAFC)
    val KeyDarkText = Color(0xFF111827)

    // LCD standard palette (crisp color graphing calculator LCD)
    val LcdBg = Color(0xFFF8FAFD)
    val LcdBgHighContrast = Color(0xFFFFFFFF)
    val LcdText = Color(0xFF0F172A)
    val LcdStatusBg = Color(0xFFE6EDF8)
    val LcdStatusDivider = Color(0xFF94A3B8)
    val LcdSelectionBg = Color(0xFF1D4ED8)
    val LcdSelectionText = Color(0xFFFFFFFF)
    val LcdSoftBg = Color(0xFFF1F5F9)
    val LcdSoftBorder = Color(0xFF475569)
    val LcdSoftActiveBg = Color(0xFF1E293B)
    val LcdGridLine = Color(0xFFDCE4F0)
    val LcdAxis = Color(0xFF334155)
    val LcdWarningBg = Color(0xFFFEF3C7)
    val LcdWarningText = Color(0xFF92400E)
    val LcdErrorHeader = Color(0xFFB91C1C)
    val ExamBorder = Color(0xFF16A34A)

    // Graph trace colors (standard + Okabe-Ito color-blind safe)
    val GraphColorsStandard = listOf(
        Color(0xFF1D4ED8), // Blue
        Color(0xFFDC2626), // Red
        Color(0xFF15803D), // Green
        Color(0xFFEA580C), // Orange
        Color(0xFF7C3AED), // Purple
        Color(0xFF0F172A)  // Black
    )

    val GraphColorsColorBlind = listOf(
        Color(0xFF0072B2), // Blue
        Color(0xFFD55E00), // Vermilion
        Color(0xFF009E73), // Bluish green
        Color(0xFFCC79A7), // Reddish purple
        Color(0xFFE69F00), // Orange
        Color(0xFF000000)  // Black
    )

    fun graphColor(index: Int, colorBlind: Boolean): Color {
        val list = if (colorBlind) GraphColorsColorBlind else GraphColorsStandard
        return list[index % list.size]
    }
}
