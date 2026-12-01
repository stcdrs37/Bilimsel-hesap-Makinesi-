package com.example.cghesap.ui.lcd

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cghesap.engine.base.BaseAndLogicEngine
import com.example.cghesap.engine.core.*
import com.example.cghesap.engine.datetime.DateTimeEngine
import com.example.cghesap.engine.finance.FinanceEngine
import com.example.cghesap.engine.graph.GraphEngine
import com.example.cghesap.engine.units.UnitsAndConstants
import com.example.cghesap.ui.CalculatorUiState
import com.example.cghesap.ui.CalculatorViewModel
import com.example.cghesap.ui.OverlayPanel
import com.example.cghesap.ui.screens.CalcAppId
import com.example.cghesap.ui.theme.CgPalette
import java.time.LocalDate

/**
 * Full LCD Screen Frame (384x216 logical 16:9 display) hosting all 23 official OS 3.80 applications,
 * authentic top Status Bar, bottom F1..F6 Soft Key Bar (hidden on Main Menu), and overlays/dialogs.
 */
@Composable
fun LcdDisplayFrame(
    state: CalculatorUiState,
    vm: CalculatorViewModel,
    onPickGalleryImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (state.settings.highContrastLcd) CgPalette.LcdBgHighContrast else CgPalette.LcdBg
    val borderCol = if (state.settings.examModeActive) CgPalette.ExamBorder else CgPalette.BezelInner

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(6.dp))
            .background(borderCol)
            .padding(if (state.settings.examModeActive) 3.dp else 2.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .testTag("lcd_display")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            LcdStatusBar(state)

            if (state.warningBanner != null) {
                Text(
                    text = state.warningBanner,
                    color = CgPalette.LcdWarningText,
                    fontSize = 8.5.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.fillMaxWidth().background(CgPalette.LcdWarningBg).padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
            ) {
                when (state.activeApp) {
                    CalcAppId.MAIN_MENU -> MainMenuLcdGrid(
                        selectedIndex = state.menuSelectionIndex,
                        examActive = state.settings.examModeActive,
                        onSelectApp = { vm.openApp(it) }
                    )
                    CalcAppId.RUN_MATRIX -> RunMatrixLcdBody(state, vm)
                    CalcAppId.STATISTICS -> StatisticsLcdBody(state, vm)
                    CalcAppId.E_ACTIVITY -> EActivityLcdBody(state, vm)
                    CalcAppId.SPREADSHEET -> SpreadsheetLcdBody(state, vm)
                    CalcAppId.GRAPH -> GraphLcdBody(state, vm)
                    CalcAppId.DYNAMIC_GRAPH -> DynamicGraphLcdBody(state, vm)
                    CalcAppId.TABLE -> TableLcdBody(state, vm)
                    CalcAppId.RECURSION -> RecursionLcdBody(state, vm)
                    CalcAppId.CONIC_GRAPH -> ConicLcdBody(state)
                    CalcAppId.EQUATION -> EquationLcdBody(state, vm)
                    CalcAppId.PROGRAM -> ProgramBasicLcdBody(state, vm)
                    CalcAppId.FINANCIAL -> FinancialLcdBody(state, vm)
                    CalcAppId.E_CON4 -> Econ4LcdBody(state)
                    CalcAppId.LINK -> LinkLcdBody(state)
                    CalcAppId.MEMORY -> MemoryLcdBody(state, vm)
                    CalcAppId.SYSTEM -> SystemLcdBody(state, vm)
                    CalcAppId.GEOMETRY -> GeometryLcdBody(state, vm)
                    CalcAppId.PICTURE_PLOT -> PicturePlotLcdBody(state, onPickGalleryImage)
                    CalcAppId.GRAPH_3D -> Surface3DLcdCanvas(
                        expr = state.graph3DExpr,
                        ctx = vm.evalContext,
                        yawDeg = state.graph3DYaw,
                        pitchDeg = state.graph3DPitch,
                        onRotate = { dy, dp -> vm.rotateGraph3D(dy, dp) }
                    )
                    CalcAppId.PYTHON -> PythonLcdBody(state, vm)
                    CalcAppId.PROB_SIM -> ProbSimLcdBody(state)
                    CalcAppId.CONVERSION -> ConversionLcdBody(state, vm)
                    CalcAppId.DISTRIBUTION -> DistributionLcdBody(state, vm)
                }

                // Toast banner inside LCD
                if (state.statusToast != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xDD1E293B))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(state.statusToast, color = Color.White, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                // Overlays: SET UP, OPTN, VARS, CATALOG, EXAM_EXIT
                if (state.overlay != OverlayPanel.NONE) {
                    LcdOverlayContent(state, vm)
                }

                // Error dialog (fx-CG50 box style)
                if (state.errorDialog != null) {
                    val err = state.errorDialog
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color(0x66000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White)
                                .border(1.5.dp, CgPalette.LcdErrorHeader, RoundedCornerShape(4.dp))
                                .padding(6.dp)
                        ) {
                            Text(err.type.title, color = CgPalette.LcdErrorHeader, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                            Text(err.detail, color = CgPalette.LcdText, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            Text(err.type.suggestionTr, color = Color(0xFF475569), fontSize = 8.sp)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LcdMiniAction("[Git/İptal]") { vm.handleBack() }
                            }
                        }
                    }
                }
            }

            // Authentic OS 3.80: Main Menu has no bottom F1..F6 soft-key bar unless an overlay is open
            if (state.activeApp != CalcAppId.MAIN_MENU || state.overlay != OverlayPanel.NONE) {
                LcdSoftKeyBar(
                    labels = vm.softKeyLabels(),
                    activeIndex = when {
                        state.overlay == OverlayPanel.OPTN -> state.optnCategoryIndex
                        state.activeApp == CalcAppId.DISTRIBUTION -> state.distSubMode
                        else -> -1
                    },
                    onSoftKeyTap = { idx -> vm.handleSoftKey(idx) }
                )
            }
        }
    }
}

