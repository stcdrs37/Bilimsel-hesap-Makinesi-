package com.example.cghesap.ui.keypad

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cghesap.ui.theme.CgPalette
import kotlin.math.atan2
import kotlin.math.hypot

private val NoPadKeyStyle = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))

/**
 * Reference-faithful graphing-calculator hardware keypad:
 * - Row 0: Circular metallic-ring F1..F6 soft keys with gold Trace/Zoom/V-Window/Sketch/G-Solv/G↔T legends
 * - Rows 1-2: Left 4 glossy dark control keys (SHIFT/OPTN/VARS/MENU & ALPHA/x²/^/EXIT) + Right 2-col mirror-chrome circular D-Pad
 * - Rows 3-4: 6 glossy dark sculpted scientific keys per row (including stacked fraction glyph)
 * - Rows 5-8: 5 larger pearlescent-white numeric/operator keys + cobalt-blue DEL & AC/ON + white-blue EXE
 */
@Composable
fun HardwareKeypad(
    modifierState: ModifierState,
    largeKeysMode: Boolean,
    onKeyPress: (KeyId) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isCompactH = maxHeight < 420.dp
        val isNarrowW = maxWidth < 340.dp
        val rowGap = if (isCompactH) 1.5.dp else if (largeKeysMode) 2.dp else 3.dp
        val colGap = if (isNarrowW) 3.dp else 4.dp
        val numColGap = if (isNarrowW) 4.dp else 5.5.dp
        val subLegendHeight = if (isCompactH) 9.5.dp else 11.5.dp
        val subFontSize = if (isCompactH || isNarrowW) 6.5.sp else 7.4.sp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isNarrowW) 3.dp else 5.dp, vertical = if (isCompactH) 2.dp else 3.dp),
            verticalArrangement = Arrangement.spacedBy(rowGap)
        ) {
            // Row 0: Round glossy metallic-ring soft keys F1..F6
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.84f),
                horizontalArrangement = Arrangement.spacedBy(colGap)
            ) {
                KeyMap.row0Soft.forEach { key ->
                    SoftHardwareKey(
                        key = key,
                        isCompactH = isCompactH,
                        subFontSize = subFontSize,
                        onClick = { onKeyPress(key) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }

            // Rows 1 & 2 + Mirror-Chrome Circular D-Pad on right 2 columns
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(2.04f),
                horizontalArrangement = Arrangement.spacedBy(colGap)
            ) {
                Column(
                    modifier = Modifier
                        .weight(4f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(rowGap)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(colGap)
                    ) {
                        KeyMap.row1Left.forEach { key ->
                            HardwareKeyButton(
                                key = key,
                                activeGlow = (key == KeyId.SHIFT && modifierState == ModifierState.SHIFT),
                                isCompactH = isCompactH,
                                isNarrowW = isNarrowW,
                                subLegendHeight = subLegendHeight,
                                subFontSize = subFontSize,
                                onClick = { onKeyPress(key) },
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(colGap)
                    ) {
                        KeyMap.row2Left.forEach { key ->
                            HardwareKeyButton(
                                key = key,
                                activeGlow = (key == KeyId.ALPHA && (modifierState == ModifierState.ALPHA || modifierState == ModifierState.ALPHA_LOCK)),
                                isCompactH = isCompactH,
                                isNarrowW = isNarrowW,
                                subLegendHeight = subLegendHeight,
                                subFontSize = subFontSize,
                                onClick = { onKeyPress(key) },
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                }

                // Right 2 columns: Mirror-Chrome 4-way D-Pad + center OK
                Box(
                    modifier = Modifier
                        .weight(2f)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularMetallicDPad(
                        onDirection = onKeyPress,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Row 3: 6 scientific keys
            Row(
                modifier = Modifier.fillMaxWidth().weight(0.95f),
                horizontalArrangement = Arrangement.spacedBy(colGap)
            ) {
                KeyMap.row3Sci.forEach { key ->
                    HardwareKeyButton(
                        key = key,
                        isCompactH = isCompactH,
                        isNarrowW = isNarrowW,
                        subLegendHeight = subLegendHeight,
                        subFontSize = subFontSize,
                        onClick = { onKeyPress(key) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }

            // Row 4: 6 scientific keys
            Row(
                modifier = Modifier.fillMaxWidth().weight(0.95f),
                horizontalArrangement = Arrangement.spacedBy(colGap)
            ) {
                KeyMap.row4Sci.forEach { key ->
                    HardwareKeyButton(
                        key = key,
                        isCompactH = isCompactH,
                        isNarrowW = isNarrowW,
                        subLegendHeight = subLegendHeight,
                        subFontSize = subFontSize,
                        onClick = { onKeyPress(key) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }

            // Rows 5..8: Large white numeric & cobalt-blue action block (5 columns)
            listOf(KeyMap.row5Num, KeyMap.row6Num, KeyMap.row7Num, KeyMap.row8Num).forEach { rowKeys ->
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1.18f),
                    horizontalArrangement = Arrangement.spacedBy(numColGap)
                ) {
                    rowKeys.forEach { key ->
                        HardwareKeyButton(
                            key = key,
                            largeText = largeKeysMode,
                            isCompactH = isCompactH,
                            isNarrowW = isNarrowW,
                            subLegendHeight = subLegendHeight,
                            subFontSize = subFontSize,
                            onClick = { onKeyPress(key) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

private fun displayShiftLegend(key: KeyId): String = when (key) {
    KeyId.F3 -> "V-Window"
    KeyId.X_THETA_T -> "∠"
    KeyId.FRAC -> "a b/c"
    KeyId.N7 -> "CAPTURE"
    KeyId.N4 -> "CATALOG"
    KeyId.N5 -> "FORMAT"
    else -> key.shiftLabel
}

@Composable
private fun SoftHardwareKey(
    key: KeyId,
    isCompactH: Boolean,
    subFontSize: TextUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Column(
        modifier = modifier
            .testTag(key.testTag)
            .semantics { contentDescription = key.contentDesc }
            .clickable(interactionSource = interaction, indication = ripple(color = CgPalette.ShiftGold), onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = displayShiftLegend(key),
            color = CgPalette.ShiftGold,
            fontSize = subFontSize,
            fontWeight = FontWeight.Bold,
            style = NoPadKeyStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val btnSize = minOf(maxWidth, maxHeight).coerceAtLeast(18.dp)
            Box(
                modifier = Modifier
                    .size(btnSize)
                    .shadow(if (pressed) 0.dp else 3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            if (pressed) listOf(Color(0xFF0E1015), Color(0xFF2B303A))
                            else listOf(Color(0xFF39404D), Color(0xFF14171D), Color(0xFF0B0D11))
                        )
                    )
                    .border(
                        width = 1.2.dp,
                        brush = Brush.linearGradient(
                            listOf(Color(0xFF94A3B8), Color(0xFF334155), Color(0xFFCBD5E1))
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = key.primary,
                    color = Color.White,
                    fontSize = if (isCompactH) 8.5.sp else 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = NoPadKeyStyle,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun HardwareKeyButton(
    key: KeyId,
    activeGlow: Boolean = false,
    largeText: Boolean = false,
    isCompactH: Boolean = false,
    isNarrowW: Boolean = false,
    subLegendHeight: Dp = 11.5.dp,
    subFontSize: TextUnit = 7.4.sp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val (topCol, botCol, borderCol, textCol) = when (key.style) {
        KeyStyle.NUMBER -> QuadColor(Color(0xFFFFFFFF), Color(0xFFE3E7EE), Color(0xFFC2CAD6), Color(0xFF12151C))
        KeyStyle.EXE_KEY -> QuadColor(Color(0xFFFFFFFF), Color(0xFFE3E7EE), Color(0xFFC2CAD6), Color(0xFF3A52C4))
        KeyStyle.BLUE_ACTION -> QuadColor(Color(0xFF5D76EC), Color(0xFF3B51C4), Color(0xFF8AA0FA), Color.White)
        KeyStyle.SHIFT_KEY -> QuadColor(
            Color(0xFF2F343E), Color(0xFF13161B),
            if (activeGlow) CgPalette.ShiftGold else Color(0xFF5B6373),
            CgPalette.ShiftGold
        )
        KeyStyle.ALPHA_KEY -> QuadColor(
            Color(0xFF2F343E), Color(0xFF13161B),
            if (activeGlow) CgPalette.AlphaCrimson else Color(0xFF5B6373),
            Color(0xFFEC5C8A)
        )
        KeyStyle.CONTROL -> QuadColor(Color(0xFF303540), Color(0xFF14171D), Color(0xFF565E6E), Color.White)
        else -> QuadColor(Color(0xFF2B303A), Color(0xFF12151B), Color(0xFF4C5464), Color.White)
    }

    val isLargeBlock = key.style == KeyStyle.NUMBER || key.style == KeyStyle.BLUE_ACTION || key.style == KeyStyle.EXE_KEY
    val shape = RoundedCornerShape(if (isLargeBlock) 7.5.dp else 6.dp)
    val shiftText = displayShiftLegend(key)
    val centeredLegendOnly = shiftText.isNotEmpty() && key.alphaLabel.isEmpty() &&
        (key == KeyId.VARS || key == KeyId.MENU || key == KeyId.EXIT || key == KeyId.ALPHA || key == KeyId.AC || key == KeyId.NEG || key == KeyId.EXE)

    Column(
        modifier = modifier
            .testTag(key.testTag)
            .semantics {
                contentDescription = "${key.contentDesc}. SHIFT: ${key.shiftLabel}. ALPHA: ${key.alphaLabel}"
            }
            .clickable(interactionSource = interaction, indication = ripple(bounded = true), onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Sub-legends row (SHIFT gold on left/center, ALPHA pink-crimson on right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(subLegendHeight)
                .padding(horizontal = 1.5.dp),
            horizontalArrangement = if (centeredLegendOnly) Arrangement.Center else Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            if (shiftText.isNotEmpty()) {
                Text(
                    text = shiftText,
                    color = CgPalette.ShiftGold,
                    fontSize = subFontSize,
                    fontWeight = FontWeight.Bold,
                    style = NoPadKeyStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = if (centeredLegendOnly) Modifier else Modifier.weight(1f, fill = false)
                )
            } else if (key.alphaLabel.isNotEmpty()) {
                Spacer(Modifier.weight(1f))
            }
            if (key.alphaLabel.isNotEmpty()) {
                Spacer(Modifier.width(1.dp))
                Text(
                    text = key.alphaLabel,
                    color = Color(0xFFEC5C8A),
                    fontSize = subFontSize,
                    fontWeight = FontWeight.Bold,
                    style = NoPadKeyStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            }
        }

        // Physical sculpted 3D keycap
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .shadow(if (pressed) 0.dp else if (isLargeBlock) 3.dp else 2.dp, shape)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        if (pressed) listOf(botCol, topCol) else listOf(topCol, botCol)
                    )
                )
                .border(if (activeGlow) 1.6.dp else 0.85.dp, borderCol, shape),
            contentAlignment = Alignment.Center
        ) {
            val scaleDown = if (isCompactH || isNarrowW) 0.88f else 1f
            KeycapFaceContent(
                key = key,
                textCol = textCol,
                largeText = largeText,
                scaleDown = scaleDown
            )
        }
    }
}

@Composable
private fun KeycapFaceContent(
    key: KeyId,
    textCol: Color,
    largeText: Boolean,
    scaleDown: Float
) {
    when (key) {
        KeyId.FRAC -> {
            // Authentic stacked fraction glyph (■ / □) matching the physical reference key
            Canvas(modifier = Modifier.size((15f * scaleDown).dp)) {
                val w = size.width; val h = size.height
                val boxSize = w * 0.44f
                val bx = (w - boxSize) / 2f
                drawRect(color = textCol, topLeft = Offset(bx, h * 0.06f), size = Size(boxSize, boxSize * 0.84f))
                drawLine(
                    color = textCol,
                    start = Offset(w * 0.12f, h * 0.50f),
                    end = Offset(w * 0.88f, h * 0.50f),
                    strokeWidth = 1.6f
                )
                drawRect(
                    color = textCol,
                    topLeft = Offset(bx, h * 0.60f),
                    size = Size(boxSize, boxSize * 0.84f),
                    style = Stroke(width = 1.4f)
                )
            }
        }
        KeyId.AC -> {
            val baseSp = 12.5f * scaleDown
            Text(
                text = buildAnnotatedString {
                    append("AC")
                    withStyle(SpanStyle(fontSize = (baseSp * 0.60f).sp, baselineShift = BaselineShift(0.28f))) {
                        append("/ON")
                    }
                },
                color = textCol,
                fontSize = baseSp.sp,
                fontWeight = FontWeight.ExtraBold,
                style = NoPadKeyStyle,
                maxLines = 1,
                softWrap = false
            )
        }
        KeyId.EXP10 -> {
            val baseSp = (if (largeText) 13.5f else 12.5f) * scaleDown
            Text(
                text = buildAnnotatedString {
                    append("×10")
                    withStyle(SpanStyle(fontSize = (baseSp * 0.68f).sp, baselineShift = BaselineShift(0.32f), fontStyle = FontStyle.Italic)) {
                        append("x")
                    }
                },
                color = textCol,
                fontSize = baseSp.sp,
                fontWeight = FontWeight.Bold,
                style = NoPadKeyStyle,
                maxLines = 1,
                softWrap = false
            )
        }
        KeyId.X_SQ -> {
            val baseSp = 12f * scaleDown
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append("x") }
                    withStyle(SpanStyle(fontSize = (baseSp * 0.68f).sp, baselineShift = BaselineShift(0.32f))) { append("2") }
                },
                color = textCol,
                fontSize = baseSp.sp,
                fontWeight = FontWeight.Bold,
                style = NoPadKeyStyle,
                maxLines = 1
            )
        }
        KeyId.POW -> {
            Text(
                text = "∧",
                color = textCol,
                fontSize = (13.5f * scaleDown).sp,
                fontWeight = FontWeight.ExtraBold,
                style = NoPadKeyStyle,
                maxLines = 1
            )
        }
        KeyId.DOT -> {
            Text(
                text = "•",
                color = textCol,
                fontSize = ((if (largeText) 20f else 18f) * scaleDown).sp,
                fontWeight = FontWeight.ExtraBold,
                style = NoPadKeyStyle,
                maxLines = 1
            )
        }
        else -> {
            val baseSp = when {
                key.style == KeyStyle.NUMBER && key.primary.length == 1 -> if (largeText) 19f else 17f
                key.style == KeyStyle.EXE_KEY -> if (largeText) 15.5f else 14f
                key.style == KeyStyle.BLUE_ACTION -> 13f
                key.primary.length >= 5 -> 8.8f
                key.primary.length == 4 -> 9.8f
                else -> 11.2f
            }
            Text(
                text = key.primary,
                color = textCol,
                fontSize = (baseSp * scaleDown).sp,
                fontWeight = FontWeight.Bold,
                style = NoPadKeyStyle,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}

private data class QuadColor(val top: Color, val bot: Color, val border: Color, val text: Color)

/**
 * Mirror-chrome brushed circular 4-way navigation dial matching the reference hardware photo,
 * with live pressed-sector glow feedback, center OK/EXE click support, and accessible hit targets.
 */
@Composable
private fun CircularMetallicDPad(
    onDirection: (KeyId) -> Unit,
    modifier: Modifier = Modifier
) {
    val upInteraction = remember { MutableInteractionSource() }
    val downInteraction = remember { MutableInteractionSource() }
    val leftInteraction = remember { MutableInteractionSource() }
    val rightInteraction = remember { MutableInteractionSource() }
    val okInteraction = remember { MutableInteractionSource() }

    val upPressed by upInteraction.collectIsPressedAsState()
    val downPressed by downInteraction.collectIsPressedAsState()
    val leftPressed by leftInteraction.collectIsPressedAsState()
    val rightPressed by rightInteraction.collectIsPressedAsState()
    val okPressed by okInteraction.collectIsPressedAsState()
    var fallbackPressed by remember { mutableStateOf<KeyId?>(null) }

    val activePressed = when {
        upPressed -> KeyId.UP
        downPressed -> KeyId.DOWN
        leftPressed -> KeyId.LEFT
        rightPressed -> KeyId.RIGHT
        okPressed -> KeyId.EXE
        else -> fallbackPressed
    }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val diameter = minOf(maxWidth, maxHeight).coerceAtLeast(48.dp)

        Box(
            modifier = Modifier
                .size(diameter)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .testTag("key_dpad")
                .semantics { contentDescription = "Dört yönlü imleç ve onay tuşu" }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = down.position.x - cx
                        val dy = down.position.y - cy
                        val r = size.width / 2f
                        val dist = hypot(dx, dy)
                        val target = if (dist <= r * 0.30f) {
                            KeyId.EXE
                        } else {
                            val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
                            when {
                                angle in -135.0..-45.0 -> KeyId.UP
                                angle in 45.0..135.0 -> KeyId.DOWN
                                angle in -45.0..45.0 -> KeyId.RIGHT
                                else -> KeyId.LEFT
                            }
                        }
                        fallbackPressed = target
                        val up = waitForUpOrCancellation()
                        fallbackPressed = null
                        if (up != null && !up.isConsumed) {
                            onDirection(target)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)

                // Dark recessed circular housing well
                drawCircle(
                    brush = Brush.linearGradient(listOf(Color(0xFF07090C), Color(0xFF3E4552))),
                    radius = r,
                    center = center
                )
                // Mirror-chrome starburst brushed silver wheel
                val wheelRadius = r * 0.90f
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color(0xFFF8FAFC), Color(0xFF94A3B8), Color(0xFFFFFFFF),
                            Color(0xFF475569), Color(0xFFE2E8F0), Color(0xFF64748B),
                            Color(0xFFFFFFFF), Color(0xFF94A3B8), Color(0xFFF8FAFC)
                        ),
                        center = center
                    ),
                    radius = wheelRadius,
                    center = center
                )
                // Crisp inner metallic bevel ring
                drawCircle(
                    color = Color(0xCCFFFFFF),
                    radius = wheelRadius - 1f,
                    center = center,
                    style = Stroke(width = 1.4f)
                )

                // Pressed sector cobalt glow wedge
                val sectorStartAngle = when (activePressed) {
                    KeyId.UP -> -135f
                    KeyId.RIGHT -> -45f
                    KeyId.DOWN -> 45f
                    KeyId.LEFT -> 135f
                    else -> null
                }
                if (sectorStartAngle != null) {
                    drawArc(
                        color = Color(0x772563EB),
                        startAngle = sectorStartAngle,
                        sweepAngle = 90f,
                        useCenter = true,
                        topLeft = Offset(center.x - wheelRadius, center.y - wheelRadius),
                        size = Size(wheelRadius * 2f, wheelRadius * 2f)
                    )
                }

                // Segmented radial chrome dividers at ±45° matching the photo
                val dOut = r * 0.86f
                val dIn = r * 0.30f
                fun diagPair(sx: Float, sy: Float) {
                    drawLine(
                        Color(0x881E293B),
                        Offset(center.x + sx * dIn, center.y + sy * dIn),
                        Offset(center.x + sx * dOut, center.y + sy * dOut),
                        strokeWidth = 2.0f
                    )
                }
                val k = 0.7071f
                diagPair(k, k); diagPair(-k, k); diagPair(k, -k); diagPair(-k, -k)

                // Subtle middle circular groove ring
                drawCircle(
                    color = Color(0x441E293B),
                    radius = r * 0.56f,
                    center = center,
                    style = Stroke(width = 1.0f)
                )

                // Center brushed silver OK cap
                val innerR = r * 0.28f
                val centerBrush = if (activePressed == KeyId.EXE) {
                    Brush.radialGradient(listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8)), center = center, radius = innerR)
                } else {
                    Brush.radialGradient(listOf(Color(0xFFCBD5E1), Color(0xFF64748B)), center = center, radius = innerR)
                }
                drawCircle(brush = centerBrush, radius = innerR, center = center)
                drawCircle(
                    color = if (activePressed == KeyId.EXE) Color(0xFF93C5FD) else Color(0x991E293B),
                    radius = innerR,
                    center = center,
                    style = Stroke(width = 1.2f)
                )

                // 4 bold directional arrowheads + outer stem ticks matching the hardware wheel
                fun drawArrow(tip: Offset, b1: Offset, b2: Offset, tickStart: Offset, tickEnd: Offset, lit: Boolean) {
                    val col = if (lit) Color.White else Color(0xFF1E2530)
                    val p = Path().apply { moveTo(tip.x, tip.y); lineTo(b1.x, b1.y); lineTo(b2.x, b2.y); close() }
                    drawPath(p, col)
                    drawLine(col, tickStart, tickEnd, strokeWidth = 1.6f)
                }
                val aOut = r * 0.74f
                val aIn = r * 0.46f
                val aHalf = r * 0.15f
                val tOut = r * 0.85f
                drawArrow(
                    Offset(center.x, center.y - aOut),
                    Offset(center.x - aHalf, center.y - aIn),
                    Offset(center.x + aHalf, center.y - aIn),
                    Offset(center.x, center.y - aOut),
                    Offset(center.x, center.y - tOut),
                    lit = activePressed == KeyId.UP
                )
                drawArrow(
                    Offset(center.x, center.y + aOut),
                    Offset(center.x - aHalf, center.y + aIn),
                    Offset(center.x + aHalf, center.y + aIn),
                    Offset(center.x, center.y + aOut),
                    Offset(center.x, center.y + tOut),
                    lit = activePressed == KeyId.DOWN
                )
                drawArrow(
                    Offset(center.x - aOut, center.y),
                    Offset(center.x - aIn, center.y - aHalf),
                    Offset(center.x - aIn, center.y + aHalf),
                    Offset(center.x - aOut, center.y),
                    Offset(center.x - tOut, center.y),
                    lit = activePressed == KeyId.LEFT
                )
                drawArrow(
                    Offset(center.x + aOut, center.y),
                    Offset(center.x + aIn, center.y - aHalf),
                    Offset(center.x + aIn, center.y + aHalf),
                    Offset(center.x + aOut, center.y),
                    Offset(center.x + tOut, center.y),
                    lit = activePressed == KeyId.RIGHT
                )
            }

            // Accessible individual directional hit targets + center OK
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(0.56f)
                    .fillMaxHeight(0.35f)
                    .testTag(KeyId.UP.testTag)
                    .semantics { contentDescription = KeyId.UP.contentDesc }
                    .clickable(interactionSource = upInteraction, indication = null) { onDirection(KeyId.UP) }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.56f)
                    .fillMaxHeight(0.35f)
                    .testTag(KeyId.DOWN.testTag)
                    .semantics { contentDescription = KeyId.DOWN.contentDesc }
                    .clickable(interactionSource = downInteraction, indication = null) { onDirection(KeyId.DOWN) }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(0.35f)
                    .fillMaxHeight(0.56f)
                    .testTag(KeyId.LEFT.testTag)
                    .semantics { contentDescription = KeyId.LEFT.contentDesc }
                    .clickable(interactionSource = leftInteraction, indication = null) { onDirection(KeyId.LEFT) }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxWidth(0.35f)
                    .fillMaxHeight(0.56f)
                    .testTag(KeyId.RIGHT.testTag)
                    .semantics { contentDescription = KeyId.RIGHT.contentDesc }
                    .clickable(interactionSource = rightInteraction, indication = null) { onDirection(KeyId.RIGHT) }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxSize(0.30f)
                    .clip(CircleShape)
                    .testTag("key_dpad_ok")
                    .semantics { contentDescription = "Onayla ve aç" }
                    .clickable(interactionSource = okInteraction, indication = null) { onDirection(KeyId.EXE) }
            )
        }
    }
}
