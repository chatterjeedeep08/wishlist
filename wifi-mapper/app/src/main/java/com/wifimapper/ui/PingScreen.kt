package com.wifimapper.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wifimapper.ping.PingConfig
import com.wifimapper.ping.PingRecord
import com.wifimapper.ping.PingRun
import com.wifimapper.ping.PingSample
import com.wifimapper.ping.PingService
import com.wifimapper.ping.PingStats
import com.wifimapper.ping.PingStore
import com.wifimapper.ping.PingTarget
import com.wifimapper.wifi.WifiReader
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import kotlin.math.max

private val durationPresets = listOf(30 to "30 s", 60 to "1 min", 300 to "5 min", 900 to "15 min", 3600 to "1 h")
private val intervalPresets = listOf(500 to "0.5 s", 1000 to "1 s", 2000 to "2 s", 5000 to "5 s")
private const val MAX_MINUTES = 360

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PingScreen() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { PingStore.init(context) }
    val run by PingStore.current.collectAsStateWithLifecycle()
    val history by PingStore.history.collectAsStateWithLifecycle()
    val running = run?.running == true

    var target by rememberSaveable { mutableStateOf(PingTarget.ROUTER) }
    var customHost by rememberSaveable { mutableStateOf("") }
    var durationSec by rememberSaveable { mutableStateOf(60) }
    var customMinutes by rememberSaveable { mutableStateOf("") }
    var intervalMs by rememberSaveable { mutableStateOf(1000) }
    var label by rememberSaveable { mutableStateOf("") }
    var startError by rememberSaveable { mutableStateOf<String?>(null) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun start() {
        val minutes = customMinutes.toDoubleOrNull()
        val duration = if (customMinutes.isNotBlank()) {
            if (minutes == null || minutes <= 0 || minutes > MAX_MINUTES) {
                startError = "Enter a duration between 0.1 and $MAX_MINUTES minutes."
                return
            }
            (minutes * 60).toInt().coerceAtLeast(5)
        } else durationSec
        val host = when (target) {
            PingTarget.ROUTER -> WifiReader(context).gatewayAddress() ?: run {
                startError = "Couldn't find your router's address. Make sure you're connected to WiFi."
                return
            }
            PingTarget.INTERNET -> PingService.DEFAULT_INTERNET_HOST
            PingTarget.CUSTOM -> customHost.trim().ifEmpty {
                startError = "Enter a host name or IP address, e.g. google.com or 8.8.8.8."
                return
            }
        }
        startError = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        PingService.start(context, PingConfig(target, host, duration, intervalMs, label.trim()))
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!running) {
            Text("Continuous ping test", style = MaterialTheme.typography.titleMedium)
            Text(
                "Pings repeatedly for as long as you choose and records every reply, so you can catch lag spikes " +
                    "and drop-outs that a single speed test misses. It keeps running with the screen off.",
                style = MaterialTheme.typography.bodySmall,
            )

            Text("Ping what?", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PingTarget.entries.forEach { t ->
                    FilterChip(selected = target == t, onClick = { target = t }, label = { Text(t.label) })
                }
            }
            Text(
                when (target) {
                    PingTarget.ROUTER -> "Tests only the WiFi link between this phone and your router. Lag here is a WiFi problem."
                    PingTarget.INTERNET -> "Pings Cloudflare (1.1.1.1). Tests WiFi plus your internet line."
                    PingTarget.CUSTOM -> "Any host name or IP, e.g. a game server."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (target == PingTarget.CUSTOM) {
                OutlinedTextField(
                    value = customHost, onValueChange = { customHost = it },
                    label = { Text("Host or IP") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }

            Text("How long?", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                durationPresets.forEach { (sec, text) ->
                    FilterChip(
                        selected = customMinutes.isBlank() && durationSec == sec,
                        onClick = { durationSec = sec; customMinutes = "" },
                        label = { Text(text) },
                    )
                }
            }
            OutlinedTextField(
                value = customMinutes, onValueChange = { customMinutes = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Custom duration (minutes)") },
                placeholder = { Text("e.g. 45") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                supportingText = { Text("Up to $MAX_MINUTES minutes. Overrides the buttons above.") },
            )

            Text("Ping every", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                intervalPresets.forEach { (ms, text) ->
                    FilterChip(selected = intervalMs == ms, onClick = { intervalMs = ms }, label = { Text(text) })
                }
            }

            OutlinedTextField(
                value = label, onValueChange = { label = it },
                label = { Text("Where are you? (optional)") },
                placeholder = { Text("e.g. Bedroom, evening") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            startError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = ::start, modifier = Modifier.fillMaxWidth()) { Text("Start ping test") }
        }

        run?.let { RunCard(it, onStop = { PingService.stop(context) }) }

        if (history.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("Past tests", style = MaterialTheme.typography.titleMedium)
            history.forEach { HistoryRow(it, onDelete = { PingStore.deleteRecord(it.id) }) }
        }
    }
}

@Composable
private fun RunCard(run: PingRun, onStop: () -> Unit) {
    val stats = run.stats
    val score = stats.score
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(run.running) {
        while (run.running) { now = System.currentTimeMillis(); delay(500) }
    }
    val totalMs = run.config.durationSec * 1000L
    val elapsedMs = if (run.running) (now - run.startedAt).coerceIn(0, totalMs) else (run.samples.lastOrNull()?.offsetMs ?: 0)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        (if (run.running) "Pinging " else "Finished: ") + run.config.target.label +
                            run.config.label.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "${run.config.host}${run.method?.let { " · $it" } ?: ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (run.running) {
                    val last = run.samples.lastOrNull()
                    Text(
                        last?.latencyMs?.let { "%.0f ms".format(it) } ?: if (last == null) "…" else "lost",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (last != null && last.latencyMs == null) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    ScoreBadge(score, big = true)
                }
            }

            if (run.running) {
                LinearProgressIndicator(progress = { elapsedMs.toFloat() / totalMs }, modifier = Modifier.fillMaxWidth())
                Text(
                    "${fmtDuration(elapsedMs / 1000)} of ${fmtDuration(run.config.durationSec.toLong())}",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else if (score != null) {
                Text(
                    "$score/5 · ${PingStats.usage(score)}",
                    color = scoreColor(score),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            run.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            LatencyChart(run.samples, Modifier.fillMaxWidth().height(160.dp))
            StatsGrid(stats)

            if (run.running) {
                Button(
                    onClick = onStop,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Stop") }
            }
        }
    }
}

@Composable
private fun StatsGrid(s: PingStats) {
    fun ms(v: Double?) = v?.let { "%.0f ms".format(it) } ?: "-"
    val rows = listOf(
        "Sent / received" to "${s.sent} / ${s.received}",
        "Packet loss" to "%.1f%%".format(s.lossPct),
        "Min / avg / max" to "${ms(s.minMs)} / ${ms(s.avgMs)} / ${ms(s.maxMs)}",
        "Median / 95th pct" to "${ms(s.medianMs)} / ${ms(s.p95Ms)}",
        "Jitter" to ms(s.jitterMs),
        "Spikes over ${PingStats.SPIKE_MS.toInt()} ms" to s.spikes.toString(),
        "Longest drop-out" to if (s.longestOutageSec == 0.0) "none" else "%.1f s".format(s.longestOutageSec),
        "Avg signal" to (s.avgRssi?.let { "$it dBm" } ?: "-"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEach { (k, v) ->
            Row {
                Text(k, Modifier.width(150.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/**
 * Latency over time. Long runs are bucketed to one column per ~2 dp showing the worst reply in that bucket,
 * so spikes stay visible. Red ticks mark lost pings.
 */
@Composable
private fun LatencyChart(samples: List<PingSample>, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val axis = MaterialTheme.colorScheme.outline
    val line = MaterialTheme.colorScheme.primary
    val labelStyle = TextStyle(fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Canvas(modifier) {
        val left = 36.dp.toPx()
        val w = size.width - left
        val h = size.height
        val ok = samples.mapNotNull { it.latencyMs }
        val sorted = ok.sorted()
        val p95 = sorted.getOrNull((sorted.size * 0.95).toInt().coerceAtMost(sorted.size - 1))
        val yMax = max(50.0, (p95 ?: 0.0) * 1.6).let { niceCeil(it) }

        for (frac in listOf(0.0, 0.5, 1.0)) {
            val y = (h - frac * h).toFloat()
            drawLine(axis.copy(alpha = 0.3f), Offset(left, y), Offset(size.width, y))
            val t = measurer.measure("${(yMax * frac).toInt()}", labelStyle)
            drawText(t, topLeft = Offset(left - t.size.width - 4.dp.toPx(), (y - t.size.height / 2).coerceIn(0f, h - t.size.height)))
        }
        if (samples.isEmpty()) return@Canvas

        val buckets = max(1, minOf(samples.size, (w / 2.dp.toPx()).toInt()))
        val per = samples.size.toDouble() / buckets
        var prev: Offset? = null
        for (b in 0 until buckets) {
            val chunk = samples.subList((b * per).toInt(), ((b + 1) * per).toInt().coerceIn((b * per).toInt() + 1, samples.size))
            val x = left + if (buckets == 1) w / 2 else w * b / (buckets - 1)
            if (chunk.any { it.latencyMs == null }) {
                drawLine(Color(0xFFC62828), Offset(x, 0f), Offset(x, h), strokeWidth = 1.5.dp.toPx())
            }
            val worst = chunk.mapNotNull { it.latencyMs }.maxOrNull()
            if (worst == null) { prev = null; continue }
            val p = Offset(x, (h - (worst.coerceAtMost(yMax) / yMax) * h).toFloat())
            prev?.let { drawLine(line, it, p, strokeWidth = 2.dp.toPx()) } ?: drawCircle(line, 2.dp.toPx(), p)
            prev = p
        }
    }
}

@Composable
private fun HistoryRow(r: PingRecord, onDelete: () -> Unit) {
    val score = r.stats.score
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ScoreBadge(score)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    r.target + r.label.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "avg ${r.stats.avgMs?.let { "%.0f".format(it) } ?: "-"} ms · p95 ${r.stats.p95Ms?.let { "%.0f".format(it) } ?: "-"} ms · " +
                        "loss ${"%.1f".format(r.stats.lossPct)}% · jitter ${r.stats.jitterMs?.let { "%.0f".format(it) } ?: "-"} ms",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(r.startedAt))} · " +
                        "${fmtDuration(r.durationSec.toLong())} · ${r.host}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
        }
    }
}

private fun fmtDuration(sec: Long): String = when {
    sec >= 3600 -> "%d h %02d min".format(sec / 3600, (sec % 3600) / 60)
    sec >= 60 -> "%d min %02d s".format(sec / 60, sec % 60)
    else -> "$sec s"
}

private fun niceCeil(v: Double): Double = listOf(50.0, 100.0, 200.0, 300.0, 500.0, 1000.0, 2000.0).firstOrNull { it >= v } ?: v
