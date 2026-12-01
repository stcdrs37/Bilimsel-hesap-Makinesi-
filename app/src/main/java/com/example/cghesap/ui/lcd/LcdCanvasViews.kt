package com.example.cghesap.ui.lcd

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cghesap.engine.core.EvalContext
import com.example.cghesap.engine.core.NumberFormatter
import com.example.cghesap.engine.graph.GraphEngine
import com.example.cghesap.engine.graph.GraphFunction
import com.example.cghesap.engine.graph.GSolveResult
import com.example.cghesap.engine.graph.ViewWindow
import com.example.cghesap.geometry.GeoShapeResult
import com.example.cghesap.ui.CalculatorUiState
import com.example.cghesap.ui.keypad.ModifierState
import com.example.cghesap.ui.screens.CalcAppId
import com.example.cghesap.ui.theme.CgPalette
import kotlin.math.*

private val NoPadStyle = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))

/**
 * Authentic OS 3.80 Top LCD Status Bar:
 * Left: Segmented Battery + Math/Line + Deg/Rad/Gra + Norm1 + d/c + Real/a+bi (+ S / A / EXAM).
 * Right: Active mode title (MAIN MENU, Run-Matrix, Graph, etc.).
 */
@Composable
fun LcdStatusBar(state: CalculatorUiState, modifier: Modifier = Modifier) {
    val s = state.settings
    val barBg = if (s.examModeActive) Color(0xFFDCFCE7) else Color(0xFFE6EDF7)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp)
            .background(barBg)
            .border(0.5.dp, Color(0xFFB8C7DC))
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.weight(1f).padding(end = 4.dp)
        ) {
            LcdBatteryIcon(percent = state.batteryPercent)
            if (state.modifierState == ModifierState.SHIFT) {
                StatusChip("S", Color(0xFFD97706), Color.White)
            }
            if (state.modifierState == ModifierState.ALPHA) {
                StatusChip("A", Color(0xFFDB2777), Color.White)
            }
            if (state.modifierState == ModifierState.ALPHA_LOCK) {
                StatusChip("A-L", Color(0xFFBE185D), Color.White)
            }
            if (s.examModeActive) {
                StatusChip("EXAM", Color(0xFF15803D), Color.White)
            }
            OsStatusFlag(s.inputMode.shortLabel)
            OsStatusFlag(s.angleUnit.shortLabel)
            OsStatusFlag(s.displayFormat.shortLabel)
            OsStatusFlag("d/c")
            OsStatusFlag(s.complexMode.shortLabel)
            if (state.isBusy) {
                Text(
                    "●",
                    color = Color(0xFFDC2626),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    style = NoPadStyle,
                    maxLines = 1
                )
            }
        }
        Text(
            text = state.activeApp.titleEn,
            color = Color(0xFF0F172A),
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            style = NoPadStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LcdBatteryIcon(percent: Int) {
    val bars = when {
        percent >= 70 -> 3
        percent >= 35 -> 2
        percent >= 12 -> 1
        else -> 0
    }
    Canvas(modifier = Modifier.width(15.dp).height(9.dp)) {
        val bodyW = size.width - 2.2f
        val bodyH = size.height
        val outline = Color(0xFF1E293B)
        drawRect(outline, Offset(0f, 0.5f), Size(bodyW, bodyH - 1f), style = Stroke(1.2f))
        drawRect(outline, Offset(bodyW, bodyH * 0.28f), Size(2.2f, bodyH * 0.44f))
        val fillCol = if (bars <= 1) Color(0xFFDC2626) else Color(0xFF15803D)
        val segW = (bodyW - 4.5f) / 3f
        for (i in 0 until bars) {
            drawRect(fillCol, Offset(1.8f + i * (segW + 0.8f), 2f), Size(segW - 0.5f, bodyH - 4f))
        }
    }
}

@Composable
private fun OsStatusFlag(text: String) {
    Text(
        text = text,
        color = Color(0xFF1E293B),
        fontSize = 8.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        style = NoPadStyle,
        maxLines = 1
    )
}

@Composable
private fun StatusChip(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(2.dp))
            .background(bg)
            .padding(horizontal = 3.dp, vertical = 0.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            style = NoPadStyle,
            maxLines = 1
        )
    }
}

