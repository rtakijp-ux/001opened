package com.okamejiiya.kotsukotsu.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitOpsTest {
    private val day = 20_000L
    private val base = Habit(id = 1, name = "水", emoji = "💧", color = 0, createdDay = day - 5)

    @Test fun toggleOnAndOffKeepsNote() {
        val on = HabitOps.toggle(base, day)
        assertTrue(HabitMath.isDone(on, day))
        val noted = HabitOps.setNote(on, day, " よくできた ")
        assertEquals("よくできた", noted.entries[day]!!.note)
        val off = HabitOps.toggle(noted, day)
        assertFalse(HabitMath.isDone(off, day))
        assertEquals("よくできた", off.entries[day]!!.note)
    }

    @Test fun countTapIncrementsThenResets() {
        var h = base.copy(goal = Goal(GoalType.COUNT, 2))
        h = HabitOps.tap(h, day); assertEquals(1, HabitMath.value(h, day))
        h = HabitOps.tap(h, day); assertTrue(HabitMath.isDone(h, day))
        h = HabitOps.tap(h, day); assertNull(h.entries[day])
    }

    @Test fun backfillBeforeStartMovesStartDay() {
        val h = HabitOps.setValue(base, day - 10, 1)
        assertEquals(day - 10, h.createdDay)
    }

    @Test fun pauseAndResume() {
        val p = HabitOps.pause(base, day)
        assertTrue(p.isPausedNow)
        val r = HabitOps.resume(p, day + 3)
        assertFalse(r.isPausedNow)
        assertEquals(Pause(day, day + 2), r.pauses.single())
        // Resuming on the same day removes the pause.
        assertTrue(HabitOps.resume(HabitOps.pause(base, day), day).pauses.isEmpty())
    }

    @Test fun moveReorders() {
        val list = (1L..4L).map { base.copy(id = it) }
        assertEquals(listOf(2L, 3L, 1L, 4L), HabitOps.move(list, 0, 2).map { it.id })
        assertEquals(list, HabitOps.move(list, 0, 9))
    }

    @Test fun notesNewestFirst() {
        val h = HabitOps.setNote(HabitOps.setNote(base, day - 1, "a"), day, "b")
        assertEquals(listOf(day to "b", day - 1 to "a"), HabitOps.notes(h))
    }

    @Test fun freeLimit() {
        val five = AppState(habits = (1L..5L).map { base.copy(id = it) })
        assertFalse(five.canAddHabit(debugBuild = false))
        assertTrue(five.copy(premium = true).canAddHabit(false))
        assertFalse(five.copy(devPremium = true).canAddHabit(false))
        assertTrue(five.copy(devPremium = true).canAddHabit(true))
    }
}
