package com.example.cghesap.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.cghesap.engine.core.CalcSettings
import java.io.File
import java.io.FileOutputStream
import kotlin.math.*

enum class BeepKind(val bitIndex: Int, val labelTr: String) {
    KEY_PRESS(0, "1. Tuş basışı"),
    SHIFT_ALPHA(1, "2. SHIFT/ALPHA etkin"),
    CALC_DONE(2, "3. Hesap tamam"),
    ERROR(3, "4. Hata (çift bip)"),
    WARNING(4, "5. Uyarı"),
    LONG_JOB_DONE(5, "6. Uzun hesap bitti"),
    MENU_NAV(6, "7. Menü geçişi"),
    DELETE_CLEAR(7, "8. Silme/temizleme"),
    EXAM_TOGGLE(8, "9. Sınav modu"),
    CAMERA_OK(9, "10. Kamera okuma tamam")
}

/**
 * Generates 10 royalty-free 16-bit PCM WAV tones programmatically and plays them via SoundPool.
 * Strictly honors Android system silent mode and Do Not Disturb (DND).
 */
class BeepPlayer(private val context: Context) {

    private var soundPool: SoundPool? = null
    private val soundIds = IntArray(10) { 0 }
    private var initialized = false

    fun initAsync() {
        if (initialized) return
        initialized = true
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
            soundPool = pool
            val dir = File(context.cacheDir, "cg_beeps").apply { mkdirs() }

            val specs: List<List<Pair<Double, Int>>> = listOf(
                listOf(1800.0 to 18),                                   // 1. Key click
                listOf(2200.0 to 35),                                   // 2. Shift/Alpha
                listOf(1046.5 to 55),                                   // 3. Calc done (C6 soft)
                listOf(330.0 to 70, 0.0 to 40, 260.0 to 90),            // 4. Error low double
                listOf(660.0 to 80),                                    // 5. Warning mid
                listOf(523.25 to 70, 659.25 to 70, 783.99 to 110),      // 6. Long job ascending 3 notes
                listOf(1320.0 to 30),                                   // 7. Menu nav
                listOf(880.0 to 25, 587.0 to 35),                       // 8. Delete/clear
                listOf(987.77 to 60, 0.0 to 30, 1479.98 to 90),         // 9. Exam toggle
                listOf(1174.66 to 45, 1567.98 to 75)                    // 10. Camera OCR ok
            )
            specs.forEachIndexed { idx, notes ->
                val f = File(dir, "beep_$idx.wav")
                if (!f.exists()) writeWav(f, synthesizeNotes(notes))
                soundIds[idx] = pool.load(f.absolutePath, 1)
            }
        }
    }

    fun play(kind: BeepKind, settings: CalcSettings) {
        if (!settings.soundEnabled) return
        if (((settings.beepMask shr kind.bitIndex) and 1) == 0) return
        if (isSystemSilentOrDnd()) return
        val id = soundIds[kind.bitIndex]
        val vol = settings.soundVolume.coerceIn(0f, 1f)
        if (id != 0 && vol > 0f) {
            runCatching { soundPool?.play(id, vol, vol, 1, 0, 1f) }
        }
    }

    fun vibrate(settings: CalcSettings, heavy: Boolean = false) {
        if (settings.vibrationStrength <= 0.01f) return
        runCatching {
            val dur = if (heavy) 24L else 12L
            val amp = (settings.vibrationStrength * 255).toInt().coerceIn(1, 255)
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vib?.vibrate(VibrationEffect.createOneShot(dur, amp))
        }
    }

    private fun isSystemSilentOrDnd(): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null) {
            val filter = nm.currentInterruptionFilter
            if (filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
                filter == NotificationManager.INTERRUPTION_FILTER_ALARMS ||
                filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
            ) return true
        }
        return false
    }

    private fun synthesizeNotes(notes: List<Pair<Double, Int>>, sampleRate: Int = 22050): ShortArray {
        val totalSamples = notes.sumOf { (sampleRate * it.second) / 1000 }
        val pcm = ShortArray(totalSamples)
        var offset = 0
        for ((freq, ms) in notes) {
            val count = (sampleRate * ms) / 1000
            for (i in 0 until count) {
                val env = when {
                    i < 40 -> i / 40.0
                    i > count - 60 -> (count - i).coerceAtLeast(0) / 60.0
                    else -> 1.0
                }
                val sample = if (freq <= 0.0) 0.0 else sin(2.0 * PI * freq * i / sampleRate) * 0.45 * env
                pcm[offset + i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            offset += count
        }
        return pcm
    }

    private fun writeWav(file: File, pcm: ShortArray, sampleRate: Int = 22050) {
        val dataSize = pcm.size * 2
        val byteRate = sampleRate * 2
        FileOutputStream(file).use { out ->
            fun writeStr(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
            fun writeIntLE(v: Int) = out.write(byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte(), ((v shr 16) and 0xFF).toByte(), ((v shr 24) and 0xFF).toByte()))
            fun writeShortLE(v: Int) = out.write(byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte()))
            writeStr("RIFF"); writeIntLE(36 + dataSize); writeStr("WAVE")
            writeStr("fmt "); writeIntLE(16); writeShortLE(1); writeShortLE(1)
            writeIntLE(sampleRate); writeIntLE(byteRate); writeShortLE(2); writeShortLE(16)
            writeStr("data"); writeIntLE(dataSize)
            val buf = ByteArray(dataSize)
            for (i in pcm.indices) {
                val s = pcm[i].toInt()
                buf[2 * i] = (s and 0xFF).toByte()
                buf[2 * i + 1] = ((s shr 8) and 0xFF).toByte()
            }
            out.write(buf)
        }
    }

    fun release() {
        runCatching { soundPool?.release() }
        soundPool = null
        initialized = false
    }
}
