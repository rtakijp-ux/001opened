package com.okamejiiya.kotsukotsu.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class GrowthTest {
    // 2026-11-30 is a Monday.
    private val mon = LocalDate.of(2026, 11, 30).toEpochDay()

    private fun habit(id: Long, done: List<Long>, created: Long = mon - 30) = Habit(
        id = id, name = "H$id", emoji = "✅", color = 0xFF000000, createdDay = created,
        entries = done.associateWith { Entry(1) },
    )

    @Test fun levelsAndStages() {
        assertEquals(1, GrowthRules.level(0))
        assertEquals(2, GrowthRules.level(8))
        assertEquals(10, GrowthRules.level(GrowthRules.MAX_POINTS))
        assertEquals(8, GrowthRules.toNext(0))
        assertNull(GrowthRules.toNext(GrowthRules.MAX_POINTS))
        assertEquals(0, GrowthRules.stage(Bond()))
        assertEquals(4, GrowthRules.stage(Bond(260, 260)))
    }

    @Test fun firstSettleGivesWelcomeGiftsOnly() {
        val s = AppState(habits = listOf(habit(1, emptyList())))
        val r = GrowthRules.settle(s, mon)
        assertEquals(3, r.growth.giftCount)
        assertEquals(mon - 1, r.growth.settledDay)
        assertFalse(r.decayed)
    }

    @Test fun completingTodayGivesOneGiftOnce() {
        val start = AppState(habits = listOf(habit(1, emptyList())), growth = Growth(settledDay = mon - 1))
        val done = start.copy(habits = listOf(habit(1, listOf(mon))))
        val r1 = GrowthRules.settle(done, mon)
        assertEquals(1, r1.newGifts.size)
        assertEquals(mon, r1.growth.awardedDay)
        val r2 = GrowthRules.settle(done.copy(growth = r1.growth), mon)
        assertTrue(r2.newGifts.isEmpty())
        // Next day: the already-awarded day is not rewarded again.
        val r3 = GrowthRules.settle(done.copy(growth = r1.growth), mon + 1)
        assertTrue(r3.newGifts.isEmpty())
    }

    @Test fun halfDayGivesASnack() {
        val s = AppState(habits = listOf(habit(1, listOf(mon - 1)), habit(2, emptyList())), growth = Growth(settledDay = mon - 2))
        val r = GrowthRules.settle(s, mon)
        assertEquals(1, r.newGifts.size)
        assertEquals(GiftRarity.COMMON, r.newGifts.single().rarity)
    }

    @Test fun idleDaysMakeBuddiesSadAndShrink() {
        val bonds = mapOf(Avatar.HINA to Bond(20, 20))
        val s = AppState(habits = listOf(habit(1, emptyList())), growth = Growth(bonds = bonds, settledDay = mon - 4))
        // mon-3, mon-2, mon-1 idle: grace on the first, then 2 decays.
        val r = GrowthRules.settle(s, mon)
        assertTrue(r.decayed)
        assertEquals(3, r.growth.idleDays)
        assertEquals(BuddyMood.SAD, GrowthRules.mood(r.growth))
        assertEquals(Bond(20 - 2 * GrowthRules.DECAY_SMART, 20 - 2 * GrowthRules.DECAY_HEART), r.growth.bonds[Avatar.HINA])
        // A check-in today cheers them up immediately.
        val back = s.copy(habits = listOf(habit(1, listOf(mon))), growth = r.growth)
        assertEquals(BuddyMood.HAPPY, GrowthRules.mood(GrowthRules.settle(back, mon).growth))
    }

    @Test fun restDaysDoNotCountAsIdle() {
        val h = habit(1, emptyList()).copy(days = setOf(1)) // Mondays only
        val s = AppState(habits = listOf(h), growth = Growth(settledDay = mon - 6))
        val r = GrowthRules.settle(s, mon)
        assertEquals(0, r.growth.idleDays)
        assertFalse(r.decayed)
    }

    @Test fun feedingGrowsAndUsesUpTheGift() {
        val g = Growth(inventory = mapOf(Gift.CAKE to 1))
        val fed = GrowthRules.feed(g, Avatar.KORO, Gift.CAKE, Random(1))
        assertNotNull(fed)
        assertEquals(Bond(1, 6, 1), fed!!.growth.bonds[Avatar.KORO]?.copy())
        assertEquals(0, fed.growth.giftCount)
        assertNull(GrowthRules.feed(fed.growth, Avatar.KORO, Gift.CAKE))
        assertNull(GrowthRules.feed(g, Avatar.NONE, Gift.CAKE))
    }

    @Test fun everyFifthGiftBringsAKeepsake() {
        var g = Growth(inventory = mapOf(Gift.RICE_BALL to 5))
        var last: GrowthRules.Fed? = null
        repeat(5) { last = GrowthRules.feed(g, Avatar.HINA, Gift.RICE_BALL, Random(it)); g = last!!.growth }
        assertNotNull(last!!.keepsake)
        assertTrue(g.keepsakes.isNotEmpty())
        assertTrue(g.keepsakes.values.all { it == Avatar.HINA })
    }

    @Test fun sadBuddyGrowsAtHalfSpeed() {
        val g = Growth(inventory = mapOf(Gift.CAKE to 1), idleDays = 3)
        assertEquals(3, GrowthRules.feed(g, Avatar.HINA, Gift.CAKE, Random(0))!!.growth.bonds[Avatar.HINA]!!.heart)
    }

    @Test fun minutesUnits() {
        assertTrue(Goal(GoalType.AMOUNT, 30, "min").isMinutes)
        assertTrue(Goal(GoalType.AMOUNT, 30, "分").isMinutes)
        assertTrue(Goal(GoalType.AMOUNT, 30, "Min.").isMinutes)
        assertFalse(Goal(GoalType.AMOUNT, 2000, "ml").isMinutes)
        assertFalse(Goal(GoalType.COUNT, 3, "min").isMinutes)
    }
}
