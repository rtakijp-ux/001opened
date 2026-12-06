package com.okamejiiya.watashirhythm.domain

/** What the user exchanged, kept in the profile. Earnings are not stored: they are recomputed from the records. */
enum class SpendKind(val bronze: Int = 0, val silver: Int = 0, val gold: Int = 0, val tickets: Int = 0, val affinity: Int) {
    /** 5 bronze coins → a snack for the character. */
    SNACK(bronze = 5, affinity = 1),
    /** 3 silver coins → a feast. */
    FEAST(silver = 3, affinity = 3),
    /** 1 gold coin → a special present. */
    PRESENT(gold = 1, affinity = 5),
    /** 2 rest tickets → food that helps the character grow (spec 4.5.1). */
    TICKET_FOOD(tickets = 2, affinity = 2),
}

data class Spend(val day: Long, val kind: SpendKind, val characterId: String)

enum class RewardEvent {
    BRONZE, SILVER, GOLD_WEEK, GOLD_MONTH, TICKET_START, TICKET_WEEK, TICKET_MONTH, TICKET_FULL,
    REST_USED, CARE_DAY, STREAK_RESET, WELCOME_BACK, SPENT,
}

data class RewardLog(val day: Long, val event: RewardEvent, val amount: Int = 1)

data class RewardState(
    val bronze: Int,
    val silver: Int,
    val gold: Int,
    val tickets: Int,
    val streak: Int,
    val bestStreak: Int,
    val recordedToday: Boolean,
    /** Affinity points per character id. */
    val affinity: Map<String, Int>,
    /** Newest first. */
    val log: List<RewardLog>,
) {
    fun canAfford(k: SpendKind) = bronze >= k.bronze && silver >= k.silver && gold >= k.gold && tickets >= k.tickets
}

/**
 * Coins, streaks and rest tickets (spec 4.5, 4.5.1), recomputed by walking the days from the start.
 *
 * - Bronze: any record that day. Silver: three or more kinds recorded that day. Gold: every 7th streak day,
 *   and one more every 30th. Coming back after 3+ missed days: "welcome back" bronze ×2.
 * - Rest tickets: 3 at the start, +1 every 7th streak day, +2 every 30th; at most [MAX_TICKETS].
 * - A missed day uses a ticket automatically (max [REST_PER_WEEK] per week, and only for the first
 *   [MAX_REST_RUN] missed days in a row). Days inside a recorded period are "care days" and never
 *   break the streak. Nothing is ever taken away for missing days.
 */
object Rewards {
    const val MAX_TICKETS = 10
    const val REST_PER_WEEK = 2
    const val MAX_REST_RUN = 2
    const val START_TICKETS = 3
    const val POINTS_PER_LEVEL = 15
    const val MAX_LEVEL = 10

    fun startDay(state: AppState, today: Long): Long =
        state.profile.startedOn ?: state.profile.modeSince ?: state.logs.keys.minOrNull() ?: today

    fun kindsRecorded(l: DayLog?): Int {
        if (l == null) return 0
        var n = 0
        if (l.flow != Flow.NONE) n++
        if (l.bbtC != null) n++
        if (l.mucus != Mucus.NONE || l.lh != LhResult.NONE) n++
        if (l.symptoms.isNotEmpty() || l.mood != null) n++
        if (l.weightKg != null || l.bodyFatPct != null) n++
        if (l.pillTaken != null || l.pregnancyTest != null) n++
        if (l.sex != SexLog.NONE) n++
        if (l.note.isNotBlank()) n++
        return n
    }

    private fun inPeriod(state: AppState, day: Long, today: Long): Boolean =
        state.periods.any { day >= it.start && day <= (it.end ?: today) }

    fun compute(state: AppState, today: Long): RewardState {
        val start = startDay(state, today)
        var bronze = 0; var silver = 0; var gold = 0
        var tickets = 0; var streak = 0; var best = 0
        var missedRun = 0
        val restWeek = mutableMapOf<Long, Int>()
        val affinity = mutableMapOf<String, Int>()
        val log = mutableListOf<RewardLog>()
        val spends = state.profile.spends.groupBy { it.day }

        fun addTickets(n: Int, day: Long, ev: RewardEvent) {
            val room = MAX_TICKETS - tickets
            val got = minOf(n, room)
            if (got > 0) { tickets += got; log += RewardLog(day, ev, got) }
            if (got < n) log += RewardLog(day, RewardEvent.TICKET_FULL, n - got)
        }

        addTickets(START_TICKETS, start, RewardEvent.TICKET_START)
        var d = start
        while (d <= today) {
            val l = state.logs[d]
            val recorded = (l != null && !l.isEmpty) || state.periods.any { it.start == d || it.end == d }
            if (recorded) {
                if (missedRun >= 3) { bronze += 2; log += RewardLog(d, RewardEvent.WELCOME_BACK, 2) }
                missedRun = 0
                streak++
                best = maxOf(best, streak)
                bronze++; log += RewardLog(d, RewardEvent.BRONZE)
                if (kindsRecorded(l) >= 3) { silver++; log += RewardLog(d, RewardEvent.SILVER) }
                if (streak % 7 == 0) { gold++; log += RewardLog(d, RewardEvent.GOLD_WEEK); addTickets(1, d, RewardEvent.TICKET_WEEK) }
                if (streak % 30 == 0) { gold++; log += RewardLog(d, RewardEvent.GOLD_MONTH); addTickets(2, d, RewardEvent.TICKET_MONTH) }
            } else if (d < today) {
                // Today is still in progress, so only past days can be "missed".
                val week = Math.floorDiv(d + 3, 7) // epoch day 0 was a Thursday → weeks start on Monday
                when {
                    inPeriod(state, d, today) -> log += RewardLog(d, RewardEvent.CARE_DAY, 0)
                    tickets > 0 && missedRun < MAX_REST_RUN && (restWeek[week] ?: 0) < REST_PER_WEEK -> {
                        tickets--; restWeek[week] = (restWeek[week] ?: 0) + 1
                        missedRun++
                        log += RewardLog(d, RewardEvent.REST_USED)
                    }
                    else -> {
                        if (streak > 0) log += RewardLog(d, RewardEvent.STREAK_RESET, streak)
                        streak = 0
                        missedRun++
                    }
                }
            }
            spends[d]?.forEach { sp ->
                val k = sp.kind
                if (bronze >= k.bronze && silver >= k.silver && gold >= k.gold && tickets >= k.tickets) {
                    bronze -= k.bronze; silver -= k.silver; gold -= k.gold; tickets -= k.tickets
                    affinity[sp.characterId] = (affinity[sp.characterId] ?: 0) + k.affinity
                    log += RewardLog(d, RewardEvent.SPENT, k.affinity)
                }
            }
            d++
        }
        val todayLog = state.logs[today]
        return RewardState(
            bronze, silver, gold, tickets, streak, best,
            recordedToday = (todayLog != null && !todayLog.isEmpty) || state.periods.any { it.start == today || it.end == today },
            affinity = affinity, log = log.asReversed().toList(),
        )
    }

    /** Level 1..10 from affinity points, and points into the current level. */
    fun level(points: Int): Pair<Int, Int> {
        val lv = (points / POINTS_PER_LEVEL + 1).coerceAtMost(MAX_LEVEL)
        val into = if (lv == MAX_LEVEL) POINTS_PER_LEVEL else points % POINTS_PER_LEVEL
        return lv to into
    }
}
