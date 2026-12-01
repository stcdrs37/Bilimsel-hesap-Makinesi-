package com.example

import com.example.cghesap.engine.base.BaseAndLogicEngine
import com.example.cghesap.engine.base.WordSize
import com.example.cghesap.engine.calculus.CalculusEngine
import com.example.cghesap.engine.complex.Complex
import com.example.cghesap.engine.core.*
import com.example.cghesap.engine.datetime.DateTimeEngine
import com.example.cghesap.engine.finance.FinanceEngine
import com.example.cghesap.engine.finance.TvmParams
import com.example.cghesap.engine.func.SpecialFunctions
import com.example.cghesap.engine.graph.GraphEngine
import com.example.cghesap.engine.graph.ViewWindow
import com.example.cghesap.engine.matrix.MatrixEngine
import com.example.cghesap.engine.matrix.VectorEngine
import com.example.cghesap.engine.prob.ProbSimEngine
import com.example.cghesap.engine.prob.SimExperiment
import com.example.cghesap.engine.program.BasicInterpreter
import com.example.cghesap.engine.python.MiniPythonInterpreter
import com.example.cghesap.engine.sheet.SpreadsheetEngine
import com.example.cghesap.engine.solver.SolverEngine
import com.example.cghesap.engine.stats.RegressionType
import com.example.cghesap.engine.stats.StatsEngine
import com.example.cghesap.engine.units.UnitsAndConstants
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import kotlin.math.*

class ScientificModulesTest {

    @Test
    fun complexNumberOperations() {
        val a = Complex(3.0, 4.0)
        val b = Complex(1.0, -2.0)
        val prod = a * b
        assertEquals(11.0, prod.re, 1e-9)
        assertEquals(-2.0, prod.im, 1e-9)
        assertEquals(5.0, a.abs, 1e-9)

        val euler = Complex(0.0, PI).exp()
        assertEquals(-1.0, euler.re, 1e-9)
        assertEquals(0.0, euler.im, 1e-9)

        val roots = Complex(-4.0, 0.0).nthRoots(2)
        assertEquals(2, roots.size)
        assertEquals(2.0, roots[0].im, 1e-9)
    }

    @Test
    fun matrix50x50InversePerformanceAndDecompositions() {
        // Diagonally dominant 50x50 matrix guaranteed invertible
        val n = 50
        val data = List(n) { r ->
            List(n) { c -> if (r == c) 10.0 + r * 0.1 else if (abs(r - c) == 1) 1.0 else 0.05 }
        }
        val m = CalcValue.MatrixVal(n, n, data)
        val t0 = System.currentTimeMillis()
        val inv = MatrixEngine.inverse(m)
        val elapsed = System.currentTimeMillis() - t0
        val prod = MatrixEngine.multiply(m, inv)
        for (i in 0 until n) {
            assertEquals(1.0, prod.data[i][i], 1e-7)
            if (i + 1 < n) assertEquals(0.0, prod.data[i][i + 1], 1e-7)
        }
        assertTrue("50x50 inverse took ${elapsed}ms (> 2000ms)", elapsed < 2000L)
        println("50x50 Matrix Inverse verified in ${elapsed}ms")

        // Decompositions & RREF on SPD matrix
        val spd = CalcValue.MatrixVal(2, 2, listOf(listOf(4.0, 2.0), listOf(2.0, 3.0)))
        assertEquals(8.0, MatrixEngine.determinant(spd), 1e-9)
        assertEquals(7.0, MatrixEngine.trace(spd), 1e-9)
        assertEquals(2, MatrixEngine.rank(spd))
        val (rref, steps) = MatrixEngine.rrefWithSteps(spd)
        assertEquals(1.0, rref.data[0][0], 1e-9)
        assertTrue(steps.isNotEmpty())

        val chol = MatrixEngine.cholesky(spd)
        val reconstructed = MatrixEngine.multiply(chol, MatrixEngine.transpose(chol))
        assertEquals(4.0, reconstructed.data[0][0], 1e-9)
        assertEquals(3.0, reconstructed.data[1][1], 1e-9)

        val lu = MatrixEngine.luDecompose(spd)
        val qr = MatrixEngine.qrDecompose(spd)
        assertEquals(4.0, MatrixEngine.multiply(qr.q, qr.r).data[0][0], 1e-7)
        assertTrue(lu.l.rows == 2)

        val eigs = MatrixEngine.eigenvalues(spd).sorted()
        assertEquals(1.438447, eigs[0], 1e-4)
        assertEquals(5.561553, eigs[1], 1e-4)

        // Vector Engine
        val u = CalcValue.VectorVal(listOf(1.0, 0.0, 0.0))
        val v = CalcValue.VectorVal(listOf(0.0, 1.0, 0.0))
        assertEquals(0.0, VectorEngine.dot(u, v), 1e-9)
        assertEquals(listOf(0.0, 0.0, 1.0), VectorEngine.cross(u, v).components)
        assertEquals(90.0, VectorEngine.angle(u, v, AngleUnit.DEG), 1e-7)
    }