@Composable
private fun LcdMiniAction(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF1D4ED8))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(label, color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun RunMatrixLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 2.dp)) {
        // Live Base-N simultaneous strip when BaseMode != DEC
        if (state.settings.baseMode != BaseMode.DEC) {
            val snap = BaseAndLogicEngine.snapshot(state.baseValue, state.baseWordSize)
            Row(
                modifier = Modifier.fillMaxWidth().background(Color(0xFFE0F2FE)).padding(horizontal = 4.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("DEC:${snap.decSigned}", fontSize = 8.sp, fontFamily = FontFamily.Monospace, color = CgPalette.LcdText)
                Text("HEX:${snap.hex.takeLast(8)}", fontSize = 8.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF1D4ED8))
                Text("BIN:${snap.bin.takeLast(12)}", fontSize = 8.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF15803D))
                Text("OCT:${snap.oct}", fontSize = 8.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF7C3AED))
            }
        }

        // Scrollable output history
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) {
            items(state.runLines.reversed()) { line ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.setInputTextDirect(line.expr) }
                        .padding(vertical = 1.5.dp)
                ) {
                    Text(
                        text = line.expr,
                        color = Color(0xFF334155),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    val shown = if (line.showExact && line.resultExact != null) line.resultExact else line.resultDecimal
                    Text(
                        text = shown,
                        color = CgPalette.LcdText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Active Input Editor with blinking/block cursor
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .border(0.8.dp, Color(0xFF94A3B8), RoundedCornerShape(2.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val pos = state.cursorPos.coerceIn(0, state.inputText.length)
            val before = state.inputText.substring(0, pos)
            val after = state.inputText.substring(pos)
            val cursorChar = if (state.insertMode) "│" else "█"
            Text(
                text = "$before$cursorChar$after",
                color = Color(0xFF0F172A),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f).testTag("run_matrix_input")
            )
        }
    }
}

@Composable
private fun GraphLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    if (state.graphShowingPlot) {
        Graph2DLcdCanvas(
            functions = state.graphFunctions,
            ctx = vm.evalContext,
            win = state.viewWindow,
            showGrid = state.settings.showGrid,
            showAxes = state.settings.showAxes,
            colorBlind = state.settings.colorBlindPalette,
            traceActive = state.traceActive,
            traceX = state.traceX,
            gSolve = state.gSolveResult
        )
    } else {
        Column(modifier = Modifier.fillMaxSize().background(Color.White).padding(horizontal = 4.dp, vertical = 2.dp).verticalScroll(rememberScrollState())) {
            Text(
                text = "Graph Func :Y=",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF0F172A),
                modifier = Modifier.padding(bottom = 2.dp)
            )
            state.graphFunctions.forEachIndexed { idx, fn ->
                val sel = idx == state.graphSelectedIdx
                val fnColor = CgPalette.graphColor(fn.colorIndex, state.settings.colorBlindPalette)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("graph_fn_row_${fn.id}")
                        .background(if (sel) Color(0xFF1D56C8) else Color.Transparent)
                        .clickable { vm.selectGraphFunction(idx) }
                        .padding(horizontal = 4.dp, vertical = 2.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Y${fn.id}",
                            color = if (sel) Color.White else fnColor,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .background(if (fn.enabled) (if (sel) Color.White else Color(0xFF0F172A)) else Color.Transparent)
                                .padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = "=",
                                color = if (fn.enabled) (if (sel) Color(0xFF1D56C8) else Color.White) else (if (sel) Color.White else Color(0xFF64748B)),
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = fn.expr,
                            color = if (sel) Color.White else Color(0xFF0F172A),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = if (fn.enabled && fn.expr.isNotBlank()) "[—]" else "[ ]",
                        color = if (sel) Color(0xFFFDE047) else fnColor,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            if (state.inputText.isNotEmpty()) {
                Text(
                    text = "Y${state.graphSelectedIdx + 1}= ${state.inputText}│",
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1D4ED8),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun DynamicGraphLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Dyna: Y=${state.dynaExpr}  [A = ${NumberFormatter.formatDoubleShort(state.dynaParamA)}] ${if (state.dynaPlaying) "▶" else "⏸"}",
            fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Color(0xFFEA580C),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
        val expanded = state.dynaExpr.replace("A", "(${state.dynaParamA})")
        Graph2DLcdCanvas(
            functions = listOf(com.example.cghesap.engine.graph.GraphFunction(1, expanded, enabled = true, colorIndex = 3)),
            ctx = vm.evalContext, win = state.viewWindow,
            showGrid = true, showAxes = true, colorBlind = state.settings.colorBlindPalette,
            traceActive = false, traceX = 0.0, gSolve = null,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TableLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    val exprs = state.graphFunctions.filter { it.enabled && it.expr.isNotBlank() }.map { it.expr }.ifEmpty { listOf("x^2") }
    val rows = remember(exprs, state.tableStart, state.tableEnd, state.tableStep) {
        GraphEngine.buildTable(exprs, vm.evalContext, state.tableStart, state.tableEnd, state.tableStep)
    }
    Column(modifier = Modifier.fillMaxSize().padding(3.dp)) {
        Text("X       | Y1 (${exprs.first()})", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color(0xFF1D4ED8))
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(rows) { (x, ys) ->
                Text(
                    text = "${NumberFormatter.formatDoubleShort(x).padEnd(8)}| ${ys.joinToString(" | ") { NumberFormatter.formatDoubleShort(it) }}",
                    fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, color = CgPalette.LcdText
                )
            }
        }
    }
}

@Composable
private fun RecursionLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    val seq = remember(state.recursionRule, state.recursionA0) {
        runCatching { GraphEngine.buildRecursion(state.recursionRule, state.recursionA0, 1, 10, vm.evalContext) }.getOrDefault(emptyList())
    }
    Column(modifier = Modifier.fillMaxSize().padding(4.dp)) {
        Text("aₙ₊₁ = ${state.recursionRule}  (a₁=${NumberFormatter.formatDoubleShort(state.recursionA0)})", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color(0xFF7C3AED))
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(seq) { (n, v) ->
                Text("n=$n   aₙ = ${NumberFormatter.formatDoubleShort(v)}", fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, color = CgPalette.LcdText)
            }
        }
    }
}

@Composable
private fun ConicLcdBody(state: CalculatorUiState) {
    val c = state.conicInfo
    Column(modifier = Modifier.fillMaxSize().padding(5.dp).verticalScroll(rememberScrollState())) {
        Text("Konik: ${state.conicKind}", fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color(0xFFD97706))
        if (c != null) {
            Text("Merkez: (${NumberFormatter.formatDoubleShort(c.center.first)}, ${NumberFormatter.formatDoubleShort(c.center.second)})", fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
            Text("Odaklar: ${c.foci.joinToString { "(${NumberFormatter.formatDoubleShort(it.first)}, ${NumberFormatter.formatDoubleShort(it.second)})" }}", fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
            Text("Eksantrisite e = ${NumberFormatter.formatDoubleShort(c.eccentricity)}", fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
            Text(c.extra, fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF1D4ED8))
        }
    }
}

@Composable
private fun StatisticsLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    Column(modifier = Modifier.fillMaxSize().padding(4.dp).verticalScroll(rememberScrollState())) {
        when (state.statSubTab) {
            0 -> {
                Text("List 1: ${state.statList1.joinToString(", ") { NumberFormatter.formatDoubleShort(it) }}", fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                Text("List 2: ${state.statList2.joinToString(", ") { NumberFormatter.formatDoubleShort(it) }}", fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                Text("F2: 1-Var Hesap  |  F3: Regresyon  |  F4: Dağılım/Test", fontSize = 8.5.sp, color = Color(0xFF1D4ED8))
            }
            1 -> {
                val s = state.statOneVar
                if (s != null) {
                    Text("1-Variable İstatistik (n=${s.n})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669), fontFamily = FontFamily.Monospace)
                    Text("x̄=${NumberFormatter.formatDoubleShort(s.mean)}  Med=${NumberFormatter.formatDoubleShort(s.median)}  Σx=${NumberFormatter.formatDoubleShort(s.sumX)}", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    Text("sx=${NumberFormatter.formatDoubleShort(s.sx)}  σx=${NumberFormatter.formatDoubleShort(s.sigmaX)}  IQR=${NumberFormatter.formatDoubleShort(s.iqr)}", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    Text("Min=${NumberFormatter.formatDoubleShort(s.min)} Q1=${NumberFormatter.formatDoubleShort(s.q1)} Q3=${NumberFormatter.formatDoubleShort(s.q3)} Max=${NumberFormatter.formatDoubleShort(s.max)}", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }
            }
            2 -> {
                val r = state.statRegResult
                if (r != null) {
                    Text("Regresyon: ${r.type.label}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669), fontFamily = FontFamily.Monospace)
                    Text(r.formulaText, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text("r = ${"%.5f".format(r.r)}   r² = ${"%.5f".format(r.r2)}", fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                }
            }
            else -> {
                val t = runCatching { com.example.cghesap.engine.stats.StatsEngine.oneSampleTTest(state.statList1, 20.0) }.getOrNull()
                val nc = com.example.cghesap.engine.stats.StatsEngine.normalCdfRange(-1.96, 1.96)
                Text("normCDF(-1.96, 1.96, 0, 1) = ${"%.5f".format(nc)}", fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                if (t != null) {
                    Text("${t.testName}: t=${"%.3f".format(t.statistic)}, p=${"%.4f".format(t.pValue)}", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    Text("Karar: ${t.decision}  GA:[${"%.2f".format(t.ciLow)}, ${"%.2f".format(t.ciHigh)}]", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF1D4ED8))
                }
            }
        }
    }
}

@Composable
private fun EquationLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    Column(modifier = Modifier.fillMaxSize().padding(4.dp).verticalScroll(rememberScrollState())) {
        val titles = listOf("Doğrusal Sistem", "Polinom (Katsayılar)", "Genel Solver (f(x)=0)", "Diferansiyel Denklem (RK4)")
        Text(titles.getOrElse(state.eqSubMode) { "" }, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0D9488), fontFamily = FontFamily.Monospace)
        if (state.eqSubMode == 1) {
            LcdHardwareField("Katsayılar:", state.eqPolyInput, testTag = "eq_poly_field") { vm.clearActiveField() }
        } else if (state.eqSubMode == 2) {
            LcdHardwareField("Denklem:", state.eqSolverInput, testTag = "eq_solver_field") { vm.clearActiveField() }
        }
        state.eqOutputLines.forEach { l ->
            Text(l, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, color = CgPalette.LcdText)
        }
    }
}

@Composable
private fun ProgramBasicLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    Column(modifier = Modifier.fillMaxSize().padding(4.dp).verticalScroll(rememberScrollState())) {
        LcdHardwareField("Girdi (?→N):", state.basicInputArg, testTag = "basic_arg_field") { vm.clearActiveField() }
        Text(state.basicCode.lines().take(4).joinToString("\n"), fontSize = 8.5.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF475569))
        Text("Çıktı: ${state.basicOutput.joinToString(" | ")}", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color(0xFF1D4ED8))
    }
}

@Composable
private fun PythonLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    Column(modifier = Modifier.fillMaxSize().padding(4.dp).verticalScroll(rememberScrollState())) {
        Text("MicroPython 3 (Çevrimdışı — Tuş Takımıyla Düzenle)", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCA8A04), fontFamily = FontFamily.Monospace)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp, max = 64.dp)
                .background(Color.White)
                .border(0.8.dp, Color(0xFF64748B), RoundedCornerShape(2.dp))
                .padding(3.dp)
                .testTag("python_code_field")
        ) {
            Text(
                text = "${state.pythonCode}│",
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace,
                color = CgPalette.LcdText,
                maxLines = 4
            )
        }
        Text(">>> ${state.pythonOutput.joinToString(", ")}", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color(0xFF15803D))
    }
}

@Composable
private fun EActivityLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    Column(modifier = Modifier.fillMaxSize().padding(4.dp).verticalScroll(rememberScrollState())) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp, max = 64.dp)
                .background(Color.White)
                .border(0.8.dp, Color(0xFF64748B), RoundedCornerShape(2.dp))
                .padding(3.dp)
                .testTag("eactivity_text_field")
        ) {
            Text(
                text = "${state.eActivityText}│",
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = CgPalette.LcdText,
                maxLines = 4
            )
        }
        state.eActivityRendered.forEach {
            Text(it, fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF0284C7))
        }
    }
}

