package com.okamejiiya.watashirhythm.domain

import com.okamejiiya.watashirhythm.domain.BodyMath.GoalCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyMathTest {
    @Test fun bmi() {
        assertEquals(20.0, BodyMath.round1(BodyMath.bmi(51.2, 160.0)), 0.01)
    }

    @Test fun goalRules() {
        // 160 cm: BMI 18.5 = 47.36 kg, BMI 16 = 40.96 kg
        assertEquals(GoalCheck.OK, BodyMath.checkGoal(50.0, 160.0, 30, Mode.NORMAL))
        assertEquals(GoalCheck.NEEDS_CONSENT, BodyMath.checkGoal(45.0, 160.0, 30, Mode.NORMAL))
        assertEquals(GoalCheck.BLOCKED_FLOOR, BodyMath.checkGoal(40.0, 160.0, 30, Mode.NORMAL))
        assertEquals(GoalCheck.BLOCKED_MINOR, BodyMath.checkGoal(45.0, 160.0, 17, Mode.NORMAL))
        assertEquals(GoalCheck.BLOCKED_MODE, BodyMath.checkGoal(45.0, 160.0, 30, Mode.TTC))
        assertEquals(GoalCheck.BLOCKED_MODE, BodyMath.checkGoal(45.0, 160.0, 30, Mode.PREGNANT))
        assertEquals(GoalCheck.BLOCKED_MODE, BodyMath.checkGoal(45.0, 160.0, 30, Mode.POSTPARTUM))
        assertEquals(GoalCheck.NEED_HEIGHT, BodyMath.checkGoal(45.0, null, 30, Mode.NORMAL))
    }

    @Test fun consentExpiresAfter30Days() {
        val day = 24L * 60 * 60 * 1000
        assertFalse(BodyMath.consentExpired(0, 29 * day))
        assertTrue(BodyMath.consentExpired(0, 31 * day))
        assertTrue(BodyMath.consentExpired(null, 0))
    }

    @Test fun paceIsSlowerForLowGoal() {
        assertTrue(BodyMath.weeksToGoal(50.0, 46.0, true) > BodyMath.weeksToGoal(50.0, 46.0, false))
        assertEquals(0, BodyMath.weeksToGoal(50.0, 52.0, false))
    }

    @Test fun movingAverage() {
        val ma = BodyMath.movingAverage(listOf(1L to 50.0, 2L to 52.0, 10L to 49.0))
        assertEquals(51.0, ma[1].second, 1e-9)
        assertEquals(49.0, ma[2].second, 1e-9)
    }

    @Test fun dueDate() {
        assertEquals(280L, PregnancyMath.dueDate(0, 28.0))
        assertEquals(284L, PregnancyMath.dueDate(0, 32.0))
        assertEquals(10 to 3, PregnancyMath.weeksAndDays(280, 73))
    }
}
