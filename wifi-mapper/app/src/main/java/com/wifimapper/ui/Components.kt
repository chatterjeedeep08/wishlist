package com.wifimapper.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wifimapper.analysis.Scoring
import com.wifimapper.data.Measurement
import com.wifimapper.wifi.WifiSnapshot
import java.text.DateFormat
import java.util.Date

fun scoreColor(score: Int?): Color = when (score) {
    5 -> Color(0xFF2E7D32)
    4 -> Color(0xFF7CB342)
    3 -> Color(0xFFF9A825)
    2 -> Color(0xFFEF6C00)
    1 -> Color(0xFFC62828)
    else -> Color(0xFF9E9E9E)
}

fun bandOf(freq: Int) = when {
    freq >= 5925 -> "6 GHz"
    freq >= 4900 -> "5 GHz"
    freq > 0 -> "2.4 GHz"
    else -> "?"
}

fun fmtMbps(v: Double?): String = when {
    v == null -> "-"
    v >= 10 -> "%.0f".format(v)
    else -> "%.1f".format(v)
}

@Composable
fun ScoreBadge(score: Int?, big: Boolean = false) {
    val size = if (big) 56.dp else 40.dp
    Box(
        Modifier.size(size).clip(CircleShape).background(scoreColor(score)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            score?.toString() ?: "?",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = if (big) 26.sp else 18.sp,
        )
    }
}

/** Five bars filled according to RSSI. */
@Composable
fun SignalBars(rssi: Int?, modifier: Modifier = Modifier) {
    val level = rssi?.let { Scoring.signalScore(it) } ?: 0
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 1..5) {
            Box(
                Modifier
                    .width(5.dp)
                    .height((6 + i * 4).dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (i <= level) scoreColor(level) else Color(0x33888888)),
            )
        }
    }
}

@Composable
fun LiveSignalCard(live: WifiSnapshot?, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SignalBars(live?.rssi)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (live == null) {
                    Text("Not connected to WiFi", fontWeight = FontWeight.SemiBold)
                    Text("Connect to your home network to start", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(
                        live.ssid ?: "WiFi (allow location to see the name)",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Text(
                        "${bandOf(live.frequencyMhz)} · link ${live.linkSpeedMbps} Mbps",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (live != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text("${live.rssi}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = scoreColor(Scoring.signalScore(live.rssi)))
                    Text("dBm live", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** Two-column grid of all stats from a measurement. */
@Composable
fun MeasurementStats(m: Measurement) {
    val rows = listOf(
        "Signal" to "${m.rssiAvg} dBm (${m.rssiMin} to ${m.rssiMax})",
        "Download" to "${fmtMbps(m.downloadMbps)} Mbps",
        "Upload" to "${fmtMbps(m.uploadMbps)} Mbps",
        "Ping" to (m.latencyMs?.let { "%.0f ms (jitter %.0f)".format(it, m.jitterMs ?: 0.0) } ?: "-"),
        "WiFi link rate" to "${m.linkSpeedMbps} Mbps",
        "Band" to m.band,
        "Good for" to Scoring.usageHint(m.downloadMbps),
        "Access point" to (m.bssid ?: "hidden"),
        "Measured" to DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(m.timestamp)),
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { (k, v) ->
            Row {
                Text(k, Modifier.width(120.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
