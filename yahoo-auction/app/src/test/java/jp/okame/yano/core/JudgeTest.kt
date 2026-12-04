package jp.okame.yano.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class JudgeTest {
    private val rules = TestFiles.rules()

    @Test fun sameExpectationsAsJsCore() {
        val exp = JSONObject(TestFiles.fixture("expected.json"))
        val now = Calendar.getInstance().apply { clear(); set(2026, 11, 4) }.timeInMillis
        for (file in exp.keys()) {
            val e = exp.getJSONObject(file)
            val html = TestFiles.fixture(file)
            val o = Judge.judge(html, rules)
            val want: Boolean? = when (if (e.isNull("result")) null else e.getString("result")) {
                "あり" -> true
                "なし" -> false
                else -> null
            }
            assertEquals(file, want, o.autoExtend)
            if (e.has("source")) assertEquals(file, e.getString("source"), o.source)
            if (e.has("reason")) assertEquals(file, e.getString("reason"), o.reason)
            if (e.has("reasonContains")) assertTrue(file, o.reason!!.contains(e.getString("reasonContains")))
            if (e.has("endTime")) {
                val a = e.getJSONArray("endTime")
                val c = Calendar.getInstance().apply { timeInMillis = Judge.findEndTime(Judge.stripTags(html), rules, now)!! }
                assertEquals(file, listOf(a.getInt(0), a.getInt(1), a.getInt(2), a.getInt(3)),
                    listOf(c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)))
            }
        }
    }

    @Test fun tagsBetweenLabelAndValueAreIgnored() {
        val html = "<dt class=\"sc-34b4a2c0-4 eBcRsqXYZ very-long\">自動延長</dt>\n<dd class=\"sc-34b4a2c0-5\"><span class=\"a b c d e f g\">あり</span></dd>"
        assertEquals(true, Judge.judge(html, rules).autoExtend)
    }

    @Test fun partialHtmlWithOpenScriptIsNotDecided() {
        val partial = "<html><body><script>var label = \"自動延長あり"
        assertFalse(Judge.decided(partial, rules))
        assertTrue(Judge.decided("<p>自動延長</p><p>なし</p><script>var a=", rules))
    }

    @Test fun endTimeRollsIntoNextYear() {
        val now = Calendar.getInstance().apply { clear(); set(2026, 11, 30, 10, 0) }.timeInMillis
        val t = Judge.findEndTime("終了日時 1月2日（土）9時05分", rules, now)!!
        val c = Calendar.getInstance().apply { timeInMillis = t }
        assertEquals(2027, c.get(Calendar.YEAR))
        assertNull(Judge.findEndTime("終了 未定", rules, now))
    }

    @Test fun timeLeftToMinutes() {
        assertEquals(2880L, TimeText.minutes("残り 2日"))
        assertEquals(300L, TimeText.minutes("5時間"))
        assertNull(TimeText.minutes(""))
    }

    @Test fun brokenRulesGiveJapaneseMessage() {
        val e = runCatching { Rules.parse("{\"search\":{}}") }.exceptionOrNull()
        assertTrue(e is IllegalArgumentException && e.message!!.contains("judge") || e!!.message!!.contains("cardSelectors"))
    }
}
