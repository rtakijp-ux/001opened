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

    // Keywords in Japanese, English, Korean, Chinese, Spanish, French and German. Order matters: the first match wins.
    private val RULES = listOf(
        Rule(listOf("読書", "本", "読む", "読ん", "read", "book", "독서", "책", "阅读", "閱讀", "读书", "讀書", "看书", "leer", "libro", "lire", "livre", "lesen"), "📖", 1),
        Rule(listOf("ラン", "走", "ジョギング", "マラソン", "run", "jog", "달리", "조깅", "跑", "correr", "courir", "course", "laufen", "joggen"), "🏃", 2),
        Rule(listOf("散歩", "歩", "ウォーキング", "歩数", "walk", "step", "걷", "산책", "散步", "步", "caminar", "paseo", "marcher", "marche", "spazier", "gehen"), "🚶", 7),
        Rule(listOf("運動", "筋トレ", "腕立て", "腹筋", "スクワット", "ジム", "exercise", "workout", "push-up", "pushup", "squat", "gym", "운동", "헬스", "运动", "健身", "ejercicio", "gimnasio", "sport", "muscu", "training", "fitness"), "💪", 3),
        Rule(listOf("瞑想", "マインドフル", "ヨガ", "ストレッチ", "深呼吸", "meditat", "mindful", "yoga", "stretch", "breath", "명상", "요가", "스트레칭", "冥想", "瑜伽", "拉伸", "伸展", "meditar", "estira", "méditer", "méditation", "étirement", "meditier", "dehn"), "🧘", 4),
        Rule(listOf("水", "白湯", "water", "hydrat", "물 ", "물을", "물2", "물 2", "喝水", "agua", "eau", "wasser"), "💧", 5),
        Rule(listOf("スマホ", "SNS", "ゲーム", "phone", "social media", "screen", "폰", "휴대폰", "핸드폰", "手机", "手機", "móvil", "teléfono", "celular", "pantalla", "téléphone", "écran", "handy", "bildschirm"), "📵", 8),
        Rule(listOf("寝", "睡眠", "就寝", "早寝", "sleep", "bed", "자기", "수면", "잠", "睡", "dormir", "sueño", "coucher", "schlaf"), "😴", 9),
        Rule(listOf("野菜", "サラダ", "食", "自炊", "料理", "vegetable", "salad", "cook", "채소", "요리", "蔬菜", "做饭", "做飯", "verdura", "cocinar", "légume", "cuisiner", "gemüse", "kochen"), "🥗", 7),
        Rule(listOf("日記", "書く", "ジャーナル", "journal", "diary", "write", "일기", "日记", "写", "寫", "diario", "escribir", "écrire", "tagebuch", "schreiben"), "✍️", 6),
        Rule(listOf("勉強", "学習", "英語", "単語", "資格", "語学", "study", "learn", "english", "language", "vocab", "공부", "영어", "학습", "学习", "學習", "英语", "英語", "estudiar", "aprender", "inglés", "étudier", "apprendre", "anglais", "lernen", "englisch", "vokabel"), "🧠", 4),
        Rule(listOf("掃除", "片付", "片づけ", "洗濯", "clean", "tidy", "laundry", "청소", "정리", "打扫", "打掃", "整理", "limpiar", "ordenar", "ménage", "ranger", "aufräum", "putzen"), "🧹", 5),
        Rule(listOf("薬", "サプリ", "ビタミン", "medicine", "pill", "vitamin", "supplement", "약", "비타민", "药", "藥", "维生素", "medicina", "vitamina", "médicament", "medikament", "tablette"), "💊", 3),
        Rule(listOf("歯", "フロス", "teeth", "floss", "tooth", "치실", "양치", "牙", "dientes", "dents", "zähne", "zahnseide"), "🦷", 1),
        Rule(listOf("貯金", "節約", "家計", "お金", "save money", "budget", "money", "저축", "가계부", "存钱", "存錢", "记账", "記帳", "ahorrar", "économiser", "sparen"), "💰", 6),
        Rule(listOf("ギター", "ピアノ", "楽器", "練習", "歌", "guitar", "piano", "practice", "music", "sing", "기타", "피아노", "연습", "吉他", "钢琴", "鋼琴", "练习", "練習", "guitarra", "guitare", "gitarre", "klavier", "üben"), "🎸", 2),
        Rule(listOf("早起き", "朝", "wake", "morning", "early", "일찍", "아침", "早起", "madrugar", "levantarse", "réveil", "lever", "aufstehen", "früh"), "☀️", 6),
        Rule(listOf("禁煙", "タバコ", "たばこ", "禁酒", "smok", "alcohol", "drink less", "금연", "금주", "戒烟", "戒菸", "戒酒", "fumar", "fumer", "rauchen", "alkohol"), "🚭", 8),
        Rule(listOf("絵", "描", "スケッチ", "draw", "paint", "sketch", "그림", "画", "畫", "dibujar", "pintar", "dessiner", "peindre", "zeichnen", "malen"), "🎨", 4),
        Rule(listOf("感謝", "祈", "gratitude", "grateful", "pray", "감사", "感恩", "gratitud", "gratitude", "dankbar"), "🙏", 9),
        Rule(listOf("植物", "水やり", "plant", "garden", "식물", "浇花", "澆花", "planta", "plante", "pflanze"), "🌱", 0),
        Rule(listOf("犬", "ペット", "dog", "강아지", "반려", "狗", "宠物", "寵物", "perro", "chien", "hund"), "🐕", 8),
        Rule(listOf("メモ", "計画", "予定", "plan", "todo", "계획", "计划", "計畫", "planificar", "planifier", "planen"), "📝", 1),
        Rule(listOf("果物", "フルーツ", "fruit", "과일", "水果", "fruta"), "🍎", 3),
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
}
