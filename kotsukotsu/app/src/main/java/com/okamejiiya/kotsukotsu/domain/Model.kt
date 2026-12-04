package com.okamejiiya.kotsukotsu.domain

/** Free version can keep this many habits; Premium removes the limit. */
const val FREE_HABIT_LIMIT = 5

val ALL_DAYS: Set<Int> = (1..7).toSet()
val WEEKDAYS: Set<Int> = (1..5).toSet()
val WEEKEND: Set<Int> = setOf(6, 7)

/**
 * P3: how a habit counts as "done" for a day.
 * - CHECK: done / not done (default, same as before)
 * - COUNT: N times a day (e.g. 1日2回)
 * - AMOUNT: a number with a unit reaches the target (e.g. 30分, 10ページ)
 * - WEEKLY: any N days a week (e.g. 週3回); streaks count in weeks
 */
enum class GoalType { CHECK, COUNT, AMOUNT, WEEKLY }

data class Goal(
    val type: GoalType = GoalType.CHECK,
    val target: Int = 1,
    val unit: String = "",
) {
    /** The value a single day needs to count as done. */
    val dailyTarget: Int
        get() = when (type) {
            GoalType.CHECK, GoalType.WEEKLY -> 1
            GoalType.COUNT, GoalType.AMOUNT -> target.coerceAtLeast(1)
        }

    val label: String
        get() = when (type) {
            GoalType.CHECK -> "やった／やらない"
            GoalType.COUNT -> "1日${target}回"
            GoalType.AMOUNT -> "1日${target}${unit.ifBlank { "" }}"
            GoalType.WEEKLY -> "週${target}回"
        }
}

/** One day's record: the amount done and an optional reflection note (P5). */
data class Entry(val value: Int = 1, val note: String = "")

/** P4: a pause period (epochDay, inclusive). end == null means still paused. */
data class Pause(val start: Long, val end: Long? = null)

data class Habit(
    val id: Long,
    val name: String,
    val emoji: String,
    val color: Long,
    /** ISO days of week, 1 = Monday … 7 = Sunday. Ignored for WEEKLY goals except for reminders. */
    val days: Set<Int> = ALL_DAYS,
    /** Minutes after midnight, or null for no reminder. */
    val reminderMinutes: Int? = null,
    /** epochDay of the logical day the habit was started. */
    val createdDay: Long,
    val goal: Goal = Goal(),
    /** Records keyed by logical epochDay. */
    val entries: Map<Long, Entry> = emptyMap(),
    val pauses: List<Pause> = emptyList(),
) {
    val isPausedNow: Boolean get() = pauses.any { it.end == null }
}

data class AppState(
    val habits: List<Habit> = emptyList(),
    /** Purchased through Google Play (cached; re-checked with Play Billing). */
    val premium: Boolean = false,
    /** Debug builds only: lets testers try Premium without a purchase. */
    val devPremium: Boolean = false,
    /** P2: the hour (0–5) when a new day starts. 2 means checks before 2:00 belong to the previous day. */
    val dayStartHour: Int = 0,
    /** P1: offer a reminder once after adding a habit, unless the user said not to ask again. */
    val askReminderAfterAdd: Boolean = true,
) {
    fun hasPremium(debugBuild: Boolean): Boolean = premium || (debugBuild && devPremium)

    fun canAddHabit(debugBuild: Boolean): Boolean = hasPremium(debugBuild) || habits.size < FREE_HABIT_LIMIT
}

fun daysLabel(days: Set<Int>): String = when (days) {
    ALL_DAYS -> "毎日"
    WEEKDAYS -> "平日"
    WEEKEND -> "週末"
    else -> days.sorted().joinToString("・") { DAY_NAMES[it - 1] }
}

val DAY_NAMES = listOf("月", "火", "水", "木", "金", "土", "日")

fun minutesLabel(minutes: Int): String = "%d:%02d".format(minutes / 60, minutes % 60)