/**
 * Authentic OS 3.80 Bottom LCD Soft-Key Bar (F1..F6 dark-bordered chamfered tabs).
 */
@Composable
fun LcdSoftKeyBar(
    labels: List<String>,
    activeIndex: Int = -1,
    onSoftKeyTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(21.dp)
            .background(Color(0xFFE2E8F0))
            .border(0.6.dp, Color(0xFF334155))
            .padding(horizontal = 2.dp, vertical = 1.5.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (i in 0 until 6) {
            val lbl = labels.getOrElse(i) { "" }
            val active = i == activeIndex && lbl.isNotEmpty()
            val isSubMenuTab = lbl == "▷" || lbl == "◁"
            val tabBg = when {
                active -> Color(0xFF1D56C8)
                lbl.isEmpty() -> Color.Transparent
                isSubMenuTab -> Color(0xFF334155)
                else -> Color(0xFFF8FAFC)
            }
            val tabFg = when {
                active || isSubMenuTab -> Color.White
                else -> Color(0xFF0F172A)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("lcd_soft_f${i + 1}")
                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp, bottomStart = 0.dp, bottomEnd = 0.dp))
                    .background(tabBg)
                    .border(
                        width = if (lbl.isNotEmpty()) 1.dp else 0.dp,
                        color = if (active) Color(0xFF0F172A) else Color(0xFF1E293B),
                        shape = RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)
                    )
                    .clickable(enabled = lbl.isNotEmpty()) { onSoftKeyTap(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = lbl,
                    color = tabFg,
                    fontSize = 8.2.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    style = NoPadStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}

/**
 * Authentic OS 3.80 Main Menu: 23 Official Apps (1–9, A–N) in a clean 4×3 icon grid,
 * top-right shortcut badge, solid #1D56C8 active tile, scrollbar, and footer status strip.
 */
@Composable
fun MainMenuLcdGrid(
    selectedIndex: Int,
    examActive: Boolean,
    onSelectApp: (CalcAppId) -> Unit,
    modifier: Modifier = Modifier
) {
    val apps = CalcAppId.menuApps
    val safeIdx = selectedIndex.coerceIn(0, apps.lastIndex)
    val selectedApp = apps[safeIdx]
    val gridState = rememberLazyGridState()

    LaunchedEffect(safeIdx) {
        val visible = gridState.layoutInfo.visibleItemsInfo
        val isFullyVisible = visible.any {
            it.index == safeIdx &&
                it.offset.y >= 0 &&
                (it.offset.y + it.size.height) <= gridState.layoutInfo.viewportEndOffset
        }
        if (!isFullyVisible) {
            gridState.animateScrollToItem(safeIdx)
        }
    }

    Column(modifier = modifier.fillMaxSize().background(Color.White)) {
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 5.dp, top = 4.dp, end = 2.dp, bottom = 2.dp)
                    .testTag("main_menu_grid"),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(apps) { idx, app ->
                    val selected = idx == safeIdx
                    val blocked = examActive && app.blockedInExam
                    Box(
                        modifier = Modifier
                            .testTag("menu_app_${app.name.lowercase()}")
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (selected) Color(0xFF1D56C8) else if (blocked) Color(0xFFE2E8F0) else Color(0xFFF8FAFC))
                            .border(
                                width = if (selected) 1.5.dp else 0.8.dp,
                                color = if (selected) Color(0xFF0F2F7A) else Color(0xFFCBD5E1),
                                shape = RoundedCornerShape(4.dp)
                            )
                            .clickable { onSelectApp(app) }
                            .padding(horizontal = 3.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = app.shortcut,
                            color = if (selected) Color(0xFFFDE047) else Color(0xFF475569),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            style = NoPadStyle,
                            modifier = Modifier.align(Alignment.TopEnd)
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            CustomAppVectorIcon(
                                app = app,
                                tint = if (selected) Color.White else if (blocked) Color(0xFF94A3B8) else app.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = app.titleEn,
                                color = if (selected) Color.White else Color(0xFF0F172A),
                                fontSize = 8.2.sp,
                                fontWeight = FontWeight.Bold,
                                style = NoPadStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            val totalRows = (apps.size + 3) / 4
            val currentRow = safeIdx / 4
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp, horizontal = 0.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFDDE5F0))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val thumbH = (size.height / totalRows).coerceAtLeast(12f)
                    val travel = (size.height - thumbH).coerceAtLeast(0f)
                    val topY = if (totalRows > 1) travel * currentRow / (totalRows - 1) else 0f
                    drawRect(
                        color = Color(0xFF1D56C8),
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, thumbH)
                    )
                }
            }
        }

        // Thin OS 3.80 Main Menu footer (replaces fake F1..F6 bar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(17.dp)
                .background(Color(0xFFE8EFFA))
                .border(0.5.dp, Color(0xFFB8C7DC))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "[${selectedApp.shortcut}] ${selectedApp.titleEn} • [EXE] Open",
                color = Color(0xFF1E3A8A),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                style = NoPadStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).testTag("main_menu_selected_summary")
            )
            Text(
                text = "${safeIdx + 1}/${apps.size}",
                color = Color(0xFF475569),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                style = NoPadStyle
            )
        }
    }
}

