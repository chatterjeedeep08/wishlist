package com.wifimapper.wifi

import android.net.Network
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.min

/**
 * Internet speed test against Cloudflare's public speed-test endpoints.
 * All traffic is pinned to the WiFi [Network] so mobile data never skews the result.
 */
class SpeedTester {

    data class Latency(val medianMs: Double, val jitterMs: Double)

    /** HTTP round trips on a kept-alive connection. The first request pays for DNS/TLS and is discarded. */
    suspend fun latency(network: Network, samples: Int = 8): Latency = withContext(Dispatchers.IO) {
        val times = mutableListOf<Double>()
        repeat(samples + 1) { i ->
            ensureActive()
            val conn = open(network, "$BASE/__down?bytes=0")
            val t0 = System.nanoTime()
            conn.inputStream.use { it.readBytes() }
            val ms = (System.nanoTime() - t0) / 1e6
            if (i > 0) times += ms
        }
        val sorted = times.sorted()
        val median = sorted[sorted.size / 2]
        val jitter = times.zipWithNext { a, b -> abs(a - b) }.average()
        Latency(median, jitter)
    }

    suspend fun download(network: Network, onProgress: (mbps: Double, fraction: Float) -> Unit): Double =
        timedTransfer(onProgress) { counter, deadline ->
            val buf = ByteArray(64 * 1024)
            val conn = open(network, "$BASE/__down?bytes=$DOWNLOAD_CHUNK")
            try {
                conn.inputStream.use { input ->
                    while (System.nanoTime() < deadline) {
                        val n = input.read(buf)
                        if (n < 0) break
                        counter.addAndGet(n.toLong())
                    }
                }
            } finally {
                conn.disconnect()
            }
        }

    suspend fun upload(network: Network, onProgress: (mbps: Double, fraction: Float) -> Unit): Double =
        timedTransfer(onProgress) { counter, deadline ->
            val buf = ByteArray(64 * 1024)
            val conn = open(network, "$BASE/__up").apply {
                requestMethod = "POST"
                doOutput = true
                setFixedLengthStreamingMode(UPLOAD_CHUNK)
                setRequestProperty("Content-Type", "application/octet-stream")
            }
            try {
                conn.outputStream.use { out ->
                    var sent = 0
                    while (sent < UPLOAD_CHUNK && System.nanoTime() < deadline) {
                        val n = min(buf.size, UPLOAD_CHUNK - sent)
                        out.write(buf, 0, n)
                        sent += n
                        counter.addAndGet(n.toLong())
                    }
                }
                conn.responseCode
            } catch (e: IOException) {
                // Stopping mid-body at the deadline makes the connection complain; the bytes already counted.
                if (System.nanoTime() < deadline) throw e
            } finally {
                conn.disconnect()
            }
        }

    /**
     * Runs [STREAMS] parallel workers for [DURATION_MS], each repeatedly calling [transferOnce].
     * The first [WARMUP_MS] are excluded so TCP slow-start does not drag the number down.
     */
    private suspend fun timedTransfer(
        onProgress: (Double, Float) -> Unit,
        transferOnce: (AtomicLong, Long) -> Unit,
    ): Double = coroutineScope {
        val bytes = AtomicLong()
        val failures = AtomicInteger()
        val start = System.nanoTime()
        val deadline = start + DURATION_MS * 1_000_000

        val workers = List(STREAMS) {
            launch(Dispatchers.IO) {
                while (isActive && System.nanoTime() < deadline) {
                    try {
                        transferOnce(bytes, deadline)
                    } catch (e: IOException) {
                        if (failures.incrementAndGet() > 6) break
                        delay(200)
                    }
                }
            }
        }

        var warmBytes = -1L
        var warmTime = 0L
        var mbps = 0.0
        while (workers.any { it.isActive }) {
            delay(250)
            val now = System.nanoTime()
            val total = bytes.get()
            if (warmBytes < 0 && now - start >= WARMUP_MS * 1_000_000) {
                warmBytes = total
                warmTime = now
            }
            mbps = if (warmBytes >= 0 && now > warmTime) {
                (total - warmBytes) * 8 / ((now - warmTime) / 1e9) / 1e6
            } else {
                total * 8 / ((now - start) / 1e9) / 1e6
            }
            onProgress(mbps, ((now - start) / 1e6 / DURATION_MS).toFloat().coerceIn(0f, 1f))
        }
        if (bytes.get() == 0L) throw IOException("No data transferred - is the internet reachable?")
        mbps
    }

    private fun open(network: Network, url: String): HttpURLConnection =
        (network.openConnection(URL(url)) as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 8_000
            useCaches = false
            setRequestProperty("User-Agent", "WifiMapper/1.0")
        }

    companion object {
        private const val BASE = "https://speed.cloudflare.com"
        private const val STREAMS = 3
        private const val DURATION_MS = 8_000L
        private const val WARMUP_MS = 1_500L
        private const val DOWNLOAD_CHUNK = 50_000_000
        private const val UPLOAD_CHUNK = 10_000_000
    }
}
