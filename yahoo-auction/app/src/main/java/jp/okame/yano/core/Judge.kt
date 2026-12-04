package jp.okame.yano.core

import java.util.Calendar

/** yano-core.js の judgeHtml / findEndTime と同じ判定を Kotlin で行う（同じ見本 HTML でテスト）。 */
object Judge {
    data class Outcome(
        /** true=あり / false=なし / null=判定できず */
        val autoExtend: Boolean?,
        val source: String?,
        val snippet: String,
        val reason: String?,
    )

    private val cleaners = listOf(
        Regex("<!--[\\s\\S]*?-->") to " ",
        Regex("<(script|style|noscript|svg)\\b[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE) to " ",
        // 途中まで読んだ HTML の閉じていない script と書きかけのタグも消す
        Regex("<(script|style)\\b[\\s\\S]*$", RegexOption.IGNORE_CASE) to " ",
        Regex("<[^>]*$") to " ",
        Regex("<br\\s*/?>", RegexOption.IGNORE_CASE) to " ",
        Regex("<[^>]+>") to " ",
    )
    private val entities = listOf("&nbsp;" to " ", "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&#39;" to "'")
    private val spaces = Regex("[\\s　]+")

    fun stripTags(html: String): String {
        var s = html
        for ((re, rep) in cleaners) s = re.replace(s, rep)
        for ((a, b) in entities) s = s.replace(a, b)
        return spaces.replace(s, " ").trim()
    }

    private fun answer(v: String): Boolean? = when (v.lowercase()) {
        "あり", "有り", "true", "1" -> true
        "なし", "無し", "false", "0" -> false
        else -> null
    }

    private fun around(text: String, index: Int, len: Int): String {
        val from = (index - 10).coerceAtLeast(0)
        return text.substring(from, (from + len).coerceAtMost(text.length)).trim()
    }

    /** Yahoo の「不正アクセス防止」ページ（一時的なブロック）の判定理由。 */
    const val BLOCKED = "Yahooのアクセス制限"

    fun isBlocked(html: String, rules: Rules): Boolean = rules.blockedPatterns.any { html.contains(it) }

    fun judge(html: String, rules: Rules): Outcome {
        val text = stripTags(html)
        rules.blockedPatterns.firstOrNull { text.contains(it) }?.let { return Outcome(null, null, it, BLOCKED) }
        for (re in rules.textPatterns) {
            val m = re.find(text) ?: continue
            return Outcome(answer(m.groupValues[1]), "本文", around(text, m.range.first, 30), null)
        }
        for (re in rules.jsonPatterns) {
            val m = re.find(html) ?: continue
            return Outcome(answer(m.groupValues[1]), "JSON", m.value.take(60), null)
        }
        rules.endedPatterns.firstOrNull { text.contains(it) }?.let { return Outcome(null, null, it, "終了済み") }
        val k = text.indexOf(rules.keyword)
        if (k >= 0) return Outcome(null, null, around(text, k, 50), "「${rules.keyword}」はあるが値が読めない")
        return Outcome(null, null, text.take(40), "「${rules.keyword}」の文字なし")
    }

    /** 途中まで読んだ HTML で判定が付くか（付けば通信を打ち切ってよい）。 */
    fun decided(partialHtml: String, rules: Rules): Boolean {
        if (!partialHtml.contains(rules.keyword) && rules.jsonPatterns.none { it.containsMatchIn(partialHtml) }) return false
        return judge(partialHtml, rules).autoExtend != null
    }

    fun findEndTime(text: String, rules: Rules, now: Long): Long? {
        for (re in rules.endTimePatterns) {
            val g = re.find(text)?.groupValues ?: continue
            val c = Calendar.getInstance().apply { timeInMillis = now }
            val year = c.get(Calendar.YEAR)
            c.clear()
            c.set(year, g[1].toInt() - 1, g[2].toInt(), g[3].toInt(), g[4].toInt(), 0)
            if (c.timeInMillis < now - 7 * 86_400_000L) c.add(Calendar.YEAR, 1)
            return c.timeInMillis
        }
        return null
    }
}
