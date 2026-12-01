package com.example.cghesap.engine.finance

import com.example.cghesap.engine.core.*
import com.example.cghesap.engine.solver.SolverEngine
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.*

data class TvmParams(
    val n: Double = 60.0,       // Number of payments
    val iPercent: Double = 12.0,// Annual nominal interest rate (%)
    val pv: Double = 100_000.0, // Present value
    val pmt: Double = -2224.44, // Payment per period
    val fv: Double = 0.0,       // Future value
    val py: Double = 12.0,      // Payments per year
    val cy: Double = 12.0,      // Compounding per year
    val beginMode: Boolean = false
)

data class AmortRow(val period: Int, val payment: Double, val interest: Double, val principal: Double, val balance: Double)

object FinanceEngine {

    // Simple, Compound, Continuous Interest
    fun simpleInterest(p: Double, annualRatePercent: Double, years: Double): Pair<Double, Double> {
        val interest = p * (annualRatePercent / 100.0) * years
        return interest to (p + interest)
    }

    fun compoundAmount(p: Double, annualRatePercent: Double, nPerYear: Double, years: Double): Double =
        p * (1.0 + (annualRatePercent / 100.0) / nPerYear).pow(nPerYear * years)

    fun continuousCompound(p: Double, annualRatePercent: Double, years: Double): Double =
        p * exp((annualRatePercent / 100.0) * years)

    fun nominalToEffective(aprPercent: Double, cy: Double): Double =
        ((1.0 + (aprPercent / 100.0) / cy).pow(cy) - 1.0) * 100.0

    fun effectiveToNominal(effPercent: Double, cy: Double): Double =
        cy * ((1.0 + effPercent / 100.0).pow(1.0 / cy) - 1.0) * 100.0

    // --- TVM Solver ---
    private fun effectivePeriodRate(iPercent: Double, py: Double, cy: Double): Double {
        if (iPercent == 0.0) return 0.0
        val i = iPercent / 100.0
        return (1.0 + i / cy).pow(cy / py) - 1.0
    }

    private fun tvmEquation(n: Double, iPercent: Double, pv: Double, pmt: Double, fv: Double, py: Double, cy: Double, begin: Boolean): Double {
        val r = effectivePeriodRate(iPercent, py, cy)
        val type = if (begin) 1.0 else 0.0
        if (abs(r) < 1e-12) return pv + pmt * n + fv
        val pow = (1.0 + r).pow(n)
        return pv * pow + pmt * (1.0 + r * type) * (pow - 1.0) / r + fv
    }

    fun solveTvmPmt(p: TvmParams): Double {
        val r = effectivePeriodRate(p.iPercent, p.py, p.cy)
        val type = if (p.beginMode) 1.0 else 0.0
        if (abs(r) < 1e-12) return -(p.pv + p.fv) / p.n
        val pow = (1.0 + r).pow(p.n)
        return -(p.pv * pow + p.fv) * r / ((1.0 + r * type) * (pow - 1.0))
    }

    fun solveTvmFv(p: TvmParams): Double {
        val r = effectivePeriodRate(p.iPercent, p.py, p.cy)
        val type = if (p.beginMode) 1.0 else 0.0
        if (abs(r) < 1e-12) return -(p.pv + p.pmt * p.n)
        val pow = (1.0 + r).pow(p.n)
        return -(p.pv * pow + p.pmt * (1.0 + r * type) * (pow - 1.0) / r)
    }

    fun solveTvmPv(p: TvmParams): Double {
        val r = effectivePeriodRate(p.iPercent, p.py, p.cy)
        val type = if (p.beginMode) 1.0 else 0.0
        if (abs(r) < 1e-12) return -(p.pmt * p.n + p.fv)
        val pow = (1.0 + r).pow(p.n)
        return -(p.pmt * (1.0 + r * type) * (pow - 1.0) / r + p.fv) / pow
    }

    fun solveTvmN(p: TvmParams): Double =
        SolverEngine.solveEquation({ n -> tvmEquation(n, p.iPercent, p.pv, p.pmt, p.fv, p.py, p.cy, p.beginMode) }, guess = max(1.0, p.n), lower = 0.01, upper = 1200.0).root