@Composable
private fun CustomAppVectorIcon(app: CalcAppId, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val stroke = Stroke(width = 1.5f)
        when (app) {
            CalcAppId.RUN_MATRIX -> {
                drawLine(tint, Offset(2f, h * 0.3f), Offset(w * 0.45f, h * 0.3f), 1.4f)
                drawLine(tint, Offset(w * 0.23f, h * 0.1f), Offset(w * 0.23f, h * 0.5f), 1.4f)
                drawLine(tint, Offset(w * 0.55f, h * 0.3f), Offset(w - 2f, h * 0.3f), 1.4f)
                drawLine(tint, Offset(2f, h * 0.72f), Offset(w * 0.45f, h * 0.72f), 1.4f)
                drawLine(tint, Offset(w * 0.55f, h * 0.65f), Offset(w - 2f, h * 0.65f), 1.4f)
                drawLine(tint, Offset(w * 0.55f, h * 0.85f), Offset(w - 2f, h * 0.85f), 1.4f)
            }
            CalcAppId.GRAPH, CalcAppId.DYNAMIC_GRAPH -> {
                drawLine(tint, Offset(1.5f, h / 2), Offset(w - 1.5f, h / 2), 1f)
                drawLine(tint, Offset(w / 2, 1.5f), Offset(w / 2, h - 1.5f), 1f)
                val p = Path().apply {
                    moveTo(2f, h * 0.75f); cubicTo(w * 0.35f, 0f, w * 0.65f, h, w - 2, h * 0.25f)
                }
                drawPath(p, tint, style = stroke)
            }
            CalcAppId.STATISTICS, CalcAppId.PROB_SIM -> {
                drawRect(tint, Offset(2f, h * 0.52f), Size(w * 0.22f, h * 0.43f))
                drawRect(tint, Offset(w * 0.39f, h * 0.18f), Size(w * 0.22f, h * 0.77f))
                drawRect(tint, Offset(w * 0.74f, h * 0.35f), Size(w * 0.22f, h * 0.6f))
            }
            CalcAppId.SPREADSHEET, CalcAppId.TABLE -> {
                drawRect(tint, Offset(2f, 2f), Size(w - 4, h - 4), style = stroke)
                drawLine(tint, Offset(2f, h * 0.36f), Offset(w - 2f, h * 0.36f), 1.1f)
                drawLine(tint, Offset(2f, h * 0.68f), Offset(w - 2f, h * 0.68f), 1.1f)
                drawLine(tint, Offset(w * 0.45f, 2f), Offset(w * 0.45f, h - 2f), 1.1f)
            }
            CalcAppId.GEOMETRY, CalcAppId.CONIC_GRAPH -> {
                val p = Path().apply { moveTo(w / 2, 2f); lineTo(w - 2, h - 2); lineTo(2f, h - 2); close() }
                drawPath(p, tint, style = stroke)
                drawCircle(tint, w * 0.16f, Offset(w / 2, h * 0.64f), style = Stroke(1.1f))
            }
            CalcAppId.GRAPH_3D -> {
                drawRect(tint, Offset(2.5f, 5.5f), Size(w * 0.52f, h * 0.52f), style = stroke)
                drawRect(tint, Offset(w * 0.36f, 2f), Size(w * 0.52f, h * 0.52f), style = stroke)
                drawLine(tint, Offset(2.5f, 5.5f), Offset(w * 0.36f, 2f), 1.1f)
            }
            CalcAppId.EQUATION, CalcAppId.RECURSION -> {
                drawLine(tint, Offset(2f, h * 0.25f), Offset(w * 0.45f, h * 0.75f), 1.5f)
                drawLine(tint, Offset(w * 0.45f, h * 0.25f), Offset(2f, h * 0.75f), 1.5f)
                drawLine(tint, Offset(w * 0.58f, h * 0.4f), Offset(w - 2f, h * 0.4f), 1.5f)
                drawLine(tint, Offset(w * 0.58f, h * 0.65f), Offset(w - 2f, h * 0.65f), 1.5f)
            }
            CalcAppId.PROGRAM, CalcAppId.PYTHON -> {
                val p = Path().apply { moveTo(2.5f, h * 0.25f); lineTo(w * 0.45f, h * 0.5f); lineTo(2.5f, h * 0.75f) }
                drawPath(p, tint, style = stroke)
                drawLine(tint, Offset(w * 0.52f, h * 0.75f), Offset(w - 2f, h * 0.75f), 1.6f)
            }
            CalcAppId.FINANCIAL -> {
                drawCircle(tint, w * 0.36f, Offset(w / 2, h / 2), style = stroke)
                drawLine(tint, Offset(w / 2, h * 0.22f), Offset(w / 2, h * 0.78f), 1.4f)
            }
            CalcAppId.CONVERSION, CalcAppId.LINK -> {
                drawLine(tint, Offset(2f, h * 0.35f), Offset(w - 3f, h * 0.35f), 1.5f)
                drawLine(tint, Offset(w - 6f, h * 0.18f), Offset(w - 2.5f, h * 0.35f), 1.5f)
                drawLine(tint, Offset(w - 2f, h * 0.68f), Offset(3f, h * 0.68f), 1.5f)
                drawLine(tint, Offset(6f, h * 0.85f), Offset(2.5f, h * 0.68f), 1.5f)
            }
            CalcAppId.SYSTEM, CalcAppId.MEMORY -> {
                drawCircle(tint, w * 0.34f, Offset(w / 2, h / 2), style = stroke)
                drawCircle(tint, w * 0.12f, Offset(w / 2, h / 2))
            }
            CalcAppId.PICTURE_PLOT -> {
                drawRect(tint, Offset(2f, 3.5f), Size(w - 4, h - 7), style = stroke)
                val mountain = Path().apply {
                    moveTo(3.5f, h - 4.5f)
                    lineTo(w * 0.38f, h * 0.45f)
                    lineTo(w * 0.62f, h * 0.68f)
                    lineTo(w * 0.78f, h * 0.52f)
                    lineTo(w - 3.5f, h - 4.5f)
                }
                drawPath(mountain, tint, style = Stroke(1.3f))
            }
            CalcAppId.DISTRIBUTION -> {
                // Normal bell curve
                drawLine(tint, Offset(2f, h * 0.82f), Offset(w - 2f, h * 0.82f), 1.1f)
                val bell = Path().apply {
                    moveTo(2f, h * 0.8f)
                    cubicTo(w * 0.30f, h * 0.8f, w * 0.34f, h * 0.16f, w * 0.5f, h * 0.16f)
                    cubicTo(w * 0.66f, h * 0.16f, w * 0.70f, h * 0.8f, w - 2f, h * 0.8f)
                }
                drawPath(bell, tint, style = stroke)
            }
            else -> {
                drawRect(tint, Offset(2.5f, 2f), Size(w - 5f, h - 4f), style = stroke)
                drawLine(tint, Offset(4.5f, h * 0.35f), Offset(w - 4.5f, h * 0.35f), 1.2f)
                drawLine(tint, Offset(4.5f, h * 0.62f), Offset(w - 4.5f, h * 0.62f), 1.2f)
            }
        }
    }
}

