package com.example.cghesap.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.cghesap.data.CgDatabase
import com.example.cghesap.data.CgRepository
import com.example.cghesap.data.LongJobEntity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.math.BigInteger

data class LongJobProgress(
    val jobId: Long = 0,
    val running: Boolean = false,
    val label: String = "",
    val progress: Float = 0f,
    val stepCurrent: Long = 0,
    val stepTotal: Long = 0,
    val resultPreview: String = ""
)

/**
 * Pure-Kotlin resumable checkpoint runner for long computations (up to 5h) — also directly
 * testable in JVM/Robolectric for process-death + checkpoint resume verification!
 */
object ResumableComputeEngine {

    data class Checkpoint(val step: Long, val totalSteps: Long, val accumulator: String, val kind: String)

    fun serializeCheckpoint(cp: Checkpoint): String = JSONObject().apply {
        put("step", cp.step); put("total", cp.totalSteps)
        put("acc", cp.accumulator); put("kind", cp.kind)
    }.toString()

    fun deserializeCheckpoint(json: String): Checkpoint? = runCatching {
        val o = JSONObject(json)
        Checkpoint(o.getLong("step"), o.getLong("total"), o.getString("acc"), o.getString("kind"))
    }.getOrNull()

    /**
     * Executes a chunked long computation with periodic checkpointing and optional CPU throttle.
     * Supports: "PRIME_COUNT", "BIG_FACTORIAL", "MONTE_CARLO_PI", "SIMULATED_5H".
     */
    suspend fun executeWithCheckpoints(
        job: LongJobEntity,
        cpuThrottlePercent: Int = 75,
        checkpointEverySteps: Long = 500L,
        onCheckpoint: suspend (step: Long, total: Long, progress: Float, blob: String) -> Unit
    ): String {
        val params = runCatching { JSONObject(job.paramsJson) }.getOrDefault(JSONObject())
        val total = params.optLong("totalSteps", 10_000L).coerceAtLeast(1L)
        val restored = deserializeCheckpoint(job.checkpointBlob)
        var step = restored?.step ?: 0L
        var acc = restored?.accumulator ?: when (job.kind) {
            "BIG_FACTORIAL" -> "1"
            else -> "0"
        }

        val sleepPerBatchMs = when {
            cpuThrottlePercent <= 50 -> 8L
            cpuThrottlePercent <= 75 -> 3L
            else -> 0L
        }

        while (step < total) {
            currentCoroutineContext().ensureActive()
            val batchEnd = minOf(total, step + checkpointEverySteps)
            when (job.kind) {
                "PRIME_COUNT" -> {
                    var cnt = acc.toLongOrNull() ?: 0L
                    var n = maxOf(2L, step + 1)
                    while (n <= batchEnd) {
                        if (BigInteger.valueOf(n).isProbablePrime(15)) cnt++
                        n++
                    }
                    acc = cnt.toString()
                }
                "BIG_FACTORIAL" -> {
                    var prod = BigInteger(acc)
                    var k = maxOf(1L, step + 1)
                    while (k <= batchEnd) {
                        prod = prod.multiply(BigInteger.valueOf(k))
                        k++
                    }
                    acc = prod.toString()
                }
                "MONTE_CARLO_PI" -> {
                    var hits = acc.toLongOrNull() ?: 0L
                    var i = step
                    var seed = 1469598103934665603L xor (i * 1099511628211L)
                    while (i < batchEnd) {
                        seed = seed * 6364136223846793005L + 1442695040888963407L
                        val x = ((seed ushr 11) and 0x1FFFFFL) / 2097152.0
                        seed = seed * 6364136223846793005L + 1442695040888963407L
                        val y = ((seed ushr 11) and 0x1FFFFFL) / 2097152.0
                        if (x * x + y * y <= 1.0) hits++
                        i++
                    }
                    acc = hits.toString()
                }
                else -> { // SIMULATED_5H or generic sum
                    var s = acc.toLongOrNull() ?: 0L
                    var k = step + 1
                    while (k <= batchEnd) { s += (k % 97); k++ }
                    acc = s.toString()
                }
            }
            step = batchEnd
            val prog = (step.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            val blob = serializeCheckpoint(Checkpoint(step, total, acc, job.kind))
            onCheckpoint(step, total, prog, blob)
            if (sleepPerBatchMs > 0) delay(sleepPerBatchMs) else yield()
        }

        return when (job.kind) {
            "PRIME_COUNT" -> "Asal sayısı (≤$total): $acc"
            "BIG_FACTORIAL" -> "${total}! (${acc.length} basamak): ${acc.take(18)}…"
            "MONTE_CARLO_PI" -> {
                val piEst = 4.0 * (acc.toDoubleOrNull() ?: 0.0) / total
                "Monte Carlo π ≈ ${"%.6f".format(piEst)} (N=$total)"
            }
            else -> "Tamamlandı ($total adım): checksum=$acc"
        }
    }
}

/**
 * Foreground Service (dataSync) running computations > 2s up to 5 hours with Room checkpoints,
 * partial wake lock (released on completion/cancel), and progress notifications.
 */
class LongComputeService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            activeJob?.cancel()
            stopSelf()
            return START_NOT_STICKY
        }
        val jobId = intent?.getLongExtra(EXTRA_JOB_ID, -1L) ?: -1L
        val throttle = intent?.getIntExtra(EXTRA_THROTTLE, 75) ?: 75
        ensureChannel()
        startForeground(NOTIF_ID, buildNotification("Uzun hesap başlatılıyor…", 0))

        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CgHesap::LongCompute")?.apply {
            acquire(5 * 60 * 60 * 1000L) // Max 5 hours
        }

        activeJob?.cancel()
        activeJob = scope.launch {
            val repo = CgRepository(CgDatabase.getInstance(applicationContext))
            val entity = repo.getLongJob(jobId) ?: return@launch
            try {
                repo.upsertLongJob(entity.copy(state = "RUNNING", updatedTs = System.currentTimeMillis()))
                val result = ResumableComputeEngine.executeWithCheckpoints(
                    job = entity,
                    cpuThrottlePercent = throttle
                ) { step, total, prog, blob ->
                    _progressFlow.value = LongJobProgress(jobId, true, entity.kind, prog, step, total)
                    repo.upsertLongJob(
                        entity.copy(
                            state = "RUNNING",
                            progress = prog,
                            checkpointBlob = blob,
                            updatedTs = System.currentTimeMillis()
                        )
                    )
                    val pct = (prog * 100).toInt()
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIF_ID, buildNotification("${entity.kind}: %$pct", pct))
                }
                repo.upsertLongJob(
                    entity.copy(state = "COMPLETED", progress = 1f, resultText = result, updatedTs = System.currentTimeMillis())
                )
                _progressFlow.value = LongJobProgress(jobId, false, entity.kind, 1f, 1, 1, result)
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIF_DONE_ID, buildDoneNotification(result))
            } catch (_: CancellationException) {
                val latest = repo.getLongJob(jobId) ?: entity
                repo.upsertLongJob(latest.copy(state = "PAUSED", updatedTs = System.currentTimeMillis()))
                _progressFlow.value = _progressFlow.value.copy(running = false)
            } catch (e: Exception) {
                repo.upsertLongJob(entity.copy(state = "FAILED", resultText = e.message ?: "Hata", updatedTs = System.currentTimeMillis()))
                _progressFlow.value = _progressFlow.value.copy(running = false, resultPreview = e.message ?: "Hata")
            } finally {
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_REDELIVER_INTENT
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        activeJob?.cancel()
        scope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(CHANNEL_ID, getString(R.string.long_compute_channel_name), NotificationManager.IMPORTANCE_LOW)
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(text: String, progressPct: Int): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("CG Hesap — Uzun Hesap")
            .setContentText(text)
            .setProgress(100, progressPct, false)
            .setOngoing(true)
            .build()

    private fun buildDoneNotification(result: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.long_compute_done))
            .setContentText(result)
            .setAutoCancel(true)
            .build()

    companion object {
        const val CHANNEL_ID = "cg_long_compute"
        const val NOTIF_ID = 5001
        const val NOTIF_DONE_ID = 5002
        const val EXTRA_JOB_ID = "job_id"
        const val EXTRA_THROTTLE = "throttle"
        const val ACTION_CANCEL = "com.example.cghesap.CANCEL_LONG_JOB"

        private val _progressFlow = MutableStateFlow(LongJobProgress())
        val progressFlow: StateFlow<LongJobProgress> = _progressFlow

        fun isBatteryLow(context: Context): Boolean {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return false
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            return pct in 1..10
        }
    }
}
