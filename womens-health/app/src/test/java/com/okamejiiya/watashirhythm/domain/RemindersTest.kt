package com.okamejiiya.watashirhythm.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemindersTest {
    private val periods = listOf(Period(0, 4), Period(28, 32), Period(56, 60))
    private fun st(r: ReminderSettings, mode: Mode = Mode.NORMAL, logs: Map<Long, DayLog> = emptyMap()) =
        AppState(Profile(onboarded = true, typicalCycle = 28, mode = mode, reminders = r), periods, logs)

    @Test fun nothingWhenOff() {
        val s = st(ReminderSettings(enabled = false, bbt = true))
        assertTrue(Reminders.next(s, CyclePredictor.predict(s, 70), 70, 0).isEmpty())
    }

    @Test fun periodSoonAndDay() {
        val s = st(ReminderSettings(enabled = true, pms = false, fertile = false))
        val p = CyclePredictor.predict(s, 70)
        val next = p.nextPeriod!!
        val first = Reminders.next(s, p, 70, 0)
        assertEquals(ReminderKind.PERIOD_SOON, first.single().kind)
        assertEquals(next - 2, first.single().day)
        assertTrue(Reminders.onDay(s, p, next).any { it.kind == ReminderKind.PERIOD_DAY })
    }

    @Test fun pillFollowUpOnlyWhenNotTaken() {
        val s = st(ReminderSettings(enabled = true, period = false, pms = false, fertile = false, pill = true, pillMinute = 21 * 60))
        val p = CyclePredictor.predict(s, 70)
        val dues = Reminders.next(s, p, 70, 21 * 60) // right after the first pill reminder
        assertEquals(ReminderKind.PILL_LATE, dues.single().kind)
        assertTrue(Reminders.stillNeeded(s, dues.single()))
        val taken = st(s.profile.reminders, logs = mapOf(70L to DayLog(70, pillTaken = true)))
        assertFalse(Reminders.stillNeeded(taken, dues.single()))
    }

    @Test fun noCycleRemindersWhilePregnant() {
        val s = st(ReminderSettings(enabled = true, bbt = true), mode = Mode.PREGNANT)
        val p = CyclePredictor.predict(s, 70)
        assertTrue((70L..120L).flatMap { Reminders.onDay(s, p, it) }.isEmpty())
    }

    @Test fun pregnancyTestAWeekAfterExpectedInTtc() {
        val s = st(ReminderSettings(enabled = true), mode = Mode.TTC)
        val p = CyclePredictor.predict(s, 70)
        assertTrue(Reminders.onDay(s, p, p.nextPeriod!! + 7).any { it.kind == ReminderKind.PREG_TEST })
    }
}
