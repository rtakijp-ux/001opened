package com.okamejiiya.watashirhythm.domain

/** Days are java.time epoch days (Long) everywhere in the domain layer. */

enum class Mode { NORMAL, AVOID, TTC, PREGNANT, POSTPARTUM }

/** What the user wants most; chosen at onboarding, decides which mode starts and whether body questions are asked. */
enum class MainGoal { HEALTH, DIET, TTC, AVOID }

enum class Flow { NONE, SPOTTING, LIGHT, MEDIUM, HEAVY, VERY_HEAVY }

enum class Mucus { NONE, DRY, STICKY, CREAMY, WATERY, EGG_WHITE }

/** Ovulation (LH) test as the user read it from the product's instructions. The app never judges the strip. */
enum class LhResult { NONE, NEGATIVE, POSITIVE, PEAK }

enum class Symptom { CRAMPS, HEADACHE, BACKACHE, BREAST_TENDERNESS, BLOATING, ACNE, FATIGUE, IRRITABLE, LOW_MOOD, CRAVINGS }

enum class SexLog { NONE, PROTECTED, UNPROTECTED }

/** A period from [start] to [end] inclusive. A null end means it is still going on. */
data class Period(val start: Long, val end: Long?) {
    fun lastDay(fallbackLength: Int, today: Long): Long =
        end ?: minOf(today, start + fallbackLength - 1).coerceAtLeast(start)

    fun contains(day: Long, fallbackLength: Int, today: Long): Boolean =
        day >= start && day <= lastDay(fallbackLength, today)
}

data class DayLog(
    val day: Long,
    val flow: Flow = Flow.NONE,
    val bbtC: Double? = null,
    /** Poor sleep, alcohol, fever, late measurement... the reading is ignored for ovulation detection. */
    val bbtDisturbed: Boolean = false,
    val mucus: Mucus = Mucus.NONE,
    val lh: LhResult = LhResult.NONE,
    val sex: SexLog = SexLog.NONE,
    val symptoms: Set<Symptom> = emptySet(),
    /** 1 (low) .. 5 (great), null = not logged */
    val mood: Int? = null,
    val weightKg: Double? = null,
    val bodyFatPct: Double? = null,
    val pillTaken: Boolean? = null,
    val pregnancyTest: Boolean? = null,
    val note: String = "",
) {
    val isEmpty: Boolean
        get() = flow == Flow.NONE && bbtC == null && !bbtDisturbed && mucus == Mucus.NONE && lh == LhResult.NONE &&
            sex == SexLog.NONE && symptoms.isEmpty() && mood == null && weightKg == null && bodyFatPct == null &&
            pillTaken == null && pregnancyTest == null && note.isBlank()
}

data class Profile(
    val onboarded: Boolean = false,
    val birthYear: Int? = null,
    val heightCm: Double? = null,
    /** What the user says her usual cycle is; null = "I don't know" (28 is used). */
    val typicalCycle: Int? = null,
    val typicalPeriod: Int = 5,
    /** When set, predictions always use this cycle length instead of the learned one. */
    val fixedCycle: Int? = null,
    /** A change proposal the user declined, so the same proposal is not shown again. */
    val declinedSuggestion: Int? = null,
    val mainGoal: MainGoal = MainGoal.HEALTH,
    val mode: Mode = Mode.NORMAL,
    val modeSince: Long? = null,
    /** Pregnancy: due date given by the doctor overrides the calculated one. */
    val dueDateOverride: Long? = null,
    val goalWeightKg: Double? = null,
    /** When the user ticked "I understand and set this at my own risk" for a goal below BMI 18.5 (epoch millis). */
    val lowGoalConsentAt: Long? = null,
    val appLock: Boolean = false,
    val healthConnect: Boolean = false,
    val lastHealthSync: Long? = null,
    /** Who cheers the user on: a coach or an otome-game style partner. */
    val companionMode: CompanionMode = CompanionMode.COACH,
    val characterId: String? = null,
    val relationship: Relationship = Relationship.LOVER,
    /** What the characters call the user. */
    val nickname: String = "",
    /** Which tab opens first. */
    val startTab: StartTab = StartTab.HOME,
    /** Home cards in display order; cards not in the list are hidden. */
    val homeCards: List<HomeCard> = HomeCard.DEFAULT,
    /** Quick-input buttons on the home screen, in display order. */
    val quickButtons: List<QuickInput> = QuickInput.DEFAULT,
    /** First day of using the app (start of streaks and rewards). */
    val startedOn: Long? = null,
    val reminders: ReminderSettings = ReminderSettings(),
    /** Coins and tickets the user exchanged (earnings are recomputed from the records). */
    val spends: List<Spend> = emptyList(),
)

enum class StartTab { HOME, BODY, RECORDS }

enum class HomeCard {
    QUICK, CYCLE, TODAY, REWARDS, WEIGHT, TIP;
    companion object {
        val DEFAULT = listOf(QUICK, CYCLE, TODAY, REWARDS, WEIGHT, TIP)
        /** Cards added after v1 of the saved layout; appended once to layouts saved before them. */
        val ADDED_IN = mapOf(REWARDS to 2)
        const val LAYOUT_VERSION = 2
    }
}

enum class QuickInput {
    PERIOD, BBT, WEIGHT, MOOD, SYMPTOMS, PILL, MUCUS, LH, SEX, FULL;
    companion object { val DEFAULT = listOf(PERIOD, BBT, WEIGHT, MOOD, SYMPTOMS, FULL) }
}

data class AppState(
    val profile: Profile = Profile(),
    val periods: List<Period> = emptyList(),
    val logs: Map<Long, DayLog> = emptyMap(),
) {
    fun log(day: Long): DayLog = logs[day] ?: DayLog(day)

    fun withLog(log: DayLog): AppState =
        copy(logs = if (log.isEmpty) logs - log.day else logs + (log.day to log))
}
