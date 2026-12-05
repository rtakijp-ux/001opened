package com.okamejiiya.kotsukotsu.domain

/**
 * The on-device coach. Rule-based insights always work offline; when Gemini Nano is available the same
 * facts are turned into a prompt so the model can write a personal message in the user's language.
 */
sealed interface Insight {
    val priority: Int

    data class NothingYet(val habitCount: Int) : Insight { override val priority = 100 }
    data class TodayLeft(val left: Int, val total: Int) : Insight { override val priority = 60 }
    data object AllDoneToday : Insight { override val priority = 70 }
    data class NearRecord(val habit: Habit, val current: Int, val best: Int) : Insight { override val priority = 90 }
    data class NewRecord(val habit: Habit, val current: Int) : Insight { override val priority = 95 }
    data class Slipping(val habit: Habit, val recent: Int, val before: Int) : Insight { override val priority = 85 }
    data class TooHard(val habit: Habit, val rate: Int) : Insight { override val priority = 80 }
    data class Strong(val habit: Habit, val rate: Int) : Insight { override val priority = 50 }
    data class WeakDay(val weekday: Int, val rate: Int) : Insight { override val priority = 65 }
    data class SuggestTime(val habit: Habit, val minutes: Int) : Insight { override val priority = 55 }
    data class LongPause(val habit: Habit, val days: Long) : Insight { override val priority = 40 }
    data object GettingStarted : Insight { override val priority = 30 }
}

object Coach {

    fun insights(state: AppState, today: Long, shield: Boolean = false): List<Insight> {
        val habits = state.habits
        if (habits.isEmpty()) return listOf(Insight.NothingYet(0))
        val out = mutableListOf<Insight>()
        val (done, total) = HabitMath.dayProgress(habits, today)
        if (total > 0) out += if (done == total) Insight.AllDoneToday else Insight.TodayLeft(total - done, total)
        val first = habits.minOf { HabitMath.firstDay(it) }
        if (today - first < 7) out += Insight.GettingStarted

        for (h in habits) {
            if (h.isPausedNow) {
                val since = h.pauses.firstOrNull { it.end == null }?.start ?: today
                if (today - since >= 14) out += Insight.LongPause(h, today - since)
                continue
            }
            val cur = HabitMath.currentStreak(h, today, shield)
            val best = HabitMath.longestStreak(h, today, shield)
            if (cur >= 3 && cur == best) out += Insight.NewRecord(h, cur)
            else if (best >= 5 && cur >= best - 2 && cur < best) out += Insight.NearRecord(h, cur, best)
            if (h.goal.type != GoalType.WEEKLY && today - h.createdDay >= 27) {
                val recent = HabitMath.habitRate(h, today - 13, today - 1)
                val before = HabitMath.habitRate(h, today - 27, today - 14)
                if (recent != null && before != null && before - recent >= 25) out += Insight.Slipping(h, recent, before)
            }
            val rate = HabitMath.rate30(h, today)
            if (rate != null && today - h.createdDay >= 14) {
                if (rate < 40) out += Insight.TooHard(h, rate)
                else if (rate >= 85) out += Insight.Strong(h, rate)
            }
            val typical = HabitMath.typicalTime(h)
            if (!h.hasNotifications && typical != null) out += Insight.SuggestTime(h, (typical / 15) * 15)
        }
        if (today - first >= 21) {
            val rates = HabitMath.weekdayRates(habits, today)
            val known = rates.withIndex().filter { it.value != null }
            if (known.size >= 5) {
                val avg = known.sumOf { it.value!! } / known.size
                val weakest = known.minBy { it.value!! }
                if (avg - weakest.value!! >= 20) out += Insight.WeakDay(weakest.index + 1, weakest.value!!)
            }
        }
        return out.sortedByDescending { it.priority }.distinctBy { it::class to ((it as? Insight.Strong)?.habit?.id) }.take(5)
    }

    /**
     * Prompt for Gemini Nano. Facts only (numbers, names, the user's own goal text); the model is asked to answer
     * in [languageName] with a short, kind, concrete message. [question] is an optional free question from the user.
     */
    fun prompt(state: AppState, today: Long, languageName: String, styleHint: String, question: String?): String {
        val b = StringBuilder()
        b.append("You are a warm, practical habit coach inside a habit tracker app. ")
        b.append("Write in ").append(languageName).append(". Tone: ").append(styleHint).append(". ")
        b.append("Keep it under 120 words, use at most 3 short bullet points, mention concrete habits by name, ")
        b.append("never shame the user, never give medical advice.\n\n")
        if (state.coachGoal.isNotBlank()) b.append("User's long-term goal: ").append(state.coachGoal.take(200)).append("\n")
        val (done, total) = HabitMath.dayProgress(state.habits, today)
        b.append("Today: ").append(done).append(" of ").append(total).append(" planned habits done.\n")
        b.append("Habits:\n")
        for (h in state.habits.take(12)) {
            b.append("- ").append(h.name.take(40))
            b.append(" | goal: ").append(goalText(h.goal))
            b.append(" | streak: ").append(HabitMath.currentStreak(h, today))
            b.append(" | best: ").append(HabitMath.longestStreak(h, today))
            b.append(" | 30-day rate: ").append(HabitMath.rate30(h, today)?.let { "$it%" } ?: "n/a")
            if (h.isPausedNow) b.append(" | paused")
            HabitMath.typicalTime(h)?.let { b.append(" | usually done at ").append(minutesLabel(it)) }
            val lastNote = h.entries.entries.filter { it.value.note.isNotBlank() }.maxByOrNull { it.key }?.value?.note
            if (lastNote != null) b.append(" | latest note: \"").append(lastNote.take(60)).append("\"")
            b.append("\n")
        }
        val weekday = HabitMath.weekdayRates(state.habits, today)
        if (weekday.any { it != null }) {
            val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            b.append("Rate by weekday: ").append(weekday.mapIndexed { i, r -> "${names[i]} ${r?.let { "$it%" } ?: "-"}" }.joinToString(", ")).append("\n")
        }
        if (!question.isNullOrBlank()) {
            b.append("\nThe user asks: ").append(question.take(300)).append("\nAnswer this question using the data above.")
        } else {
            b.append("\nGive today's coaching: one thing to praise, one small next step, and one tip to make it easier.")
        }
        return b.toString()
    }

    private fun goalText(g: Goal): String = when (g.type) {
        GoalType.CHECK -> "do it"
        GoalType.COUNT -> "${g.target} times a day"
        GoalType.AMOUNT -> "${g.target} ${g.unit} a day"
        GoalType.WEEKLY -> "${g.target} days a week"
    }
}
