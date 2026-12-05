package com.okamejiiya.watashirhythm.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodOpsTest {
    @Test fun startAndEnd() {
        var ps = PeriodOps.start(emptyList(), 10, 5, 10)
        assertEquals(listOf(Period(10, null)), ps)
        ps = PeriodOps.end(ps, 14, 5, 14)
        assertEquals(listOf(Period(10, 14)), ps)
    }

    @Test fun startRightAfterEndContinuesSamePeriod() {
        val ps = PeriodOps.start(listOf(Period(10, 12)), 14, 5, 14)
        assertEquals(listOf(Period(10, null)), ps)
    }

    @Test fun markingDaysMergesAndUnmarkingSplits() {
        var ps = PeriodOps.setDay(emptyList(), 10, true, 5, 30)
        ps = PeriodOps.setDay(ps, 11, true, 5, 30)
        ps = PeriodOps.setDay(ps, 13, true, 5, 30) // one-day gap is merged
        assertEquals(listOf(Period(10, 13)), ps)
        ps = PeriodOps.setDay(ps, 11, false, 5, 30)
        assertEquals(listOf(Period(10, 10), Period(12, 13)), ps)
        ps = PeriodOps.setDay(ps, 10, false, 5, 30)
        assertEquals(listOf(Period(12, 13)), ps)
    }

    @Test fun separatePeriodsStaySeparate() {
        val ps = PeriodOps.setDay(listOf(Period(0, 4)), 28, true, 5, 30)
        assertEquals(listOf(Period(0, 4), Period(28, 28)), ps)
    }
}
