package com.example.cghesap.ui

import android.app.Application
import android.os.BatteryManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cghesap.CgHesapApp
import com.example.cghesap.audio.BeepKind
import com.example.cghesap.engine.core.*
import com.example.cghesap.engine.finance.FinanceEngine
import com.example.cghesap.engine.graph.GraphEngine
import com.example.cghesap.engine.graph.ViewWindow
import com.example.cghesap.engine.prob.ProbSimEngine
import com.example.cghesap.engine.prob.SimExperiment
import com.example.cghesap.engine.program.BasicInterpreter
import com.example.cghesap.engine.python.MiniPythonInterpreter
import com.example.cghesap.engine.sheet.SpreadsheetEngine
import com.example.cghesap.engine.solver.SolverEngine
import com.example.cghesap.engine.stats.RegressionType
import com.example.cghesap.engine.stats.StatsEngine
import com.example.cghesap.engine.units.UnitsAndConstants
import com.example.cghesap.geometry.GeometryEngine
import com.example.cghesap.ui.keypad.KeyId
import com.example.cghesap.ui.keypad.ModifierState
import com.example.cghesap.ui.screens.CalcAppId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CalculatorViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CgHesapApp
    private val repo = app.repository
    private val settingsStore = app.settingsStore
    private val beep = app.beepPlayer

    val evalContext = EvalContext()
    val spreadsheet = SpreadsheetEngine(rows = 16, cols = 6).apply {
        setCell("A1", "10"); setCell("A2", "20"); setCell("A3", "30")
        setCell("B1", "=A1*2"); setCell("B2", "=SUM(A1:A3)"); setCell("B3", "=MEAN(A1:A3)")
    }

    private val _state = MutableStateFlow(CalculatorUiState())
    val state: StateFlow<CalculatorUiState> = _state.asStateFlow()

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private var historyNavIndex = -1
    private var dynaJob: Job? = null
    private var evalJob: Job? = null

    init {
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { s ->
                evalContext.settings = s
                _state.update { it.copy(settings = s) }
            }
        }
        viewModelScope.launch {
            settingsStore.examLogFlow.collect { log -> _state.update { it.copy(examLog = log) } }
        }
        viewModelScope.launch {
            repo.history.collect { list -> _state.update { it.copy(historyEntries = list) } }
        }
        refreshBattery()
        recomputeDefaultSubApps()
    }

    private fun refreshBattery() {
        val bm = app.getSystemService(Application.BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 92
        if (pct in 1..100) _state.update { it.copy(batteryPercent = pct) }
    }

    private fun recomputeDefaultSubApps() {
        val st = _state.value
        val oneVar = runCatching { StatsEngine.oneVar(st.statList1) }.getOrNull()
        val reg = runCatching { StatsEngine.regression(st.statList1, st.statList2, st.statRegType) }.getOrNull()
        val conic = GraphEngine.analyzeConic(st.conicKind, st.conicH, st.conicK, st.conicA, st.conicB)
        val prob = ProbSimEngine.run(st.probExperiment, st.probTrials, seed = 42L)
        _state.update {
            it.copy(statOneVar = oneVar, statRegResult = reg, conicInfo = conic, probOutcome = prob)
        }
        calculateDistribution(silent = true)
    }

    fun softKeyLabels(): List<String> {
        val s = _state.value
        if (s.overlay == OverlayPanel.OPTN) {
            return listOf("LIST", "MAT", "CPLX", "CALC", "STAT", "PROB")
        }
        if (s.overlay == OverlayPanel.SETUP) {
            return listOf("Math", "Line", "Deg", "Rad", "Norm", "Fix")
        }
        return when (s.activeApp) {
            CalcAppId.MAIN_MENU -> listOf("", "", "", "", "", "")
            CalcAppId.RUN_MATRIX -> if (s.runSoftKeyPage == 0) {
                listOf("JUMP", "DEL", "MAT", "MATH", "BASE", "▷")
            } else {
                listOf("d/dx", "∫dx", "Σ(", "log", "Abs", "◁")
            }
            CalcAppId.STATISTICS -> listOf("LIST", "1-VAR", "REG", "DIST", "TEST", "GRAF")
            CalcAppId.E_ACTIVITY -> listOf("HESAPLA", "EKLE", "KAYDET", "TEMİZLE", "", "")
            CalcAppId.SPREADSHEET -> listOf("DÜZEN", "SUM", "MEAN", "CSV", "YENİLE", "")
            CalcAppId.GRAPH -> when {
                s.graphShowingPlot && s.graphGSolvMenuOpen -> listOf("ROOT", "MAX", "MIN", "Y-ICPT", "ISCT", "∫dx")
                s.graphShowingPlot -> listOf("TRACE", "Z-IN", "Z-OUT", "G-SLV", "V-WIN", "G↔T")
                else -> listOf("SELECT", "DELETE", "TYPE", "V-WIN", "INIT", "DRAW")
            }
            CalcAppId.DYNAMIC_GRAPH -> listOf("OYNAT", "DUR", "A−", "A+", "SIFIR", "")
            CalcAppId.TABLE -> listOf("ARALIK", "GRAFİK", "+ADIM", "−ADIM", "", "")
            CalcAppId.RECURSION -> listOf("TABLO", "aₙ+1", "FİB", "SIFIR", "", "")
            CalcAppId.CONIC_GRAPH -> listOf("PARAB", "ÇEMB", "ELİPS", "HİPER", "ÇİZ", "")
            CalcAppId.EQUATION -> listOf("DOĞR", "POLİ", "SOLVE", "ODE", "ÇÖZ", "")
            CalcAppId.PROGRAM -> listOf("ÇALIŞ", "ASAL", "KAYDET", "TEMİZ", "", "")
            CalcAppId.FINANCIAL -> listOf("TVM", "AMORT", "CF", "KDV", "KUR", "ÇÖZ")
            CalcAppId.E_CON4 -> listOf("ANALİZ", "ÖRNEK", "TEMİZ", "", "", "")
            CalcAppId.LINK -> listOf("YEDEK", "PNG", "İÇE AK", "", "", "")
            CalcAppId.MEMORY -> listOf("DEĞİŞ", "GEÇMİŞ", "SİL", "", "", "")
            CalcAppId.SYSTEM -> listOf("CNTRST", "POWER", "LANG", "VER", "RESET", "EXAM")
            CalcAppId.PYTHON -> listOf("ÇALIŞ", "ÖRNEK", "TURTL", "TEMİZ", "", "")
            CalcAppId.GEOMETRY -> listOf("ÜÇGEN", "DÖRTG", "ÇEMB", "ÇOKGN", "3B", "HESAPL")
            CalcAppId.PICTURE_PLOT -> listOf("GALERİ", "ÇİZ", "TEMİZ", "", "", "")
            CalcAppId.GRAPH_3D -> listOf("SOL", "SAĞ", "YUK", "AŞAĞ", "ÖRNEK", "")
            CalcAppId.PROB_SIM -> listOf("ZAR", "PARA", "2ZAR", "KART", "×100", "×1000")
            CalcAppId.CONVERSION -> listOf("BİRİM", "SABİT", "KİMYA", "TARİH", "KAT", "TERS")
            CalcAppId.DISTRIBUTION -> listOf("NORM", "t", "χ²", "BINOM", "POISS", "CALC")
        }
    }

    // --- Physical Hardware Key Dispatch ---
    fun onKeyPress(key: KeyId) {
        val st = _state.value
        beep.vibrate(st.settings, heavy = (key == KeyId.EXE || key == KeyId.AC))

        // Dismiss error dialog on EXIT / AC
        if (st.errorDialog != null) {
            if (key == KeyId.EXIT || key == KeyId.AC) {
                _state.update { it.copy(errorDialog = null) }
            }
            return
        }

        // Handle SHIFT and ALPHA modifiers
        if (key == KeyId.SHIFT) {
            beep.play(BeepKind.SHIFT_ALPHA, st.settings)
            val next = if (st.modifierState == ModifierState.SHIFT) ModifierState.NONE else ModifierState.SHIFT
            _state.update { it.copy(modifierState = next) }
            return
        }
        if (key == KeyId.ALPHA) {
            beep.play(BeepKind.SHIFT_ALPHA, st.settings)
            val next = when (st.modifierState) {
                ModifierState.SHIFT -> ModifierState.ALPHA_LOCK
                ModifierState.ALPHA, ModifierState.ALPHA_LOCK -> ModifierState.NONE
                ModifierState.NONE -> ModifierState.ALPHA
            }
            _state.update { it.copy(modifierState = next) }
            return
        }

        val mod = st.modifierState
        // Consume one-shot modifier unless stickyShift or ALPHA_LOCK
        val nextMod = when (mod) {
            ModifierState.SHIFT -> if (st.settings.stickyShift) ModifierState.SHIFT else ModifierState.NONE
            ModifierState.ALPHA -> ModifierState.NONE
            ModifierState.ALPHA_LOCK -> ModifierState.ALPHA_LOCK
            ModifierState.NONE -> ModifierState.NONE
        }
        _state.update { it.copy(modifierState = nextMod, statusToast = null) }

        // Global keys
        when (key) {
            KeyId.MENU -> {
                beep.play(BeepKind.MENU_NAV, st.settings)
                if (mod == ModifierState.SHIFT) {
                    _state.update { it.copy(overlay = if (it.overlay == OverlayPanel.SETUP) OverlayPanel.NONE else OverlayPanel.SETUP) }
                } else {
                    _state.update { it.copy(activeApp = CalcAppId.MAIN_MENU, overlay = OverlayPanel.NONE) }
                }
                return
            }
            KeyId.EXIT -> {
                beep.play(BeepKind.MENU_NAV, st.settings)
                if (mod == ModifierState.SHIFT) {
                    // QUIT: jump straight back to Main Menu and close overlays
                    _state.update {
                        it.copy(
                            activeApp = CalcAppId.MAIN_MENU,
                            overlay = OverlayPanel.NONE,
                            graphShowingPlot = false,
                            graphGSolvMenuOpen = false,
                            traceActive = false,
                            warningBanner = null
                        )
                    }
                } else {
                    handleBack()
                }
                return
            }
            KeyId.OPTN -> {
                beep.play(BeepKind.MENU_NAV, st.settings)
                _state.update { it.copy(overlay = if (it.overlay == OverlayPanel.OPTN) OverlayPanel.NONE else OverlayPanel.OPTN) }
                return
            }
            KeyId.VARS -> {
                beep.play(BeepKind.MENU_NAV, st.settings)
                if (mod == ModifierState.SHIFT) {
                    openApp(CalcAppId.PROGRAM)
                } else {
                    _state.update { it.copy(overlay = if (it.overlay == OverlayPanel.VARS) OverlayPanel.NONE else OverlayPanel.VARS) }
                }
                return
            }
            KeyId.F1, KeyId.F2, KeyId.F3, KeyId.F4, KeyId.F5, KeyId.F6 -> {
                beep.play(BeepKind.KEY_PRESS, st.settings)
                val idx = key.ordinal - KeyId.F1.ordinal
                handleSoftKey(idx, isShift = (mod == ModifierState.SHIFT))
                return
            }
            else -> {}
        }

        // Main Menu navigation & shortcut jump
        if (st.activeApp == CalcAppId.MAIN_MENU && st.overlay == OverlayPanel.NONE) {
            handleMainMenuKey(key, mod)
            return
        }

        // Special shifted system/editor actions
        if (mod == ModifierState.SHIFT) {
            when (key) {
                KeyId.N7 -> { captureLcdPng(); return }
                KeyId.N8 -> { _state.update { it.copy(clipboard = it.inputText, statusToast = "Kopyalandı") }; return }
                KeyId.N9 -> { insertText(st.clipboard); return }
                KeyId.N4 -> { _state.update { it.copy(overlay = OverlayPanel.CATALOG) }; return }
                KeyId.N5 -> {
                    val formats = DisplayFormat.entries
                    val nextFmt = formats[(formats.indexOf(st.settings.displayFormat) + 1) % formats.size]
                    updateSettings { it.copy(displayFormat = nextFmt) }
                    _state.update { it.copy(statusToast = "Biçim: ${nextFmt.shortLabel}") }
                    return
                }
                KeyId.DEL -> { _state.update { it.copy(insertMode = !it.insertMode, statusToast = if (!it.insertMode) "INS modu" else "OVR modu") }; return }
                KeyId.AC -> { _state.update { it.copy(statusToast = "Güç tasarrufu (uyku)") }; return }
                else -> {}
            }
        }
        if (mod == ModifierState.ALPHA && key == KeyId.DEL) {
            performUndo()
            return
        }

        // Direction keys
        when (key) {
            KeyId.LEFT, KeyId.RIGHT, KeyId.UP, KeyId.DOWN -> {
                handleDirectionKey(key)
                return
            }
            KeyId.DEL -> {
                beep.play(BeepKind.DELETE_CLEAR, st.settings)
                deleteCharBeforeCursor()
                return
            }
            KeyId.AC -> {
                beep.play(BeepKind.DELETE_CLEAR, st.settings)
                evalJob?.cancel()
                clearActiveField()
                return
            }
            KeyId.S_TO_D -> {
                beep.play(BeepKind.KEY_PRESS, st.settings)
                if (mod == ModifierState.ALPHA || mod == ModifierState.ALPHA_LOCK) {
                    insertText(key.alphaInsert)
                } else {
                    toggleLastExactDecimal()
                }
                return
            }
            KeyId.EXE -> {
                if (mod == ModifierState.SHIFT && (st.activeApp == CalcAppId.PYTHON || st.activeApp == CalcAppId.E_ACTIVITY)) {
                    beep.play(BeepKind.KEY_PRESS, st.settings)
                    insertText("\n")
                    return
                }
                when (st.overlay) {
                    OverlayPanel.OPTN, OverlayPanel.SETUP -> _state.update { it.copy(overlay = OverlayPanel.NONE) }
                    OverlayPanel.EXAM_EXIT -> toggleExamMode(st.examExitCodeInput)
                    else -> executeActiveApp()
                }
                return
            }
            else -> {}
        }

        // Text insertion based on KeyMap
        beep.play(BeepKind.KEY_PRESS, st.settings)
        val insertion = when (mod) {
            ModifierState.SHIFT -> key.shiftInsert.ifEmpty { key.primaryInsert }
            ModifierState.ALPHA, ModifierState.ALPHA_LOCK -> key.alphaInsert.ifEmpty { key.primaryInsert }
            ModifierState.NONE -> key.primaryInsert
        }
        if (insertion.isNotEmpty()) insertText(insertion)
    }

    private fun handleDirectionKey(key: KeyId) {
        val st = _state.value
        val step = if (key == KeyId.RIGHT || key == KeyId.DOWN) 1 else -1

        // 1. Overlays (OPTN / SETUP)
        if (st.overlay == OverlayPanel.OPTN) {
            if (key == KeyId.LEFT || key == KeyId.RIGHT) {
                beep.play(BeepKind.MENU_NAV, st.settings)
                _state.update { it.copy(optnCategoryIndex = (it.optnCategoryIndex + step + 6) % 6) }
            }
            return
        }
        if (st.overlay == OverlayPanel.SETUP) {
            beep.play(BeepKind.MENU_NAV, st.settings)
            if (key == KeyId.LEFT || key == KeyId.RIGHT) {
                val units = AngleUnit.entries
                val next = units[(units.indexOf(st.settings.angleUnit) + step + units.size) % units.size]
                updateSettings { it.copy(angleUnit = next) }
            } else {
                val nextMode = if (st.settings.inputMode == InputMode.MATH) InputMode.LINE else InputMode.MATH
                updateSettings { it.copy(inputMode = nextMode) }
            }
            return
        }

        // 2. App-specific directional navigation
        when (st.activeApp) {
            CalcAppId.GRAPH -> {
                if (st.graphShowingPlot) {
                    when (key) {
                        KeyId.LEFT -> if (st.traceActive) moveTrace(-1) else _state.update { it.copy(viewWindow = it.viewWindow.pan(-0.15, 0.0)) }
                        KeyId.RIGHT -> if (st.traceActive) moveTrace(1) else _state.update { it.copy(viewWindow = it.viewWindow.pan(0.15, 0.0)) }
                        KeyId.UP -> _state.update { it.copy(viewWindow = it.viewWindow.pan(0.0, 0.15)) }
                        KeyId.DOWN -> _state.update { it.copy(viewWindow = it.viewWindow.pan(0.0, -0.15)) }
                        else -> {}
                    }
                } else {
                    when (key) {
                        KeyId.UP -> {
                            beep.play(BeepKind.MENU_NAV, st.settings)
                            _state.update { it.copy(graphSelectedIdx = (it.graphSelectedIdx - 1).coerceAtLeast(0)) }
                        }
                        KeyId.DOWN -> {
                            beep.play(BeepKind.MENU_NAV, st.settings)
                            _state.update { it.copy(graphSelectedIdx = (it.graphSelectedIdx + 1).coerceAtMost(it.graphFunctions.lastIndex)) }
                        }
                        KeyId.LEFT -> _state.update { it.copy(cursorPos = (it.cursorPos - 1).coerceAtLeast(0)) }
                        KeyId.RIGHT -> _state.update { it.copy(cursorPos = (it.cursorPos + 1).coerceAtMost(it.inputText.length)) }
                        else -> {}
                    }
                }
            }
            CalcAppId.GRAPH_3D -> {
                when (key) {
                    KeyId.LEFT -> _state.update { it.copy(graph3DYaw = it.graph3DYaw - 15f) }
                    KeyId.RIGHT -> _state.update { it.copy(graph3DYaw = it.graph3DYaw + 15f) }
                    KeyId.UP -> _state.update { it.copy(graph3DPitch = (it.graph3DPitch + 10f).coerceAtMost(80f)) }
                    KeyId.DOWN -> _state.update { it.copy(graph3DPitch = (it.graph3DPitch - 10f).coerceAtLeast(5f)) }
                    else -> {}
                }
            }
            CalcAppId.STATISTICS -> if (key == KeyId.LEFT || key == KeyId.RIGHT) {
                beep.play(BeepKind.MENU_NAV, st.settings)
                val next = (st.statSubTab + step + 4) % 4
                if (next == 1 || next == 2) recomputeStats()
                _state.update { it.copy(statSubTab = next) }
            }
            CalcAppId.EQUATION -> if (key == KeyId.LEFT || key == KeyId.RIGHT) {
                beep.play(BeepKind.MENU_NAV, st.settings)
                val next = (st.eqSubMode + step + 4) % 4
                _state.update { it.copy(eqSubMode = next) }
                solveActiveEquation()
            }
            CalcAppId.FINANCIAL -> if (key == KeyId.LEFT || key == KeyId.RIGHT) {
                beep.play(BeepKind.MENU_NAV, st.settings)
                _state.update { it.copy(finSubTab = (it.finSubTab + step + 4) % 4) }
            }
            CalcAppId.CONVERSION -> when (key) {
                KeyId.LEFT, KeyId.RIGHT -> {
                    beep.play(BeepKind.MENU_NAV, st.settings)
                    _state.update { it.copy(convSubTab = (it.convSubTab + step + 4) % 4) }
                }
                KeyId.UP -> if (st.convSubTab == 0) {
                    beep.play(BeepKind.MENU_NAV, st.settings)
                    cycleConversionFrom()
                }
                KeyId.DOWN -> if (st.convSubTab == 0) {
                    beep.play(BeepKind.MENU_NAV, st.settings)
                    cycleConversionTo()
                }
                else -> {}
            }
            CalcAppId.SPREADSHEET -> {
                beep.play(BeepKind.MENU_NAV, st.settings)
                val ref = st.sheetSelectedCell
                val col = (ref.firstOrNull()?.uppercaseChar()?.minus('A') ?: 0).coerceIn(0, 3)
                val row = ((ref.drop(1).toIntOrNull() ?: 1) - 1).coerceIn(0, 4)
                val nextRow = when (key) {
                    KeyId.UP -> (row - 1).coerceAtLeast(0)
                    KeyId.DOWN -> (row + 1).coerceAtMost(4)
                    else -> row
                }
                val nextCol = when (key) {
                    KeyId.LEFT -> (col - 1).coerceAtLeast(0)
                    KeyId.RIGHT -> (col + 1).coerceAtMost(3)
                    else -> col
                }
                selectSheetCell(spreadsheet.cellRef(nextRow, nextCol))
            }
            CalcAppId.CONIC_GRAPH -> if (key == KeyId.LEFT || key == KeyId.RIGHT) {
                beep.play(BeepKind.MENU_NAV, st.settings)
                val kinds = listOf("Parabol", "Çember", "Elips", "Hiperbol")
                val idx = kinds.indexOf(st.conicKind).coerceAtLeast(0)
                setConic(kinds[(idx + step + kinds.size) % kinds.size])
            }
            CalcAppId.GEOMETRY -> if (key == KeyId.LEFT || key == KeyId.RIGHT) {
                beep.play(BeepKind.MENU_NAV, st.settings)
                val presets = listOf(
                    "Üçgen" to "3, 4, 5",
                    "Dikdörtgen" to "6, 4",
                    "Çember" to "5",
                    "Çokgen" to "6, 4",
                    "Silindir" to "3, 7"
                )
                val idx = presets.indexOfFirst { it.first == st.geoShapeKind }.coerceAtLeast(0)
                val (kind, params) = presets[(idx + step + presets.size) % presets.size]
                setGeometryPreset(kind, params)
            }
            CalcAppId.PROB_SIM -> if (key == KeyId.LEFT || key == KeyId.RIGHT) {
                beep.play(BeepKind.MENU_NAV, st.settings)
                val all = SimExperiment.entries
                val next = all[(all.indexOf(st.probExperiment) + step + all.size) % all.size]
                runProbSim(next, st.probTrials)
            }
            CalcAppId.DISTRIBUTION -> if (key == KeyId.LEFT || key == KeyId.RIGHT) {
                beep.play(BeepKind.MENU_NAV, st.settings)
                selectDistributionMode((st.distSubMode + step + 5) % 5)
            }
            CalcAppId.SYSTEM -> if (key == KeyId.LEFT || key == KeyId.RIGHT) {
                beep.play(BeepKind.MENU_NAV, st.settings)
                _state.update { it.copy(systemSubTab = (it.systemSubTab + step + 3) % 3) }
            }
            else -> {
                when (key) {
                    KeyId.LEFT -> _state.update { it.copy(cursorPos = (it.cursorPos - 1).coerceAtLeast(0)) }
                    KeyId.RIGHT -> _state.update { it.copy(cursorPos = (it.cursorPos + 1).coerceAtMost(it.inputText.length)) }
                    KeyId.UP -> if (st.activeApp == CalcAppId.RUN_MATRIX) recallHistory(-1)
                    KeyId.DOWN -> if (st.activeApp == CalcAppId.RUN_MATRIX) recallHistory(1)
                    else -> {}
                }
            }
        }
    }

    private fun handleMainMenuKey(key: KeyId, mod: ModifierState) {
        val apps = CalcAppId.menuApps
        val cols = 4
        val cur = _state.value.menuSelectionIndex
        val settings = _state.value.settings
        when (key) {
            KeyId.LEFT -> {
                beep.play(BeepKind.MENU_NAV, settings)
                _state.update { it.copy(menuSelectionIndex = (cur - 1 + apps.size) % apps.size) }
            }
            KeyId.RIGHT -> {
                beep.play(BeepKind.MENU_NAV, settings)
                _state.update { it.copy(menuSelectionIndex = (cur + 1) % apps.size) }
            }
            KeyId.UP -> {
                beep.play(BeepKind.MENU_NAV, settings)
                _state.update { it.copy(menuSelectionIndex = (cur - cols + apps.size) % apps.size) }
            }
            KeyId.DOWN -> {
                beep.play(BeepKind.MENU_NAV, settings)
                _state.update { it.copy(menuSelectionIndex = (cur + cols) % apps.size) }
            }
            KeyId.EXE -> openApp(apps[cur])
            else -> {
                val sc = if (mod == ModifierState.ALPHA || mod == ModifierState.ALPHA_LOCK) key.alphaLabel else key.primary
                CalcAppId.byShortcut(sc)?.let { openApp(it) }
                    ?: CalcAppId.byShortcut(key.alphaLabel)?.let { openApp(it) }
            }
        }
    }

    fun openApp(appId: CalcAppId) {
        val st = _state.value
        if (st.settings.examModeActive && appId.blockedInExam) {
            beep.play(BeepKind.WARNING, st.settings)
            _state.update { it.copy(warningBanner = "Sınav modunda ${appId.titleEn} kapalıdır.") }
            return
        }
        beep.play(BeepKind.MENU_NAV, st.settings)
        val idx = CalcAppId.menuApps.indexOf(appId).coerceAtLeast(0)
        _state.update { it.copy(activeApp = appId, menuSelectionIndex = idx, overlay = OverlayPanel.NONE, warningBanner = null) }
    }

    fun handleBack(): Boolean {
        val st = _state.value
        if (st.errorDialog != null) { _state.update { it.copy(errorDialog = null) }; return true }
        if (st.overlay != OverlayPanel.NONE) {
            _state.update { it.copy(overlay = OverlayPanel.NONE, examExitCodeInput = "", warningBanner = null) }
            return true
        }
        if (st.activeApp == CalcAppId.GRAPH && st.graphGSolvMenuOpen) {
            _state.update { it.copy(graphGSolvMenuOpen = false) }
            return true
        }
        if (st.activeApp == CalcAppId.GRAPH && st.graphShowingPlot) {
            _state.update { it.copy(graphShowingPlot = false, graphGSolvMenuOpen = false, traceActive = false, gSolveResult = null) }
            return true
        }
        if (st.activeApp != CalcAppId.MAIN_MENU) {
            _state.update { it.copy(activeApp = CalcAppId.MAIN_MENU, warningBanner = null) }
            return true
        }
        return false
    }

    // --- Editor Operations (100% Hardware Keypad Routed — Zero Android IME) ---
    fun insertText(text: String) {
        val st = _state.value
        val normalized = text.replace('−', '-')
        if (st.overlay == OverlayPanel.EXAM_EXIT) {
            _state.update { it.copy(examExitCodeInput = (it.examExitCodeInput + normalized).take(12)) }
            return
        }
        when (st.activeApp) {
            CalcAppId.CONVERSION -> {
                if (st.convSubTab == 0) {
                    val clean = normalized.filter { it.isDigit() || it == '.' || it == '-' || it == 'E' || it == 'e' }
                    if (clean.isNotEmpty()) {
                        updateConversion(valStr = st.convValueInput + clean)
                    }
                    return
                } else if (st.convSubTab == 2) {
                    updateChemFormula(st.chemFormulaInput + text)
                    return
                }
            }
            CalcAppId.EQUATION -> {
                if (st.eqSubMode == 1) {
                    updateEquationInputs(poly = st.eqPolyInput + normalized)
                    return
                } else if (st.eqSubMode == 2) {
                    updateEquationInputs(solver = st.eqSolverInput + normalized)
                    return
                }
            }
            CalcAppId.GEOMETRY -> {
                _state.update { it.copy(geoParamsInput = it.geoParamsInput + normalized) }
                return
            }
            CalcAppId.DISTRIBUTION -> {
                val clean = normalized.filter { it.isDigit() || it == '.' || it == ',' || it == '-' || it == ' ' }
                if (clean.isNotEmpty()) {
                    _state.update { it.copy(distParamsInput = it.distParamsInput + clean) }
                }
                return
            }
            CalcAppId.PROGRAM -> {
                _state.update { it.copy(basicInputArg = it.basicInputArg + normalized) }
                return
            }
            CalcAppId.PYTHON -> {
                _state.update { it.copy(pythonCode = it.pythonCode + text) }
                return
            }
            CalcAppId.E_ACTIVITY -> {
                _state.update { it.copy(eActivityText = it.eActivityText + text) }
                return
            }
            CalcAppId.SPREADSHEET -> {
                val cur = spreadsheet.getRaw(st.sheetSelectedCell)
                spreadsheet.setCell(st.sheetSelectedCell, cur + normalized)
                _state.update { it.copy(sheetVersion = it.sheetVersion + 1) }
                return
            }
            else -> {}
        }

        pushUndo(st.inputText)
        val pos = st.cursorPos.coerceIn(0, st.inputText.length)
        val updated = if (st.insertMode || pos >= st.inputText.length) {
            st.inputText.substring(0, pos) + text + st.inputText.substring(pos)
        } else {
            val end = (pos + text.length).coerceAtMost(st.inputText.length)
            st.inputText.substring(0, pos) + text + st.inputText.substring(end)
        }
        _state.update { it.copy(inputText = updated, cursorPos = pos + text.length) }
    }

    fun setInputTextDirect(text: String) {
        _state.update { it.copy(inputText = text, cursorPos = text.length) }
    }

    private fun deleteCharBeforeCursor() {
        val st = _state.value
        if (st.overlay == OverlayPanel.EXAM_EXIT) {
            _state.update { it.copy(examExitCodeInput = it.examExitCodeInput.dropLast(1)) }
            return
        }
        when (st.activeApp) {
            CalcAppId.CONVERSION -> {
                if (st.convSubTab == 0) {
                    val next = st.convValueInput.dropLast(1)
                    if (next.isEmpty()) {
                        _state.update { it.copy(convValueInput = "", convResultText = "0 ${it.convTo}") }
                    } else {
                        updateConversion(valStr = next)
                    }
                    return
                } else if (st.convSubTab == 2) {
                    val next = st.chemFormulaInput.dropLast(1)
                    if (next.isEmpty()) _state.update { it.copy(chemFormulaInput = "", chemResultText = "") }
                    else updateChemFormula(next)
                    return
                }
            }
            CalcAppId.EQUATION -> {
                if (st.eqSubMode == 1) {
                    updateEquationInputs(poly = st.eqPolyInput.dropLast(1))
                    return
                } else if (st.eqSubMode == 2) {
                    updateEquationInputs(solver = st.eqSolverInput.dropLast(1))
                    return
                }
            }
            CalcAppId.GEOMETRY -> {
                _state.update { it.copy(geoParamsInput = it.geoParamsInput.dropLast(1)) }
                return
            }
            CalcAppId.DISTRIBUTION -> {
                _state.update { it.copy(distParamsInput = it.distParamsInput.dropLast(1)) }
                return
            }
            CalcAppId.PROGRAM -> {
                _state.update { it.copy(basicInputArg = it.basicInputArg.dropLast(1)) }
                return
            }
            CalcAppId.PYTHON -> {
                _state.update { it.copy(pythonCode = it.pythonCode.dropLast(1)) }
                return
            }
            CalcAppId.E_ACTIVITY -> {
                _state.update { it.copy(eActivityText = it.eActivityText.dropLast(1)) }
                return
            }
            CalcAppId.SPREADSHEET -> {
                val cur = spreadsheet.getRaw(st.sheetSelectedCell)
                spreadsheet.setCell(st.sheetSelectedCell, cur.dropLast(1))
                _state.update { it.copy(sheetVersion = it.sheetVersion + 1) }
                return
            }
            else -> {}
        }

        if (st.cursorPos <= 0 || st.inputText.isEmpty()) return
        pushUndo(st.inputText)
        val p = st.cursorPos.coerceAtMost(st.inputText.length)
        val updated = st.inputText.removeRange(p - 1, p)
        _state.update { it.copy(inputText = updated, cursorPos = p - 1) }
    }

    fun clearActiveField() {
        val st = _state.value
        if (st.overlay == OverlayPanel.EXAM_EXIT) {
            _state.update { it.copy(examExitCodeInput = "", warningBanner = null) }
            return
        }
        when (st.activeApp) {
            CalcAppId.CONVERSION -> {
                if (st.convSubTab == 0) {
                    _state.update { it.copy(convValueInput = "", convResultText = "0 ${it.convTo}", warningBanner = null) }
                    return
                } else if (st.convSubTab == 2) {
                    _state.update { it.copy(chemFormulaInput = "", chemResultText = "", warningBanner = null) }
                    return
                }
            }
            CalcAppId.EQUATION -> {
                if (st.eqSubMode == 1) { updateEquationInputs(poly = ""); return }
                if (st.eqSubMode == 2) { updateEquationInputs(solver = ""); return }
            }
            CalcAppId.GEOMETRY -> {
                _state.update { it.copy(geoParamsInput = "", warningBanner = null) }
                return
            }
            CalcAppId.DISTRIBUTION -> {
                _state.update { it.copy(distParamsInput = "", warningBanner = null) }
                return
            }
            CalcAppId.PROGRAM -> {
                _state.update { it.copy(basicInputArg = "", warningBanner = null) }
                return
            }
            CalcAppId.PYTHON -> {
                _state.update { it.copy(pythonCode = "", warningBanner = null) }
                return
            }
            CalcAppId.E_ACTIVITY -> {
                _state.update { it.copy(eActivityText = "", warningBanner = null) }
                return
            }
            CalcAppId.SPREADSHEET -> {
                spreadsheet.setCell(st.sheetSelectedCell, "")
                _state.update { it.copy(sheetVersion = it.sheetVersion + 1, warningBanner = null) }
                return
            }
            else -> {}
        }
        pushUndo(st.inputText)
        _state.update { it.copy(inputText = "", cursorPos = 0, warningBanner = null, isBusy = false) }
    }

    fun selectSheetCell(ref: String) {
        _state.update { it.copy(sheetSelectedCell = ref) }
    }

    private fun pushUndo(snapshot: String) {
        if (undoStack.size >= 50) undoStack.removeFirst()
        undoStack.addLast(snapshot)
        redoStack.clear()
    }

    fun performUndo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_state.value.inputText)
        _state.update { it.copy(inputText = prev, cursorPos = prev.length, statusToast = "Geri alındı") }
    }

    private fun recallHistory(dir: Int) {
        val lines = _state.value.runLines
        if (lines.isEmpty()) return
        historyNavIndex = if (historyNavIndex == -1) lines.lastIndex else (historyNavIndex + dir).coerceIn(0, lines.lastIndex)
        val expr = lines[historyNavIndex].expr
        _state.update { it.copy(inputText = expr, cursorPos = expr.length) }
    }

    private fun toggleLastExactDecimal() {
        val lines = _state.value.runLines
        if (lines.isEmpty()) return
        val last = lines.last()
        val updated = last.copy(showExact = !last.showExact)
        _state.update { it.copy(runLines = lines.dropLast(1) + updated) }
    }

    // --- Execution ---
    fun executeActiveApp() {
        val st = _state.value
        when (st.activeApp) {
            CalcAppId.RUN_MATRIX -> evaluateRunMatrix()
            CalcAppId.GRAPH -> {
                if (!st.graphShowingPlot && st.inputText.isNotBlank()) {
                    updateGraphFunction(st.graphSelectedIdx, st.inputText)
                    _state.update { it.copy(inputText = "", cursorPos = 0, graphShowingPlot = true) }
                } else {
                    _state.update { it.copy(graphShowingPlot = true) }
                }
            }
            CalcAppId.EQUATION -> solveActiveEquation()
            CalcAppId.GEOMETRY -> buildGeometryShape()
            CalcAppId.PROGRAM -> runBasicProgram()
            CalcAppId.PYTHON -> runPythonProgram()
            CalcAppId.E_ACTIVITY -> evaluateEActivity()
            CalcAppId.CONVERSION -> {
                if (st.convSubTab == 2) updateChemFormula(st.chemFormulaInput) else runConversion()
            }
            CalcAppId.DISTRIBUTION -> calculateDistribution()
            CalcAppId.SPREADSHEET -> {
                spreadsheet.recalculateAll()
                _state.update { it.copy(sheetVersion = it.sheetVersion + 1) }
            }
            CalcAppId.FINANCIAL -> solveFinanceTvm("PMT")
            CalcAppId.PROB_SIM -> runProbSim(st.probExperiment, st.probTrials)
            else -> evaluateRunMatrix()
        }
    }

    fun evaluateRunMatrix(customExpr: String? = null) {
        val expr = (customExpr ?: _state.value.inputText).trim()
        if (expr.isEmpty()) return
        evalJob?.cancel()
        evalJob = viewModelScope.launch {
            _state.update { it.copy(isBusy = true, warningBanner = null) }
            try {
                val out = withContext(Dispatchers.Default) {
                    Evaluator(evalContext).evaluate(expr, updateAns = true)
                }
                val line = RunMatrixLine(
                    expr = expr,
                    resultPrimary = out.formattedPrimary,
                    resultDecimal = out.formattedDecimal,
                    resultExact = out.formattedExact,
                    showExact = true
                )
                val baseLong = (out.value as? CalcValue.RealVal)?.value?.toLong()
                _state.update {
                    it.copy(
                        runLines = (it.runLines + line).takeLast(60),
                        inputText = "",
                        cursorPos = 0,
                        isBusy = false,
                        baseValue = baseLong ?: it.baseValue,
                        warningBanner = out.warning
                    )
                }
                historyNavIndex = -1
                runCatching { beep.play(BeepKind.CALC_DONE, _state.value.settings) }
                runCatching { repo.addHistory("RUN", expr, out.formattedPrimary, out.formattedExact) }
            } catch (ce: CalcException) {
                beep.play(BeepKind.ERROR, _state.value.settings)
                _state.update {
                    it.copy(
                        isBusy = false,
                        errorDialog = CalcDialogError(ce.errorType, ce.message.ifEmpty { ce.errorType.title }, ce.position)
                    )
                }
            } catch (e: Exception) {
                beep.play(BeepKind.ERROR, _state.value.settings)
                _state.update {
                    it.copy(isBusy = false, errorDialog = CalcDialogError(CalcErrorType.MATH, e.message ?: "Sistem hatası"))
                }
            }
        }
    }

    // --- Soft Key F1..F6 Handler ---
    fun handleSoftKey(index: Int, isShift: Boolean = false) {
        val st = _state.value
        if (st.overlay == OverlayPanel.SETUP) {
            when (index) {
                0 -> updateSettings { it.copy(inputMode = InputMode.MATH) }
                1 -> updateSettings { it.copy(inputMode = InputMode.LINE) }
                2 -> updateSettings { it.copy(angleUnit = AngleUnit.DEG) }
                3 -> updateSettings { it.copy(angleUnit = AngleUnit.RAD) }
                4 -> updateSettings { it.copy(displayFormat = DisplayFormat.NORM1) }
                5 -> updateSettings { it.copy(displayFormat = DisplayFormat.FIX) }
            }
            return
        }
        if (st.overlay == OverlayPanel.OPTN) {
            _state.update { it.copy(optnCategoryIndex = index) }
            return
        }

        // Shifted F-keys on Graph (Trace, Zoom, V-Win, Sketch, G-Solv, G↔T)
        if (isShift && st.activeApp == CalcAppId.GRAPH) {
            when (index) {
                0 -> _state.update { it.copy(graphShowingPlot = true, traceActive = !it.traceActive, traceX = 0.0) }
                1 -> _state.update { it.copy(viewWindow = it.viewWindow.zoom(0.6)) }
                2 -> _state.update { it.copy(viewWindow = ViewWindow.STANDARD) }
                3 -> {
                    val nextGrid = !st.settings.showGrid
                    updateSettings { it.copy(showGrid = nextGrid) }
                    _state.update { it.copy(statusToast = if (nextGrid) "Sketch: Izgara Açık" else "Sketch: Izgara Kapalı") }
                }
                4 -> _state.update { it.copy(graphShowingPlot = true, graphGSolvMenuOpen = true) }
                5 -> _state.update { it.copy(graphShowingPlot = !it.graphShowingPlot, graphGSolvMenuOpen = false) }
            }
            return
        }

        when (st.activeApp) {
            CalcAppId.MAIN_MENU -> Unit // OS 3.80 Main Menu has no bottom F1..F6 soft-key bar
            CalcAppId.RUN_MATRIX -> if (st.runSoftKeyPage == 0) {
                when (index) {
                    0 -> _state.update { it.copy(runLines = emptyList(), statusToast = "Ekran temizlendi") }
                    1 -> _state.update { it.copy(runLines = it.runLines.dropLast(1)) }
                    2 -> insertText("[[1,2],[3,4]]")
                    3 -> insertText("∫(x^2,0,3)")
                    4 -> cycleBaseMode()
                    5 -> _state.update { it.copy(runSoftKeyPage = 1) }
                }
            } else {
                when (index) {
                    0 -> insertText("d/dx(x^3,2)")
                    1 -> insertText("∫(x^2,0,3)")
                    2 -> insertText("Σ(k,1,10)")
                    3 -> insertText("log(")
                    4 -> insertText("Abs(")
                    5 -> _state.update { it.copy(runSoftKeyPage = 0) }
                }
            }
            CalcAppId.STATISTICS -> when (index) {
                0 -> _state.update { it.copy(statSubTab = 0) }
                1 -> { recomputeStats(); _state.update { it.copy(statSubTab = 1) } }
                2 -> { cycleRegression(); _state.update { it.copy(statSubTab = 2) } }
                3 -> _state.update { it.copy(statSubTab = 3) }
                4 -> _state.update { it.copy(statSubTab = 3) }
                5 -> _state.update { it.copy(statSubTab = 2) }
            }
            CalcAppId.E_ACTIVITY -> when (index) {
                0 -> evaluateEActivity()
                1 -> _state.update { it.copy(eActivityText = it.eActivityText + "\n=sin(30)+cos(60)") }
                2 -> viewModelScope.launch { repo.saveActivity("Not", _state.value.eActivityText); _state.update { it.copy(statusToast = "Kaydedildi") } }
                3 -> _state.update { it.copy(eActivityText = "", eActivityRendered = emptyList()) }
            }
            CalcAppId.SPREADSHEET -> when (index) {
                0 -> _state.update { it.copy(statusToast = "${it.sheetSelectedCell} düzenle: rakam tuşlarıyla yazın") }
                1 -> { spreadsheet.setCell(st.sheetSelectedCell, "=SUM(A1:A5)"); _state.update { it.copy(sheetVersion = it.sheetVersion + 1) } }
                2 -> { spreadsheet.setCell(st.sheetSelectedCell, "=MEAN(A1:A5)"); _state.update { it.copy(sheetVersion = it.sheetVersion + 1) } }
                3 -> _state.update { it.copy(statusToast = "CSV hazır (${spreadsheet.exportCsv().length} B)") }
                4 -> { spreadsheet.recalculateAll(); _state.update { it.copy(sheetVersion = it.sheetVersion + 1) } }
            }
            CalcAppId.GRAPH -> when {
                st.graphShowingPlot && st.graphGSolvMenuOpen -> {
                    runGSolve(index)
                }
                st.graphShowingPlot -> when (index) {
                    0 -> _state.update { it.copy(traceActive = !it.traceActive, traceX = 0.0) }
                    1 -> _state.update { it.copy(viewWindow = it.viewWindow.zoom(0.65)) }
                    2 -> _state.update { it.copy(viewWindow = it.viewWindow.zoom(1.5)) }
                    3 -> _state.update { it.copy(graphGSolvMenuOpen = true) }
                    4 -> _state.update { it.copy(viewWindow = ViewWindow.STANDARD) }
                    5 -> _state.update { it.copy(graphShowingPlot = false, graphGSolvMenuOpen = false) }
                }
                else -> when (index) {
                    0 -> toggleGraphEnabled(st.graphSelectedIdx)
                    1 -> updateGraphFunction(st.graphSelectedIdx, "")
                    2 -> {
                        val presets = listOf("sin(x)", "0.5*x^2-1", "1/x", "cos(x)")
                        val cur = st.graphFunctions.getOrNull(st.graphSelectedIdx)?.expr ?: ""
                        val next = presets[(presets.indexOf(cur) + 1) % presets.size]
                        updateGraphFunction(st.graphSelectedIdx, next)
                        _state.update { it.copy(statusToast = "Y${st.graphSelectedIdx + 1} = $next") }
                    }
                    3 -> _state.update { it.copy(viewWindow = ViewWindow.TRIG, statusToast = "V-Win: Trig") }
                    4 -> _state.update { it.copy(viewWindow = ViewWindow.INITIAL, statusToast = "V-Win: Initial") }
                    5 -> _state.update { it.copy(graphShowingPlot = true, graphGSolvMenuOpen = false) }
                }
            }
            CalcAppId.DYNAMIC_GRAPH -> when (index) {
                0 -> startDynamicAnimation()
                1 -> stopDynamicAnimation()
                2 -> _state.update { it.copy(dynaParamA = it.dynaParamA - 0.5) }
                3 -> _state.update { it.copy(dynaParamA = it.dynaParamA + 0.5) }
                4 -> _state.update { it.copy(dynaParamA = 1.0) }
            }
            CalcAppId.TABLE -> when (index) {
                0 -> {
                    val (ns, ne) = when (st.tableStart) {
                        -3.0 -> -5.0 to 5.0
                        -5.0 -> 0.0 to 10.0
                        else -> -3.0 to 3.0
                    }
                    _state.update { it.copy(tableStart = ns, tableEnd = ne, statusToast = "Aralık: [${ns.toInt()}..${ne.toInt()}]") }
                }
                1 -> openApp(CalcAppId.GRAPH).also { _state.update { it.copy(graphShowingPlot = true) } }
                2 -> _state.update { it.copy(tableStep = (it.tableStep * 2.0).coerceAtMost(5.0)) }
                3 -> _state.update { it.copy(tableStep = (it.tableStep / 2.0).coerceAtLeast(0.25)) }
            }
            CalcAppId.RECURSION -> when (index) {
                0 -> _state.update { it.copy(statusToast = "Tablo güncel: aₙ₊₁ = ${it.recursionRule}") }
                1 -> _state.update { it.copy(recursionRule = "2*an+1", recursionA0 = 1.0) }
                2 -> _state.update { it.copy(recursionRule = "1.618*an", recursionA0 = 1.0) }
                3 -> _state.update { it.copy(recursionRule = "0.5*an+2", recursionA0 = 10.0) }
            }
            CalcAppId.CONIC_GRAPH -> when (index) {
                0 -> setConic("Parabol")
                1 -> setConic("Çember")
                2 -> setConic("Elips")
                3 -> setConic("Hiperbol")
                4 -> {
                    val expr = when (st.conicKind) {
                        "Parabol" -> "0.25*x^2"
                        "Çember" -> "sqrt(max(0, 16-x^2))"
                        "Elips" -> "2.5*sqrt(max(0, 1-x^2/16))"
                        else -> "sqrt(x^2/4+1)"
                    }
                    updateGraphFunction(0, expr)
                    openApp(CalcAppId.GRAPH)
                    _state.update { it.copy(graphShowingPlot = true) }
                }
            }
            CalcAppId.EQUATION -> when (index) {
                0, 1, 2, 3 -> _state.update { it.copy(eqSubMode = index) }.also { solveActiveEquation() }
                4 -> solveActiveEquation()
            }
            CalcAppId.PROGRAM -> when (index) {
                0 -> runBasicProgram()
                1 -> _state.update { it.copy(basicCode = BasicInterpreter.SAMPLE_PRIME_CHECK, basicInputArg = "17") }.also { runBasicProgram() }
                2 -> viewModelScope.launch { repo.saveProgram("ASAL", "BASIC", _state.value.basicCode); _state.update { it.copy(statusToast = "Program kaydedildi") } }
                3 -> _state.update { it.copy(basicOutput = emptyList(), basicDraws = emptyList()) }
            }
            CalcAppId.FINANCIAL -> when (index) {
                0, 1, 2, 3 -> _state.update { it.copy(finSubTab = index) }
                4 -> _state.update { it.copy(finSubTab = 3) }
                5 -> solveFinanceTvm("PMT")
            }
            CalcAppId.E_CON4 -> when (index) {
                0 -> analyzeEconCsv()
                1 -> _state.update { it.copy(econCsvInput = "0,10.2\n1,12.5\n2,15.1\n3,14.8\n4,18.0") }.also { analyzeEconCsv() }
                2 -> _state.update { it.copy(econCsvInput = "", econSummary = "Temizlendi") }
            }
            CalcAppId.LINK -> when (index) {
                0 -> exportBackupToCache()
                1 -> captureLcdPng()
                2 -> importBackupFromCache()
            }
            CalcAppId.MEMORY -> when (index) {
                0 -> _state.update { it.copy(memorySubTab = 0) }
                1 -> _state.update { it.copy(memorySubTab = 1) }
                2 -> viewModelScope.launch { repo.clearAllMemory(); _state.update { it.copy(runLines = emptyList(), statusToast = "Bellek temizlendi") } }
            }
            CalcAppId.SYSTEM -> when (index) {
                0 -> {
                    updateSettings { it.copy(highContrastLcd = !it.highContrastLcd) }
                    _state.update { it.copy(systemSubTab = 0, statusToast = if (!st.settings.highContrastLcd) "Kontrast: Yüksek" else "Kontrast: Normal") }
                }
                1 -> {
                    refreshBattery()
                    _state.update { it.copy(systemSubTab = 1) }
                }
                2 -> {
                    val nextLang = if (st.settings.language == "tr") "en" else "tr"
                    updateSettings { it.copy(language = nextLang) }
                    _state.update { it.copy(systemSubTab = 0, statusToast = "Language: ${nextLang.uppercase()}") }
                }
                3 -> _state.update { it.copy(systemSubTab = 2) }
                4 -> viewModelScope.launch {
                    settingsStore.resetDefaults()
                    _state.update { it.copy(systemSubTab = 0, statusToast = "Ayarlar sıfırlandı") }
                }
                5 -> toggleExamMode()
            }
            CalcAppId.GEOMETRY -> when (index) {
                0 -> setGeometryPreset("Üçgen", "3, 4, 5")
                1 -> setGeometryPreset("Dikdörtgen", "6, 4")
                2 -> setGeometryPreset("Çember", "5")
                3 -> setGeometryPreset("Çokgen", "6, 4")
                4 -> setGeometryPreset("Silindir", "3, 7")
                5 -> buildGeometryShape()
            }
            CalcAppId.PICTURE_PLOT -> when (index) {
                0 -> requestGalleryPicker()
                1 -> { openApp(CalcAppId.GRAPH); _state.update { it.copy(graphShowingPlot = true) } }
                2 -> _state.update { it.copy(picturePlotUri = null, statusToast = "Görsel temizlendi") }
            }
            CalcAppId.GRAPH_3D -> when (index) {
                0 -> _state.update { it.copy(graph3DYaw = it.graph3DYaw - 15f) }
                1 -> _state.update { it.copy(graph3DYaw = it.graph3DYaw + 15f) }
                2 -> _state.update { it.copy(graph3DPitch = (it.graph3DPitch + 10f).coerceAtMost(80f)) }
                3 -> _state.update { it.copy(graph3DPitch = (it.graph3DPitch - 10f).coerceAtLeast(5f)) }
                4 -> _state.update {
                    val next = if (it.graph3DExpr.contains("sin")) "x^2-y^2" else "sin(sqrt(x^2+y^2))"
                    it.copy(graph3DExpr = next)
                }
            }
            CalcAppId.PYTHON -> when (index) {
                0 -> runPythonProgram()
                1 -> _state.update { it.copy(pythonCode = MiniPythonInterpreter.SAMPLE_SCRIPT) }.also { runPythonProgram() }
                2 -> {
                    val turtleDemo = "for i in range(4):\n    forward(40)\n    right(90)\nprint(\"Kare çizildi\")"
                    _state.update { it.copy(pythonCode = turtleDemo) }
                    runPythonProgram()
                }
                3 -> _state.update { it.copy(pythonOutput = emptyList(), pythonDraws = emptyList()) }
            }
            CalcAppId.PROB_SIM -> when (index) {
                0 -> runProbSim(SimExperiment.DICE, st.probTrials)
                1 -> runProbSim(SimExperiment.COIN, st.probTrials)
                2 -> runProbSim(SimExperiment.TWO_DICE, st.probTrials)
                3 -> runProbSim(SimExperiment.CARD, st.probTrials)
                4 -> runProbSim(st.probExperiment, 100)
                5 -> runProbSim(st.probExperiment, 1000)
            }
            CalcAppId.CONVERSION -> when (index) {
                0, 1, 2, 3 -> _state.update { it.copy(convSubTab = index) }
                4 -> cycleConversionCategory()
                5 -> swapConversionUnits()
            }
            CalcAppId.DISTRIBUTION -> when (index) {
                0, 1, 2, 3, 4 -> selectDistributionMode(index)
                5 -> calculateDistribution()
            }
        }
    }

    // --- Sub-App Operations ---
    fun updateSettings(transform: (CalcSettings) -> CalcSettings) {
        val updated = transform(_state.value.settings)
        evalContext.settings = updated
        _state.update { it.copy(settings = updated) }
        viewModelScope.launch { settingsStore.saveSettings(updated) }
    }

    private fun cycleBaseMode() {
        val modes = BaseMode.entries
        val next = modes[(modes.indexOf(_state.value.settings.baseMode) + 1) % modes.size]
        updateSettings { it.copy(baseMode = next) }
    }

    fun selectGraphFunction(idx: Int) {
        if (idx in _state.value.graphFunctions.indices) {
            _state.update { it.copy(graphSelectedIdx = idx) }
        }
    }

    fun updateGraphFunction(idx: Int, expr: String) {
        val list = _state.value.graphFunctions.toMutableList()
        if (idx in list.indices) {
            list[idx] = list[idx].copy(expr = expr, enabled = expr.isNotBlank())
            _state.update { it.copy(graphFunctions = list) }
        }
    }

    private fun toggleGraphEnabled(idx: Int) {
        val list = _state.value.graphFunctions.toMutableList()
        if (idx in list.indices) {
            list[idx] = list[idx].copy(enabled = !list[idx].enabled)
            _state.update { it.copy(graphFunctions = list) }
        }
    }

    private fun moveTrace(dir: Int) {
        val win = _state.value.viewWindow
        val step = (win.xMax - win.xMin) / 40.0
        _state.update { it.copy(traceX = (it.traceX + dir * step).coerceIn(win.xMin, win.xMax)) }
    }

    fun runGSolveRoot() = runGSolve(0)

    /**
     * Full OS 3.80 G-Solv suite:
     * 0=ROOT, 1=MAX, 2=MIN, 3=Y-ICPT, 4=ISCT, 5=∫dx
     */
    fun runGSolve(mode: Int) {
        val st = _state.value
        val activeFns = st.graphFunctions.filter { it.enabled && it.expr.isNotBlank() }
        val fn = activeFns.firstOrNull() ?: return
        val win = st.viewWindow
        runCatching {
            val res = when (mode) {
                0 -> GraphEngine.gSolveRoots(fn.expr, evalContext, win).firstOrNull()
                    ?: GraphEngine.gSolveMin(fn.expr, evalContext, win)
                1 -> GraphEngine.gSolveMax(fn.expr, evalContext, win)
                2 -> GraphEngine.gSolveMin(fn.expr, evalContext, win)
                3 -> GraphEngine.gSolveYIntercept(fn.expr, evalContext)
                4 -> {
                    val fn2 = activeFns.getOrNull(1)
                    if (fn2 != null) {
                        GraphEngine.gSolveIntersect(fn.expr, fn2.expr, evalContext, win).firstOrNull()
                    } else null
                }
                5 -> GraphEngine.gSolveIntegral(fn.expr, evalContext, win.xMin / 2.0, win.xMax / 2.0)
                else -> GraphEngine.gSolveRoots(fn.expr, evalContext, win).firstOrNull()
            }
            if (res != null) {
                _state.update {
                    it.copy(
                        gSolveResult = res,
                        graphShowingPlot = true,
                        graphGSolvMenuOpen = false,
                        statusToast = "${res.label}: X=${NumberFormatter.formatDoubleShort(res.x)} Y=${NumberFormatter.formatDoubleShort(res.y)}"
                    )
                }
                beep.play(BeepKind.CALC_DONE, st.settings)
            } else {
                _state.update { it.copy(graphGSolvMenuOpen = false, statusToast = "Not Found") }
                beep.play(BeepKind.WARNING, st.settings)
            }
        }.onFailure { err ->
            _state.update { it.copy(graphGSolvMenuOpen = false, warningBanner = err.message ?: "G-Solv hatası") }
            beep.play(BeepKind.ERROR, st.settings)
        }
    }

    private fun startDynamicAnimation() {
        dynaJob?.cancel()
        _state.update { it.copy(dynaPlaying = true) }
        dynaJob = viewModelScope.launch {
            var dir = 1.0
            while (true) {
                delay(120)
                _state.update { st ->
                    var next = st.dynaParamA + 0.25 * dir
                    if (next > 3.0) { next = 3.0; dir = -1.0 }
                    if (next < -3.0) { next = -3.0; dir = 1.0 }
                    st.copy(dynaParamA = next)
                }
            }
        }
    }

    private fun stopDynamicAnimation() {
        dynaJob?.cancel()
        _state.update { it.copy(dynaPlaying = false) }
    }

    private fun setConic(kind: String) {
        val st = _state.value
        val info = GraphEngine.analyzeConic(kind, st.conicH, st.conicK, st.conicA, st.conicB)
        _state.update { it.copy(conicKind = kind, conicInfo = info) }
    }

    fun recomputeStats() {
        val st = _state.value
        val ov = runCatching { StatsEngine.oneVar(st.statList1) }.getOrNull()
        val reg = runCatching { StatsEngine.regression(st.statList1, st.statList2, st.statRegType) }.getOrNull()
        _state.update { it.copy(statOneVar = ov, statRegResult = reg) }
    }

    fun updateStatLists(l1Text: String, l2Text: String) {
        val l1 = l1Text.split(",", " ", ";").mapNotNull { it.trim().toDoubleOrNull() }
        val l2 = l2Text.split(",", " ", ";").mapNotNull { it.trim().toDoubleOrNull() }
        if (l1.isNotEmpty()) {
            _state.update { it.copy(statList1 = l1, statList2 = if (l2.size == l1.size) l2 else it.statList2) }
            recomputeStats()
        }
    }

    private fun cycleRegression() {
        val all = RegressionType.entries
        val next = all[(all.indexOf(_state.value.statRegType) + 1) % all.size]
        _state.update { it.copy(statRegType = next) }
        recomputeStats()
    }

    fun updateEquationInputs(poly: String? = null, solver: String? = null, guess: String? = null) {
        _state.update {
            it.copy(
                eqPolyInput = poly ?: it.eqPolyInput,
                eqSolverInput = solver ?: it.eqSolverInput,
                eqSolverGuess = guess ?: it.eqSolverGuess
            )
        }
    }

    fun solveActiveEquation() {
        val st = _state.value
        val lines = runCatching {
            when (st.eqSubMode) {
                0 -> {
                    val sol = SolverEngine.solveLinear(listOf(listOf(2.0, 1.0), listOf(1.0, -1.0)), listOf(5.0, 1.0))
                    listOf("2x + y = 5, x − y = 1", "Durum: ${sol.status}") +
                            sol.solution.mapIndexed { i, v -> "x${i + 1} = ${NumberFormatter.formatDoubleShort(v)}" } +
                            sol.steps.take(3)
                }
                1 -> {
                    val coeffs = st.eqPolyInput.split(",").mapNotNull { it.trim().toDoubleOrNull() }
                    val roots = SolverEngine.solvePolynomial(coeffs)
                    val extra = if (coeffs.size == 3) {
                        val q = SolverEngine.solveQuadratic(coeffs[0], coeffs[1], coeffs[2])
                        listOf("Δ = ${NumberFormatter.formatDoubleShort(q.discriminant)}, Tepe=(${NumberFormatter.formatDoubleShort(q.vertexX)}, ${NumberFormatter.formatDoubleShort(q.vertexY)})")
                    } else emptyList()
                    extra + roots.mapIndexed { i, c -> "x${i + 1} = ${c.format(st.settings)}" }
                }
                2 -> {
                    val expr = st.eqSolverInput.let { if (it.contains("=")) "(${it.substringBefore("=")})-(${it.substringAfter("=")})" else it }
                    val ast = Parser(Lexer(expr).tokenize(), true).parse()
                    val ev = Evaluator(evalContext)
                    val g = st.eqSolverGuess.toDoubleOrNull() ?: 1.0
                    val res = SolverEngine.solveEquation({ x -> ev.evaluateAstDouble(ast, mapOf("x" to x)) }, guess = g)
                    listOf(
                        "x = ${NumberFormatter.formatDoubleShort(res.root)}",
                        "L−R = ${"%.2e".format(res.residual)}",
                        "Yöntem: ${res.method} (${res.iterations} iter)"
                    )
                }
                else -> {
                    // ODE RK4: dy/dx = -y + x, y(0) = 1
                    val pts = SolverEngine.solveOdeRk4({ x, y -> x - y }, 0.0, 1.0, 2.0, 10)
                    listOf("ODE RK4: y' = x − y, y(0)=1") + pts.filterIndexed { i, _ -> i % 2 == 0 }.map {
                        "x=${NumberFormatter.formatDoubleShort(it.x)} → y=${NumberFormatter.formatDoubleShort(it.y)}"
                    }
                }
            }
        }.getOrElse { listOf("Hata: ${it.message}") }
        _state.update { it.copy(eqOutputLines = lines) }
        beep.play(BeepKind.CALC_DONE, st.settings)
    }

    fun updateBasicCode(code: String, arg: String? = null) {
        _state.update { it.copy(basicCode = code, basicInputArg = arg ?: it.basicInputArg) }
    }

    fun runBasicProgram() {
        val st = _state.value
        val args = st.basicInputArg.split(",").mapNotNull { it.trim().toDoubleOrNull() }
        val res = BasicInterpreter(evalContext, args).run(st.basicCode)
        val out = res.outputLines + (res.errorMessage?.let { listOf("Satır ${res.errorLine}: $it") } ?: emptyList())
        _state.update { it.copy(basicOutput = out.ifEmpty { listOf("Program bitti (çıktı yok)") }, basicDraws = res.drawCommands) }
        beep.play(if (res.errorMessage == null) BeepKind.CALC_DONE else BeepKind.ERROR, st.settings)
    }

    fun updatePythonCode(code: String) { _state.update { it.copy(pythonCode = code) } }

    fun runPythonProgram() {
        val st = _state.value
        val res = MiniPythonInterpreter().run(st.pythonCode)
        val out = res.outputLines + (res.errorMessage?.let { listOf("Hata: $it") } ?: emptyList())
        _state.update { it.copy(pythonOutput = out.ifEmpty { listOf(">>> Tamamlandı") }, pythonDraws = res.drawCommands) }
        beep.play(if (res.errorMessage == null) BeepKind.CALC_DONE else BeepKind.ERROR, st.settings)
    }

    fun updateEActivity(text: String) { _state.update { it.copy(eActivityText = text) } }

    fun evaluateEActivity() {
        val lines = _state.value.eActivityText.lines().map { line ->
            val t = line.trim()
            if (t.startsWith("=")) {
                val res = runCatching { Evaluator(evalContext).evaluate(t.substring(1), false).formattedPrimary }.getOrElse { "ERR" }
                "$t  →  $res"
            } else line
        }
        _state.update { it.copy(eActivityRendered = lines) }
    }

    fun solveFinanceTvm(target: String) {
        val p = _state.value.tvm
        val msg = runCatching {
            when (target) {
                "PMT" -> {
                    val v = FinanceEngine.solveTvmPmt(p)
                    _state.update { it.copy(tvm = p.copy(pmt = v)) }
                    "PMT = ${"%.2f".format(v)} (N=${p.n.toInt()}, I%=${p.iPercent})"
                }
                "FV" -> {
                    val v = FinanceEngine.solveTvmFv(p)
                    _state.update { it.copy(tvm = p.copy(fv = v)) }
                    "FV = ${"%.2f".format(v)}"
                }
                "PV" -> {
                    val v = FinanceEngine.solveTvmPv(p)
                    _state.update { it.copy(tvm = p.copy(pv = v)) }
                    "PV = ${"%.2f".format(v)}"
                }
                else -> "N=${p.n}, I%=${p.iPercent}, PV=${p.pv}"
            }
        }.getOrElse { "Hata: ${it.message}" }
        _state.update { it.copy(finSummary = msg) }
        beep.play(BeepKind.CALC_DONE, _state.value.settings)
    }

    fun runProbSim(exp: SimExperiment, trials: Int) {
        val out = ProbSimEngine.run(exp, trials)
        _state.update { it.copy(probExperiment = exp, probTrials = trials, probOutcome = out) }
        beep.play(BeepKind.CALC_DONE, _state.value.settings)
    }

    fun updateConversion(cat: String? = null, from: String? = null, to: String? = null, valStr: String? = null) {
        _state.update {
            it.copy(
                convCategory = cat ?: it.convCategory,
                convFrom = from ?: it.convFrom,
                convTo = to ?: it.convTo,
                convValueInput = valStr ?: it.convValueInput
            )
        }
        runConversion()
    }

    fun cycleConversionCategory() {
        val cats = UnitsAndConstants.categories
        if (cats.isEmpty()) return
        val curIdx = cats.indexOf(_state.value.convCategory).coerceAtLeast(0)
        val nextCat = cats[(curIdx + 1) % cats.size]
        val unitsInCat = UnitsAndConstants.units.filter { it.category == nextCat }
        val fromSym = unitsInCat.getOrNull(0)?.symbol ?: _state.value.convFrom
        val toSym = unitsInCat.getOrNull(1)?.symbol ?: fromSym
        updateConversion(cat = nextCat, from = fromSym, to = toSym)
    }

    fun cycleConversionFrom() {
        val unitsInCat = UnitsAndConstants.units.filter { it.category == _state.value.convCategory }
        if (unitsInCat.isEmpty()) return
        val idx = unitsInCat.indexOfFirst { it.symbol == _state.value.convFrom }.coerceAtLeast(0)
        val next = unitsInCat[(idx + 1) % unitsInCat.size].symbol
        updateConversion(from = next)
    }

    fun cycleConversionTo() {
        val unitsInCat = UnitsAndConstants.units.filter { it.category == _state.value.convCategory }
        if (unitsInCat.isEmpty()) return
        val idx = unitsInCat.indexOfFirst { it.symbol == _state.value.convTo }.coerceAtLeast(0)
        val next = unitsInCat[(idx + 1) % unitsInCat.size].symbol
        updateConversion(to = next)
    }

    fun swapConversionUnits() {
        val st = _state.value
        updateConversion(from = st.convTo, to = st.convFrom)
    }

    fun runConversion() {
        val st = _state.value
        val v = st.convValueInput.replace(',', '.').toDoubleOrNull()
        if (v == null) {
            _state.update { it.copy(convResultText = "— ${st.convTo}") }
            return
        }
        val res = runCatching {
            val out = UnitsAndConstants.convert(v, st.convFrom, st.convTo)
            "${NumberFormatter.formatDoubleShort(out)} ${st.convTo}"
        }.getOrElse { it.message ?: "Hata" }
        _state.update { it.copy(convResultText = res) }
    }

    fun updateChemFormula(formula: String) {
        val res = runCatching { "${UnitsAndConstants.molarMass(formula)} g/mol" }.getOrElse { "Hata: ${it.message}" }
        _state.update { it.copy(chemFormulaInput = formula, chemResultText = res) }
    }

    // --- Distribution (OS 3.80 Official Slot N) ---
    fun selectDistributionMode(mode: Int) {
        val defaultParams = when (mode) {
            0 -> "1.96, 0, 1"     // x, mu, sigma
            1 -> "2.0, 10"        // t, df
            2 -> "3.84, 1"        // x, df
            3 -> "3, 10, 0.5"     // k, n, p
            else -> "4, 3.0"      // k, lambda
        }
        _state.update { it.copy(distSubMode = mode.coerceIn(0, 4), distParamsInput = defaultParams) }
        calculateDistribution()
    }

    fun calculateDistribution(silent: Boolean = false) {
        val st = _state.value
        val p = st.distParamsInput.split(",", " ").mapNotNull { it.trim().toDoubleOrNull() }
        val lines = runCatching {
            when (st.distSubMode) {
                0 -> {
                    val x = p.getOrElse(0) { 1.96 }
                    val mu = p.getOrElse(1) { 0.0 }
                    val sigma = p.getOrElse(2) { 1.0 }
                    val pdf = StatsEngine.normalPdf(x, mu, sigma)
                    val cdf = StatsEngine.normalCdf(x, mu, sigma)
                    val invP = if (x > 0.0 && x < 1.0) x else 0.975
                    val inv = StatsEngine.normalInvCdf(invP, mu, sigma)
                    listOf(
                        "Normal (μ=${NumberFormatter.formatDoubleShort(mu)}, σ=${NumberFormatter.formatDoubleShort(sigma)})",
                        "Npd(x=${NumberFormatter.formatDoubleShort(x)}) = ${"%.6f".format(pdf)}",
                        "Ncd(X≤${NumberFormatter.formatDoubleShort(x)}) = ${"%.6f".format(cdf)}",
                        "InvN(p=${NumberFormatter.formatDoubleShort(invP)}) = ${"%.5f".format(inv)}"
                    )
                }
                1 -> {
                    val t = p.getOrElse(0) { 2.0 }
                    val df = p.getOrElse(1) { 10.0 }
                    val pdf = StatsEngine.studentTPdf(t, df)
                    val cdf = StatsEngine.studentTCdf(t, df)
                    val p2 = 2.0 * (1.0 - StatsEngine.studentTCdf(kotlin.math.abs(t), df))
                    listOf(
                        "Student-t (df=${NumberFormatter.formatDoubleShort(df)})",
                        "tpd(t=${NumberFormatter.formatDoubleShort(t)}) = ${"%.6f".format(pdf)}",
                        "tcd(T≤${NumberFormatter.formatDoubleShort(t)}) = ${"%.6f".format(cdf)}",
                        "2-Tail p = ${"%.6f".format(p2)}"
                    )
                }
                2 -> {
                    val x = p.getOrElse(0) { 3.84 }
                    val df = p.getOrElse(1) { 1.0 }
                    val pdf = StatsEngine.chiSquarePdf(x, df)
                    val cdf = StatsEngine.chiSquareCdf(x, df)
                    listOf(
                        "Chi-Square χ² (df=${NumberFormatter.formatDoubleShort(df)})",
                        "χ²pd(x=${NumberFormatter.formatDoubleShort(x)}) = ${"%.6f".format(pdf)}",
                        "χ²cd(X≤${NumberFormatter.formatDoubleShort(x)}) = ${"%.6f".format(cdf)}",
                        "P(X≥x) = ${"%.6f".format((1.0 - cdf).coerceIn(0.0, 1.0))}"
                    )
                }
                3 -> {
                    val k = p.getOrElse(0) { 3.0 }.toInt()
                    val n = p.getOrElse(1) { 10.0 }.toInt().coerceAtLeast(1)
                    val prob = p.getOrElse(2) { 0.5 }.coerceIn(0.0, 1.0)
                    val pmf = StatsEngine.binomialPmf(k, n, prob)
                    val cdf = StatsEngine.binomialCdf(k, n, prob)
                    listOf(
                        "Binomial (n=$n, p=${NumberFormatter.formatDoubleShort(prob)})",
                        "Bpd(X=$k) = ${"%.6f".format(pmf)}",
                        "Bcd(X≤$k) = ${"%.6f".format(cdf)}",
                        "E[X]=${NumberFormatter.formatDoubleShort(n * prob)}  σ=${"%.4f".format(kotlin.math.sqrt(n * prob * (1.0 - prob)))}"
                    )
                }
                else -> {
                    val k = p.getOrElse(0) { 4.0 }.toInt().coerceAtLeast(0)
                    val lam = p.getOrElse(1) { 3.0 }
                    val pmf = StatsEngine.poissonPmf(k, lam)
                    val cdf = StatsEngine.poissonCdf(k, lam)
                    listOf(
                        "Poisson (λ=${NumberFormatter.formatDoubleShort(lam)})",
                        "Ppd(X=$k) = ${"%.6f".format(pmf)}",
                        "Pcd(X≤$k) = ${"%.6f".format(cdf)}",
                        "E[X]=Var=${NumberFormatter.formatDoubleShort(lam)}"
                    )
                }
            }
        }.getOrElse { listOf("Hata: ${it.message}") }
        _state.update { it.copy(distOutputLines = lines) }
        if (!silent) beep.play(BeepKind.CALC_DONE, st.settings)
    }

    fun setGeometryPreset(kind: String, params: String) {
        _state.update { it.copy(geoShapeKind = kind, geoParamsInput = params) }
        buildGeometryShape()
    }

    fun buildGeometryShape() {
        val st = _state.value
        val p = st.geoParamsInput.split(",", " ").mapNotNull { it.trim().toDoubleOrNull() }
        runCatching {
            val res = when (st.geoShapeKind) {
                "Üçgen" -> GeometryEngine.triangleSSS(p.getOrElse(0) { 3.0 }, p.getOrElse(1) { 4.0 }, p.getOrElse(2) { 5.0 })
                "Kare" -> GeometryEngine.square(p.getOrElse(0) { 4.0 })
                "Dikdörtgen" -> GeometryEngine.rectangle(p.getOrElse(0) { 6.0 }, p.getOrElse(1) { 4.0 })
                "Çember" -> GeometryEngine.circle(p.getOrElse(0) { 5.0 }, p.getOrElse(1) { 360.0 })
                "Elips" -> GeometryEngine.ellipse(p.getOrElse(0) { 5.0 }, p.getOrElse(1) { 3.0 })
                "Çokgen" -> GeometryEngine.regularPolygon(p.getOrElse(0) { 6.0 }.toInt(), p.getOrElse(1) { 4.0 })
                "Silindir", "Küp", "Küre", "Koni", "Prizma" -> GeometryEngine.solid3D(st.geoShapeKind, p.getOrElse(0) { 3.0 }, p.getOrElse(1) { 6.0 }, p.getOrElse(2) { 4.0 })
                else -> GeometryEngine.triangleSSS(3.0, 4.0, 5.0)
            }
            _state.update { it.copy(geoResult = res) }
            beep.play(BeepKind.CALC_DONE, st.settings)
        }.onFailure { err ->
            beep.play(BeepKind.ERROR, st.settings)
            _state.update { it.copy(warningBanner = err.message) }
        }
    }

    private fun analyzeEconCsv() {
        val pts = _state.value.econCsvInput.lines().mapNotNull { l ->
            val p = l.split(",").mapNotNull { it.trim().toDoubleOrNull() }
            if (p.size >= 2) p[0] to p[1] else null
        }
        if (pts.size >= 2) {
            val reg = StatsEngine.regression(pts.map { it.first }, pts.map { it.second }, RegressionType.LINEAR)
            _state.update { it.copy(econSummary = "N=${pts.size}, ${reg.formulaText}, r²=${"%.4f".format(reg.r2)}") }
        }
    }

    // --- System, Exam Mode, Sound Test, PNG Capture, Long Compute ---
    fun toggleExamMode(codeAttempt: String? = null) {
        val st = _state.value
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        if (!st.settings.examModeActive) {
            updateSettings { it.copy(examModeActive = true, examStartTimeMs = System.currentTimeMillis()) }
            viewModelScope.launch { settingsStore.appendExamLog("GİRİŞ: ${sdf.format(Date())}") }
            beep.play(BeepKind.EXAM_TOGGLE, st.settings)
            _state.update { it.copy(statusToast = "Sınav modu açıldı (Çıkış kodu: 1234)") }
        } else if (codeAttempt == null) {
            _state.update { it.copy(overlay = OverlayPanel.EXAM_EXIT, examExitCodeInput = "", warningBanner = null) }
        } else if (codeAttempt == st.settings.examExitCode) {
            updateSettings { it.copy(examModeActive = false, examStartTimeMs = 0L) }
            viewModelScope.launch { settingsStore.appendExamLog("ÇIKIŞ: ${sdf.format(Date())}") }
            beep.play(BeepKind.EXAM_TOGGLE, st.settings)
            _state.update { it.copy(overlay = OverlayPanel.NONE, examExitCodeInput = "", statusToast = "Sınav modu kapatıldı") }
        } else {
            beep.play(BeepKind.ERROR, st.settings)
            _state.update { it.copy(warningBanner = "Hatalı sınav çıkış kodu") }
        }
    }

    fun toggleBeepBit(kind: BeepKind) {
        updateSettings { s -> s.copy(beepMask = s.beepMask xor (1 shl kind.bitIndex)) }
    }

    fun captureLcdPng() {
        viewModelScope.launch(Dispatchers.IO) {
            val st = _state.value
            val lines = st.runLines.takeLast(6).flatMap { listOf(it.expr, "  = ${it.resultPrimary}") }
            val bmp = com.example.cghesap.ui.lcd.PixelFontRenderer.renderSnapshotBitmap(st.activeApp.titleEn, lines, softKeyLabels())
            val outFile = File(app.cacheDir, "lcd_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
            _state.update { it.copy(statusToast = "PNG kaydedildi: ${outFile.name}") }
        }
    }

    fun rotateGraph3D(deltaYaw: Float, deltaPitch: Float) {
        _state.update {
            it.copy(
                graph3DYaw = it.graph3DYaw + deltaYaw,
                graph3DPitch = (it.graph3DPitch + deltaPitch).coerceIn(5f, 80f)
            )
        }
    }

    fun requestGalleryPicker() {
        _state.update { it.copy(galleryPickerNonce = it.galleryPickerNonce + 1) }
    }

    fun setPicturePlotUri(uri: String?) {
        _state.update { it.copy(picturePlotUri = uri, statusToast = if (uri != null) "Görsel yüklendi (F2: ÇİZ)" else "Görsel temizlendi") }
    }

    private fun exportBackupToCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val json = repo.exportBackupJson()
            val file = File(app.cacheDir, "cghesap_backup.cgbackup")
            file.writeText(json)
            _state.update { it.copy(statusToast = "Yedek hazır: ${file.name} (${json.length} B)") }
        }
    }

    private fun importBackupFromCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(app.cacheDir, "cghesap_backup.cgbackup")
            if (!file.exists()) {
                _state.update { it.copy(statusToast = "Önce F1 ile yedek oluşturun") }
                return@launch
            }
            runCatching {
                repo.importBackupJson(file.readText())
                _state.update { it.copy(statusToast = "Yedek geri yüklendi") }
            }.onFailure { err ->
                _state.update { it.copy(warningBanner = "İçe aktarma hatası: ${err.message}") }
            }
        }
    }
}
