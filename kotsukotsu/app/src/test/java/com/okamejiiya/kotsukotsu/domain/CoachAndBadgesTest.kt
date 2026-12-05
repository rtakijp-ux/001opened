package com.okamejiiya.kotsukotsu.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CoachAndBadgesTest {
    // 2026-11-30 is a Monday.
    private val mon = LocalDate.of(2026, 11, 30).toEpochDay()

    private fun habit(id: Long, done: List<Long>, created: Long = mon - 60) = Habit(
        id = id, name = "Habit $id", emoji = "✅", color = 0xFF000000, createdDay = created,
        entries = done.associateWith { Entry(1, "", 6 * 60) },
    )

    @Test fun emptyStateAsksForFirstHabit() {
        assertEquals(listOf<Insight>(Insight.NothingYet(0)), Coach.insights(AppState(), mon))
    }

    @Test fun reportsTodayAndRecords() {
        val h = habit(1, (mon - 10..mon - 1).toList(), created = mon - 10)
        val ins = Coach.insights(AppState(habits = listOf(h)), mon)
        assertTrue(ins.any { it is Insight.NewRecord && it.current == 10 })
        assertTrue(ins.any { it is Insight.TodayLeft && it.left == 1 && it.total == 1 })
        assertTrue(ins.size <= 5)
        assertEquals(ins.sortedByDescending { it.priority }, ins)
    }

    @Test fun lowRateSuggestsSmallerGoal() {
        val h = habit(1, listOf(mon - 20, mon - 10), created = mon - 40)
        assertTrue(Coach.insights(AppState(habits = listOf(h)), mon).any { it is Insight.TooHard })
    }

    @Test fun promptContainsFactsAndLanguage() {
        val h = habit(1, (mon - 5..mon - 1).toList())
        val p = Coach.prompt(AppState(habits = listOf(h), coachGoal = "Run a marathon"), mon, "German", "gentle", "How?")
        assertTrue(p.contains("German"))
        assertTrue(p.contains("Habit 1"))
        assertTrue(p.contains("Run a marathon"))
        assertTrue(p.contains("How?"))
    }

    @Test fun badges() {
        assertTrue(Badges.earned(AppState(), mon).isEmpty())
        val h = habit(1, (mon - 13..mon - 1).toList(), created = mon - 13)
        val earned = Badges.earned(AppState(habits = listOf(h)), mon)
        assertTrue(Badge.FIRST_CHECK in earned)
        assertTrue(Badge.STREAK_7 in earned)
        assertFalse(Badge.STREAK_21 in earned)
        assertTrue(Badge.EARLY_BIRD in earned) // 13 check-ins at 6:00
        assertTrue(Badge.PERFECT_WEEK in earned) // last week Mon–Sun all done
    }
}
