package com.example.cghesap.engine.datetime

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

object DateTimeEngine {

    // Fixed Turkish national public holidays (month, day)
    private val trFixedHolidays = setOf(
        1 to 1, 4 to 23, 5 to 1, 5 to 19, 7 to 15, 8 to 30, 10 to 29
    )

    fun daysBetween(start: LocalDate, end: LocalDate): Long = ChronoUnit.DAYS.between(start, end)

    fun periodBetween(start: LocalDate, end: LocalDate): Period = Period.between(start, end)

    fun addPeriod(date: LocalDate, years: Long, months: Long, days: Long): LocalDate =
        date.plusYears(years).plusMonths(months).plusDays(days)

    fun isLeapYear(year: Int): Boolean = LocalDate.of(year, 1, 1).isLeapYear

    fun weekdayTr(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "Pazartesi"
        DayOfWeek.TUESDAY -> "Salı"
        DayOfWeek.WEDNESDAY -> "Çarşamba"
        DayOfWeek.THURSDAY -> "Perşembe"
        DayOfWeek.FRIDAY -> "Cuma"
        DayOfWeek.SATURDAY -> "Cumartesi"
        DayOfWeek.SUNDAY -> "Pazar"
    }

    fun businessDaysBetween(start: LocalDate, end: LocalDate): Int {
        if (end.isBefore(start)) return -businessDaysBetween(end, start)
        var cur = start
        var count = 0
        while (!cur.isAfter(end)) {
            val isWeekend = cur.dayOfWeek == DayOfWeek.SATURDAY || cur.dayOfWeek == DayOfWeek.SUNDAY
            val isHoliday = (cur.monthValue to cur.dayOfMonth) in trFixedHolidays
            if (!isWeekend && !isHoliday) count++
            cur = cur.plusDays(1)
        }
        return count
    }

    fun addHms(h1: Int, m1: Int, s1: Int, h2: Int, m2: Int, s2: Int, subtract: Boolean = false): Triple<Int, Int, Int> {
        val t1 = h1 * 3600 + m1 * 60 + s1
        val t2 = h2 * 3600 + m2 * 60 + s2
        val tot = if (subtract) t1 - t2 else t1 + t2
        val sign = if (tot < 0) -1 else 1
        val a = kotlin.math.abs(tot)
        return Triple(sign * (a / 3600), (a % 3600) / 60, a % 60)
    }

    fun ageSummary(birthDate: LocalDate, today: LocalDate = LocalDate.now()): String {
        val p = Period.between(birthDate, today)
        val totalDays = ChronoUnit.DAYS.between(birthDate, today)
        return "${p.years} yıl, ${p.months} ay, ${p.days} gün ($totalDays gün)"
    }
}
