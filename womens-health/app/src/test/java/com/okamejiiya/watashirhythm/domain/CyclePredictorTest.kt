package com.okamejiiya.watashirhythm.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CyclePredictorTest {
    private fun state(starts: List<Long>, typical: Int? = null, logs: Map<Long, DayLog> = emptyMap()) =
        AppState(Profile(onboarded = true, typicalCycle = typical), starts.map { Period(it, it + 4) }, logs)

    @Test fun noDataGivesNoPrediction() {
        val p = CyclePredictor.predict(AppState(), 100)
        assertNull(p.nextPeriod)
    }

    @Test fun firstPeriodUsesStatedCycleWithWideRange() {
        val p = CyclePredictor.predict(state(listOf(100), typical = 30), 105)
        assertEquals(130L, p.nextPeriod)
        assertEquals(5, p.range)
        assertEquals(6, p.cycleDay)
    }

    @Test fun learnsFromRegularCycles() {
        // Six 32-day cycles; the stated 28 days should lose most of its weight.
        val starts = (0..6).map { 1000L + it * 32 }
        val p = CyclePredictor.predict(state(starts, typical = 28), starts.last() + 3)
        val next = p.nextPeriod!! - starts.last()
        assertTrue("next=$next", next in 31..32)
        assertEquals(2, p.range) // perfectly regular → narrowest range
        assertEquals(6, p.cyclesUsed)
    }

    @Test fun outlierCycleIsIgnored() {
        val starts = listOf(0L, 28, 56, 84, 154, 182) // 70-day gap (missed record) between 84 and 154
        val p = CyclePredictor.predict(state(starts), 185)
        assertTrue(p.history.any { it.length == 70 })
        assertTrue(p.meanCycle < 32)
    }

    @Test fun fertileWindowEndsDayAfterOvulationAndCoversFiveDaysBefore() {
        val starts = (0..6).map { it * 28L }
        val p = CyclePredictor.predict(state(starts), starts.last() + 2)
        val ov = p.ovulation!!
        assertEquals(p.nextPeriod!! - 12, ov) // luteal 12.4 → 12
        assertTrue(p.fertileStart!! <= ov - 5)
        assertTrue(p.fertileEnd!! >= ov + 1)
    }

    private fun bbtCycle(start: Long, ovDay: Long, len: Int): Map<Long, DayLog> =
        (0 until len).associate { i ->
            val d = start + i
            d to DayLog(d, bbtC = if (d <= ovDay) 36.3 + (i % 2) * 0.05 else 36.75)
        }

    @Test fun bbtThreeOverSixDetectsOvulation() {
        val logs = bbtCycle(0, 14, 28)
        assertEquals(14L, CyclePredictor.detectOvulationByBbt(logs, 0, 28))
    }

    @Test fun disturbedReadingsAreIgnored() {
        val logs = bbtCycle(0, 14, 28).toMutableMap()
        // A fever spike on day 8 alone must not count as the shift.
        logs[8] = DayLog(8, bbtC = 37.5, bbtDisturbed = true)
        assertEquals(14L, CyclePredictor.detectOvulationByBbt(logs, 0, 28))
    }

    @Test fun learnsOwnLutealPhaseAndNarrowsRangeAfterConfirmedOvulation() {
        // Three cycles of 30 days with ovulation on day 19 (0-based 18) → luteal 12 days... use 10-day luteal.
        val logs = mutableMapOf<Long, DayLog>()
        val starts = listOf(0L, 30, 60, 90)
        for (s in starts.dropLast(1)) logs += bbtCycle(s, s + 19, 30)
        // Current cycle: ovulation on day 90+15 shown by BBT, observed until day 90+22.
        logs += bbtCycle(90, 105, 23)
        val p = CyclePredictor.predict(state(starts, logs = logs), 112)
        assertTrue(p.ovulationConfirmed)
        assertEquals(105L, p.ovulation)
        assertEquals(3, p.lutealLearned)
        // luteal learned ≈ (12.4 + 10.5*... ) → between 10 and 12
        val next = p.nextPeriod!! - 105
        assertTrue("next=$next", next in 10..12)
        assertEquals(2, p.range)
        assertEquals(105L + 1, p.fertileEnd)
    }

    @Test fun lhPositiveConfirmsOvulationNextDay() {
        val logs = mapOf(14L to DayLog(14, lh = LhResult.POSITIVE))
        val p = CyclePredictor.predict(state(listOf(0L), logs = logs), 16)
        assertTrue(p.ovulationConfirmed)
        assertEquals(15L, p.ovulation)
    }

    @Test fun noticesForLongCyclesAndNoPeriod() {
        val starts = listOf(0L, 45, 90, 135)
        val p = CyclePredictor.predict(state(starts), 140)
        assertTrue(CyclePredictor.Notice.LONG_CYCLES in p.notices)
        val q = CyclePredictor.predict(state(listOf(0L)), 95)
        assertTrue(CyclePredictor.Notice.NO_PERIOD_90 in q.notices)
        val pregnant = AppState(Profile(mode = Mode.PREGNANT), listOf(Period(0, 4)))
        assertFalse(CyclePredictor.Notice.NO_PERIOD_90 in CyclePredictor.predict(pregnant, 95).notices)
    }

    @Test fun irregularNoticeUsesAgeLimit() {
        val starts = listOf(0L, 25, 58, 84, 117) // lengths 25, 33, 26, 33 → spread 8 days
        assertFalse(CyclePredictor.Notice.IRREGULAR in CyclePredictor.predict(state(starts), 120, age = 22).notices)
        assertTrue(CyclePredictor.Notice.IRREGULAR in CyclePredictor.predict(state(starts), 120, age = 30).notices)
    }

    @Test fun lastErrorReportsHowEarlyThePeriodCame() {
        val starts = (0..4).map { it * 30L } + 146 // expected 150, came at 146
        assertEquals(-4, CyclePredictor.lastError(state(starts)))
    }

    @Test fun fixedCycleIsUsedAsIsAndChangeIsOnlyProposed() {
        val starts = (0..4).map { it * 33L } // she actually runs 33-day cycles
        val base = state(starts)
        val fixedState = base.copy(profile = base.profile.copy(fixedCycle = 28))
        val p = CyclePredictor.predict(fixedState, starts.last() + 3)
        assertTrue(p.fixed)
        assertEquals(starts.last() + 28, p.nextPeriod)
        assertEquals(33, CyclePredictor.fixedCycleSuggestion(fixedState.profile, p))
        // Declined proposals are not shown again
        val declined = fixedState.profile.copy(declinedSuggestion = 33)
        assertNull(CyclePredictor.fixedCycleSuggestion(declined, p))
        // No proposal when close to the fixed value or without a fixed value
        val close = fixedState.profile.copy(fixedCycle = 32)
        assertNull(CyclePredictor.fixedCycleSuggestion(close, CyclePredictor.predict(fixedState.copy(profile = close), starts.last() + 3)))
        assertNull(CyclePredictor.fixedCycleSuggestion(base.profile, CyclePredictor.predict(base, starts.last() + 3)))
    }

    @Test fun noProposalBeforeThreeCycles() {
        val s = state(listOf(0L, 35, 70)).let { it.copy(profile = it.profile.copy(fixedCycle = 28)) }
        assertNull(CyclePredictor.fixedCycleSuggestion(s.profile, CyclePredictor.predict(s, 72)))
    }
}
