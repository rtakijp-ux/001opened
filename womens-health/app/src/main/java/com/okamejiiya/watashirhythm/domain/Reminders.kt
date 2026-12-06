package com.okamejiiya.watashirhythm.domain

/** Kinds of reminders (spec 3.6). */
enum class ReminderKind {
    PERIOD_SOON, PERIOD_DAY, PMS, FERTILE, BBT, PILL, PILL_LATE, PREG_TEST, DAILY_LOG,
}

/** Minutes are minutes after midnight, local time. */
data class ReminderSettings(
    /** Master switch; turned on from Settings (asks for the notification permission). */
    val enabled: Boolean = false,
    val period: Boolean = true,
    val pms: Boolean = true,
    val fertile: Boolean = true,
    val pregTest: Boolean = true,
    val bbt: Boolean = false,
    val bbtMinute: Int = 6 * 60 + 30,
    val pill: Boolean = false,
    val pillMinute: Int = 21 * 60,
    /** Follow-up when the pill is not marked as taken; 0 = off. */
    val pillLateMinutes: Int = 120,
    val dailyLog: Boolean = false,
    val dailyLogMinute: Int = 21 * 60 + 30,
    /** Time for date-based reminders (period, PMS, fertile window, pregnancy test). */
    val generalMinute: Int = 8 * 60,
    /** Default: the text does not say what the reminder is about (lock screens always get the hidden version). */
    val discreet: Boolean = true,
)

data class Due(val kind: ReminderKind, val day: Long, val minute: Int) {
    val key: Long get() = day * 24 * 60 + minute
}

object Reminders {
    private val CYCLE_MODES = setOf(Mode.NORMAL, Mode.AVOID, Mode.TTC)

    /**
     * Reminders that would fire on [day], before checking whether they are still needed at that moment
     * (pill taken, something logged). Date-based reminders come from the current prediction.
     */
    fun onDay(state: AppState, p: CyclePredictor.Prediction, day: Long): List<Due> {
        val s = state.profile.reminders
        if (!s.enabled) return emptyList()
        val mode = state.profile.mode
        val out = mutableListOf<Due>()
        val g = s.generalMinute
        val ongoing = state.periods.lastOrNull()?.let { it.end == null || it.end >= p.today } == true
        if (mode in CYCLE_MODES && p.nextPeriod != null) {
            val next = p.nextPeriod
            if (s.period && day == next - 2 && day >= p.today) out += Due(ReminderKind.PERIOD_SOON, day, g)
            if (s.period && day == next && !ongoing) out += Due(ReminderKind.PERIOD_DAY, day, g)
            if (s.pms && day == next - 7 && !ongoing) out += Due(ReminderKind.PMS, day, g)
            val fs = p.fertileStart
            if (s.fertile && fs != null && day == fs && (mode == Mode.TTC || mode == Mode.AVOID || mode == Mode.NORMAL)) {
                out += Due(ReminderKind.FERTILE, day, g)
            }
            // A pregnancy test is reliable from about one week after the expected period.
            if (s.pregTest && (mode == Mode.TTC || mode == Mode.AVOID) && day == next + 7) out += Due(ReminderKind.PREG_TEST, day, g)
        }
        if (s.bbt && mode in CYCLE_MODES) out += Due(ReminderKind.BBT, day, s.bbtMinute)
        if (s.pill && mode != Mode.PREGNANT) {
            out += Due(ReminderKind.PILL, day, s.pillMinute)
            if (s.pillLateMinutes > 0 && s.pillMinute + s.pillLateMinutes < 24 * 60) {
                out += Due(ReminderKind.PILL_LATE, day, s.pillMinute + s.pillLateMinutes)
            }
        }
        if (s.dailyLog) out += Due(ReminderKind.DAILY_LOG, day, s.dailyLogMinute)
        return out
    }

    /** The earliest reminders strictly after now (all that share that moment), looking up to [horizon] days ahead. */
    fun next(state: AppState, p: CyclePredictor.Prediction, today: Long, nowMinute: Int, horizon: Int = 60): List<Due> {
        for (d in today..today + horizon) {
            val dues = onDay(state, p, d).filter { d > today || it.minute > nowMinute }
            if (dues.isNotEmpty()) {
                val first = dues.minOf { it.key }
                return dues.filter { it.key == first }
            }
        }
        return emptyList()
    }

    /** Checked at the moment a reminder fires: skip it when it is no longer needed. */
    fun stillNeeded(state: AppState, due: Due): Boolean {
        val log = state.logs[due.day]
        return when (due.kind) {
            ReminderKind.PILL, ReminderKind.PILL_LATE -> log?.pillTaken != true
            ReminderKind.BBT -> log?.bbtC == null
            ReminderKind.DAILY_LOG -> log == null || log.isEmpty
            ReminderKind.PREG_TEST -> state.periods.none { it.start in (due.day - 7)..due.day }
            else -> true
        }
    }
}
