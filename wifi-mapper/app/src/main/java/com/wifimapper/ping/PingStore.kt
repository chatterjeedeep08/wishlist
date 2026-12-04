package com.wifimapper.ping

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import java.io.File

/** Process-wide state shared by the ping service (writer) and the UI (reader). */
object PingStore {
    private val _current = MutableStateFlow<PingRun?>(null)
    val current: StateFlow<PingRun?> = _current

    private val _history = MutableStateFlow<List<PingRecord>>(emptyList())
    val history: StateFlow<List<PingRecord>> = _history
    private var file: File? = null

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        file = File(context.applicationContext.filesDir, "pings.json")
        _history.value = runCatching {
            val arr = JSONArray(file!!.readText())
            (0 until arr.length()).map { PingRecord.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun update(run: PingRun?) {
        _current.value = run
    }

    @Synchronized
    fun addRecord(record: PingRecord) = saveHistory(listOf(record) + _history.value)

    @Synchronized
    fun deleteRecord(id: String) = saveHistory(_history.value.filterNot { it.id == id })

    private fun saveHistory(list: List<PingRecord>) {
        _history.value = list
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        file?.writeText(arr.toString())
    }
}
