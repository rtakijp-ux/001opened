package com.okamejiiya.kotsukotsu.domain

/** Achievement badges (free). Earned badges are derived from the records, so nothing extra is stored. */
enum class Badge(val emoji: String, val threshold: Int) {
    FIRST_CHECK("🌱", 1),
    STREAK_3("🔥", 3),
    STREAK_7("🎖️", 7),
    STREAK_21("🏅", 21),
    STREAK_30("🥉", 30),
    STREAK_66("🥈", 66),
    STREAK_100("🥇", 100),
    STREAK_365("👑", 365),
    TOTAL_50("⭐", 50),
    TOTAL_100("🌟", 100),
    TOTAL_500("💫", 500),
    TOTAL_1000("🌌", 1000),
    PERFECT_WEEK("🗓️", 1),
    NOTES_10("📝", 10),
    EARLY_BIRD("🌅", 10),
    MULTI_5("🎯", 5),
}

object Badges {
    fun earned(state: AppState, today: Long): Set<Badge> {
        val habits = state.habits
        val total = habits.sumOf { HabitMath.totalDone(it) }
        val best = habits.maxOfOrNull { HabitMath.longestStreak(it, today) } ?: 0
        val notes = habits.sumOf { h -> h.entries.values.count { it.note.isNotBlank() } }
        val early = habits.sumOf { h -> h.entries.values.count { e -> e.value > 0 && (e.time ?: 9999) < 7 * 60 } }
        val out = mutableSetOf<Badge>()
        if (total >= 1) out += Badge.FIRST_CHECK
        listOf(Badge.STREAK_3, Badge.STREAK_7, Badge.STREAK_21, Badge.STREAK_30, Badge.STREAK_66, Badge.STREAK_100, Badge.STREAK_365)
            .filter { best >= it.threshold }.forEach { out += it }
        listOf(Badge.TOTAL_50, Badge.TOTAL_100, Badge.TOTAL_500, Badge.TOTAL_1000).filter { total >= it.threshold }.forEach { out += it }
        if (hasPerfectWeek(habits, today)) out += Badge.PERFECT_WEEK
        if (notes >= Badge.NOTES_10.threshold) out += Badge.NOTES_10
        if (early >= Badge.EARLY_BIRD.threshold) out += Badge.EARLY_BIRD
        if (habits.count { !it.isPausedNow } >= Badge.MULTI_5.threshold) out += Badge.MULTI_5
        return out
    }

    /** A finished Monday–Sunday week where every planned habit-day was done (at least 5 planned). */
    fun hasPerfectWeek(habits: List<Habit>, today: Long): Boolean {
        if (habits.isEmpty()) return false
        val first = habits.minOf { HabitMath.firstDay(it) }
        var w = HabitMath.weekStart(today) - 7
        while (w + 6 >= first) {
            var done = 0
            var total = 0
            for (d in w..w + 6) {
                val (a, b) = HabitMath.dayProgress(habits, d)
                done += a; total += b
            }
            if (total >= 5 && done == total) return true
            w -= 7
        }
        return false
    }
}
