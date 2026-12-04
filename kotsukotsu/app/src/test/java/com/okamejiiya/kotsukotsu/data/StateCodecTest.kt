package com.okamejiiya.kotsukotsu.data

import com.okamejiiya.kotsukotsu.domain.AppState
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
                id = 3, name = "読書", emoji = "📖", color = 0xFF3A7BD5, days = setOf(1, 3, 5), reminderMinutes = 1260,
                createdDay = 20_000, goal = Goal(GoalType.AMOUNT, 30, "分"),
                entries = mapOf(20_001L to Entry(30, "楽しかった"), 20_002L to Entry(10)),
                pauses = listOf(Pause(20_003, 20_004), Pause(20_010, null)),
            ),
        ),
        premium = true, devPremium = true, dayStartHour = 3, askReminderAfterAdd = false,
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
        assertEquals(null, h.reminderMinutes)
        assertEquals(0xFF333333L, h.color)
    }
}