/**
 * 2D Interactive Graph Canvas (grid, axes, Y1..Y4 color curves, Trace crosshair, G-Solve highlight).
 */
@Composable
fun Graph2DLcdCanvas(
    functions: List<GraphFunction>,
    ctx: EvalContext,
    win: ViewWindow,
    showGrid: Boolean,
    showAxes: Boolean,
    colorBlind: Boolean,
    traceActive: Boolean,
    traceX: Double,
    gSolve: GSolveResult?,
    modifier: Modifier = Modifier
) {
    val angleUnit = ctx.settings.angleUnit
    val sampledCurves = remember(functions, win, angleUnit) {
        functions
            .filter { it.enabled && it.expr.isNotBlank() }
            .map { fn -> fn.colorIndex to GraphEngine.sampleY(fn.expr, ctx, win, samples = 220) }
    }
    val traceY = remember(traceActive, traceX, functions, angleUnit) {
        if (!traceActive) Double.NaN
        else {
            val first = functions.firstOrNull { it.enabled && it.expr.isNotBlank() }
            if (first != null) {
                runCatching { com.example.cghesap.engine.core.Evaluator(ctx).evaluateDouble(first.expr, "x", traceX) }
                    .getOrDefault(Double.NaN)
            } else Double.NaN
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Color.White)
    ) {
        clipRect {
            val w = size.width; val h = size.height
            val xSpan = (win.xMax - win.xMin).takeIf { it > 0.0 } ?: 1.0
            val ySpan = (win.yMax - win.yMin).takeIf { it > 0.0 } ?: 1.0
            val maxSegmentJumpY = ySpan * 8.0
            fun sx(x: Double) = ((x - win.xMin) / xSpan * w).toFloat()
            fun sy(y: Double) = ((win.yMax - y) / ySpan * h).toFloat()

            if (showGrid) {
                var gx = ceil(win.xMin / win.xScale) * win.xScale
                var guard = 0
                while (gx <= win.xMax && guard++ < 50) {
                    val px = sx(gx)
                    drawLine(CgPalette.LcdGridLine, Offset(px, 0f), Offset(px, h), 1f)
                    gx += win.xScale
                }
                var gy = ceil(win.yMin / win.yScale) * win.yScale
                guard = 0
                while (gy <= win.yMax && guard++ < 50) {
                    val py = sy(gy)
                    drawLine(CgPalette.LcdGridLine, Offset(0f, py), Offset(w, py), 1f)
                    gy += win.yScale
                }
            }
            if (showAxes) {
                val y0 = sy(0.0); val x0 = sx(0.0)
                if (y0 in 0f..h) drawLine(CgPalette.LcdAxis, Offset(0f, y0), Offset(w, y0), 1.6f)
                if (x0 in 0f..w) drawLine(CgPalette.LcdAxis, Offset(x0, 0f), Offset(x0, h), 1.6f)
            }

            sampledCurves.forEach { (colorIndex, pts) ->
                val color = CgPalette.graphColor(colorIndex, colorBlind)
                val path = Path()
                var started = false
                var prevY = Double.NaN
                for ((x, y) in pts) {
                    if (y.isFinite() && abs(y) < 1e4) {
                        val px = sx(x); val py = sy(y)
                        val isAsymptoteJump = started && prevY.isFinite() && abs(y - prevY) > maxSegmentJumpY
                        if (!started || isAsymptoteJump) {
                            path.moveTo(px, py)
                            started = true
                        } else {
                            path.lineTo(px, py)
                        }
                        prevY = y
                    } else {
                        started = false
                        prevY = Double.NaN
                    }
                }
                drawPath(path, color, style = Stroke(width = 2.4f))
            }

            if (traceActive && traceY.isFinite()) {
                val px = sx(traceX); val py = sy(traceY)
                drawLine(Color(0xFFDC2626), Offset(px, 0f), Offset(px, h), 1f)
                drawLine(Color(0xFFDC2626), Offset(0f, py), Offset(w, py), 1f)
                drawCircle(Color(0xFFDC2626), 5f, Offset(px, py))
                PixelFontRenderer.drawText(
                    this,
                    "X=${NumberFormatter.formatDoubleShort(traceX)} Y=${NumberFormatter.formatDoubleShort(traceY)}",
                    4f,
                    (h - 14f).coerceAtLeast(18f),
                    Color(0xFFDC2626),
                    1.0f
                )
            }

            if (gSolve != null) {
                val px = sx(gSolve.x); val py = sy(gSolve.y)
                drawCircle(Color(0xFF15803D), 6f, Offset(px, py))
                PixelFontRenderer.drawText(
                    this,
                    "${gSolve.label} X=${NumberFormatter.formatDoubleShort(gSolve.x)} Y=${NumberFormatter.formatDoubleShort(gSolve.y)}",
                    4f, 6f, Color(0xFF15803D), 1.05f
                )
            }
        }
    }
}

