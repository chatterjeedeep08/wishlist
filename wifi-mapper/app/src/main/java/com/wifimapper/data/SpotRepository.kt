package com.wifimapper.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import java.io.File
import java.util.UUID

/** Stores spots as a small JSON file in the app's private storage. */
class SpotRepository(context: Context) {
    private val file = File(context.filesDir, "spots.json")
    private val _spots = MutableStateFlow(load())
    val spots: StateFlow<List<Spot>> = _spots

    fun add(name: String, x: Float, y: Float, isRouter: Boolean): String {
        val id = UUID.randomUUID().toString()
        update { list ->
            val cleared = if (isRouter) list.map { it.copy(isRouter = false) } else list
            cleared + Spot(id, name, x, y, isRouter, null)
        }
        return id
    }

    fun setMeasurement(id: String, m: Measurement) =
        update { list -> list.map { if (it.id == id) it.copy(measurement = m) else it } }

    fun setRouter(id: String) =
        update { list -> list.map { it.copy(isRouter = it.id == id) } }

    fun rename(id: String, name: String) =
        update { list -> list.map { if (it.id == id) it.copy(name = name) else it } }

    fun delete(id: String) = update { list -> list.filterNot { it.id == id } }

    fun clear() = update { emptyList() }

    @Synchronized
    private fun update(transform: (List<Spot>) -> List<Spot>) {
        val next = transform(_spots.value)
        _spots.value = next
        save(next)
    }

    private fun load(): List<Spot> = try {
        if (!file.exists()) emptyList() else {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { Spot.fromJson(arr.getJSONObject(it)) }
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(spots: List<Spot>) {
        val arr = JSONArray()
        spots.forEach { arr.put(it.toJson()) }
        val tmp = File(file.parentFile, "spots.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }
}
