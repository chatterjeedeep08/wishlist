package com.saveup.app.data

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/** One deposit (positive) or withdrawal (negative), in minor units (paise/cents). */
@Serializable
data class Entry(
    val id: String,
    val amountMinor: Long,
    val note: String = "",
    val timestamp: Long,
)

@Serializable
data class Goal(
    val id: String,
    val name: String,
    val targetMinor: Long,
    /** Optional "buy by" date as epoch day. */
    val deadlineEpochDay: Long? = null,
    val createdAt: Long,
    val isTop: Boolean = false,
    val entries: List<Entry> = emptyList(),
) {
    val savedMinor: Long get() = entries.sumOf { it.amountMinor }.coerceAtLeast(0)
    val remainingMinor: Long get() = (targetMinor - savedMinor).coerceAtLeast(0)
    val progress: Float
        get() = if (targetMinor <= 0) 1f else (savedMinor.toFloat() / targetMinor).coerceIn(0f, 1f)
    val isReached: Boolean get() = savedMinor >= targetMinor

    val deadline: LocalDate? get() = deadlineEpochDay?.let(LocalDate::ofEpochDay)

    /** How much has to go in per week to hit the deadline; null without a deadline. */
    fun perWeekNeeded(today: LocalDate = LocalDate.now()): Long? {
        val d = deadline ?: return null
        if (isReached) return 0
        val days = ChronoUnit.DAYS.between(today, d)
        if (days <= 0) return remainingMinor
        val weeks = ceil(days / 7.0).coerceAtLeast(1.0)
        return ceil(remainingMinor / weeks).toLong()
    }

    /** Same as [perWeekNeeded] but per calendar month. */
    fun perMonthNeeded(today: LocalDate = LocalDate.now()): Long? {
        val d = deadline ?: return null
        if (isReached) return 0
        val months = ChronoUnit.MONTHS.between(today.withDayOfMonth(1), d.withDayOfMonth(1)) + 1
        if (d.isBefore(today) || months <= 0) return remainingMinor
        return ceil(remainingMinor / months.toDouble()).toLong()
    }
}

@Serializable
data class SavingsData(val goals: List<Goal> = emptyList()) {
    /** The goal flagged as top, falling back to the oldest one. */
    val topGoal: Goal? get() = goals.firstOrNull { it.isTop } ?: goals.minByOrNull { it.createdAt }

    /** Top goal first, then the rest in the order they were added. */
    val ordered: List<Goal>
        get() {
            val top = topGoal
            return listOfNotNull(top) + goals.filter { it.id != top?.id }.sortedBy { it.createdAt }
        }
}
