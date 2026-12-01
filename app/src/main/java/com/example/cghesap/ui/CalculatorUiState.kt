package com.example.cghesap.ui

import com.example.cghesap.data.HistoryEntry
import com.example.cghesap.engine.base.WordSize
import com.example.cghesap.engine.core.*
import com.example.cghesap.engine.finance.TvmParams
import com.example.cghesap.engine.graph.ConicInfo
import com.example.cghesap.engine.graph.GSolveResult
import com.example.cghesap.engine.graph.GraphFunction
import com.example.cghesap.engine.graph.ViewWindow
import com.example.cghesap.engine.prob.SimExperiment
import com.example.cghesap.engine.prob.SimOutcome
import com.example.cghesap.engine.program.DrawCommand
import com.example.cghesap.engine.stats.OneVarStats
import com.example.cghesap.engine.stats.RegressionResult
import com.example.cghesap.engine.stats.RegressionType
import com.example.cghesap.geometry.GeoShapeResult
import com.example.cghesap.geometry.GeometryEngine
import com.example.cghesap.ui.keypad.ModifierState
import com.example.cghesap.ui.screens.CalcAppId

data class CalcDialogError(
    val type: CalcErrorType,
    val detail: String,
    val errorPos: Int = -1
)

enum class OverlayPanel { NONE, SETUP, OPTN, VARS, CATALOG, EXAM_EXIT }

data class RunMatrixLine(
    val expr: String,
    val resultPrimary: String,
    val resultDecimal: String,
    val resultExact: String? = null,
    val showExact: Boolean = true
)

