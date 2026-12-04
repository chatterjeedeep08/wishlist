package com.wifimapper.ping

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

/**
 * Sends one ping at a time. Uses the system `ping` binary (real ICMP) when the device allows it,
 * and falls back to timing a TCP connection when it does not.
 */
class PingEngine(private val host: String, private val tcpPort: Int) {

    enum class Method(val label: String) { ICMP("ICMP ping"), TCP("TCP connect") }

    var method: Method? = null
        private set

    private var address: InetAddress? = null

    /** Round-trip time in ms, or null if the ping was lost. Throws if the host can't be reached at all. */
    suspend fun ping(timeoutMs: Int): Double? = withContext(Dispatchers.IO) {
        when (method) {
            Method.ICMP -> icmp(timeoutMs).let { if (it is Result.Reply) it.ms else null }
            Method.TCP -> tcp(timeoutMs)
            null -> when (val r = icmp(timeoutMs)) {
                is Result.Reply -> { method = Method.ICMP; r.ms }
                Result.NoReply -> { method = Method.ICMP; null }
                Result.Unusable -> { method = Method.TCP; tcp(timeoutMs) }
            }
        }
    }

    private sealed interface Result {
        data class Reply(val ms: Double) : Result
        data object NoReply : Result
        data object Unusable : Result
    }

    private fun icmp(timeoutMs: Int): Result {
        val waitSec = ceil(timeoutMs / 1000.0).toInt().coerceAtLeast(1)
        return try {
            val process = ProcessBuilder("ping", "-n", "-c", "1", "-W", waitSec.toString(), host)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText()
            if (!process.waitFor(timeoutMs + 2_000L, TimeUnit.MILLISECONDS)) {
                process.destroy()
                return Result.NoReply
            }
            val ms = TIME_REGEX.find(output)?.groupValues?.get(1)?.toDoubleOrNull()
            when {
                ms != null -> Result.Reply(ms)
                process.exitValue() == 1 -> Result.NoReply // ping ran, nothing came back
                else -> Result.Unusable                    // blocked, missing or unknown host
            }
        } catch (e: IOException) {
            Result.Unusable
        }
    }

    private fun tcp(timeoutMs: Int): Double? {
        val addr = address ?: InetAddress.getByName(host).also { address = it } // DNS once, outside the timing
        val socket = Socket()
        val t0 = System.nanoTime()
        return try {
            socket.connect(InetSocketAddress(addr, tcpPort), timeoutMs)
            (System.nanoTime() - t0) / 1e6
        } catch (e: ConnectException) {
            // "Connection refused" still means the host answered, so the round trip counts.
            if (e.message?.contains("refused", ignoreCase = true) == true) (System.nanoTime() - t0) / 1e6 else null
        } catch (e: IOException) {
            null
        } finally {
            runCatching { socket.close() }
        }
    }

    companion object {
        private val TIME_REGEX = Regex("""time[=<]\s*([0-9.]+)\s*ms""")
    }
}
