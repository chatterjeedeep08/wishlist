package com.wifimapper.analysis

import com.wifimapper.data.Measurement
import com.wifimapper.data.Spot
import kotlin.math.roundToInt

/**
 * Rates each spot 1-5.
 *
 * Signal: the RSSI in dBm, banded the way WiFi vendors usually describe it.
 * Speed: download compared with the fastest spot in the house (normally the one next to the router),
 * because the question is "is it slower here than it could be". A spot that is slower than the best
 * but still fast in absolute terms is not penalised, since nobody notices 180 vs 300 Mbps.
 * The overall score weights speed 60% and signal 40%; slow ping (over 150 ms) costs a point.
 */
object Scoring {

    val labels = mapOf(5 to "Excellent", 4 to "Good", 3 to "Fair", 2 to "Weak", 1 to "Dead zone")

    fun signalScore(rssi: Int): Int = when {
        rssi >= -55 -> 5
        rssi >= -63 -> 4
        rssi >= -70 -> 3
        rssi >= -78 -> 2
        else -> 1
    }

    fun speedScore(download: Double, bestDownload: Double): Int {
        val ratio = if (bestDownload > 0) download / bestDownload else 1.0
        val relative = when {
            ratio >= 0.8 -> 5
            ratio >= 0.6 -> 4
            ratio >= 0.4 -> 3
            ratio >= 0.2 -> 2
            else -> 1
        }
        val absolute = when {
            download >= 150 -> 5
            download >= 75 -> 4
            download >= 40 -> 3
            else -> 1
        }
        return maxOf(relative, absolute)
    }

    fun score(m: Measurement, bestDownload: Double?): Int {
        val signal = signalScore(m.rssiAvg)
        val dl = m.downloadMbps
        if (dl == null || bestDownload == null) return signal
        var overall = 0.4 * signal + 0.6 * speedScore(dl, bestDownload)
        if ((m.latencyMs ?: 0.0) > 150) overall -= 1
        return overall.roundToInt().coerceIn(1, 5)
    }

    fun bestDownload(spots: List<Spot>): Double? =
        spots.mapNotNull { it.measurement?.downloadMbps }.maxOrNull()

    /** Scores for every measured spot, keyed by spot id. Recomputed whenever spots change. */
    fun scores(spots: List<Spot>): Map<String, Int> {
        val best = bestDownload(spots)
        return spots.mapNotNull { s -> s.measurement?.let { s.id to score(it, best) } }.toMap()
    }

    /** What a given download speed is good for, in plain words. */
    fun usageHint(downloadMbps: Double?): String = when {
        downloadMbps == null -> "No speed test"
        downloadMbps >= 100 -> "Anything, incl. big downloads"
        downloadMbps >= 25 -> "4K streaming"
        downloadMbps >= 10 -> "HD streaming, video calls"
        downloadMbps >= 3 -> "Browsing, SD video"
        else -> "Struggles with video"
    }
}