@Composable
private fun SpreadsheetLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    val ver = state.sheetVersion
    Column(modifier = Modifier.fillMaxSize().padding(3.dp).verticalScroll(rememberScrollState())) {
        Text(
            text = "Spreadsheet (v$ver) | ${state.sheetSelectedCell}: ${vm.spreadsheet.getRaw(state.sheetSelectedCell)}│",
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.testTag("sheet_formula_bar")
        )
        for (r in 0..4) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (c in 0..3) {
                    val ref = vm.spreadsheet.cellRef(r, c)
                    val disp = vm.spreadsheet.getDisplay(ref)
                    val selected = ref == state.sheetSelectedCell
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (selected) CgPalette.LcdSelectionBg else Color.White)
                            .border(if (selected) 1.dp else 0.5.dp, if (selected) Color(0xFF1E3A8A) else Color(0xFFCBD5E1))
                            .clickable { vm.selectSheetCell(ref) }
                            .padding(2.dp)
                            .testTag("sheet_cell_$ref")
                    ) {
                        Text(
                            text = "$ref:$disp",
                            fontSize = 8.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (selected) Color.White else CgPalette.LcdText,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FinancialLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    Column(modifier = Modifier.fillMaxSize().padding(4.dp).verticalScroll(rememberScrollState())) {
        when (state.finSubTab) {
            0 -> {
                val p = state.tvm
                Text("TVM Bileşik Faiz / Kredi", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D), fontFamily = FontFamily.Monospace)
                Text("N=${p.n.toInt()}  I%=${p.iPercent}  PV=${p.pv.toInt()}  PMT=${"%.2f".format(p.pmt)}  FV=${p.fv.toInt()}", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text(state.finSummary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), fontFamily = FontFamily.Monospace)
            }
            1 -> {
                val rows = FinanceEngine.amortizationSchedule(state.tvm, maxRows = 4)
                Text("Amortisman (İlk 4 Taksit):", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                rows.forEach { r ->
                    Text("#${r.period}: Taksit=${"%.0f".format(r.payment)} Faiz=${"%.0f".format(r.interest)} Kalan=${"%.0f".format(r.balance)}", fontSize = 8.5.sp, fontFamily = FontFamily.Monospace)
                }
            }
            2 -> {
                val cfs = listOf(-10000.0, 3500.0, 4000.0, 4500.0)
                val npv = FinanceEngine.npv(10.0, cfs)
                val irr = FinanceEngine.irr(cfs)
                Text("Nakit Akışı CF: [-10000, 3500, 4000, 4500]", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("NPV(%10) = ${"%.2f".format(npv)}   IRR = ${"%.2f".format(irr)}%", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            else -> {
                val (k20, g20) = FinanceEngine.kdvAdd(1000.0, 20.0)
                val usd = FinanceEngine.convertCurrency(100.0, "USD", "TRY")
                Text("KDV %20 (1000 TL): Vergi=${"%.0f".format(k20)} Brüt=${"%.0f".format(g20)} TL", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("Çevrimdışı Kur: 100 USD ≈ ${"%.2f".format(usd)} TRY", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun Econ4LcdBody(state: CalculatorUiState) {
    Column(modifier = Modifier.fillMaxSize().padding(4.dp).verticalScroll(rememberScrollState())) {
        Text("E-CON4 Sensör CSV Analizi (Çevrimdışı)", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0369A1), fontFamily = FontFamily.Monospace)
        Text(state.econSummary, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Text(state.econCsvInput.replace("\n", " | "), fontSize = 8.5.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF475569))
    }
}

@Composable
private fun LinkLcdBody(state: CalculatorUiState) {
    Column(modifier = Modifier.fillMaxSize().padding(5.dp).verticalScroll(rememberScrollState())) {
        Text("LINK — Yedekleme & Dışa Aktarma", fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        Text("F1: .cgbackup JSON Yedeği Oluştur", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        Text("F2: LCD Ekranını PNG Kaydet", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        Text("Tüm veriler cihaz içi Room + DataStore'dadır (İnternet izni YOK).", fontSize = 8.5.sp, color = Color(0xFF15803D))
    }
}

@Composable
private fun MemoryLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    Column(modifier = Modifier.fillMaxSize().padding(4.dp).verticalScroll(rememberScrollState())) {
        Text(
            text = "Bellek (${if (state.memorySubTab == 0) "Değişkenler" else "Geçmiş"}) | ${state.historyEntries.size} kayıt",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        if (state.memorySubTab == 0) {
            val vars = vm.evalContext.variables.entries.take(10).joinToString("  ") { (k, v) ->
                "$k=${NumberFormatter.formatValue(v, state.settings).formattedPrimary}"
            }
            Text("Değişkenler: ${vars.ifEmpty { "(yok)" }}", fontSize = 8.5.sp, fontFamily = FontFamily.Monospace)
        } else {
            val recent = state.historyEntries.take(6)
            if (recent.isEmpty()) {
                Text("Kayıtlı işlem geçmişi yok.", fontSize = 8.5.sp, fontFamily = FontFamily.Monospace)
            } else {
                recent.forEach { h ->
                    Text("${h.expr} = ${h.resultText}", fontSize = 8.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                }
            }
        }
        Text("F1: Değişkenler | F2: Geçmiş | F3: Temizle", fontSize = 8.sp, color = Color(0xFF1D4ED8))
    }
}

@Composable
private fun SystemLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    val s = state.settings
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(5.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "System Manager",
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            color = Color(0xFF1D4ED8)
        )
        when (state.systemSubTab) {
            1 -> {
                Text("Power Properties", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text("Battery Level  : ${state.batteryPercent}%", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("Auto Power Off : 10 min", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("Backlight      : Normal", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
            2 -> {
                Text("Version Information", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text("OS Version     : 03.80.2200", fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                Text("Model          : CG-500 PRO", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("Mode           : 100% Offline", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF15803D))
            }
            else -> {
                Text("F1: Contrast   : ${if (s.highContrastLcd) "High" else "Normal"}", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("F2: Power      : ${state.batteryPercent}%", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("F3: Language   : ${if (s.language == "tr") "Türkçe" else "English"}", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("F4: Version    : OS 03.80", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("F5: Reset      : Factory Defaults", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text(
                    text = "F6: Exam Mode  : ${if (s.examModeActive) "ACTIVE" else "Off"}",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = if (s.examModeActive) Color(0xFF15803D) else CgPalette.LcdText
                )
                if (state.examLog.isNotEmpty()) {
                    Text("Log: ${state.examLog.lines().last()}", fontSize = 8.sp, color = Color(0xFF15803D), fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
private fun GeometryLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    Row(modifier = Modifier.fillMaxSize().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.weight(1.05f).fillMaxHeight().clipToBounds().border(0.7.dp, Color(0xFFCBD5E1))) {
            GeometryLcdCanvas(state.geoResult)
        }
        Column(modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
            Text(state.geoResult.subType, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE11D48), fontFamily = FontFamily.Monospace)
            LcdHardwareField("Ölçü:", state.geoParamsInput, testTag = "geo_params_field") { vm.clearActiveField() }
            state.geoResult.properties.forEach { (k, v) ->
                Text("$k: $v", fontSize = 8.5.sp, fontFamily = FontFamily.Monospace, color = CgPalette.LcdText)
            }
        }
    }
}

@Composable
private fun PicturePlotLcdBody(state: CalculatorUiState, onPickGallery: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("PICTURE PLOT — Resim Üzerine Grafik", fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color(0xFF0891B2))
        Spacer(Modifier.height(3.dp))
        Text(
            text = if (state.picturePlotUri != null) "Görsel seçildi ✓ (F2: ÇİZ | F3: TEMİZ)" else "F1 veya aşağıdaki tuşla fotoğraf seçin",
            fontSize = 8.5.sp,
            fontFamily = FontFamily.Monospace,
            color = if (state.picturePlotUri != null) Color(0xFF15803D) else Color(0xFF475569)
        )
        Spacer(Modifier.height(4.dp))
        LcdMiniAction("Fotoğraf Seç (Photo Picker)", onPickGallery)
    }
}

@Composable
private fun ProbSimLcdBody(state: CalculatorUiState) {
    val o = state.probOutcome
    Column(modifier = Modifier.fillMaxSize().padding(4.dp).verticalScroll(rememberScrollState())) {
        Text("Olasılık Simülasyonu: ${state.probExperiment.titleTr} (N=${state.probTrials})", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFBE123C), fontFamily = FontFamily.Monospace)
        if (o != null) {
            val top = o.frequencies.entries.sortedBy { it.key }.take(6)
            val maxF = top.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
            top.forEach { (k, cnt) ->
                val pct = cnt * 100.0 / o.trials
                val bar = "█".repeat((cnt * 12 / maxF).coerceAtLeast(1))
                Text("${k.padEnd(5)} $bar $cnt (${"%.1f".format(pct)}%)", fontSize = 8.5.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun ConversionLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    Column(
        modifier = Modifier.fillMaxSize().padding(4.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        when (state.convSubTab) {
            0 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LcdUnitChip("${state.convCategory} ▾", Color(0xFF047857), "conv_cat_chip") { vm.cycleConversionCategory() }
                    LcdUnitChip("${state.convFrom} ▾", Color(0xFF1D4ED8), "conv_from_chip") { vm.cycleConversionFrom() }
                    LcdUnitChip("⇄", Color(0xFF475569), "conv_swap_chip") { vm.swapConversionUnits() }
                    LcdUnitChip("${state.convTo} ▾", Color(0xFF1D4ED8), "conv_to_chip") { vm.cycleConversionTo() }
                }
                LcdHardwareField(
                    label = "${state.convFrom}→${state.convTo}:",
                    value = state.convValueInput,
                    testTag = "conv_value_field",
                    onClearTap = { vm.clearActiveField() }
                )
                Text(
                    text = "Sonuç: ${state.convResultText}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1D4ED8),
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.testTag("conv_result_text")
                )
                Text(
                    text = "Rakam tuşlarıyla yazın • ▲/▼ birim • F5 kategori • F6 ters",
                    fontSize = 7.5.sp,
                    color = Color(0xFF64748B),
                    fontFamily = FontFamily.Monospace
                )
            }
            1 -> {
                Text("CODATA 2022 Fiziksel Sabitler", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                UnitsAndConstants.constants.take(5).forEach { c ->
                    Text("${c.symbol} = ${c.value} ${c.unit} (${c.nameTr})", fontSize = 8.sp, fontFamily = FontFamily.Monospace)
                }
            }
            2 -> {
                Text("Mol Kütlesi Hesaplayıcı (ALPHA + Rakam)", fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                LcdHardwareField("Formül:", state.chemFormulaInput, testTag = "chem_formula_field") { vm.clearActiveField() }
                Text("M = ${state.chemResultText}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF047857), fontFamily = FontFamily.Monospace)
            }
            else -> {
                val today = LocalDate.now()
                val wd = DateTimeEngine.weekdayTr(today)
                val biz = DateTimeEngine.businessDaysBetween(today, today.plusDays(30))
                Text("Tarih: $today ($wd)", fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                Text("Artık yıl: ${if (DateTimeEngine.isLeapYear(today.year)) "Evet" else "Hayır"} | 30 günde iş günü: $biz", fontSize = 8.5.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun LcdUnitChip(label: String, bg: Color, tag: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .testTag(tag)
            .clip(RoundedCornerShape(3.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Text(label, color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1)
    }
}

@Composable
private fun DistributionLcdBody(state: CalculatorUiState, vm: CalculatorViewModel) {
    val titles = listOf(
        "Normal (x, μ, σ)",
        "Student-t (t, df)",
        "Chi-Square χ² (x, df)",
        "Binomial (k, n, p)",
        "Poisson (k, λ)"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(4.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "Distribution : ${titles.getOrElse(state.distSubMode) { "Normal" }}",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF2563EB),
            fontFamily = FontFamily.Monospace
        )
        LcdHardwareField("Params:", state.distParamsInput, testTag = "dist_params_field") { vm.clearActiveField() }
        state.distOutputLines.forEachIndexed { idx, line ->
            Text(
                text = line,
                fontSize = if (idx == 0) 9.sp else 9.5.sp,
                fontWeight = if (idx == 2) FontWeight.Bold else FontWeight.Normal,
                fontFamily = FontFamily.Monospace,
                color = if (idx == 2) Color(0xFF1D4ED8) else CgPalette.LcdText
            )
        }
    }
}

/**
 * Hardware-keypad-driven LCD input box (NEVER opens Android system soft keyboard / IME).
 */
@Composable
private fun LcdHardwareField(
    label: String,
    value: String,
    testTag: String,
    onClearTap: () -> Unit = {}
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(end = 4.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .testTag(testTag)
                .background(Color.White)
                .border(0.9.dp, Color(0xFF2563EB), RoundedCornerShape(2.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$value│",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = CgPalette.LcdText,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            if (value.isNotEmpty()) {
                Text(
                    text = "×",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    modifier = Modifier
                        .clickable(onClick = onClearTap)
                        .padding(start = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun LcdOverlayContent(state: CalculatorUiState, vm: CalculatorViewModel) {
    val s = state.settings
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF5F8FAFC))
            .padding(5.dp)
            .verticalScroll(rememberScrollState())
    ) {
        when (state.overlay) {
            OverlayPanel.SETUP -> {
                Text("SET UP (SHIFT+MENU)", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1D4ED8), fontFamily = FontFamily.Monospace)
                Text("Input/Output : ${s.inputMode.shortLabel} (F1:Math F2:Line)", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("Angle Unit   : ${s.angleUnit.shortLabel} (F3:Deg F4:Rad)", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("Display      : ${s.displayFormat.shortLabel} (F5:Norm F6:Fix)", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("Complex Mode : ${s.complexMode.shortLabel} | Base: ${s.baseMode.shortLabel}", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("Grid:${if (s.showGrid) "On" else "Off"} | ColorBlind:${if (s.colorBlindPalette) "On" else "Off"} | Sound:${if (s.soundEnabled) "On" else "Off"}", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 3.dp)) {
                    LcdMiniAction("RenkKör") { vm.updateSettings { it.copy(colorBlindPalette = !it.colorBlindPalette) } }
                    LcdMiniAction("Ses:${if (s.soundEnabled) "Açık" else "Kap"}") { vm.updateSettings { it.copy(soundEnabled = !it.soundEnabled) } }
                    LcdMiniAction("Kapat") { vm.handleBack() }
                }
            }
            OverlayPanel.OPTN -> {
                val cats = listOf("LIST", "MAT/VCT", "COMPLEX", "CALC", "STAT", "PROB")
                val itemsByCat = listOf(
                    listOf("Seq(", "mean(", "median(", "min(", "max("),
                    listOf("det(", "inv(", "trn(", "rref(", "dot(", "cross("),
                    listOf("i", "Conj(", "Arg(", "Re(", "Im("),
                    listOf("d/dx(", "∫(", "Σ(", "Π(", "lim("),
                    listOf("normCDF(", "normPDF(", "invNorm(", "tCDF("),
                    listOf("nPr(", "nCr(", "gcd(", "lcm(", "isPrime(")
                )
                Text("OPTN — ${cats.getOrElse(state.optnCategoryIndex) { "" }}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), fontFamily = FontFamily.Monospace)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                    itemsByCat.getOrElse(state.optnCategoryIndex) { emptyList() }.take(4).forEach { token ->
                        LcdMiniAction(token.take(12)) { vm.insertText(token); vm.handleBack() }
                    }
                }
            }
            OverlayPanel.VARS -> {
                Text("VARS — Sistem Değişkenleri", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), fontFamily = FontFamily.Monospace)
                val all = vm.evalContext.variables.entries.take(10).joinToString(" | ") { "${it.key}=${NumberFormatter.formatValue(it.value, s).formattedPrimary}" }
                Text(all, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
            OverlayPanel.CATALOG -> {
                Text("CATALOG — Fonksiyon Kataloğu", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8), fontFamily = FontFamily.Monospace)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                    listOf("Abs(", "det(", "d/dx(", "∫(", "nCr(", "normCDF(").forEach { fn ->
                        LcdMiniAction(fn) { vm.insertText(fn); vm.handleBack() }
                    }
                }
            }
            OverlayPanel.EXAM_EXIT -> {
                Text("Sınav Modundan Çıkış Kodu (Varsayılan: 1234)", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D))
                LcdHardwareField("Kod:", state.examExitCodeInput, testTag = "exam_exit_code_field") { vm.clearActiveField() }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LcdMiniAction("Onayla (EXE)") { vm.toggleExamMode(state.examExitCodeInput) }
                    LcdMiniAction("İptal") { vm.handleBack() }
                }
            }
            OverlayPanel.NONE -> {}
        }
    }
}
