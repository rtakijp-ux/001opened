package com.okamejiiya.watashirhythm.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RewardsTest {
    private fun logged(vararg days: Long) = days.associateWith { DayLog(it, mood = 3) }
    private fun state(logs: Map<Long, DayLog>, periods: List<Period> = emptyList(), spends: List<Spend> = emptyList()) =
        AppState(Profile(onboarded = true, startedOn = 0, spends = spends), periods, logs)

    @Test fun startsWithThreeTicketsAndNoCoins() {
        val r = Rewards.compute(state(emptyMap()), 0)
        assertEquals(3, r.tickets); assertEquals(0, r.bronze); assertEquals(0, r.streak); assertFalse(r.recordedToday)
    }

    @Test fun sevenDaysGiveGoldAndATicket() {
        val r = Rewards.compute(state(logged(*(0L..6L).toList().toLongArray())), 6)
        assertEquals(7, r.bronze); assertEquals(1, r.gold); assertEquals(4, r.tickets); assertEquals(7, r.streak)
    }

    @Test fun silverNeedsThreeKinds() {
        val logs = mapOf(0L to DayLog(0, bbtC = 36.5, weightKg = 50.0, mood = 3))
        assertEquals(1, Rewards.compute(state(logs), 0).silver)
        assertEquals(0, Rewards.compute(state(logged(0)), 0).silver)
    }

    @Test fun missedDayUsesATicketAndKeepsStreak() {
        val r = Rewards.compute(state(logged(0, 1, 3)), 3)
        assertEquals(3, r.streak)
        assertEquals(2, r.tickets)
        assertTrue(r.log.any { it.event == RewardEvent.REST_USED && it.day == 2L })
    }

    @Test fun threeMissedDaysResetTheStreakAndWelcomeBack() {
        val r = Rewards.compute(state(logged(0, 1, 5)), 5)
        assertEquals(1, r.streak)
        assertTrue(r.log.any { it.event == RewardEvent.STREAK_RESET })
        assertTrue(r.log.any { it.event == RewardEvent.WELCOME_BACK })
        assertEquals(2, r.bestStreak)
    }

    @Test fun periodDaysAreCareDaysWithoutTickets() {
        // Period 2..5 recorded only by its start and end: days 3 and 4 have no log but must not cost anything.
        val r = Rewards.compute(state(logged(0, 1, 6), listOf(Period(2, 5))), 6)
        assertEquals(3, r.tickets)
        assertEquals(5, r.streak) // 0,1,2(start),5(end),6
    }

    @Test fun atMostTwoRestsPerWeekAndTenTickets() {
        // Week of epoch day 4 (Mon) .. 10 (Sun): log Mon, miss Tue, log Wed, miss Thu, log Fri, miss Sat → third rest not allowed.
        val r = Rewards.compute(state(logged(4, 6, 8, 10)).let { it.copy(profile = it.profile.copy(startedOn = 4)) }, 10)
        assertEquals(1, r.log.count { it.event == RewardEvent.STREAK_RESET })
        assertEquals(1, r.tickets)
        val long = Rewards.compute(state(logged(*(0L..400L).toList().toLongArray())), 400)
        assertEquals(Rewards.MAX_TICKETS, long.tickets)
        assertTrue(long.log.any { it.event == RewardEvent.TICKET_FULL })
    }

    @Test fun spendingFeedsTheCharacter() {
        val days = (0L..9L).toList().toLongArray()
        val r = Rewards.compute(state(logged(*days), spends = listOf(Spend(9, SpendKind.SNACK, "ren"), Spend(9, SpendKind.TICKET_FOOD, "ren"))), 9)
        assertEquals(5, r.bronze)
        assertEquals(4 - 2, r.tickets)
        assertEquals(3, r.affinity["ren"])
        // Unaffordable spends are ignored.
        val poor = Rewards.compute(state(logged(0), spends = listOf(Spend(0, SpendKind.PRESENT, "ren"))), 0)
        assertEquals(null, poor.affinity["ren"])
    }

    @Test fun levels() {
        assertEquals(1 to 0, Rewards.level(0))
        assertEquals(2 to 1, Rewards.level(16))
        assertEquals(10 to Rewards.POINTS_PER_LEVEL, Rewards.level(10_000))
    }
}
