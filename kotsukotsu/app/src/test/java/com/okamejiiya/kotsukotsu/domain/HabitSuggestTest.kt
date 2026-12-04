package com.okamejiiya.kotsukotsu.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitSuggestTest {
    @Test fun emojiFromName() {
        assertEquals("📖", HabitSuggest.emojiFor("読書 10分"))
        assertEquals("💧", HabitSuggest.emojiFor("水を2L飲む"))
        assertEquals("📵", HabitSuggest.emojiFor("寝る前スマホなし"))
        assertEquals("✅", HabitSuggest.emojiFor("なにか"))
    }

    @Test fun colorAlwaysFromPalette() {
        listOf("", "読書", "zzz", "毎日がんばる").forEach { assertTrue(HabitSuggest.colorFor(it) in HabitSuggest.COLORS) }
    }

    @Test fun examplesAllHaveIcons() {
        assertTrue(HabitSuggest.EXAMPLES.all { HabitSuggest.emojiFor(it) != "✅" })
    }
}