    fun solveTvmI(p: TvmParams): Double =
        SolverEngine.solveEquation({ i -> tvmEquation(p.n, i, p.pv, p.pmt, p.fv, p.py, p.cy, p.beginMode) }, guess = max(1.0, p.iPercent), lower = -50.0, upper = 200.0).root

    /** Amortization schedule */
    fun amortizationSchedule(p: TvmParams, maxRows: Int = 360): List<AmortRow> {
        val r = effectivePeriodRate(p.iPercent, p.py, p.cy)
        val pmt = if (p.pmt == 0.0) solveTvmPmt(p) else p.pmt
        val rows = mutableListOf<AmortRow>()
        var bal = p.pv
        val total = min(p.n.toInt(), maxRows)
        for (k in 1..total) {
            val interest = bal * r
            val princ = -pmt - interest
            bal -= princ
            rows.add(AmortRow(k, -pmt, interest, princ, if (abs(bal) < 0.01) 0.0 else bal))
        }
        return rows
    }

    // --- Cash Flow ---
    fun npv(ratePercent: Double, cashFlows: List<Double>): Double {
        val r = ratePercent / 100.0
        return cashFlows.mapIndexed { t, cf -> cf / (1.0 + r).pow(t) }.sum()
    }

    fun irr(cashFlows: List<Double>): Double =
        SolverEngine.solveEquation({ r -> npv(r, cashFlows) }, guess = 10.0, lower = -95.0, upper = 500.0).root

    fun paybackPeriod(cashFlows: List<Double>): Double {
        var cum = 0.0
        for (t in cashFlows.indices) {
            val prev = cum
            cum += cashFlows[t]
            if (cum >= 0.0 && t > 0) return (t - 1) + (-prev / cashFlows[t])
        }
        return Double.POSITIVE_INFINITY
    }

    // --- Cost / Sell / Margin & KDV ---
    fun marginFromCostSell(cost: Double, sell: Double): Double = ((sell - cost) / sell) * 100.0
    fun sellFromCostMargin(cost: Double, marginPercent: Double): Double = cost / (1.0 - marginPercent / 100.0)
    fun kdvAdd(net: Double, ratePercent: Double): Pair<Double, Double> {
        val tax = net * (ratePercent / 100.0)
        return tax to (net + tax)
    }
    fun kdvExtract(gross: Double, ratePercent: Double): Pair<Double, Double> {
        val net = gross / (1.0 + ratePercent / 100.0)
        return (gross - net) to net
    }

    // --- Depreciation ---
    fun depreciationSL(cost: Double, salvage: Double, life: Int): Double = (cost - salvage) / life
    fun depreciationSYD(cost: Double, salvage: Double, life: Int, year: Int): Double {
        val sumYears = life * (life + 1) / 2.0
        return (cost - salvage) * (life - year + 1) / sumYears
    }

    // --- Day Count ---
    fun daysBetweenActual(d1: LocalDate, d2: LocalDate): Long = ChronoUnit.DAYS.between(d1, d2)
    fun daysBetween30_360(d1: LocalDate, d2: LocalDate): Long =
        360L * (d2.year - d1.year) + 30L * (d2.monthValue - d1.monthValue) + (min(d2.dayOfMonth, 30) - min(d1.dayOfMonth, 30))

    // --- Offline editable currency rates (base TRY) ---
    val defaultOfflineRates = mutableMapOf(
        "TRY" to 1.0,
        "USD" to 34.50,
        "EUR" to 37.20,
        "GBP" to 43.80,
        "CHF" to 39.10,
        "JPY" to 0.23
    )

    fun convertCurrency(amount: Double, from: String, to: String, rates: Map<String, Double> = defaultOfflineRates): Double {
        val f = rates[from] ?: throw CalcException(CalcErrorType.UNIT)
        val t = rates[to] ?: throw CalcException(CalcErrorType.UNIT)
        return amount * f / t
    }
}
