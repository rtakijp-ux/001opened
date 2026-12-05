package com.okamejiiya.kotsukotsu.data

import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.Avatar
import com.okamejiiya.kotsukotsu.domain.DarkMode
import com.okamejiiya.kotsukotsu.domain.PraiseStyle
import com.okamejiiya.kotsukotsu.domain.ThemeColor
import com.okamejiiya.kotsukotsu.domain.Entry
import com.okamejiiya.kotsukotsu.domain.Goal
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.Habit
import com.okamejiiya.kotsukotsu.domain.Pause
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class StateCodecTest {
    private val state = AppState(
        habits = listOf(
            Habit(
                id = 3, name = "読書", emoji = "📖", color = 0xFF3A7BD5, days = setOf(1, 3, 5),
                doTimes = listOf(7 * 60, 19 * 60 + 30), nudgeMinutes = 1260,
                createdDay = 20_000, goal = Goal(GoalType.AMOUNT, 30, "分"),
                entries = mapOf(20_001L to Entry(30, "楽しかった", 6 * 60 + 45), 20_002L to Entry(10)),
                pauses = listOf(Pause(20_003, 20_004), Pause(20_010, null)),
            ),
        ),
        premium = true, devPremium = true, dayStartHour = 3, askReminderAfterAdd = false,
        praiseOn = false, confettiOn = false, praiseStyle = PraiseStyle.POET, avatar = Avatar.MOCHI,
        theme = ThemeColor.OCEAN, darkMode = DarkMode.DARK, streakShield = true, coachGoal = "Read 20 books",
    )

    @Test fun roundTrip() = assertEquals(state, StateCodec.decode(StateCodec.encode(state)))

    @Test fun backupLeavesOutPurchaseFlags() {
        val back = StateCodec.decode(StateCodec.encode(state, forBackup = true))
        assertFalse(back.premium)
        assertFalse(back.devPremium)
        assertEquals(state.habits, back.habits)
        assertEquals(3, back.dayStartHour)
    }

    @Test(expected = StateCodec.NotOurFileException::class)
    fun rejectsOtherApps() {
        StateCodec.decode("""{"app":"other","habits":[]}""")
    }

    @Test fun readsVersion1Files() {
        val v1 = """{"app":"kotsukotsu","v":1,"premium":false,"habits":[
            {"id":1,"name":"運動する","emoji":"💪","color":-13421773,"days":[1,2,3,4,5],"reminderMinutes":null,
             "createdDay":19990,"done":[19991,19992]}]}"""
        val s = StateCodec.decode(v1)
        val h = s.habits.single()
        assertEquals(setOf(19991L, 19992L), h.entries.keys)
        assertEquals(GoalType.CHECK, h.goal.type)
        assertEquals(19990L, h.createdDay)
        assertEquals(null, h.nudgeMinutes)
        assertEquals(emptyList<Int>(), h.doTimes)
        assertEquals(0xFF333333L, h.color)
    }

    @Test fun migratesOldReminderToForgotReminder() {
        val v2 = """{"app":"kotsukotsu","v":2,"habits":[{"id":1,"name":"Read","reminder":1290,"created":100}]}"""
        val h = StateCodec.decode(v2).habits.single()
        assertEquals(1290, h.nudgeMinutes)
        assertEquals(emptyList<Int>(), h.doTimes)
    }

    @Test fun unknownEnumsFallBack() {
        val s = StateCodec.decode("""{"app":"kotsukotsu","v":3,"praiseStyle":"NOPE","avatar":"X","theme":"Y","habits":[]}""")
        assertEquals(PraiseStyle.GENTLE, s.praiseStyle)
        assertEquals(Avatar.HINA, s.avatar)
        assertEquals(ThemeColor.MATCHA, s.theme)
    }

    @Test fun doTimesAreCleanedUp() {
        val json = """{"app":"kotsukotsu","v":3,"habits":[{"id":1,"name":"Read","doTimes":[600,600,-5,2000,60,120,180,240,300,360],"created":1}]}"""
        assertEquals(listOf(60, 120, 180, 240, 300, 360), StateCodec.decode(json).habits.single().doTimes)
    }

    @Test fun allAvatarsRoundTripAndEffectiveFallback() {
        assertEquals(10, Avatar.entries.size) // NONE + 9 distinct characters
        for (a in Avatar.entries) {
            val encoded = StateCodec.encode(AppState(avatar = a))
            assertEquals(a, StateCodec.decode(encoded).avatar)
            val effFree = AppState(avatar = a, premium = false).effective(debugBuild = false)
            assertEquals(if (a.premium) Avatar.HINA else a, effFree.avatar)
        }
    }

    @Test fun growthRoundTrip() {
        val g = com.okamejiiya.kotsukotsu.domain.Growth(
            inventory = mapOf(com.okamejiiya.kotsukotsu.domain.Gift.CAKE to 2),
            bonds = mapOf(Avatar.KORO to com.okamejiiya.kotsukotsu.domain.Bond(12, 30, 7)),
            keepsakes = mapOf(com.okamejiiya.kotsukotsu.domain.Keepsake.CLOVER to Avatar.KORO),
            discovered = setOf(com.okamejiiya.kotsukotsu.domain.Gift.CAKE),
            settledDay = 20_100, awardedDay = 20_099, idleDays = 2,
        )
        val s = AppState(growth = g)
        assertEquals(g, StateCodec.decode(StateCodec.encode(s)).growth)
        assertEquals(g, StateCodec.decode(StateCodec.encode(s, forBackup = true)).growth)
    }
}
