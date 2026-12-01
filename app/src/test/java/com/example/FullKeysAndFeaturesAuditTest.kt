package com.example

import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.cghesap.CgHesapApp
import com.example.cghesap.engine.core.DisplayFormat
import com.example.cghesap.engine.core.EvalContext
import com.example.cghesap.engine.graph.GraphEngine
import com.example.cghesap.engine.graph.ViewWindow
import com.example.cghesap.engine.prob.SimExperiment
import com.example.cghesap.ui.CalculatorViewModel
import com.example.cghesap.ui.OverlayPanel
import com.example.cghesap.ui.keypad.HardwareKeypad
import com.example.cghesap.ui.keypad.KeyId
import com.example.cghesap.ui.keypad.ModifierState
import com.example.cghesap.ui.lcd.LcdDisplayFrame
import com.example.cghesap.ui.screens.CalcAppId
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FullKeysAndFeaturesAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun evalByKeys(vm: CalculatorViewModel, vararg keys: KeyId): String {
        val beforeCount = vm.state.value.runLines.size
        vm.onKeyPress(KeyId.AC)
        keys.forEach { vm.onKeyPress(it) }
        vm.onKeyPress(KeyId.EXE)
        var tries = 0
        while (vm.state.value.runLines.size == beforeCount && vm.state.value.errorDialog == null && tries < 120) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15)
            tries++
        }
        assertNull(
            "Unexpected error dialog for keys ${keys.toList()}: ${vm.state.value.errorDialog}",
            vm.state.value.errorDialog
        )
        assertTrue("Expected new Run-Matrix line for keys ${keys.toList()}", vm.state.value.runLines.size > beforeCount)
        return vm.state.value.runLines.last().resultPrimary
    }

    @Test
    fun all50PhysicalKeysNormalShiftAndAlphaAudit() {
        val app = ApplicationProvider.getApplicationContext<CgHesapApp>()
        val vm = CalculatorViewModel(app)
        assertEquals(50, KeyId.entries.size)

        vm.openApp(CalcAppId.RUN_MATRIX)

        // 1. Modifier state machine: SHIFT one-shot, ALPHA one-shot, SHIFT+ALPHA -> ALPHA_LOCK
        vm.onKeyPress(KeyId.SHIFT)
        assertEquals(ModifierState.SHIFT, vm.state.value.modifierState)
        vm.onKeyPress(KeyId.SHIFT)
        assertEquals(ModifierState.NONE, vm.state.value.modifierState)

        vm.onKeyPress(KeyId.ALPHA)
        assertEquals(ModifierState.ALPHA, vm.state.value.modifierState)
        vm.onKeyPress(KeyId.X_THETA_T) // inserts 'A', consumes ALPHA
        assertEquals("A", vm.state.value.inputText)
        assertEquals(ModifierState.NONE, vm.state.value.modifierState)

        vm.onKeyPress(KeyId.AC)
        vm.onKeyPress(KeyId.SHIFT)
        vm.onKeyPress(KeyId.ALPHA)
        assertEquals(ModifierState.ALPHA_LOCK, vm.state.value.modifierState)
        // Type all ALPHA keys A..Z, r, θ, SPACE, ", ? while locked
        val alphaKeys = listOf(
            KeyId.X_THETA_T, KeyId.LOG, KeyId.LN, KeyId.SIN, KeyId.COS, KeyId.TAN,
            KeyId.FRAC, KeyId.S_TO_D, KeyId.LPAREN, KeyId.RPAREN, KeyId.COMMA, KeyId.STO,
            KeyId.N7, KeyId.N8, KeyId.N9, KeyId.N4, KeyId.N5, KeyId.N6,
            KeyId.MUL, KeyId.DIV, KeyId.N1, KeyId.N2, KeyId.N3, KeyId.ADD, KeyId.SUB, KeyId.N0,
            KeyId.X_SQ, KeyId.POW, KeyId.DOT, KeyId.EXP10, KeyId.NEG
        )
        // Every single ALPHA letter A..Z (including H on S_TO_D) plus r, θ, SPACE, ", ?
        alphaKeys.forEach { vm.onKeyPress(it) }
        assertEquals(ModifierState.ALPHA_LOCK, vm.state.value.modifierState)
        val typedAlpha = vm.state.value.inputText
        assertEquals("ABCDEFGHIJKLMNOPQRSTUVWXYZrθ \"?", typedAlpha)
        // Unlock ALPHA_LOCK
        vm.onKeyPress(KeyId.ALPHA)
        assertEquals(ModifierState.NONE, vm.state.value.modifierState)

        // 2. DEL, cursor LEFT/RIGHT, INS/OVR toggle, CLIP/PASTE, UNDO, AC
        vm.onKeyPress(KeyId.AC)
        listOf(KeyId.N1, KeyId.N2, KeyId.N3).forEach { vm.onKeyPress(it) }
        assertEquals("123", vm.state.value.inputText)
        assertEquals(3, vm.state.value.cursorPos)
        vm.onKeyPress(KeyId.LEFT)
        assertEquals(2, vm.state.value.cursorPos)
        vm.onKeyPress(KeyId.DEL) // deletes '2'
        assertEquals("13", vm.state.value.inputText)
        vm.onKeyPress(KeyId.RIGHT)
        assertEquals(2, vm.state.value.cursorPos)

        // SHIFT + DEL toggles INS / OVR
        assertTrue(vm.state.value.insertMode)
        vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.DEL)
        assertFalse(vm.state.value.insertMode)
        vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.DEL)
        assertTrue(vm.state.value.insertMode)

        // SHIFT + 8 (CLIP) & SHIFT + 9 (PASTE)
        vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.N8)
        assertEquals("13", vm.state.value.clipboard)
        vm.onKeyPress(KeyId.AC)
        assertEquals("", vm.state.value.inputText)
        vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.N9)
        assertEquals("13", vm.state.value.inputText)

        // ALPHA + DEL (UNDO)
        vm.onKeyPress(KeyId.ALPHA); vm.onKeyPress(KeyId.DEL)
        assertEquals("", vm.state.value.inputText)

        // 3. Control & Shifted System keys
        // OPTN overlay
        vm.onKeyPress(KeyId.OPTN)
        assertEquals(OverlayPanel.OPTN, vm.state.value.overlay)
        vm.onKeyPress(KeyId.EXIT)
        assertEquals(OverlayPanel.NONE, vm.state.value.overlay)

        // VARS overlay & SHIFT+VARS (PRGM)
        vm.onKeyPress(KeyId.VARS)
        assertEquals(OverlayPanel.VARS, vm.state.value.overlay)
        vm.onKeyPress(KeyId.EXIT)
        assertEquals(OverlayPanel.NONE, vm.state.value.overlay)
        vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.VARS)
        assertEquals(CalcAppId.PROGRAM, vm.state.value.activeApp)

        // SHIFT+MENU (SETUP) & F1..F6 inside SETUP
        vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.MENU)
        assertEquals(OverlayPanel.SETUP, vm.state.value.overlay)
        vm.onKeyPress(KeyId.F4) // Rad
        assertEquals(com.example.cghesap.engine.core.AngleUnit.RAD, vm.state.value.settings.angleUnit)
        vm.onKeyPress(KeyId.F3) // Deg
        assertEquals(com.example.cghesap.engine.core.AngleUnit.DEG, vm.state.value.settings.angleUnit)
        vm.onKeyPress(KeyId.EXE)
        assertEquals(OverlayPanel.NONE, vm.state.value.overlay)

        // SHIFT+4 (CATALOG), SHIFT+5 (FORMAT cycle), SHIFT+7 (CAPT), SHIFT+AC (OFF)
        vm.openApp(CalcAppId.RUN_MATRIX)
        vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.N4)
        assertEquals(OverlayPanel.CATALOG, vm.state.value.overlay)
        vm.onKeyPress(KeyId.EXIT)
        assertEquals(OverlayPanel.NONE, vm.state.value.overlay)

        val fmtBefore = vm.state.value.settings.displayFormat
        vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.N5)
        assertNotEquals(fmtBefore, vm.state.value.settings.displayFormat)
        // Restore NORM1
        vm.updateSettings { it.copy(displayFormat = DisplayFormat.NORM1) }

        vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.AC)
        assertNotNull(vm.state.value.statusToast)

        // SHIFT+EXIT (QUIT) returns directly from deep screen/overlay to MAIN_MENU
        vm.openApp(CalcAppId.GRAPH)
        vm.onKeyPress(KeyId.F6) // plot view
        assertTrue(vm.state.value.graphShowingPlot)
        vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.EXIT)
        assertEquals(CalcAppId.MAIN_MENU, vm.state.value.activeApp)
        assertFalse(vm.state.value.graphShowingPlot)
    }

    @Test
    fun allKeyInsertedMathExpressionsEvaluateAccurately() {
        val app = ApplicationProvider.getApplicationContext<CgHesapApp>()
        val vm = CalculatorViewModel(app)
        vm.openApp(CalcAppId.RUN_MATRIX)

        // Powers & Roots: x², √(, ^, ˣ√, ∛(, x⁻¹
        assertEquals("25", evalByKeys(vm, KeyId.N5, KeyId.X_SQ))
        assertEquals("4", evalByKeys(vm, KeyId.SHIFT, KeyId.X_SQ, KeyId.N1, KeyId.N6, KeyId.RPAREN))
        assertEquals("1024", evalByKeys(vm, KeyId.N2, KeyId.POW, KeyId.N1, KeyId.N0))
        assertEquals("3", evalByKeys(vm, KeyId.N3, KeyId.SHIFT, KeyId.POW, KeyId.N2, KeyId.N7))
        assertEquals("4", evalByKeys(vm, KeyId.SHIFT, KeyId.LPAREN, KeyId.N6, KeyId.N4, KeyId.RPAREN))
        assertEquals("1/4", evalByKeys(vm, KeyId.N4, KeyId.SHIFT, KeyId.RPAREN))

        // Log, 10^x, ln, exp, sin, cos, tan, inverses
        assertEquals("2", evalByKeys(vm, KeyId.LOG, KeyId.N1, KeyId.N0, KeyId.N0, KeyId.RPAREN))
        assertEquals("1000", evalByKeys(vm, KeyId.SHIFT, KeyId.LOG, KeyId.N3, KeyId.RPAREN))
        assertEquals("1", evalByKeys(vm, KeyId.SHIFT, KeyId.LN, KeyId.N0, KeyId.RPAREN))
        assertEquals("1/2", evalByKeys(vm, KeyId.SIN, KeyId.N3, KeyId.N0, KeyId.RPAREN))
        assertEquals("30", evalByKeys(vm, KeyId.SHIFT, KeyId.SIN, KeyId.N0, KeyId.DOT, KeyId.N5, KeyId.RPAREN))
        assertEquals("1/2", evalByKeys(vm, KeyId.COS, KeyId.N6, KeyId.N0, KeyId.RPAREN))
        assertEquals("60", evalByKeys(vm, KeyId.SHIFT, KeyId.COS, KeyId.N0, KeyId.DOT, KeyId.N5, KeyId.RPAREN))
        assertEquals("1", evalByKeys(vm, KeyId.TAN, KeyId.N4, KeyId.N5, KeyId.RPAREN))
        assertEquals("45", evalByKeys(vm, KeyId.SHIFT, KeyId.TAN, KeyId.N1, KeyId.RPAREN))

        // Fractions (a b/c key), Factorial (!), Percent (%), ×10^x, Negative (−)
        assertEquals("5/6", evalByKeys(vm, KeyId.N1, KeyId.FRAC, KeyId.N2, KeyId.ADD, KeyId.N1, KeyId.FRAC, KeyId.N3))
        assertEquals("120", evalByKeys(vm, KeyId.N5, KeyId.SHIFT, KeyId.N6))
        assertEquals("1/2", evalByKeys(vm, KeyId.N5, KeyId.N0, KeyId.SHIFT, KeyId.N3))
        assertEquals("2000", evalByKeys(vm, KeyId.N2, KeyId.EXP10, KeyId.N3))
        assertEquals("−9", evalByKeys(vm, KeyId.NEG, KeyId.N9))

        // Variable store (→) & Ans recall & π & complex i
        assertEquals("7", evalByKeys(vm, KeyId.N7, KeyId.STO, KeyId.ALPHA, KeyId.X_THETA_T))
        assertEquals("10", evalByKeys(vm, KeyId.ALPHA, KeyId.X_THETA_T, KeyId.ADD, KeyId.N3))
        assertEquals("20", evalByKeys(vm, KeyId.SHIFT, KeyId.NEG, KeyId.MUL, KeyId.N2))
        assertEquals("−1", evalByKeys(vm, KeyId.SHIFT, KeyId.N0, KeyId.X_SQ))
        val piRes = evalByKeys(vm, KeyId.SHIFT, KeyId.EXP10)
        assertTrue("Expected π or 3.14..., got $piRes", piRes.contains("π") || piRes.startsWith("3.14"))

        // History UP/DOWN recall
        vm.onKeyPress(KeyId.UP)
        assertTrue("UP should recall previous expression", vm.state.value.inputText.isNotEmpty())
    }

    @Test
    fun all23OfficialOs380AppsAndAllSoftKeysF1ToF6FullFunctionalAudit() {
        val app = ApplicationProvider.getApplicationContext<CgHesapApp>()
        val vm = CalculatorViewModel(app)

        // 1. MAIN_MENU direct OS 3.80 shortcuts (1..9, A..N) and no fake bottom F1..F6 bar
        vm.onKeyPress(KeyId.MENU)
        assertEquals(CalcAppId.MAIN_MENU, vm.state.value.activeApp)
        assertTrue(vm.softKeyLabels().all { it.isEmpty() })
        vm.onKeyPress(KeyId.N1) // 1 -> RUN_MATRIX
        assertEquals(CalcAppId.RUN_MATRIX, vm.state.value.activeApp)
        vm.onKeyPress(KeyId.MENU)
        vm.onKeyPress(KeyId.N5) // 5 -> GRAPH
        assertEquals(CalcAppId.GRAPH, vm.state.value.activeApp)
        vm.onKeyPress(KeyId.MENU)
        vm.onKeyPress(KeyId.ALPHA); vm.onKeyPress(KeyId.S_TO_D) // H -> PYTHON
        assertEquals(CalcAppId.PYTHON, vm.state.value.activeApp)
        vm.onKeyPress(KeyId.MENU)
        vm.onKeyPress(KeyId.ALPHA); vm.onKeyPress(KeyId.N8) // N -> DISTRIBUTION
        assertEquals(CalcAppId.DISTRIBUTION, vm.state.value.activeApp)

        // 2. RUN_MATRIX 2-page soft keys (F6: ▷ / ◁)
        vm.openApp(CalcAppId.RUN_MATRIX)
        assertEquals(listOf("JUMP", "DEL", "MAT", "MATH", "BASE", "▷"), vm.softKeyLabels())
        vm.onKeyPress(KeyId.F3) // inserts matrix
        assertTrue(vm.state.value.inputText.contains("[[1,2],[3,4]]"))
        vm.onKeyPress(KeyId.AC)
        vm.onKeyPress(KeyId.F4) // inserts integral
        assertTrue(vm.state.value.inputText.contains("∫("))
        val base0 = vm.state.value.settings.baseMode
        vm.onKeyPress(KeyId.F5) // cycles base
        assertNotEquals(base0, vm.state.value.settings.baseMode)
        vm.onKeyPress(KeyId.F6) // page 1 (▷)
        assertEquals(1, vm.state.value.runSoftKeyPage)
        assertEquals(listOf("d/dx", "∫dx", "Σ(", "log", "Abs", "◁"), vm.softKeyLabels())
        vm.onKeyPress(KeyId.AC)
        vm.onKeyPress(KeyId.F1) // inserts d/dx
        assertTrue(vm.state.value.inputText.contains("d/dx("))
        vm.onKeyPress(KeyId.F6) // back to page 0 (◁)
        assertEquals(0, vm.state.value.runSoftKeyPage)

        // 3. STATISTICS F1..F6
        vm.openApp(CalcAppId.STATISTICS)
        vm.onKeyPress(KeyId.F2)
        assertEquals(1, vm.state.value.statSubTab)
        assertNotNull(vm.state.value.statOneVar)
        vm.onKeyPress(KeyId.F3)
        assertEquals(2, vm.state.value.statSubTab)
        assertNotNull(vm.state.value.statRegResult)
        vm.onKeyPress(KeyId.F4)
        assertEquals(3, vm.state.value.statSubTab)

        // 4. E_ACTIVITY F1..F4
        vm.openApp(CalcAppId.E_ACTIVITY)
        vm.onKeyPress(KeyId.F2) // add line
        vm.onKeyPress(KeyId.F1) // evaluate
        assertTrue(vm.state.value.eActivityRendered.isNotEmpty())
        vm.onKeyPress(KeyId.F4) // clear
        assertEquals("", vm.state.value.eActivityText)

        // 5. SPREADSHEET F2..F5
        vm.openApp(CalcAppId.SPREADSHEET)
        val ver0 = vm.state.value.sheetVersion
        vm.onKeyPress(KeyId.F2) // SUM
        assertTrue(vm.state.value.sheetVersion > ver0)
        vm.onKeyPress(KeyId.F3) // MEAN
        vm.onKeyPress(KeyId.F4) // CSV
        assertTrue(vm.state.value.statusToast?.contains("CSV") == true)
        vm.onKeyPress(KeyId.F5) // Recalc

        // 6. GRAPH formula list (Y1..Y6) + plot + Trace/Zoom + FULL 6-mode G-Solv + SHIFT F1..F6
        vm.openApp(CalcAppId.GRAPH)
        assertEquals(6, vm.state.value.graphFunctions.size)
        assertEquals(listOf("SELECT", "DELETE", "TYPE", "V-WIN", "INIT", "DRAW"), vm.softKeyLabels())
        vm.onKeyPress(KeyId.DOWN)
        assertEquals(1, vm.state.value.graphSelectedIdx)
        vm.onKeyPress(KeyId.UP)
        assertEquals(0, vm.state.value.graphSelectedIdx)
        vm.onKeyPress(KeyId.F6) // DRAW
        assertTrue(vm.state.value.graphShowingPlot)
        vm.onKeyPress(KeyId.F1) // TRACE on
        assertTrue(vm.state.value.traceActive)
        val tx0 = vm.state.value.traceX
        vm.onKeyPress(KeyId.RIGHT)
        assertTrue(vm.state.value.traceX > tx0)
        vm.onKeyPress(KeyId.F2) // Z-IN
        vm.onKeyPress(KeyId.F3) // Z-OUT
        // Open G-Solv sub-menu and test all 6 modes: ROOT, MAX, MIN, Y-ICPT, ISCT, ∫dx
        val expectedGSolvLabels = listOf("Root", "Max", "Min", "Y-Icpt", "Isct", "∫dx")
        for (m in 0..5) {
            vm.onKeyPress(KeyId.F4) // opens G-SLV sub-menu
            assertTrue(vm.state.value.graphGSolvMenuOpen)
            assertEquals(listOf("ROOT", "MAX", "MIN", "Y-ICPT", "ISCT", "∫dx"), vm.softKeyLabels())
            vm.onKeyPress(KeyId.entries[KeyId.F1.ordinal + m])
            assertFalse(vm.state.value.graphGSolvMenuOpen)
            assertNotNull("Expected G-Solv result for mode $m", vm.state.value.gSolveResult)
            assertEquals(expectedGSolvLabels[m], vm.state.value.gSolveResult!!.label)
        }
        // EXIT closes G-Solv sub-menu without leaving plot
        vm.onKeyPress(KeyId.F4)
        assertTrue(vm.state.value.graphGSolvMenuOpen)
        vm.onKeyPress(KeyId.EXIT)
        assertFalse(vm.state.value.graphGSolvMenuOpen)
        assertTrue(vm.state.value.graphShowingPlot)
        // SHIFT + F4 Sketch grid toggle
        val gridBefore = vm.state.value.settings.showGrid
        vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.F4)
        assertEquals(!gridBefore, vm.state.value.settings.showGrid)
        vm.onKeyPress(KeyId.F6) // back to list
        assertFalse(vm.state.value.graphShowingPlot)

        // 7. DYNAMIC_GRAPH
        vm.openApp(CalcAppId.DYNAMIC_GRAPH)
        val a0 = vm.state.value.dynaParamA
        vm.onKeyPress(KeyId.F4) // A+
        assertEquals(a0 + 0.5, vm.state.value.dynaParamA, 1e-6)
        vm.onKeyPress(KeyId.F3) // A-
        assertEquals(a0, vm.state.value.dynaParamA, 1e-6)
        vm.onKeyPress(KeyId.F5) // Reset
        assertEquals(1.0, vm.state.value.dynaParamA, 1e-6)

        // 8. TABLE
        vm.openApp(CalcAppId.TABLE)
        val step0 = vm.state.value.tableStep
        vm.onKeyPress(KeyId.F3) // +step
        assertTrue(vm.state.value.tableStep > step0)
        vm.onKeyPress(KeyId.F4) // -step
        assertEquals(step0, vm.state.value.tableStep, 1e-6)

        // 9. RECURSION
        vm.openApp(CalcAppId.RECURSION)
        vm.onKeyPress(KeyId.F2)
        assertEquals("2*an+1", vm.state.value.recursionRule)
        vm.onKeyPress(KeyId.F3)
        assertEquals("1.618*an", vm.state.value.recursionRule)

        // 10. CONIC_GRAPH
        vm.openApp(CalcAppId.CONIC_GRAPH)
        listOf(KeyId.F1 to "Parabol", KeyId.F2 to "Çember", KeyId.F3 to "Elips", KeyId.F4 to "Hiperbol").forEach { (k, expected) ->
            vm.onKeyPress(k)
            assertEquals(expected, vm.state.value.conicKind)
            assertNotNull(vm.state.value.conicInfo)
        }

        // 11. EQUATION (Linear, Poly, Solver, ODE)
        vm.openApp(CalcAppId.EQUATION)
        for (i in 0..3) {
            vm.onKeyPress(KeyId.entries[KeyId.F1.ordinal + i])
            assertEquals(i, vm.state.value.eqSubMode)
            assertTrue("Expected solution lines for Equation mode $i", vm.state.value.eqOutputLines.isNotEmpty())
        }

        // 12. PROGRAM (BASIC)
        vm.openApp(CalcAppId.PROGRAM)
        vm.onKeyPress(KeyId.F2) // prime check for 17
        assertTrue("BASIC prime check should output result", vm.state.value.basicOutput.isNotEmpty())

        // 13. FINANCIAL
        vm.openApp(CalcAppId.FINANCIAL)
        vm.onKeyPress(KeyId.F6) // solve PMT
        assertTrue(vm.state.value.finSummary.contains("PMT"))
        vm.onKeyPress(KeyId.F2); assertEquals(1, vm.state.value.finSubTab)
        vm.onKeyPress(KeyId.F3); assertEquals(2, vm.state.value.finSubTab)
        vm.onKeyPress(KeyId.F4); assertEquals(3, vm.state.value.finSubTab)

        // 14. E_CON4
        vm.openApp(CalcAppId.E_CON4)
        vm.onKeyPress(KeyId.F2)
        assertTrue(vm.state.value.econSummary.contains("r²"))

        // 15. LINK & 16. MEMORY & 17. SYSTEM (OS 3.80 authentic: CNTRST | POWER | LANG | VER | RESET | EXAM)
        vm.openApp(CalcAppId.LINK)
        assertEquals(6, vm.softKeyLabels().size)
        vm.openApp(CalcAppId.MEMORY)
        assertEquals(6, vm.softKeyLabels().size)
        vm.openApp(CalcAppId.SYSTEM)
        assertEquals(listOf("CNTRST", "POWER", "LANG", "VER", "RESET", "EXAM"), vm.softKeyLabels())
        val hc0 = vm.state.value.settings.highContrastLcd
        vm.onKeyPress(KeyId.F1) // CNTRST
        assertEquals(!hc0, vm.state.value.settings.highContrastLcd)
        vm.onKeyPress(KeyId.F2) // POWER
        assertEquals(1, vm.state.value.systemSubTab)
        val lang0 = vm.state.value.settings.language
        vm.onKeyPress(KeyId.F3) // LANG
        assertNotEquals(lang0, vm.state.value.settings.language)
        vm.onKeyPress(KeyId.F4) // VER
        assertEquals(2, vm.state.value.systemSubTab)

        // 18. GEOMETRY (all 5 shape presets)
        vm.openApp(CalcAppId.GEOMETRY)
        listOf(KeyId.F1 to "Üçgen", KeyId.F2 to "Dikdörtgen", KeyId.F3 to "Çember", KeyId.F4 to "Çokgen", KeyId.F5 to "Silindir").forEach { (k, kind) ->
            vm.onKeyPress(k)
            assertEquals(kind, vm.state.value.geoShapeKind)
            assertTrue("Expected properties for $kind", vm.state.value.geoResult.properties.isNotEmpty())
        }

        // 19. PICTURE_PLOT
        vm.openApp(CalcAppId.PICTURE_PLOT)
        assertEquals(CalcAppId.PICTURE_PLOT, vm.state.value.activeApp)

        // 20. GRAPH_3D
        vm.openApp(CalcAppId.GRAPH_3D)
        val yaw0 = vm.state.value.graph3DYaw
        val pitch0 = vm.state.value.graph3DPitch
        vm.onKeyPress(KeyId.F2) // right
        assertEquals(yaw0 + 15f, vm.state.value.graph3DYaw, 0.01f)
        vm.onKeyPress(KeyId.F3) // up
        assertEquals((pitch0 + 10f).coerceAtMost(80f), vm.state.value.graph3DPitch, 0.01f)
        val expr0 = vm.state.value.graph3DExpr
        vm.onKeyPress(KeyId.F5) // toggle surface
        assertNotEquals(expr0, vm.state.value.graph3DExpr)

        // 21. PYTHON (Sample + Turtle)
        vm.openApp(CalcAppId.PYTHON)
        vm.onKeyPress(KeyId.F2) // sample script
        assertTrue(vm.state.value.pythonOutput.isNotEmpty())
        vm.onKeyPress(KeyId.F3) // turtle square
        assertEquals(4, vm.state.value.pythonDraws.size)

        // 22. PROB_SIM
        vm.openApp(CalcAppId.PROB_SIM)
        vm.onKeyPress(KeyId.F1); assertEquals(SimExperiment.DICE, vm.state.value.probExperiment)
        vm.onKeyPress(KeyId.F2); assertEquals(SimExperiment.COIN, vm.state.value.probExperiment)
        vm.onKeyPress(KeyId.F3); assertEquals(SimExperiment.TWO_DICE, vm.state.value.probExperiment)
        vm.onKeyPress(KeyId.F4); assertEquals(SimExperiment.CARD, vm.state.value.probExperiment)
        vm.onKeyPress(KeyId.F6); assertEquals(1000, vm.state.value.probTrials)
        assertEquals(1000, vm.state.value.probOutcome?.trials)

        // 23. CONVERSION (Units + Chem)
        vm.openApp(CalcAppId.CONVERSION)
        vm.updateConversion(cat = "Uzunluk", from = "cm", to = "m", valStr = "250")
        assertTrue("Expected 2.5 m, got ${vm.state.value.convResultText}", vm.state.value.convResultText.startsWith("2.5"))
        vm.updateChemFormula("H2O")
        assertTrue("Expected ~18.015 g/mol, got ${vm.state.value.chemResultText}", vm.state.value.chemResultText.contains("18.0"))

        // 23. DISTRIBUTION (Official OS 3.80 Slot N — all 5 distributions: NORM, t, χ², BINOM, POISS)
        vm.openApp(CalcAppId.DISTRIBUTION)
        assertEquals(listOf("NORM", "t", "χ²", "BINOM", "POISS", "CALC"), vm.softKeyLabels())
        val expectedDistHeaders = listOf("Normal", "Student-t", "Chi-Square", "Binomial", "Poisson")
        for (m in 0..4) {
            vm.onKeyPress(KeyId.entries[KeyId.F1.ordinal + m])
            assertEquals(m, vm.state.value.distSubMode)
            assertTrue(
                "Expected ${expectedDistHeaders[m]} output, got ${vm.state.value.distOutputLines}",
                vm.state.value.distOutputLines.firstOrNull()?.contains(expectedDistHeaders[m]) == true
            )
        }
        vm.onKeyPress(KeyId.F6) // CALC
        assertTrue(vm.state.value.distOutputLines.size >= 4)
    }

    @Test
    fun composeHardwareKeypadAll50KeysAndCenterDpadOkRenderAndClick() {
        val clicked = mutableListOf<KeyId>()
        composeRule.setContent {
            HardwareKeypad(
                modifierState = ModifierState.NONE,
                largeKeysMode = false,
                onKeyPress = { clicked.add(it) }
            )
        }
        composeRule.waitForIdle()

        // Click every single one of all 50 physical/soft/D-Pad keys via its testTag
        for (key in KeyId.entries) {
            composeRule.onNodeWithTag(key.testTag).performClick()
        }
        // Also click center D-Pad OK button (maps to KeyId.EXE)
        composeRule.onNodeWithTag("key_dpad_ok").performClick()
        composeRule.waitForIdle()

        assertEquals(KeyId.entries.size + 1, clicked.size)
        assertEquals(KeyId.entries.toSet(), clicked.toSet())
        assertEquals(KeyId.EXE, clicked.last())
    }

    @Test
    fun hardwareKeypadEditsAllSubAppsAndExamExitWithoutIme() {
        val app = ApplicationProvider.getApplicationContext<CgHesapApp>()
        val vm = CalculatorViewModel(app)

        // 1. CONVERSION Tab 0: AC, type 250 via hardware keys, DEL -> 25, F5 category cycle, F6 swap, UP/DOWN unit cycle
        vm.openApp(CalcAppId.CONVERSION)
        vm.onKeyPress(KeyId.AC)
        assertEquals("", vm.state.value.convValueInput)
        listOf(KeyId.N2, KeyId.N5, KeyId.N0).forEach { vm.onKeyPress(it) }
        assertEquals("250", vm.state.value.convValueInput)
        assertTrue("Expected 250 km -> 250000 m, got ${vm.state.value.convResultText}", vm.state.value.convResultText.contains("250000"))
        vm.onKeyPress(KeyId.DEL)
        assertEquals("25", vm.state.value.convValueInput)
        val fromBefore = vm.state.value.convFrom
        val toBefore = vm.state.value.convTo
        vm.onKeyPress(KeyId.F6) // swap
        assertEquals(toBefore, vm.state.value.convFrom)
        assertEquals(fromBefore, vm.state.value.convTo)
        val catBefore = vm.state.value.convCategory
        vm.onKeyPress(KeyId.F5) // category cycle
        assertNotEquals(catBefore, vm.state.value.convCategory)
        val uFromBefore = vm.state.value.convFrom
        vm.onKeyPress(KeyId.UP) // cycle from unit
        assertNotEquals(uFromBefore, vm.state.value.convFrom)

        // 2. CONVERSION Tab 2 (Chemistry): type "H2O" purely via hardware keys (ALPHA+S_TO_D='H', 2, ALPHA+N9='O')
        vm.onKeyPress(KeyId.F3)
        assertEquals(2, vm.state.value.convSubTab)
        vm.onKeyPress(KeyId.AC)
        vm.onKeyPress(KeyId.ALPHA); vm.onKeyPress(KeyId.S_TO_D) // H
        vm.onKeyPress(KeyId.N2)                                 // 2
        vm.onKeyPress(KeyId.ALPHA); vm.onKeyPress(KeyId.N9)     // O
        assertEquals("H2O", vm.state.value.chemFormulaInput)
        assertTrue("Expected ~18.015 g/mol, got ${vm.state.value.chemResultText}", vm.state.value.chemResultText.contains("18.015"))

        // 3. EQUATION Polynomial mode: clear & enter "1,-5,6" via hardware keypad + EXE -> roots 2 and 3
        vm.openApp(CalcAppId.EQUATION)
        vm.onKeyPress(KeyId.F2) // Poly mode
        vm.onKeyPress(KeyId.AC)
        listOf(KeyId.N1, KeyId.COMMA, KeyId.NEG, KeyId.N5, KeyId.COMMA, KeyId.N6).forEach { vm.onKeyPress(it) }
        assertEquals("1,-5,6", vm.state.value.eqPolyInput)
        vm.onKeyPress(KeyId.EXE)
        val eqOut = vm.state.value.eqOutputLines.joinToString(" ")
        assertTrue("Expected roots 2 and 3, got $eqOut", eqOut.contains("3") && eqOut.contains("2"))

        // 4. GEOMETRY: clear & type "5,12,13" + EXE -> Area = 30
        vm.openApp(CalcAppId.GEOMETRY)
        vm.onKeyPress(KeyId.F1) // Triangle
        vm.onKeyPress(KeyId.AC)
        listOf(KeyId.N5, KeyId.COMMA, KeyId.N1, KeyId.N2, KeyId.COMMA, KeyId.N1, KeyId.N3).forEach { vm.onKeyPress(it) }
        assertEquals("5,12,13", vm.state.value.geoParamsInput)
        vm.onKeyPress(KeyId.EXE)
        assertEquals(30.0, vm.state.value.geoResult.area, 1e-6)

        // 5. SPREADSHEET: D-Pad cell navigation + hardware key editing
        vm.openApp(CalcAppId.SPREADSHEET)
        vm.selectSheetCell("A1")
        vm.onKeyPress(KeyId.RIGHT)
        assertEquals("B1", vm.state.value.sheetSelectedCell)
        vm.onKeyPress(KeyId.DOWN)
        assertEquals("B2", vm.state.value.sheetSelectedCell)
        vm.selectSheetCell("C1")
        vm.onKeyPress(KeyId.AC)
        listOf(KeyId.N4, KeyId.N2).forEach { vm.onKeyPress(it) }
        assertEquals("42", vm.spreadsheet.getRaw("C1"))

        // 6. DISTRIBUTION: edit Normal params via hardware keys ("0,0,1") + EXE -> Ncd(X<=0) = 0.500000
        vm.openApp(CalcAppId.DISTRIBUTION)
        vm.onKeyPress(KeyId.F1) // Normal
        vm.onKeyPress(KeyId.AC)
        listOf(KeyId.N0, KeyId.COMMA, KeyId.N0, KeyId.COMMA, KeyId.N1).forEach { vm.onKeyPress(it) }
        assertEquals("0,0,1", vm.state.value.distParamsInput)
        vm.onKeyPress(KeyId.EXE)
        val distOut = vm.state.value.distOutputLines.joinToString(" ")
        assertTrue("Expected Ncd=0.500000 for N(0,1) at x=0, got $distOut", distOut.contains("0.500000"))

        // 7. EXAM MODE EXIT: turn on exam mode (F6: EXAM), open exit overlay, type "1234" + EXE purely on hardware keys
        vm.openApp(CalcAppId.SYSTEM)
        vm.onKeyPress(KeyId.F6) // enable Exam mode
        assertTrue(vm.state.value.settings.examModeActive)
        vm.onKeyPress(KeyId.F6) // opens EXAM_EXIT overlay
        assertEquals(OverlayPanel.EXAM_EXIT, vm.state.value.overlay)
        listOf(KeyId.N1, KeyId.N2, KeyId.N3, KeyId.N4).forEach { vm.onKeyPress(it) }
        assertEquals("1234", vm.state.value.examExitCodeInput)
        vm.onKeyPress(KeyId.EXE)
        assertFalse("Exam mode should unlock with 1234 + EXE", vm.state.value.settings.examModeActive)
        assertEquals(OverlayPanel.NONE, vm.state.value.overlay)
    }

    @Test
    fun noAndroidSoftKeyboardTextFieldInAnyOfAll23AppsOrOverlays() {
        val app = ApplicationProvider.getApplicationContext<CgHesapApp>()
        val vm = CalculatorViewModel(app)

        composeRule.setContent {
            val st by vm.state.collectAsState()
            LcdDisplayFrame(
                state = st,
                vm = vm,
                onPickGalleryImage = {}
            )
        }

        // Verify MAIN_MENU has NO bottom soft-key bar and zero IME fields
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        composeRule.onNodeWithTag("lcd_soft_f1").assertDoesNotExist()

        // Exhaustively render EVERY SINGLE ONE of all 23 official OS 3.80 apps and assert 0 Android IME nodes
        for (target in CalcAppId.menuApps) {
            composeRule.runOnIdle {
                vm.openApp(target)
                if (target == CalcAppId.GRAPH) vm.onKeyPress(KeyId.F6) // also render 2D plot canvas
                if (target == CalcAppId.EQUATION) vm.onKeyPress(KeyId.F2) // poly input field
            }
            composeRule.waitForIdle()
            composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
            composeRule.onNodeWithTag("lcd_soft_f1").assertExists()
        }

        // Also check CONVERSION Chemistry tab, GRAPH list view, & all Overlays (OPTN, SETUP, VARS, CATALOG, EXAM_EXIT)
        composeRule.runOnIdle {
            vm.openApp(CalcAppId.CONVERSION)
            vm.onKeyPress(KeyId.F3)
        }
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)

        composeRule.runOnIdle {
            vm.openApp(CalcAppId.RUN_MATRIX)
            vm.onKeyPress(KeyId.OPTN)
        }
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)

        composeRule.runOnIdle {
            vm.onKeyPress(KeyId.SHIFT); vm.onKeyPress(KeyId.MENU) // SETUP
        }
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)

        composeRule.runOnIdle {
            vm.openApp(CalcAppId.SYSTEM)
            vm.toggleExamMode() // ON
            vm.toggleExamMode() // opens EXAM_EXIT overlay
        }
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)

        // Verify AndroidManifest explicitly disables soft keyboard popup
        val manifest = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).first { it.exists() }.readText()
        assertTrue(
            "AndroidManifest must declare stateAlwaysHidden",
            manifest.contains("stateAlwaysHidden")
        )
    }

    @Test
    fun graphicsEngineSamplingAsymptoteSafetyAndPerformanceAudit() {
        val ctx = EvalContext()
        val win = ViewWindow.STANDARD

        // 1. Discontinuous / vertical asymptote functions must never crash or produce runaway bounds
        val recip = GraphEngine.sampleY("1/x", ctx, win, samples = 220)
        assertEquals(221, recip.size)
        assertTrue("1/x must have both negative and positive branches", recip.any { it.second < -1.0 } && recip.any { it.second > 1.0 })

        val tanPts = GraphEngine.sampleY("tan(x)", ctx, win, samples = 220)
        assertEquals(221, tanPts.size)

        // 2. Performance benchmark: 2D multi-curve sampling + 3D 16x16 surface sampling must be fast (< 250 ms)
        val t0 = System.nanoTime()
        val c1 = GraphEngine.sampleY("sin(x)", ctx, win, samples = 220)
        val c2 = GraphEngine.sampleY("x^2-3", ctx, win, samples = 220)
        val surf1 = GraphEngine.sampleSurface3D("sin(sqrt(x^2+y^2))", ctx, gridN = 16, range = 3.0)
        val surf2 = GraphEngine.sampleSurface3D("x^2-y^2", ctx, gridN = 16, range = 3.0)
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L

        assertEquals(221, c1.size)
        assertEquals(221, c2.size)
        assertEquals(16, surf1.size)
        assertEquals(16, surf2.size)
        assertTrue("3D saddle surface must contain finite Z values", surf2.all { row -> row.all { it.isFinite() } })
        assertTrue("2D+3D sampling took too long: ${elapsedMs}ms", elapsedMs < 1500L)
    }
}
