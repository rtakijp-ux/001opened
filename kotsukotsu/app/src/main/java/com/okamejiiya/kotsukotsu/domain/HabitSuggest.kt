package com.okamejiiya.kotsukotsu.domain

/** P1: pick an icon and color from the habit name so "just type a name" is enough. */
object HabitSuggest {

    val EMOJIS = listOf(
        "✅", "📖", "🏃", "🚶", "💪", "🧘", "💧", "😴", "📵", "🥗",
        "✍️", "🧠", "🧹", "💊", "🦷", "💰", "🎸", "☀️", "🚭", "🎨",
        "🌱", "🙏", "🍎", "🐕", "📝",
    )

    /** ARGB colors that read well in both light and dark themes. */
    val COLORS: List<Long> = listOf(
        0xFF2E9D6BL, 0xFF3A7BD5L, 0xFFE0703AL, 0xFFD94B6BL, 0xFF8E5CC9L,
        0xFF1FA2B4L, 0xFFC9A227L, 0xFF6D8B2FL, 0xFF7A6A5BL, 0xFF5965D0L,
    )

    private data class Rule(val words: List<String>, val emoji: String, val color: Int)

    private val RULES = listOf(
        Rule(listOf("読書", "本", "読む", "読ん"), "📖", 1),
        Rule(listOf("ラン", "走", "ジョギング", "マラソン"), "🏃", 2),
        Rule(listOf("散歩", "歩", "ウォーキング", "歩数"), "🚶", 7),
        Rule(listOf("運動", "筋トレ", "腕立て", "腹筋", "スクワット", "ジム"), "💪", 3),
        Rule(listOf("瞑想", "マインドフル", "ヨガ", "ストレッチ", "深呼吸"), "🧘", 4),
        Rule(listOf("水", "白湯"), "💧", 5),
        Rule(listOf("スマホ", "SNS", "ゲーム"), "📵", 8),
        Rule(listOf("寝", "睡眠", "就寝", "早寝"), "😴", 9),
        Rule(listOf("野菜", "サラダ", "食", "自炊", "料理"), "🥗", 7),
        Rule(listOf("日記", "書く", "ジャーナル"), "✍️", 6),
        Rule(listOf("勉強", "学習", "英語", "単語", "資格", "語学"), "🧠", 4),
        Rule(listOf("掃除", "片付", "片づけ", "洗濯"), "🧹", 5),
        Rule(listOf("薬", "サプリ", "ビタミン"), "💊", 3),
        Rule(listOf("歯", "フロス"), "🦷", 1),
        Rule(listOf("貯金", "節約", "家計", "お金"), "💰", 6),
        Rule(listOf("ギター", "ピアノ", "楽器", "練習", "歌"), "🎸", 2),
        Rule(listOf("早起き", "朝"), "☀️", 6),
        Rule(listOf("禁煙", "タバコ", "たばこ", "禁酒"), "🚭", 8),
        Rule(listOf("絵", "描", "スケッチ"), "🎨", 4),
        Rule(listOf("感謝", "祈"), "🙏", 9),
        Rule(listOf("植物", "水やり"), "🌱", 0),
        Rule(listOf("犬", "ペット"), "🐕", 8),
        Rule(listOf("メモ", "計画", "予定"), "📝", 1),
        Rule(listOf("果物", "フルーツ"), "🍎", 3),
    )

    fun emojiFor(name: String): String = ruleFor(name)?.emoji ?: "✅"

    fun colorFor(name: String): Long {
        val rule = ruleFor(name)
        if (rule != null) return COLORS[rule.color]
        val h = name.trim().hashCode()
        return COLORS[((h % COLORS.size) + COLORS.size) % COLORS.size]
    }

    private fun ruleFor(name: String): Rule? {
        val n = name.trim()
        if (n.isEmpty()) return null
        return RULES.firstOrNull { r -> r.words.any { n.contains(it, ignoreCase = true) } }
    }

    /** Examples shown when there are no habits yet (tap to add instantly). */
    val EXAMPLES = listOf(
        "読書 10分", "運動する", "水を2L飲む", "瞑想 5分",
        "23時までに寝る", "寝る前スマホなし", "日記を書く", "ストレッチ",
    )
}
