package com.wifimapper.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wifimapper.data.Measurement
import com.wifimapper.data.SpotRepository
import com.wifimapper.wifi.SpeedTester
import com.wifimapper.wifi.WifiReader
import com.wifimapper.wifi.WifiSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface MeasureState {
    data object Idle : MeasureState
    data class Running(val spotName: String, val phase: String, val progress: Float, val detail: String) : MeasureState
    data class Done(val spotId: String, val note: String?) : MeasureState
    data class Failed(val message: String) : MeasureState
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SpotRepository(app)
    private val wifi = WifiReader(app)
    private val speed = SpeedTester()
    private val floorFile = File(app.filesDir, "floorplan.img")

    val spots = repo.spots

    /** Live signal, polled every second while a screen is collecting it. */
    val live: StateFlow<WifiSnapshot?> = flow {
        while (true) {
            emit(wifi.read())
            delay(1_000)
        }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _measure = MutableStateFlow<MeasureState>(MeasureState.Idle)
    val measure: StateFlow<MeasureState> = _measure
    private var measureJob: Job? = null

    private val _floorPlan = MutableStateFlow<Bitmap?>(null)
    val floorPlan: StateFlow<Bitmap?> = _floorPlan

    init {
        viewModelScope.launch { _floorPlan.value = withContext(Dispatchers.IO) { loadFloorPlan() } }
    }

    fun addSpotAndMeasure(name: String, x: Float, y: Float, isRouter: Boolean) {
        val id = repo.add(name, x, y, isRouter)
        measure(id)
    }

    fun setRouter(id: String) = repo.setRouter(id)
    fun rename(id: String, name: String) = repo.rename(id, name)
    fun delete(id: String) = repo.delete(id)
    fun clearAll() = repo.clear()

    fun measure(spotId: String) {
        val spot = spots.value.firstOrNull { it.id == spotId } ?: return
        measureJob?.cancel()
        measureJob = viewModelScope.launch {
            try {
                val network = wifi.wifiNetwork()
                    ?: throw IllegalStateException("You're not on WiFi. Connect to your home WiFi (and turn off mobile data if it keeps switching) and try again.")

                // 1. Signal: sample for a few seconds and average, since RSSI jumps around by several dB.
                val samples = mutableListOf<WifiSnapshot>()
                val start = System.currentTimeMillis()
                while (System.currentTimeMillis() - start < SIGNAL_MS) {
                    withContext(Dispatchers.IO) { wifi.read() }?.let { samples += it }
                    val elapsed = (System.currentTimeMillis() - start).toFloat() / SIGNAL_MS
                    _measure.value = MeasureState.Running(
                        spot.name, "Reading signal - hold still", elapsed * 0.25f,
                        samples.lastOrNull()?.let { "${it.rssi} dBm" } ?: "",
                    )
                    delay(500)
                }
                if (samples.isEmpty()) throw IllegalStateException("Lost the WiFi connection while measuring.")

                // 2-4. Internet speed. Failures here still keep the signal reading.
                var note: String? = null
                _measure.value = MeasureState.Running(spot.name, "Testing ping", 0.27f, "")
                val latency = runCatching { speed.latency(network) }.getOrNull()

                val download = runCatching {
                    speed.download(network) { mbps, f ->
                        _measure.value = MeasureState.Running(spot.name, "Testing download", 0.3f + f * 0.35f, "%.1f Mbps".format(mbps))
                    }
                }.getOrNull()
                val upload = if (download == null) null else runCatching {
                    speed.upload(network) { mbps, f ->
                        _measure.value = MeasureState.Running(spot.name, "Testing upload", 0.65f + f * 0.35f, "%.1f Mbps".format(mbps))
                    }
                }.getOrNull()
                if (download == null) note = "Speed test failed (no internet?). Only the signal strength was saved."

                val rssis = samples.map { it.rssi }
                val last = samples.last()
                repo.setMeasurement(
                    spotId,
                    Measurement(
                        timestamp = System.currentTimeMillis(),
                        rssiAvg = rssis.average().toInt(),
                        rssiMin = rssis.min(),
                        rssiMax = rssis.max(),
                        linkSpeedMbps = samples.map { it.linkSpeedMbps }.sorted()[samples.size / 2],
                        frequencyMhz = last.frequencyMhz,
                        ssid = last.ssid,
                        bssid = last.bssid,
                        latencyMs = latency?.medianMs,
                        jitterMs = latency?.jitterMs,
                        downloadMbps = download,
                        uploadMbps = upload,
                    ),
                )
                _measure.value = MeasureState.Done(spotId, note)
            } catch (e: CancellationException) {
                _measure.value = MeasureState.Idle
                throw e
            } catch (e: Exception) {
                _measure.value = MeasureState.Failed(e.message ?: e.toString())
            }
        }
    }

    fun cancelMeasure() {
        measureJob?.cancel()
        _measure.value = MeasureState.Idle
    }

    fun dismissMeasure() {
        _measure.value = MeasureState.Idle
    }

    fun setFloorPlan(uri: Uri) {
        viewModelScope.launch {
            _floorPlan.value = withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    floorFile.outputStream().use { input.copyTo(it) }
                }
                loadFloorPlan()
            }
        }
    }

    fun clearFloorPlan() {
        floorFile.delete()
        _floorPlan.value = null
    }

    /** Decodes the saved floor plan, downsampled so a 12 MP photo does not eat the heap. */
    private fun loadFloorPlan(): Bitmap? {
        if (!floorFile.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(floorFile.path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
        return BitmapFactory.decodeFile(floorFile.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    companion object {
        private const val SIGNAL_MS = 6_000L
    }
}