/**
 * 3D Surface Plotter z = f(x,y) with touch drag rotation and height color mapping.
 */
@Composable
fun Surface3DLcdCanvas(
    expr: String,
    ctx: EvalContext,
    yawDeg: Float,
    pitchDeg: Float,
    onRotate: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridN = 16
    val angleUnit = ctx.settings.angleUnit
    val surfaceData = remember(expr, angleUnit) {
        val zs = GraphEngine.sampleSurface3D(expr, ctx, gridN = gridN, range = 3.0)
        var minZ = Double.POSITIVE_INFINITY
        var maxZ = Double.NEGATIVE_INFINITY
        for (row in zs) {
            for (v in row) {
                if (v.isFinite()) {
                    if (v < minZ) minZ = v
                    if (v > maxZ) maxZ = v
                }
            }
        }
        val midZ = if (minZ.isFinite() && maxZ.isFinite()) (minZ + maxZ) / 2.0 else 0.0
        val halfSpanZ = if (minZ.isFinite() && maxZ.isFinite()) max(1.0, (maxZ - minZ) / 2.0) else 1.0
        Triple(zs, midZ, halfSpanZ)
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Color(0xFF0F172A))
            .pointerInput(Unit) {
                detectDragGestures { _, drag -> onRotate(drag.x * 0.5f, -drag.y * 0.5f) }
            }
    ) {
        clipRect {
            val (zs, midZ, halfSpanZ) = surfaceData
            val yaw = Math.toRadians(yawDeg.toDouble()); val pitch = Math.toRadians(pitchDeg.toDouble())
            val cy = cos(yaw); val sy = sin(yaw); val cp = cos(pitch); val sp = sin(pitch)
            val scale = size.minDimension * 0.115f
            val cx = size.width / 2f; val cyScr = size.height * 0.52f

            fun project(i: Int, j: Int): Pair<Offset, Double> {
                val x = -3.0 + 6.0 * i / (gridN - 1)
                val y = -3.0 + 6.0 * j / (gridN - 1)
                val rawZ = zs[i][j].takeIf { it.isFinite() } ?: 0.0
                val zNorm = ((rawZ - midZ) / halfSpanZ) * 2.1
                val xr = x * cy - y * sy
                val yr = x * sy + y * cy
                val zp = zNorm * cp - yr * sp
                return Offset((cx + xr * scale).toFloat(), (cyScr - zp * scale).toFloat()) to zNorm
            }

            for (i in 0 until gridN - 1) {
                for (j in 0 until gridN - 1) {
                    val (p00, z00) = project(i, j)
                    val (p10, _) = project(i + 1, j)
                    val (p01, _) = project(i, j + 1)
                    val t = ((z00 + 2.1) / 4.2).coerceIn(0.0, 1.0).toFloat()
                    val col = Color(red = t, green = 0.4f + 0.5f * (1f - abs(t - 0.5f) * 2f), blue = 1f - t)
                    drawLine(col, p00, p10, 1.4f)
                    drawLine(col, p00, p01, 1.4f)
                }
            }
        }
    }
}