    @Test
    fun calculusDerivativeLimitIntegralSymbolicFft() {
        assertEquals(12.0, CalculusEngine.derivative({ x -> x * x * x }, 2.0, 1), 1e-7)
        assertEquals(12.0, CalculusEngine.derivative({ x -> x * x * x }, 2.0, 2), 1e-4)
        assertEquals(1.0, CalculusEngine.limit({ x -> sin(x) / x }, 0.0), 1e-6)
        assertEquals(2.0, CalculusEngine.definiteIntegral({ x -> sin(x) }, 0.0, PI), 1e-9)
        assertEquals(E - 1.0, CalculusEngine.definiteIntegral({ x -> exp(x) }, 0.0, 1.0), 1e-9)
        // Improper integral ∫_0^∞ e^(-x) dx = 1
        assertEquals(1.0, CalculusEngine.definiteIntegral({ x -> exp(-x) }, 0.0, Double.POSITIVE_INFINITY), 1e-5)
        // Double integral ∫_0^1 ∫_0^2 x*y dy dx = 1.0
        assertEquals(1.0, CalculusEngine.doubleIntegral({ x, y -> x * y }, 0.0, 1.0, 0.0, 2.0), 1e-6)
        assertEquals(55.0, CalculusEngine.summation({ k -> k.toDouble() }, 1, 10), 1e-9)
        assertEquals(120.0, CalculusEngine.product({ k -> k.toDouble() }, 1, 5), 1e-9)

        val symD = CalculusEngine.symbolicDerivative("x^3+2*x", "x")
        assertTrue("Symbolic derivative was $symD", symD.contains("x"))

        // FFT of constant signal [1, 1, 1, 1] -> [4, 0, 0, 0]
        val fft = CalculusEngine.fft(List(4) { Complex(1.0, 0.0) })
        assertEquals(4.0, fft[0].re, 1e-9)
        assertEquals(0.0, fft[1].abs, 1e-9)
    }

