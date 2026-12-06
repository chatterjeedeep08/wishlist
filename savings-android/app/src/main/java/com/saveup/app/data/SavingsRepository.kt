package com.saveup.app.data

import android.content.Context
import com.saveup.app.widget.TopGoalWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Stores everything in a single JSON file in app-private storage. The data set is a
 * handful of goals, so reading and rewriting the whole file is cheap.
 */
class SavingsRepository private constructor(private val appContext: Context) {

    private val file = File(appContext.filesDir, "savings.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private val _data = MutableStateFlow(SavingsData())
    val data: StateFlow<SavingsData> = _data.asStateFlow()
    @Volatile private var loaded = false

    suspend fun load(): SavingsData = mutex.withLock { ensureLoaded() }

    private suspend fun ensureLoaded(): SavingsData {
        if (!loaded) {
            _data.value = withContext(Dispatchers.IO) {
                if (file.exists()) runCatching { json.decodeFromString<SavingsData>(file.readText()) }
                    .getOrDefault(SavingsData())
                else SavingsData()
            }
            loaded = true
        }
        return _data.value
    }

    private suspend fun update(transform: (SavingsData) -> SavingsData) {
        mutex.withLock {
            val next = normalize(transform(ensureLoaded()))
            withContext(Dispatchers.IO) {
                val tmp = File(file.parentFile, "savings.json.tmp")
                tmp.writeText(json.encodeToString(SavingsData.serializer(), next))
                tmp.renameTo(file)
            }
            _data.value = next
        }
        TopGoalWidget.refresh(appContext)
    }

    /** Exactly one goal carries the top flag whenever any goals exist. */
    private fun normalize(d: SavingsData): SavingsData {
        val topId = d.topGoal?.id
        return d.copy(goals = d.goals.map { it.copy(isTop = it.id == topId) })
    }

    suspend fun addGoal(name: String, targetMinor: Long, deadlineEpochDay: Long?, makeTop: Boolean) = update { d ->
        val goal = Goal(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            targetMinor = targetMinor,
            deadlineEpochDay = deadlineEpochDay,
            createdAt = System.currentTimeMillis(),
            isTop = makeTop || d.goals.isEmpty(),
        )
        val others = if (goal.isTop) d.goals.map { it.copy(isTop = false) } else d.goals
        d.copy(goals = others + goal)
    }

    suspend fun editGoal(id: String, name: String, targetMinor: Long, deadlineEpochDay: Long?) = update { d ->
        d.copy(goals = d.goals.map {
            if (it.id == id) it.copy(name = name.trim(), targetMinor = targetMinor, deadlineEpochDay = deadlineEpochDay) else it
        })
    }

    suspend fun deleteGoal(id: String) = update { d -> d.copy(goals = d.goals.filter { it.id != id }) }

    suspend fun makeTop(id: String) = update { d -> d.copy(goals = d.goals.map { it.copy(isTop = it.id == id) }) }

    /** [amountMinor] is positive for a deposit, negative for a withdrawal. */
    suspend fun addEntry(goalId: String, amountMinor: Long, note: String) = update { d ->
        val entry = Entry(UUID.randomUUID().toString(), amountMinor, note.trim(), System.currentTimeMillis())
        d.copy(goals = d.goals.map { if (it.id == goalId) it.copy(entries = it.entries + entry) else it })
    }

    suspend fun deleteEntry(goalId: String, entryId: String) = update { d ->
        d.copy(goals = d.goals.map {
            if (it.id == goalId) it.copy(entries = it.entries.filter { e -> e.id != entryId }) else it
        })
    }

    companion object {
        @Volatile private var instance: SavingsRepository? = null
        fun get(context: Context): SavingsRepository =
            instance ?: synchronized(this) {
                instance ?: SavingsRepository(context.applicationContext).also { instance = it }
            }
    }
}