/**
 * Geometry 2D/3D Vector Canvas (vertices, edges, circle/ellipse, isometric 3D solids).
 */
@Composable
fun GeometryLcdCanvas(
    shape: GeoShapeResult,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize().clipToBounds().background(Color.White)) {
        clipRect {
        val w = size.width; val h = size.height
        // Faint coordinate grid
        for (k in 1..7) {
            drawLine(CgPalette.LcdGridLine, Offset(w * k / 8f, 0f), Offset(w * k / 8f, h), 0.7f)
            drawLine(CgPalette.LcdGridLine, Offset(0f, h * k / 8f), Offset(w, h * k / 8f), 0.7f)
        }
        val strokeColor = Color(0xFF1D4ED8)
        val fillColor = Color(0x222563EB)

        if (shape.is3D) {
            val cx = w * 0.5f; val cy = h * 0.52f; val r = min(w, h) * 0.28f
            when {
                shape.name.contains("Küre") -> {
                    drawCircle(fillColor, r, Offset(cx, cy))
                    drawCircle(strokeColor, r, Offset(cx, cy), style = Stroke(2f))
                    drawOval(strokeColor, Offset(cx - r, cy - r * 0.35f), Size(2 * r, r * 0.7f), style = Stroke(1.3f))
                }
                shape.name.contains("Silindir") -> {
                    drawOval(fillColor, Offset(cx - r * 0.8f, cy - r), Size(r * 1.6f, r * 0.5f))
                    drawOval(strokeColor, Offset(cx - r * 0.8f, cy - r), Size(r * 1.6f, r * 0.5f), style = Stroke(2f))
                    drawOval(strokeColor, Offset(cx - r * 0.8f, cy + r * 0.4f), Size(r * 1.6f, r * 0.5f), style = Stroke(2f))
                    drawLine(strokeColor, Offset(cx - r * 0.8f, cy - r * 0.75f), Offset(cx - r * 0.8f, cy + r * 0.65f), 2f)
                    drawLine(strokeColor, Offset(cx + r * 0.8f, cy - r * 0.75f), Offset(cx + r * 0.8f, cy + r * 0.65f), 2f)
                }
                else -> {
                    // Isometric prism/cube
                    val s = r * 0.9f
                    drawRect(fillColor, Offset(cx - s * 0.7f, cy - s * 0.4f), Size(s, s))
                    drawRect(strokeColor, Offset(cx - s * 0.7f, cy - s * 0.4f), Size(s, s), style = Stroke(2f))
                    drawRect(strokeColor, Offset(cx - s * 0.3f, cy - s * 0.8f), Size(s, s), style = Stroke(1.5f))
                    drawLine(strokeColor, Offset(cx - s * 0.7f, cy - s * 0.4f), Offset(cx - s * 0.3f, cy - s * 0.8f), 1.5f)
                    drawLine(strokeColor, Offset(cx + s * 0.3f, cy - s * 0.4f), Offset(cx + s * 0.7f, cy - s * 0.8f), 1.5f)
                    drawLine(strokeColor, Offset(cx + s * 0.3f, cy + s * 0.6f), Offset(cx + s * 0.7f, cy + s * 0.2f), 1.5f)
                }
            }
            return@Canvas
        }

        if (shape.radiusX > 0.0) {
            val maxR = max(shape.radiusX, shape.radiusY)
            val rx = (shape.radiusX / maxR * min(w, h) * 0.38f).toFloat()
            val ry = (shape.radiusY / maxR * min(w, h) * 0.38f).toFloat()
            val tl = Offset(w / 2f - rx, h / 2f - ry)
            drawOval(fillColor, tl, Size(2 * rx, 2 * ry))
            drawOval(strokeColor, tl, Size(2 * rx, 2 * ry), style = Stroke(2.2f))
            drawLine(Color(0xFFDC2626), Offset(w / 2f, h / 2f), Offset(w / 2f + rx, h / 2f), 1.6f)
            return@Canvas
        }

        if (shape.vertices.size >= 3) {
            val minX = shape.vertices.minOf { it.x }; val maxX = shape.vertices.maxOf { it.x }
            val minY = shape.vertices.minOf { it.y }; val maxY = shape.vertices.maxOf { it.y }
            val spanX = max(1e-6, maxX - minX); val spanY = max(1e-6, maxY - minY)
            val scale = min((w * 0.74) / spanX, (h * 0.72) / spanY)
            val ox = w / 2.0 - (minX + maxX) / 2.0 * scale
            val oy = h / 2.0 + (minY + maxY) / 2.0 * scale

            val mapped = shape.vertices.map { pt -> Offset((ox + pt.x * scale).toFloat(), (oy - pt.y * scale).toFloat()) }
            val path = Path().apply {
                moveTo(mapped[0].x, mapped[0].y)
                for (i in 1 until mapped.size) lineTo(mapped[i].x, mapped[i].y)
                close()
            }
            drawPath(path, fillColor)
            drawPath(path, strokeColor, style = Stroke(2.4f))
            mapped.forEachIndexed { _, pt ->
                drawCircle(Color(0xFFDC2626), 3.8f, pt)
            }
        }
        }
    }
}
