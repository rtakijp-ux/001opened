package com.okamejiiya.watashirhythm.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CompanionTest {
    private fun asset(name: String): String {
        val candidates = listOf("src/main/assets/characters/$name", "app/src/main/assets/characters/$name")
        candidates.map(::File).firstOrNull { it.exists() }?.let { return it.readText() }
        System.getProperty("assetsDir")?.let { return File(it, "characters/$name").readText() }
        error("asset $name not found from ${File(".").absolutePath}")
    }

    private val ja by lazy { Companion.parse(asset("ja.json")) }
    private val en by lazy { Companion.parse(asset("en.json")) }

    @Test fun bothLanguagesHaveTheSameCharactersAndEveryLine() {
        assertEquals(ja.map { it.id }, en.map { it.id })
        val required = Situation.entries.map { it.key } + listOf("advice_intro", "advice_outro")
        for (list in listOf(ja, en)) for (c in list) for (k in required) {
            assertTrue("${c.id} missing $k", c.lines[k].orEmpty().isNotEmpty())
        }
        // Flags must agree across languages
        ja.zip(en).forEach { (a, b) -> assertEquals(a.adult to a.strong, b.adult to b.strong) }
    }

    @Test fun linesNeverMentionDietingOrSelfHarmWords() {
        val banned = listOf("死", "太った", "デブ", "食べるな", "抜け", "fat", "die", "starve", "don't eat")
        for (c in ja + en) for (l in c.lines.values.flatten() + c.tips.values) for (b in banned) {
            assertFalse("${c.id}: '$l' contains '$b'", l.contains(b, ignoreCase = true) && !l.contains("diet", ignoreCase = true))
        }
    }

    @Test fun adultAndStrongTypesAreGated() {
        val rei = ja.first { it.id == "rei" }
        assertEquals(Companion.Block.AGE, Companion.block(rei, 17, Mode.NORMAL, false))
        assertEquals(Companion.Block.CARE_PERIOD, Companion.block(rei, 30, Mode.TTC, false))
        assertEquals(Companion.Block.CARE_PERIOD, Companion.block(rei, 30, Mode.NORMAL, true))
        assertNull(Companion.block(rei, 30, Mode.NORMAL, false))
        val profile = Profile(companionMode = CompanionMode.OTOME, characterId = "rei", mode = Mode.PREGNANT)
        val (shown, block) = Companion.active(ja, profile, 30, false)
        assertEquals(Companion.DEFAULT_OTOME, shown?.id)
        assertEquals(Companion.Block.CARE_PERIOD, block)
    }

    @Test fun friendVariantAndNickname() {
        val ren = ja.first { it.id == "ren" }
        val lover = Companion.line(ren, "morning", Relationship.LOVER, 0, "みき")
        val friend = Companion.line(ren, "morning", Relationship.FRIEND, 0, "みき")
        assertTrue(lover.contains("みき"))
        assertTrue(friend != lover && friend.contains("みき"))
    }

    @Test fun situationPriority() {
        val base = AppState(Profile(onboarded = true), listOf(Period(100, 104)))
        // Day 3 of the period → PERIOD
        val p1 = CyclePredictor.predict(base, 102)
        assertEquals(Situation.PERIOD, Companion.situation(base, p1, 9))
        // Back after 5 days without logging → COMEBACK first
        val away = base.copy(logs = mapOf(95L to DayLog(95, mood = 3)))
        assertEquals(Situation.COMEBACK, Companion.situation(away, p1, 9))
        // Mid-cycle, nothing logged, evening → NIGHT
        val p2 = CyclePredictor.predict(base, 108)
        assertEquals(Situation.NIGHT, Companion.situation(base, p2, 21))
    }

    @Test fun tipsFollowModeAndMoment() {
        assertEquals(Companion.Tip.PREGNANT, Companion.tip(Situation.PERIOD, Mode.PREGNANT))
        assertEquals(Companion.Tip.PERIOD_IRON, Companion.tip(Situation.PERIOD, Mode.NORMAL))
        assertEquals(Companion.Tip.FOLATE, Companion.tip(Situation.MORNING, Mode.TTC))
        assertEquals(Companion.Tip.WEIGHT_UP, Companion.tip(Situation.WEIGHT_UP, Mode.NORMAL))
        assertEquals(Companion.Tip.SLEEP, Companion.tip(Situation.NIGHT, Mode.NORMAL))
    }

    @Test fun blankNicknameUsesLanguageDefault() {
        assertEquals("Hi you", Companion.fill("Hi {name}", "  ", "you"))
        assertEquals("Hi Mia", Companion.fill("Hi {name}", " Mia ", "you"))
    }

    @Test fun emotionTagOverrideAndDefault() {
        val base = ja.first { it.id == "ren" }
        val tagged = base.copy(lines = base.lines + ("day" to listOf("[shy]べ、別に。")))
        val s1 = Companion.say(tagged, Situation.DAY, Relationship.LOVER, 0, "")
        assertEquals("べ、別に。", s1.text)
        assertEquals(Emotion.SHY, s1.emotion)
        // ren's JSON makes "goal" a shy face
        assertEquals(Emotion.SHY, Companion.say(base, Situation.GOAL, Relationship.LOVER, 0, "").emotion)
        // no override → default for the moment
        assertEquals(Emotion.WORRIED, Companion.say(base, Situation.PERIOD, Relationship.LOVER, 0, "").emotion)
        assertEquals("お前のために", Companion.stripTag("[smug]お前のために"))
    }

    @Test fun emotionKeysInScriptsAreValid() {
        for (name in listOf("ja.json", "en.json")) {
            val arr = org.json.JSONObject(asset(name)).getJSONArray("characters")
            for (i in 0 until arr.length()) {
                val eo = arr.getJSONObject(i).optJSONObject("emotions") ?: continue
                for (k in eo.keys()) {
                    assertTrue("$name $k", Situation.entries.any { it.key == k })
                    assertTrue("$name ${eo.getString(k)}", Emotion.of(eo.getString(k)) != null)
                }
            }
        }
    }

    @Test fun tipsArePresentForAllCharacters() {
        val requiredTips = Companion.Tip.entries.map { it.key }
        for (list in listOf(ja, en)) for (c in list) for (k in requiredTips) {
            assertTrue("${c.id} missing tip $k", !c.tips[k].isNullOrBlank())
        }
    }
}
