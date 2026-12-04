package com.wifimapper.ping

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.wifimapper.MainActivity
import com.wifimapper.R
import com.wifimapper.wifi.WifiReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.ceil

/**
 * Runs a ping test in the foreground so it keeps going with the screen off or the app in the background.
 * Live progress is published through [PingStore]; a summary is saved to the history when it ends.
 */
class PingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            job?.cancel()
            return START_NOT_STICKY
        }
        val config = PingConfig(
            target = PingTarget.valueOf(intent?.getStringExtra(EXTRA_TARGET) ?: PingTarget.INTERNET.name),
            host = intent?.getStringExtra(EXTRA_HOST) ?: DEFAULT_INTERNET_HOST,
            durationSec = intent?.getIntExtra(EXTRA_DURATION, 60) ?: 60,
            intervalMs = intent?.getIntExtra(EXTRA_INTERVAL, 1000) ?: 1000,
            label = intent?.getStringExtra(EXTRA_LABEL).orEmpty(),
        )
        startInForeground(notification("Starting ping to ${config.host}", 0, 0))
        if (job?.isActive == true) return START_NOT_STICKY

        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WifiMapper:ping")
            .apply { acquire(config.durationSec * 1000L + 60_000L) }
        job = scope.launch { run(config) }
        return START_NOT_STICKY
    }

    private suspend fun run(config: PingConfig) {
        PingStore.init(this)
        val wifi = WifiReader(this)
        val engine = PingEngine(config.host, if (config.target == PingTarget.ROUTER) 80 else 443)
        val startedAt = System.currentTimeMillis()
        val start = SystemClock.elapsedRealtime()
        val end = start + config.durationSec * 1000L
        val timeoutMs = if (config.intervalMs <= 1000) 1000 else 2000
        val samples = ArrayList<PingSample>()
        var run = PingRun(config, startedAt, emptyList(), running = true, method = null)
        PingStore.update(run)
        var error: String? = null

        try {
            var i = 0L
            while (scope.isActive) {
                val due = start + i * config.intervalMs
                if (due >= end) break
                val wait = due - SystemClock.elapsedRealtime()
                if (wait > 0) delay(wait)

                val ms = try {
                    engine.ping(timeoutMs)
                } catch (e: java.net.UnknownHostException) {
                    if (samples.isEmpty()) throw e else null // DNS can blip mid-test; count it as loss
                }
                samples += PingSample(due - start, ms, wifi.read()?.rssi)
                run = run.copy(samples = samples.toList(), method = engine.method?.label)
                PingStore.update(run)
                updateNotification(config, run, ms)

                // A slow timeout must not shift the schedule: skip slots that already passed.
                val elapsed = SystemClock.elapsedRealtime() - start
                i = maxOf(i + 1, ceil(elapsed.toDouble() / config.intervalMs).toLong())
            }
        } catch (e: java.net.UnknownHostException) {
            error = "Couldn't find host \"${config.host}\". Check the address and your connection."
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Stopped by the user: keep whatever was collected.
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        }

        val finished = run.copy(samples = samples.toList(), running = false, error = error)
        PingStore.update(finished)
        if (samples.isNotEmpty()) {
            PingStore.addRecord(
                PingRecord(
                    id = UUID.randomUUID().toString(),
                    label = config.label,
                    target = config.target.label,
                    host = config.host,
                    method = engine.method?.label ?: "",
                    startedAt = startedAt,
                    durationSec = ((samples.last().offsetMs + config.intervalMs) / 1000).toInt(),
                    intervalMs = config.intervalMs,
                    stats = finished.stats,
                ),
            )
        }
        wakeLock?.takeIf { it.isHeld }?.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateNotification(config: PingConfig, run: PingRun, last: Double?) {
        val s = run.stats
        val text = (last?.let { "%.0f ms".format(it) } ?: "lost") +
            " · avg ${s.avgMs?.let { "%.0f".format(it) } ?: "-"} ms · loss ${"%.1f".format(s.lossPct)}%"
        val total = (config.durationSec * 1000L / config.intervalMs).toInt()
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(text, s.sent, total))
    }

    private fun notification(text: String, progress: Int, max: Int): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Ping test", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, PingService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_ping)
            .setContentTitle("Ping test running")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(max, progress, max == 0)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .build()
    }

    private fun startInForeground(n: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        const val DEFAULT_INTERNET_HOST = "1.1.1.1"
        private const val CHANNEL = "ping"
        private const val NOTIF_ID = 42
        private const val ACTION_STOP = "com.wifimapper.STOP_PING"
        private const val EXTRA_TARGET = "target"
        private const val EXTRA_HOST = "host"
        private const val EXTRA_DURATION = "duration"
        private const val EXTRA_INTERVAL = "interval"
        private const val EXTRA_LABEL = "label"

        fun start(context: Context, config: PingConfig) {
            val intent = Intent(context, PingService::class.java)
                .putExtra(EXTRA_TARGET, config.target.name)
                .putExtra(EXTRA_HOST, config.host)
                .putExtra(EXTRA_DURATION, config.durationSec)
                .putExtra(EXTRA_INTERVAL, config.intervalMs)
                .putExtra(EXTRA_LABEL, config.label)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, PingService::class.java).setAction(ACTION_STOP))
        }
    }
}