    @Test
    fun solverLinearPolynomialGeneralOdeSimplex() {
        val lin = SolverEngine.solveLinear(listOf(listOf(2.0, 1.0), listOf(1.0, -1.0)), listOf(5.0, 1.0))
        assertEquals("UNIQUE", lin.status)
        assertEquals(2.0, lin.solution[0], 1e-9)
        assertEquals(1.0, lin.solution[1], 1e-9)

        // x^2 - 5x + 6 = 0 -> roots 2 and 3
        val roots = SolverEngine.solvePolynomial(listOf(1.0, -5.0, 6.0)).map { it.re }.sorted()
        assertEquals(2.0, roots[0], 1e-7)
        assertEquals(3.0, roots[1], 1e-7)

        // Complex roots: x^2 + 1 = 0
        val cRoots = SolverEngine.solvePolynomial(listOf(1.0, 0.0, 1.0))
        assertEquals(2, cRoots.size)
        assertTrue(cRoots.all { abs(it.re) < 1e-7 && abs(abs(it.im) - 1.0) < 1e-7 })

        // General solver: cos(x) - x = 0 -> 0.7390851332
        val dottie = SolverEngine.solveEquation({ x -> cos(x) - x }, guess = 0.5)
        assertEquals(0.739085133215, dottie.root, 1e-8)

        // Minimize (x - 3)^2 + 5
        val (minX, minY) = SolverEngine.minimize({ x -> (x - 3) * (x - 3) + 5 }, -5.0, 10.0)
        assertEquals(3.0, minX, 1e-6)
        assertEquals(5.0, minY, 1e-6)

        // RK4 ODE: dy/dx = y, y(0) = 1 -> y(1) = e
        val ode = SolverEngine.solveOdeRk4({ _, y -> y }, 0.0, 1.0, 1.0, 100)
        assertEquals(E, ode.last().y, 1e-6)

        // Simplex: max 3x + 2y s.t. x + y <= 4, x <= 2, y <= 3 -> x=2, y=2, z=10
        val lp = SolverEngine.simplexMaximize(
            c = doubleArrayOf(3.0, 2.0),
            a = arrayOf(doubleArrayOf(1.0, 1.0), doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 1.0)),
            b = doubleArrayOf(4.0, 2.0, 3.0)
        )
        assertEquals("Optimal", lp.status)
        assertEquals(10.0, lp.optimalValue, 1e-6)
    }

    @Test
    fun statisticsDistributionsAndHypothesisTests() {
        val ov = StatsEngine.oneVar(listOf(10.0, 20.0, 30.0, 40.0, 50.0))
        assertEquals(30.0, ov.mean, 1e-9)
        assertEquals(30.0, ov.median, 1e-9)
        assertEquals(20.0, ov.iqr, 1e-9)

        val reg = StatsEngine.regression(listOf(1.0, 2.0, 3.0, 4.0), listOf(3.0, 5.0, 7.0, 9.0), RegressionType.LINEAR)
        assertEquals(1.0, reg.r2, 1e-9)
        assertEquals(11.0, reg.predict(5.0), 1e-9)

        assertEquals(0.9500042, StatsEngine.normalCdfRange(-1.96, 1.96, 0.0, 1.0), 1e-5)
        assertEquals(1.959964, StatsEngine.normalInvCdf(0.975), 1e-4)
        assertEquals(0.24609375, StatsEngine.binomialPmf(5, 10, 0.5), 1e-7)
        assertTrue(StatsEngine.poissonPmf(3, 2.0) > 0.18)

        val tTest = StatsEngine.oneSampleTTest(listOf(10.0, 11.0, 12.0, 13.0, 14.0), mu0 = 12.0)
        assertEquals(0.0, tTest.statistic, 1e-9)
        assertTrue(tTest.pValue > 0.99)
    }

    @Test
    fun financeUnitsChemistryBaseLogicDateTime() {
        val pmt = FinanceEngine.solveTvmPmt(TvmParams(n = 12.0, iPercent = 12.0, pv = 12000.0, fv = 0.0, py = 12.0, cy = 12.0))
        assertTrue("Loan payment should be negative cash outflow ~ -1066.19, got $pmt", abs(pmt + 1066.19) < 0.1)
        val amort = FinanceEngine.amortizationSchedule(TvmParams(n = 12.0, iPercent = 12.0, pv = 12000.0, pmt = pmt, fv = 0.0, py = 12.0, cy = 12.0))
        assertEquals(12, amort.size)
        assertEquals(0.0, amort.last().balance, 0.5)

        val npv = FinanceEngine.npv(10.0, listOf(-1000.0, 600.0, 600.0))
        assertEquals(41.32, npv, 0.1)
        val (kdv, gross) = FinanceEngine.kdvAdd(1000.0, 20.0)
        assertEquals(200.0, kdv, 1e-9)
        assertEquals(1200.0, gross, 1e-9)

        // Units & Chemistry
        assertEquals(5000.0, UnitsAndConstants.convert(5.0, "km", "m"), 1e-9)
        assertEquals(212.0, UnitsAndConstants.convert(100.0, "°C", "°F"), 1e-6)
        assertEquals("5.3 km", UnitsAndConstants.tryEvaluateUnitExpression("5 km + 300 m"))
        assertEquals(98.079, UnitsAndConstants.molarMass("H2SO4"), 0.05)
        assertEquals(74.093, UnitsAndConstants.molarMass("Ca(OH)2"), 0.05)

        // Base-N & Logic
        assertEquals("FF", BaseAndLogicEngine.convertBase("255", 10, 16))
        assertEquals("1010", BaseAndLogicEngine.convertBase("10", 10, 2))
        assertEquals(0xF0L, BaseAndLogicEngine.bitOp("XOR", 0xFF, 0x0F, WordSize.BIT_8))
        val f754 = BaseAndLogicEngine.ieee754Float(-13.25f)
        assertEquals(1, f754.signBit)
        val tt = BaseAndLogicEngine.truthTable("A AND B", listOf("A", "B"))
        assertEquals(4, tt.size)
        assertEquals(1, tt.last().second)

        // DateTime
        assertTrue(DateTimeEngine.isLeapYear(2024))
        assertFalse(DateTimeEngine.isLeapYear(2025))
        assertEquals(366L, DateTimeEngine.daysBetween(LocalDate.of(2024, 1, 1), LocalDate.of(2025, 1, 1)))
        assertTrue(DateTimeEngine.businessDaysBetween(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 10)) in 5..8)
    }

    @Test
    fun spreadsheetProbSimBasicPythonAndGraph() {
        // Spreadsheet
        val sheet = SpreadsheetEngine(5, 5)
        sheet.setCell("A1", "10"); sheet.setCell("A2", "20"); sheet.setCell("A3", "30")
        sheet.setCell("B1", "=SUM(A1:A3)")
        sheet.setCell("B2", "=MEAN(A1:A3)")
        assertEquals(60.0, sheet.getValue("B1"), 1e-9)
        assertEquals(20.0, sheet.getValue("B2"), 1e-9)

        // ProbSim
        val sim = ProbSimEngine.run(SimExperiment.DICE, 1000, seed = 123L)
        assertEquals(1000, sim.frequencies.values.sum())

        // CG-BASIC Prime check
        val ctx = EvalContext()
        val basicPrime = BasicInterpreter(ctx, listOf(17.0)).run(BasicInterpreter.SAMPLE_PRIME_CHECK)
        assertNull(basicPrime.errorMessage)
        assertTrue(basicPrime.outputLines.any { it.contains("ASAL", true) })

        val basicComp = BasicInterpreter(ctx, listOf(18.0)).run(BasicInterpreter.SAMPLE_PRIME_CHECK)
        assertTrue(basicComp.outputLines.any { it.contains("DEGIL", true) })

        // MiniPython + Turtle + Infinite loop guard
        val py = MiniPythonInterpreter().run(MiniPythonInterpreter.SAMPLE_SCRIPT)
        assertNull(py.errorMessage)
        assertTrue(py.outputLines.any { it.contains("0") || it.contains("1") })

        val pyTurtle = MiniPythonInterpreter().run("for i in range(4):\n    forward(20)\n    right(90)")
        assertEquals(4, pyTurtle.drawCommands.size)

        val pyLoopGuard = MiniPythonInterpreter(maxSteps = 500).run("while 1:\n    x = 1")
        assertNotNull(pyLoopGuard.errorMessage)

        // Graph 2D G-Solve & 3D Surface
        val radCtx = EvalContext(CalcSettings(angleUnit = AngleUnit.RAD))
        val roots = GraphEngine.gSolveRoots("x^2 - 4", radCtx, ViewWindow(-5.0, 5.0, 1.0, -5.0, 5.0, 1.0))
        assertEquals(2, roots.size)
        assertEquals(-2.0, roots[0].x, 1e-5)
        assertEquals(2.0, roots[1].x, 1e-5)

        val inter = GraphEngine.gSolveIntersect("x^2", "x+2", radCtx, ViewWindow(-4.0, 4.0, 1.0, -2.0, 6.0, 1.0))
        assertEquals(2, inter.size)

        val surf = GraphEngine.sampleSurface3D("x^2+y^2", radCtx, gridN = 8)
        assertEquals(8, surf.size)
        assertTrue(surf[4][4].isFinite())

        // Special functions sanity
        assertEquals(42L, SpecialFunctions.catalan(5).toLong())
        assertEquals(55L, SpecialFunctions.fibonacci(10).toLong())
        assertEquals(1.0, SpecialFunctions.gamma(2.0), 1e-7)
        assertTrue(SpecialFunctions.isPrime(java.math.BigInteger.valueOf(7919)))
    }
}
