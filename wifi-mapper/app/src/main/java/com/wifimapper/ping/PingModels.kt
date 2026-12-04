package com.wifimapper.ping

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ceil

enum class PingTarget(val label: String) { ROUTER("Router"), INTERNET("Internet"), CUSTOM("Custom") }

data class PingConfig(
    val target: PingTarget,
    val host: String,
    val durationSec: Int,
    val intervalMs: Int,
    val label: String,
)

/** One ping. latencyMs == null means it was lost. */
data class PingSample(val offsetMs: Long, val latencyMs: Double?, val rssi: Int?)

data class PingRun(
    val config: PingConfig,
    val startedAt: Long,
    val samples: List<PingSample>,
    val running: Boolean,
    val method: String?,
    val error: String? = null,
) {
    val stats: PingStats get() = PingStats.of(samples, config.intervalMs)
}

data class PingStats(
    val sent: Int,
    val received: Int,
    val lossPct: Double,
    val minMs: Double?,
    val avgMs: Double?,
    val medianMs: Double?,
    val p95Ms: Double?,
    val maxMs: Double?,
    val jitterMs: Double?,
    val spikes: Int,
    val longestOutageSec: Double,
    val avgRssi: Int?,
) {
    /** 1-5, the weaker of packet loss and 95th-percentile latency; heavy jitter costs a point. */
    val score: Int?
        get() {
            if (sent == 0) return null
            val loss = when {
                lossPct <= 0.5 -> 5
                lossPct <= 1.0 -> 4
                lossPct <= 2.5 -> 3
                lossPct <= 5.0 -> 2
                else -> 1
            }
            val p95 = p95Ms ?: return 1
            val lat = when {
                p95 < 30 -> 5
                p95 < 60 -> 4
                p95 < 100 -> 3
                p95 < 200 -> 2
                else -> 1
            }
            var s = minOf(loss, lat)
            if ((jitterMs ?: 0.0) > 30) s -= 1
            return s.coerceIn(1, 5)
        }

    companion object {
        const val SPIKE_MS = 100.0

        fun of(samples: List<PingSample>, intervalMs: Int): PingStats {
            val ok = samples.mapNotNull { it.latencyMs }
            val sorted = ok.sorted()
            var run = 0
            var longest = 0
            samples.forEach { if (it.latencyMs == null) { run++; longest = maxOf(longest, run) } else run = 0 }
            return PingStats(
                sent = samples.size,
                received = ok.size,
                lossPct = if (samples.isEmpty()) 0.0 else (samples.size - ok.size) * 100.0 / samples.size,
                minMs = sorted.firstOrNull(),
                avgMs = ok.takeIf { it.isNotEmpty() }?.average(),
                medianMs = sorted.getOrNull(sorted.size / 2),
                p95Ms = if (sorted.isEmpty()) null else sorted[(ceil(sorted.size * 0.95).toInt() - 1).coerceIn(0, sorted.size - 1)],
                maxMs = sorted.lastOrNull(),
                jitterMs = if (ok.size < 2) null else ok.zipWithNext { a, b -> abs(a - b) }.average(),
                spikes = ok.count { it > SPIKE_MS },
                longestOutageSec = longest * intervalMs / 1000.0,
                avgRssi = samples.mapNotNull { it.rssi }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            )
        }

        fun usage(score: Int?): String = when (score) {
            5 -> "Great for gaming and video calls"
            4 -> "Fine for video calls, OK for gaming"
            3 -> "OK for browsing and streaming; calls may stutter"
            2 -> "Calls and games will lag or freeze"
            1 -> "Unreliable: expect drop-outs"
            else -> ""
        }
    }
}

/** Saved summary of a finished ping test. */
data class PingRecord(
    val id: String,
    val label: String,
    val target: String,
    val host: String,
    val method: String,
    val startedAt: Long,
    val durationSec: Int,
    val intervalMs: Int,
    val stats: PingStats,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("label", label); put("target", target); put("host", host); put("method", method)
        put("startedAt", startedAt); put("durationSec", durationSec); put("intervalMs", intervalMs)
        put("sent", stats.sent); put("received", stats.received); put("lossPct", stats.lossPct)
        putOpt("minMs", stats.minMs); putOpt("avgMs", stats.avgMs); putOpt("medianMs", stats.medianMs)
        putOpt("p95Ms", stats.p95Ms); putOpt("maxMs", stats.maxMs); putOpt("jitterMs", stats.jitterMs)
        put("spikes", stats.spikes); put("longestOutageSec", stats.longestOutageSec); putOpt("avgRssi", stats.avgRssi)
    }

    companion object {
        fun fromJson(o: JSONObject) = PingRecord(
            id = o.getString("id"),
            label = o.optString("label"),
            target = o.optString("target"),
            host = o.optString("host"),
            method = o.optString("method"),
            startedAt = o.getLong("startedAt"),
            durationSec = o.getInt("durationSec"),
            intervalMs = o.getInt("intervalMs"),
            stats = PingStats(
                sent = o.getInt("sent"),
                received = o.getInt("received"),
                lossPct = o.getDouble("lossPct"),
                minMs = o.dbl("minMs"), avgMs = o.dbl("avgMs"), medianMs = o.dbl("medianMs"),
                p95Ms = o.dbl("p95Ms"), maxMs = o.dbl("maxMs"), jitterMs = o.dbl("jitterMs"),
                spikes = o.optInt("spikes"),
                longestOutageSec = o.optDouble("longestOutageSec", 0.0),
                avgRssi = if (o.has("avgRssi")) o.getInt("avgRssi") else null,
            ),
        )

        private fun JSONObject.dbl(k: String): Double? = if (has(k) && !isNull(k)) getDouble(k) else null
    }
}