data class CalculatorUiState(
    val activeApp: CalcAppId = CalcAppId.MAIN_MENU,
    val menuSelectionIndex: Int = 0,
    val modifierState: ModifierState = ModifierState.NONE,
    val settings: CalcSettings = CalcSettings(),
    val overlay: OverlayPanel = OverlayPanel.NONE,
    val optnCategoryIndex: Int = 0,
    val errorDialog: CalcDialogError? = null,
    val warningBanner: String? = null,
    val statusToast: String? = null,
    val isBusy: Boolean = false,
    val busyProgress: Float = 0f,
    val batteryPercent: Int = 92,

    // Editor state
    val inputText: String = "",
    val cursorPos: Int = 0,
    val insertMode: Boolean = true,
    val clipboard: String = "",

    // Run-Matrix
    val runLines: List<RunMatrixLine> = emptyList(),
    val runSoftKeyPage: Int = 0,
    val baseValue: Long = 255L,
    val baseWordSize: WordSize = WordSize.BIT_32,
    val historyEntries: List<HistoryEntry> = emptyList(),

    // Graph (Y1..Y6 matching OS 3.80) / Dyna / Table / Recursion / Conic / 3D
    val graphFunctions: List<GraphFunction> = listOf(
        GraphFunction(1, "sin(x)", colorIndex = 0, enabled = true),
        GraphFunction(2, "0.5*x^2-1", colorIndex = 1, enabled = true),
        GraphFunction(3, "", colorIndex = 2, enabled = false),
        GraphFunction(4, "", colorIndex = 3, enabled = false),
        GraphFunction(5, "", colorIndex = 4, enabled = false),
        GraphFunction(6, "", colorIndex = 5, enabled = false)
    ),
    val graphShowingPlot: Boolean = false,
    val graphGSolvMenuOpen: Boolean = false,
    val graphSelectedIdx: Int = 0,
    val viewWindow: ViewWindow = ViewWindow.INITIAL,
    val traceActive: Boolean = false,
    val traceX: Double = 0.0,
    val gSolveResult: GSolveResult? = null,
    val dynaParamA: Double = 1.0,
    val dynaPlaying: Boolean = false,
    val dynaExpr: String = "A*sin(x)",
    val tableStart: Double = -3.0,
    val tableEnd: Double = 3.0,
    val tableStep: Double = 1.0,
    val recursionRule: String = "2*an+1",
    val recursionA0: Double = 1.0,
    val conicKind: String = "Elips",
    val conicH: Double = 0.0,
    val conicK: Double = 0.0,
    val conicA: Double = 4.0,
    val conicB: Double = 2.5,
    val conicInfo: ConicInfo? = null,
    val graph3DExpr: String = "sin(sqrt(x^2+y^2))",
    val graph3DYaw: Float = 35f,
    val graph3DPitch: Float = 28f,

    // Statistics
    val statList1: List<Double> = listOf(12.0, 15.0, 18.0, 22.0, 25.0, 29.0),
    val statList2: List<Double> = listOf(2.1, 2.9, 3.6, 4.5, 5.1, 6.0),
    val statOneVar: OneVarStats? = null,
    val statRegType: RegressionType = RegressionType.LINEAR,
    val statRegResult: RegressionResult? = null,
    val statSubTab: Int = 0, // 0: List, 1: 1-Var, 2: Reg, 3: Dist/Test

    // Distribution (OS 3.80 Official Slot N)
    val distSubMode: Int = 0, // 0: Normal, 1: Student-t, 2: Chi-Square, 3: Binomial, 4: Poisson
    val distParamsInput: String = "1.96, 0, 1",
    val distOutputLines: List<String> = emptyList(),

    // Equation
    val eqSubMode: Int = 0, // 0: Linear, 1: Poly, 2: Solver, 3: ODE
    val eqPolyInput: String = "1, -5, 6",
    val eqSolverInput: String = "x^2 + 3*x - 10",
    val eqSolverGuess: String = "1",
    val eqOutputLines: List<String> = listOf("F1:Simul  F2:Poly  F3:Solver  F4:ODE"),

    // Program & Python & eActivity & Spreadsheet
    val basicCode: String = com.example.cghesap.engine.program.BasicInterpreter.SAMPLE_PRIME_CHECK,
    val basicInputArg: String = "17",
    val basicOutput: List<String> = emptyList(),
    val basicDraws: List<DrawCommand> = emptyList(),
    val pythonCode: String = com.example.cghesap.engine.python.MiniPythonInterpreter.SAMPLE_SCRIPT,
    val pythonOutput: List<String> = emptyList(),
    val pythonDraws: List<DrawCommand> = emptyList(),
    val eActivityText: String = "# Fizik Notu\n=9.80665*5^2/2\n# Kinetik enerji\n=0.5*10*12^2",
    val eActivityRendered: List<String> = emptyList(),
    val sheetSelectedCell: String = "A1",
    val sheetVersion: Int = 0,

    // Financial
    val tvm: TvmParams = TvmParams(),
    val finSubTab: Int = 0, // 0: TVM, 1: Amort, 2: CashFlow, 3: KDV/Kur
    val finSummary: String = "TVM hazır. F6 ile PMT çözün.",

    // Probability Simulation
    val probExperiment: SimExperiment = SimExperiment.DICE,
    val probTrials: Int = 100,
    val probOutcome: SimOutcome? = null,

    // Conversion / Constants / Chemistry / Date
    val convSubTab: Int = 0, // 0: Birim, 1: Sabitler, 2: Mol Kütlesi, 3: Tarih
    val convCategory: String = "Uzunluk",
    val convFrom: String = "km",
    val convTo: String = "m",
    val convValueInput: String = "5",
    val convResultText: String = "5000 m",
    val chemFormulaInput: String = "H2SO4",
    val chemResultText: String = "98.079 g/mol",

    // Geometry
    val geoShapeKind: String = "Üçgen",
    val geoParamsInput: String = "3, 4, 5",
    val geoResult: GeoShapeResult = GeometryEngine.triangleSSS(3.0, 4.0, 5.0),

    // Picture Plot
    val picturePlotUri: String? = null,
    val galleryPickerNonce: Int = 0,

    // E-CON4 CSV Sensor
    val econCsvInput: String = "0,10.2\n1,12.5\n2,15.1\n3,14.8\n4,18.0",
    val econSummary: String = "CSV verisi hazır (5 nokta)",

    // Memory / System / Exam
    val memorySubTab: Int = 0, // 0: Değişkenler, 1: Geçmiş
    val systemSubTab: Int = 0, // 0: Ana, 1: Power, 2: Version
    val examLog: String = "",
    val examExitCodeInput: String = ""
)
