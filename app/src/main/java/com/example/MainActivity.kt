package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.cghesap.ui.CalculatorUiState
import com.example.cghesap.ui.CalculatorViewModel
import com.example.cghesap.ui.keypad.HardwareKeypad
import com.example.cghesap.ui.keypad.KeyId
import com.example.cghesap.ui.lcd.LcdDisplayFrame
import com.example.cghesap.ui.theme.CgPalette

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = CgPalette.KeyBlueTop,
                    secondary = CgPalette.ShiftGold,
                    background = CgPalette.BodyDark,
                    surface = CgPalette.BodyCarbon
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CgPalette.BodyDark
                ) {
                    CgHesapRootScreen()
                }
            }
        }
    }
}

@Composable
fun CgHesapRootScreen(
    vm: CalculatorViewModel = viewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()

    // Zero-permission Android Photo Picker for Picture Plot Add-In
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            vm.setPicturePlotUri(uri.toString())
        }
    }

    val launchGalleryPicker: () -> Unit = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    LaunchedEffect(state.galleryPickerNonce) {
        if (state.galleryPickerNonce > 0) {
            launchGalleryPicker()
        }
    }

    // Hardware back delegates to calculator Back/EXIT stack
    BackHandler(enabled = state.activeApp.name != "MAIN_MENU" || state.overlay.name != "NONE" || state.errorDialog != null) {
        vm.handleBack()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF15181F), CgPalette.BodyDark, Color(0xFF14171E))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        val isLandscape = maxWidth > maxHeight

        // Outer hardware calculator shell with subtle silver trim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = if (isLandscape) 920.dp else 520.dp)
                .align(Alignment.Center)
                .clip(RoundedCornerShape(22.dp))
                .background(CgPalette.BodyOuterTrim)
                .padding(2.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF1D2026), Color(0xFF16191F), Color(0xFF12151A))
                    )
                )
                .drawWithCache {
                    // Bake diagonal carbon-fiber weave once into a repeated GPU shader tile (1 draw call)
                    val tilePx = (12.dp.toPx()).toInt().coerceAtLeast(8)
                    val tile = ImageBitmap(tilePx, tilePx)
                    val canvas = Canvas(tile)
                    val hiPaint = Paint().apply { color = Color(0x20FFFFFF) }
                    val loPaint = Paint().apply { color = Color(0x2E000000) }
                    val half = tilePx / 2f
                    val cw = half * 0.65f
                    val ch = half * 0.45f
                    // Row 0
                    canvas.drawRect(0f, 0f, cw, ch, hiPaint)
                    canvas.drawRect(cw * 0.45f, ch, cw * 1.45f, ch * 2f, loPaint)
                    // Row 1 offset by half tile for seamless diagonal twill weave
                    canvas.drawRect(half, half, half + cw, half + ch, hiPaint)
                    val loX = (half + cw * 0.45f) % tilePx
                    canvas.drawRect(loX, half + ch, loX + cw, half + ch * 2f, loPaint)
                    if (loX + cw > tilePx) {
                        canvas.drawRect(0f, half + ch, (loX + cw) - tilePx, half + ch * 2f, loPaint)
                    }
                    val shaderBrush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
                    onDrawBehind {
                        drawRect(brush = shaderBrush)
                    }
                }
                .border(1.dp, Color(0xFF3A4150), RoundedCornerShape(20.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("calculator_hardware_chassis")
        ) {
            if (isLandscape) {
                LandscapeCalculatorBody(
                    state = state,
                    vm = vm,
                    onPickGallery = launchGalleryPicker
                )
            } else {
                PortraitCalculatorBody(
                    state = state,
                    vm = vm,
                    onPickGallery = launchGalleryPicker
                )
            }
        }
    }
}

@Composable
private fun CalculatorBezelHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "CG HESAP",
            color = Color(0xFFF1F5F9),
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.4.sp,
            fontFamily = FontFamily.SansSerif,
            modifier = Modifier.testTag("brand_label_left")
        )
        Text(
            text = "CG-500 PRO",
            color = Color(0xFFCBD5E1),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.testTag("brand_label_right")
        )
    }
}

@Composable
private fun PortraitCalculatorBody(
    state: CalculatorUiState,
    vm: CalculatorViewModel,
    onPickGallery: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxHeight < 640.dp
        val isTall = maxHeight > 780.dp
        val lcdWeight = when {
            isCompact -> 0.34f
            isTall -> 0.38f
            else -> 0.36f
        }
        val keypadWeight = 1f - lcdWeight

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 5.dp)
        ) {
            CalculatorBezelHeader()

            // Recessed color LCD screen
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(lcdWeight)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CgPalette.BezelInner)
                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                    .padding(if (isCompact) 4.dp else 5.dp)
            ) {
                LcdDisplayFrame(
                    state = state,
                    vm = vm,
                    onPickGalleryImage = onPickGallery,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Complete 50-key physical hardware keypad
            HardwareKeypad(
                modifierState = state.modifierState,
                largeKeysMode = state.settings.largeKeysMode,
                onKeyPress = { key: KeyId -> vm.onKeyPress(key) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(keypadWeight)
            )
        }
    }
}

@Composable
private fun LandscapeCalculatorBody(
    state: CalculatorUiState,
    vm: CalculatorViewModel,
    onPickGallery: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(0.48f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CalculatorBezelHeader()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CgPalette.BezelInner)
                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                    .padding(4.dp)
            ) {
                LcdDisplayFrame(
                    state = state,
                    vm = vm,
                    onPickGalleryImage = onPickGallery,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        HardwareKeypad(
            modifierState = state.modifierState,
            largeKeysMode = state.settings.largeKeysMode,
            onKeyPress = { key: KeyId -> vm.onKeyPress(key) },
            modifier = Modifier
                .weight(0.52f)
                .fillMaxHeight()
        )
    }
}
