package com.okamejiiya.kotsukotsu.domain

/** Free version can keep this many habits; Premium removes the limit. */
const val FREE_HABIT_LIMIT = 5

/** At most this many "time to do it" notifications per habit. */
const val MAX_DO_TIMES = 6

val ALL_DAYS: Set<Int> = (1..7).toSet()
val WEEKDAYS: Set<Int> = (1..5).toSet()
val WEEKEND: Set<Int> = setOf(6, 7)

/**
 * How a habit counts as "done" for a day.
 * - CHECK: done / not done (default)
 * - COUNT: N times a day
 * - AMOUNT: a number with a unit reaches the target (minutes, pages …)
 * - WEEKLY: any N days a week; streaks count in weeks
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
}

/** One day's record: amount done, optional reflection note, and the time (minutes after midnight) it was last checked. */
data class Entry(val value: Int = 1, val note: String = "", val time: Int? = null)

/** A pause period (epochDay, inclusive). end == null means still paused. */
data class Pause(val start: Long, val end: Long? = null)

data class Habit(
    val id: Long,
    val name: String,
    val emoji: String,
    val color: Long,
    /** ISO days of week, 1 = Monday … 7 = Sunday. For WEEKLY goals only used for notifications. */
    val days: Set<Int> = ALL_DAYS,
    /** "Time to do it" notifications (minutes after midnight), several allowed. */
    val doTimes: List<Int> = emptyList(),
    /** "Did you forget?" reminder, sent only when the day's goal is not done yet. */
    val nudgeMinutes: Int? = null,
    /** epochDay of the logical day the habit was started. */
    val createdDay: Long,
    val goal: Goal = Goal(),
    /** Records keyed by logical epochDay. */
    val entries: Map<Long, Entry> = emptyMap(),
    val pauses: List<Pause> = emptyList(),
) {
    val isPausedNow: Boolean get() = pauses.any { it.end == null }
    val hasNotifications: Boolean get() = doTimes.isNotEmpty() || nudgeMinutes != null
}

/** Units that mean minutes in the supported languages (the focus timer only makes sense for these). */
private val MINUTE_UNITS = setOf("分", "分間", "min", "mins", "min.", "minute", "minutes", "분", "分钟", "分鐘", "minuto", "minutos", "minuten", "minuti")

/** True for an amount goal counted in minutes (e.g. "Read 30 min"), where the focus timer can record the time. */
val Goal.isMinutes: Boolean get() = type == GoalType.AMOUNT && unit.trim().lowercase() in MINUTE_UNITS

enum class PraiseStyle(val premium: Boolean) { GENTLE(false), ENERGETIC(true), BUTLER(true), COACH(true), POET(true) }

/**
 * Original cheer characters drawn by the app (no external artwork). NONE hides the avatar.
 * Each character has its own visual design and distinct speaking style:
 * - HINA: casual anime-style female (gentle & warm)
 * - SORA: casual anime-style male (chill & friendly buddy)
 * - GOU: strict male coach (stoic, no-excuses sports coach)
 * - REIKA: strict female mentor (cool, sharp, articulate instructor)
 * - PIPPO: approachable companion robot (calm, analytical yet encouraging)
 * - KORO: chibi-style adorable puppy (earnest & pure)
 * - MOCHI: chibi-style adorable kitten (laid-back & affectionate)
 * - MOYAPPI: weird-cute (kimo-kawa) sprout-bean yuru-chara (surreal & quirky)
 * - BONYO: weird-cute (kimo-kawa) squishy blob yuru-chara (ultra-chill & goofy)
 */
enum class Avatar(val premium: Boolean) {
    NONE(false),
    HINA(false),
    SORA(true),
    GOU(true),
    REIKA(true),
    PIPPO(false),
    KORO(false),
    MOCHI(true),
    MOYAPPI(true),
    BONYO(true),
}

enum class ThemeColor(val premium: Boolean) { MATCHA(false), SAKURA(true), OCEAN(true), SUNSET(true), LAVENDER(true), MONO(true) }

enum class DarkMode { SYSTEM, LIGHT, DARK }

data class AppState(
    val habits: List<Habit> = emptyList(),
    /** Purchased through Google Play (cached; re-checked with Play Billing). */
    val premium: Boolean = false,
    /** Debug builds only: lets testers try Premium without a purchase. */
    val devPremium: Boolean = false,
    /** The hour (0–5) when a new day starts. */
    val dayStartHour: Int = 0,
    /** Offer a reminder once after adding a habit, unless the user said not to ask again. */
    val askReminderAfterAdd: Boolean = true,
    val praiseOn: Boolean = true,
    val confettiOn: Boolean = true,
    val praiseStyle: PraiseStyle = PraiseStyle.GENTLE,
    val avatar: Avatar = Avatar.HINA,
    val theme: ThemeColor = ThemeColor.MATCHA,
    val darkMode: DarkMode = DarkMode.SYSTEM,
    /** Premium: one missed planned day per week does not break a streak. */
    val streakShield: Boolean = false,
    /** What the user wants to achieve; given to the coach. */
    val coachGoal: String = "",
    /** Gifts, buddy growth and the keepsake album. */
    val growth: Growth = Growth(),
) {
    fun hasPremium(debugBuild: Boolean): Boolean = premium || (debugBuild && devPremium)

    fun canAddHabit(debugBuild: Boolean): Boolean = hasPremium(debugBuild) || habits.size < FREE_HABIT_LIMIT

    /** Settings fall back to free choices when Premium is not active (e.g. after a subscription ended). */
    fun effective(debugBuild: Boolean): AppState {
        if (hasPremium(debugBuild)) return this
        return copy(
            praiseStyle = if (praiseStyle.premium) PraiseStyle.GENTLE else praiseStyle,
            avatar = if (avatar.premium) Avatar.HINA else avatar,
            theme = if (theme.premium) ThemeColor.MATCHA else theme,
            streakShield = false,
        )
    }
}

fun minutesLabel(minutes: Int): String = "%d:%02d".format(minutes / 60, minutes % 60)
