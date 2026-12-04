package com.okamejiiya.kotsukotsu.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class HabitMathTest {
    // 2026-11-30 is a Monday.
    private val mon = LocalDate.of(2026, 11, 30).toEpochDay()

    private fun habit(
        days: Set<Int> = ALL_DAYS,
        done: List<Long> = emptyList(),
        created: Long = mon - 28,
        goal: Goal = Goal(),
        pauses: List<Pause> = emptyList(),
        reminder: Int? = null,
        doTimes: List<Int> = emptyList(),
    ) = Habit(
        id = 1, name = "読書", emoji = "📖", color = 0xFF000000, days = days, nudgeMinutes = reminder, doTimes = doTimes,
        createdDay = created, goal = goal, entries = done.associateWith { Entry(goal.dailyTarget) }, pauses = pauses,
    )

    @Test fun mondayIsIsoOne() = assertEquals(1, HabitMath.dayOfWeek(mon))

    @Test fun streakCountsFromYesterdayWhenTodayNotDone() {
        val h = habit(done = listOf(mon - 3, mon - 2, mon - 1))
        assertEquals(3, HabitMath.currentStreak(h, mon))
        assertEquals(4, HabitMath.currentStreak(h.copy(entries = h.entries + (mon to Entry(1))), mon))
    }

    @Test fun missedScheduledDayBreaksStreak() {
        val h = habit(done = listOf(mon - 4, mon - 2, mon - 1))
        assertEquals(2, HabitMath.currentStreak(h, mon))
    }

    @Test fun restDaysDoNotBreakAndBonusAdds() {
        // Weekdays only. Fri(mon-3) done, weekend skipped, Mon done → 2. Doing Sunday as bonus → 3.
        val h = habit(days = WEEKDAYS, done = listOf(mon - 3, mon))
        assertEquals(2, HabitMath.currentStreak(h, mon))
        val bonus = h.copy(entries = h.entries + (mon - 1 to Entry(1)))
        assertEquals(3, HabitMath.currentStreak(bonus, mon))
    }

    @Test fun pausedDaysDoNotBreakStreak() {
        val h = habit(done = listOf(mon - 6, mon - 1), pauses = listOf(Pause(mon - 5, mon - 2)))
        assertEquals(2, HabitMath.currentStreak(h, mon))
        assertFalse(HabitMath.isScheduled(h, mon - 3))
    }

    @Test fun longestStreakIgnoresTodayNotDone() {
        val h = habit(done = listOf(mon - 10, mon - 9, mon - 8, mon - 5, mon - 4, mon - 3, mon - 2, mon - 1))
        assertEquals(5, HabitMath.longestStreak(h, mon))
    }

    @Test fun rate30CountsScheduledDaysAndTodayOnlyWhenDone() {
        val h = habit(created = mon - 9, done = listOf(mon - 9, mon - 8, mon - 7, mon - 6, mon - 5))
        // 9 past scheduled days (mon-9..mon-1), today not done → excluded. 5/9 = 55%.
        assertEquals(55, HabitMath.rate30(h, mon))
        val doneToday = h.copy(entries = h.entries + (mon to Entry(1)))
        assertEquals(60, HabitMath.rate30(doneToday, mon))
    }

    @Test fun rate30NullWithoutScheduledDays() {
        assertNull(HabitMath.rate30(habit(created = mon), mon))
    }

    @Test fun countGoalNeedsTarget() {
        val h = habit(goal = Goal(GoalType.COUNT, 2)).copy(entries = mapOf(mon to Entry(1)))
        assertFalse(HabitMath.isDone(h, mon))
        assertTrue(HabitMath.isDone(h.copy(entries = mapOf(mon to Entry(2))), mon))
    }

    @Test fun weeklyGoalStreakInWeeks() {
        val g = Goal(GoalType.WEEKLY, 3)
        // Two previous weeks each with 3 days, current week 1 day so far.
        val done = listOf(mon - 14, mon - 12, mon - 10, mon - 7, mon - 6, mon - 5, mon)
        val h = habit(goal = g, done = done, created = mon - 14)
        assertEquals(2, HabitMath.currentStreak(h, mon))
        assertTrue(HabitMath.isPlannedToday(h, mon))
        // Week met → streak 3 and further days are no longer "planned" unless done.
        val met = h.copy(entries = h.entries + listOf(mon + 1, mon + 2).associateWith { Entry(1) })
        assertEquals(3, HabitMath.currentStreak(met, mon + 2))
        assertFalse(HabitMath.isPlannedToday(met, mon + 3))
    }

    @Test fun dayProgressCountsOnlyExistingPlannedHabits() {
        val a = habit(done = listOf(mon))
        val b = habit(days = WEEKEND).copy(id = 2)
        val c = habit(created = mon + 1).copy(id = 3)
        assertEquals(1 to 1, HabitMath.dayProgress(listOf(a, b, c), mon))
    }

    @Test fun logicalDayRespectsDayStart() {
        val late = LocalDateTime.of(2026, 12, 1, 1, 30)
        assertEquals(mon + 1, HabitMath.logicalDay(late, 0))
        assertEquals(mon, HabitMath.logicalDay(late, 2))
        assertEquals(mon + 1, HabitMath.logicalDay(LocalDateTime.of(2026, 12, 1, 2, 0), 2))
    }

    @Test fun nextReminderSkipsUnscheduledDays() {
        // Weekdays only, 21:00. Friday 22:00 → next is Monday 21:00.
        val h = habit(days = WEEKDAYS, reminder = 21 * 60)
        val friNight = LocalDate.ofEpochDay(mon - 3).atTime(22, 0)
        assertEquals(LocalDate.ofEpochDay(mon).atTime(21, 0), HabitMath.nextReminder(h, friNight, 0))
        val monMorning = LocalDate.ofEpochDay(mon).atTime(8, 0)
        assertEquals(LocalDate.ofEpochDay(mon).atTime(21, 0), HabitMath.nextReminder(h, monMorning, 0))
        assertNull(HabitMath.nextReminder(h.copy(nudgeMinutes = null), monMorning, 0))
    }

    @Test fun nextReminderSkipsPausedHabit() {
        val h = habit(reminder = 9 * 60, pauses = listOf(Pause(mon, null)))
        assertNull(HabitMath.nextReminder(h, LocalDate.ofEpochDay(mon).atTime(8, 0), 0))
    }

    @Test fun shouldNotifyOnlyWhenNotDone() {
        val now = LocalDate.ofEpochDay(mon).atTime(21, 0)
        assertTrue(HabitMath.shouldNotify(habit(reminder = 21 * 60), now, 0))
        assertFalse(HabitMath.shouldNotify(habit(reminder = 21 * 60, done = listOf(mon)), now, 0))
    }

    @Test fun nextEventMixesDoTimesAndNudge() {
        val h = habit(reminder = 21 * 60, doTimes = listOf(18 * 60, 7 * 60))
        val morning = LocalDate.ofEpochDay(mon).atTime(6, 0)
        assertEquals(HabitMath.NotifyEvent(LocalDate.ofEpochDay(mon).atTime(7, 0), HabitMath.NotifyKind.DO), HabitMath.nextEvent(h, morning, 0))
        val evening = LocalDate.ofEpochDay(mon).atTime(19, 0)
        assertEquals(HabitMath.NotifyEvent(LocalDate.ofEpochDay(mon).atTime(21, 0), HabitMath.NotifyKind.NUDGE), HabitMath.nextEvent(h, evening, 0))
        val night = LocalDate.ofEpochDay(mon).atTime(22, 0)
        assertEquals(LocalDate.ofEpochDay(mon + 1).atTime(7, 0), HabitMath.nextEvent(h, night, 0)!!.at)
    }

    @Test fun sameMinutePrefersNudge() {
        val h = habit(reminder = 20 * 60, doTimes = listOf(20 * 60))
        assertEquals(HabitMath.NotifyKind.NUDGE, HabitMath.nextEvent(h, LocalDate.ofEpochDay(mon).atTime(8, 0), 0)!!.kind)
    }

    @Test fun shieldForgivesOneMissPerWeek() {
        // Mon(mon-7)…Sun(mon-1): missed Wednesday only.
        val done = (mon - 7..mon - 1).filter { it != mon - 5 }
        val h = habit(done = done, created = mon - 7)
        assertEquals(4, HabitMath.currentStreak(h, mon))
        assertEquals(6, HabitMath.currentStreak(h, mon, shield = true))
        assertEquals(6, HabitMath.longestStreak(h, mon, shield = true))
        // Two misses in the same week (Wed, Fri): Fri is forgiven, Wed breaks it → Sun, Sat, Thu.
        val two = habit(done = done.filter { it != mon - 3 }, created = mon - 7)
        assertEquals(3, HabitMath.currentStreak(two, mon, shield = true))
    }

    @Test fun heatmapShape() {
        val cells = HabitMath.heatmap(listOf(habit(done = listOf(mon))), mon + 2, 15)
        assertEquals(15, cells.size)
        assertTrue(cells.all { it.size == 7 })
        assertEquals(1f, cells.last()[0]!!, 0.001f)
        assertNull(cells.last()[3]) // future
    }
}
