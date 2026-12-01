package com.example.cghesap.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.cghesap.engine.core.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cgSettingsDataStore by preferencesDataStore(name = "cg_hesap_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val INPUT_MODE = stringPreferencesKey("input_mode")
        val ANGLE_UNIT = stringPreferencesKey("angle_unit")
        val DISPLAY_FORMAT = stringPreferencesKey("display_format")
        val DISPLAY_DIGITS = intPreferencesKey("display_digits")
        val FIX_DIGITS = intPreferencesKey("fix_digits")
        val COMPLEX_MODE = stringPreferencesKey("complex_mode")
        val FRAC_FORMAT = stringPreferencesKey("frac_format")
        val BASE_MODE = stringPreferencesKey("base_mode")
        val IMPLICIT_MUL = booleanPreferencesKey("implicit_mul")
        val SHOW_GRID = booleanPreferencesKey("show_grid")
        val SHOW_AXES = booleanPreferencesKey("show_axes")
        val SHOW_LABELS = booleanPreferencesKey("show_labels")
        val LANGUAGE = stringPreferencesKey("language")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val COLOR_BLIND = booleanPreferencesKey("color_blind")
        val LARGE_KEYS = booleanPreferencesKey("large_keys")
        val STICKY_SHIFT = booleanPreferencesKey("sticky_shift")
        val BRIGHTNESS = intPreferencesKey("brightness")
        val AUTO_OFF_MIN = intPreferencesKey("auto_off_min")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val SOUND_VOLUME = floatPreferencesKey("sound_volume")
        val VIBRATION = floatPreferencesKey("vibration")
        val BEEP_MASK = intPreferencesKey("beep_mask")
        val CPU_THROTTLE = intPreferencesKey("cpu_throttle")
        val EXAM_ACTIVE = booleanPreferencesKey("exam_active")
        val EXAM_START_MS = longPreferencesKey("exam_start_ms")
        val EXAM_LOG = stringPreferencesKey("exam_log")
    }

    val settingsFlow: Flow<CalcSettings> = context.cgSettingsDataStore.data.map { p ->
        CalcSettings(
            inputMode = enumValueOr(p[Keys.INPUT_MODE], InputMode.MATH),
            angleUnit = enumValueOr(p[Keys.ANGLE_UNIT], AngleUnit.DEG),
            displayFormat = enumValueOr(p[Keys.DISPLAY_FORMAT], DisplayFormat.NORM1),
            displayDigits = p[Keys.DISPLAY_DIGITS] ?: 10,
            fixDigits = p[Keys.FIX_DIGITS] ?: 4,
            complexMode = enumValueOr(p[Keys.COMPLEX_MODE], ComplexMode.RECT),
            fracFormat = enumValueOr(p[Keys.FRAC_FORMAT], FracFormat.D_C),
            baseMode = enumValueOr(p[Keys.BASE_MODE], BaseMode.DEC),
            implicitMultiplication = p[Keys.IMPLICIT_MUL] ?: true,
            showGrid = p[Keys.SHOW_GRID] ?: true,
            showAxes = p[Keys.SHOW_AXES] ?: true,
            showLabels = p[Keys.SHOW_LABELS] ?: true,
            language = p[Keys.LANGUAGE] ?: "tr",
            highContrastLcd = p[Keys.HIGH_CONTRAST] ?: false,
            colorBlindPalette = p[Keys.COLOR_BLIND] ?: false,
            largeKeysMode = p[Keys.LARGE_KEYS] ?: false,
            stickyShift = p[Keys.STICKY_SHIFT] ?: false,
            brightness = p[Keys.BRIGHTNESS] ?: 8,
            autoPowerOffMin = p[Keys.AUTO_OFF_MIN] ?: 10,
            soundEnabled = p[Keys.SOUND_ENABLED] ?: true,
            soundVolume = p[Keys.SOUND_VOLUME] ?: 0.7f,
            vibrationStrength = p[Keys.VIBRATION] ?: 0.5f,
            beepMask = p[Keys.BEEP_MASK] ?: 0x3FF,
            cpuThrottlePercent = p[Keys.CPU_THROTTLE] ?: 75,
            examModeActive = p[Keys.EXAM_ACTIVE] ?: false,
            examStartTimeMs = p[Keys.EXAM_START_MS] ?: 0L
        )
    }

    val examLogFlow: Flow<String> = context.cgSettingsDataStore.data.map { it[Keys.EXAM_LOG] ?: "" }

    suspend fun saveSettings(s: CalcSettings) {
        context.cgSettingsDataStore.edit { p ->
            p[Keys.INPUT_MODE] = s.inputMode.name
            p[Keys.ANGLE_UNIT] = s.angleUnit.name
            p[Keys.DISPLAY_FORMAT] = s.displayFormat.name
            p[Keys.DISPLAY_DIGITS] = s.displayDigits
            p[Keys.FIX_DIGITS] = s.fixDigits
            p[Keys.COMPLEX_MODE] = s.complexMode.name
            p[Keys.FRAC_FORMAT] = s.fracFormat.name
            p[Keys.BASE_MODE] = s.baseMode.name
            p[Keys.IMPLICIT_MUL] = s.implicitMultiplication
            p[Keys.SHOW_GRID] = s.showGrid
            p[Keys.SHOW_AXES] = s.showAxes
            p[Keys.SHOW_LABELS] = s.showLabels
            p[Keys.LANGUAGE] = s.language
            p[Keys.HIGH_CONTRAST] = s.highContrastLcd
            p[Keys.COLOR_BLIND] = s.colorBlindPalette
            p[Keys.LARGE_KEYS] = s.largeKeysMode
            p[Keys.STICKY_SHIFT] = s.stickyShift
            p[Keys.BRIGHTNESS] = s.brightness
            p[Keys.AUTO_OFF_MIN] = s.autoPowerOffMin
            p[Keys.SOUND_ENABLED] = s.soundEnabled
            p[Keys.SOUND_VOLUME] = s.soundVolume
            p[Keys.VIBRATION] = s.vibrationStrength
            p[Keys.BEEP_MASK] = s.beepMask
            p[Keys.CPU_THROTTLE] = s.cpuThrottlePercent
            p[Keys.EXAM_ACTIVE] = s.examModeActive
            p[Keys.EXAM_START_MS] = s.examStartTimeMs
        }
    }

    suspend fun appendExamLog(entry: String) {
        context.cgSettingsDataStore.edit { p ->
            val cur = p[Keys.EXAM_LOG] ?: ""
            p[Keys.EXAM_LOG] = (cur + "\n" + entry).trim()
        }
    }

    suspend fun resetDefaults() {
        saveSettings(CalcSettings())
    }

    private inline fun <reified T : Enum<T>> enumValueOr(name: String?, fallback: T): T =
        if (name == null) fallback else runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
}
