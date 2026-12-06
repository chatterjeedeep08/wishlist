package com.saveup.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GoalTest {
    private fun goal(target: Long, vararg amounts: Long, deadline: LocalDate? = null, created: Long = 0, top: Boolean = false) = Goal(
        id = "g$created", name = "Phone", targetMinor = target, deadlineEpochDay = deadline?.toEpochDay(),
        createdAt = created, isTop = top,
        entries = amounts.mapIndexed { i, a -> Entry("e$i", a, "", i.toLong()) },
    )

    @Test fun progressAndRemaining() {
        val g = goal(10_000, 2_500, 1_500, -1_000)
        assertEquals(3_000, g.savedMinor)
        assertEquals(7_000, g.remainingMinor)
        assertEquals(0.3f, g.progress, 0.0001f)
    }

    @Test fun overSavingCapsProgress() {
        val g = goal(1_000, 1_500)
        assertEquals(1f, g.progress, 0f)
        assertEquals(0, g.remainingMinor)
        assertTrue(g.isReached)
    }

    @Test fun perWeekRoundsUp() {
        val today = LocalDate.of(2026, 1, 1)
        val g = goal(10_000, deadline = today.plusDays(21))
        assertEquals(3_334L, g.perWeekNeeded(today))
        assertNull(goal(10_000).perWeekNeeded(today))
    }

    @Test fun perMonthCountsCurrentMonth() {
        val today = LocalDate.of(2026, 1, 15)
        val g = goal(9_000, deadline = LocalDate.of(2026, 3, 10))
        assertEquals(3_000L, g.perMonthNeeded(today))
    }

    @Test fun topGoalFallsBackToOldest() {
        val data = SavingsData(listOf(goal(1, created = 5), goal(1, created = 2)))
        assertEquals("g2", data.topGoal?.id)
        val flagged = SavingsData(listOf(goal(1, created = 5, top = true), goal(1, created = 2)))
        assertEquals("g5", flagged.topGoal?.id)
        assertEquals(listOf("g5", "g2"), flagged.ordered.map { it.id })
    }
}
