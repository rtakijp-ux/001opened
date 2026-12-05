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

    @Test fun examplesInEveryLanguageHaveIcons() {
        // Same lists as R.array.habit_examples in each values-*/strings.xml.
        val examples = mapOf(
            "en" to listOf("Read 10 min", "Exercise", "Drink 2L of water", "Meditate 5 min", "Sleep by 11pm", "No phone before bed", "Write a journal", "Stretch"),
            "ja" to listOf("読書 10分", "運動する", "水を2L飲む", "瞑想 5分", "23時までに寝る", "寝る前スマホなし", "日記を書く", "ストレッチ"),
            "ko" to listOf("독서 10분", "운동하기", "물 2L 마시기", "명상 5분", "11시 전에 자기", "자기 전 폰 금지", "일기 쓰기", "스트레칭"),
            "zh-CN" to listOf("阅读10分钟", "运动", "喝水2升", "冥想5分钟", "23点前睡觉", "睡前不玩手机", "写日记", "拉伸"),
            "zh-TW" to listOf("閱讀10分鐘", "運動", "喝水2公升", "冥想5分鐘", "23點前睡覺", "睡前不滑手機", "寫日記", "伸展"),
            "es" to listOf("Leer 10 min", "Hacer ejercicio", "Beber 2 L de agua", "Meditar 5 min", "Dormir antes de las 23", "Sin teléfono antes de dormir", "Escribir un diario", "Estiramientos"),
            "fr" to listOf("Lire 10 min", "Faire du sport", "Boire 2 L d'eau", "Méditer 5 min", "Dormir avant 23 h", "Pas de téléphone avant de dormir", "Tenir un journal", "Étirements"),
            "de" to listOf("10 Min. lesen", "Sport machen", "2 L Wasser trinken", "5 Min. meditieren", "Vor 23 Uhr schlafen", "Kein Handy vor dem Schlafen", "Tagebuch schreiben", "Dehnen"),
        )
        for ((lang, list) in examples) for (name in list) {
            assertTrue("$lang: $name", HabitSuggest.emojiFor(name) != "✅")
        }
        // "No phone before bed" must get the phone icon, not the sleep icon.
        for (name in listOf("No phone before bed", "寝る前スマホなし", "자기 전 폰 금지", "睡前不玩手机", "Kein Handy vor dem Schlafen")) {
            assertEquals(name, "📵", HabitSuggest.emojiFor(name))
        }
    }
}
