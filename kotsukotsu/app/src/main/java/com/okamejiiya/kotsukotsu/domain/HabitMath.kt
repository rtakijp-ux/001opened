package com.okamejiiya.kotsukotsu.domain

import java.time.LocalDate
import java.time.LocalDateTime

/** Pure calculations shared by screens, reminders and the widget. All days are logical epochDays. */
object HabitMath {

    /** P2: the logical day for a wall-clock time when a day starts at [dayStartHour] (0–5). */
    fun logicalDay(now: LocalDateTime, dayStartHour: Int): Long =
        now.minusHours(dayStartHour.coerceIn(0, 5).toLong()).toLocalDate().toEpochDay()

    fun dayOfWeek(day: Long): Int = LocalDate.ofEpochDay(day).dayOfWeek.value

    fun weekStart(day: Long): Long = day - (dayOfWeek(day) - 1)

    fun isPaused(h: Habit, day: Long): Boolean =
        h.pauses.any { day >= it.start && (it.end == null || day <= it.end) }

    /** A day the habit is planned for. WEEKLY goals have no fixed days. */
    fun isScheduled(h: Habit, day: Long): Boolean =
        h.goal.type != GoalType.WEEKLY && day >= h.createdDay && dayOfWeek(day) in h.days && !isPaused(h, day)

    fun value(h: Habit, day: Long): Int = h.entries[day]?.value ?: 0

    fun isDone(h: Habit, day: Long): Boolean = value(h, day) >= h.goal.dailyTarget

    // ---------- weekly goals ----------

    fun weekCount(h: Habit, weekStart: Long, untilExclusive: Long = weekStart + 7): Int =
        (weekStart until minOf(weekStart + 7, untilExclusive)).count { isDone(h, it) }

    fun weekMet(h: Habit, weekStart: Long): Boolean = weekCount(h, weekStart) >= h.goal.target.coerceAtLeast(1)

    private fun weekFullyPaused(h: Habit, weekStart: Long): Boolean = (0..6).all { isPaused(h, weekStart + it) }

    // ---------- streaks ----------

    /**
     * Current streak. Daily: counting back from today (or yesterday when today is not done yet),
     * done days add one, a scheduled day that was missed ends it, other days are skipped
     * (rest days and paused days never break the streak; doing it anyway adds a bonus).
     * WEEKLY: the same in weeks.
     */
    fun currentStreak(h: Habit, today: Long, shield: Boolean = false): Int {
        if (h.goal.type == GoalType.WEEKLY) {
            val first = weekStart(firstDay(h))
            var w = weekStart(today).let { if (weekMet(h, it)) it else it - 7 }
            var n = 0
            while (w >= first) {
                if (weekMet(h, w)) n++ else if (!weekFullyPaused(h, w)) break
                w -= 7
            }
            return n
        }
        var d = if (isDone(h, today)) today else today - 1
        var n = 0
        val first = firstDay(h)
        val shieldWeeks = HashSet<Long>()
        while (d >= first) {
            if (isDone(h, d)) n++
            else if (isScheduled(h, d)) {
                // Streak shield (Premium): one missed planned day per week is forgiven.
                if (!(shield && shieldWeeks.add(weekStart(d)))) break
            }
            d--
        }
        return n
    }

    /** Longest streak with the same rules. Today not being done yet never breaks it. */
    fun longestStreak(h: Habit, today: Long, shield: Boolean = false): Int {
        var best = 0
        var run = 0
        if (h.goal.type == GoalType.WEEKLY) {
            var w = weekStart(firstDay(h))
            val current = weekStart(today)
            while (w <= current) {
                if (weekMet(h, w)) {
                    run++; best = maxOf(best, run)
                } else if (w != current && !weekFullyPaused(h, w)) run = 0
                w += 7
            }
            return best
        }
        val shieldWeeks = HashSet<Long>()
        for (d in firstDay(h)..today) {
            if (isDone(h, d)) {
                run++; best = maxOf(best, run)
            } else if (isScheduled(h, d) && d != today) {
                if (!(shield && shieldWeeks.add(weekStart(d)))) {
                    run = 0
                    shieldWeeks.clear()
                }
            }
        }
        return best
    }

    /** Earliest day that matters: the start day, or an earlier backfilled record. */
    fun firstDay(h: Habit): Long = minOf(h.createdDay, h.entries.keys.minOrNull() ?: h.createdDay)

    /**
     * Achievement rate (0–100) over the last 30 days: scheduled days that were done.
     * Today counts only when already done. Null when there is nothing scheduled.
     * WEEKLY: weeks that met the goal (the current week only when already met).
     */
    fun rate30(h: Habit, today: Long): Int? {
        val from = maxOf(h.createdDay, today - 29)
        if (h.goal.type == GoalType.WEEKLY) {
            var total = 0
            var met = 0
            var w = weekStart(from)
            val current = weekStart(today)
            while (w <= current) {
                val ok = weekMet(h, w)
                if (!weekFullyPaused(h, w) && (w != current || ok)) {
                    total++; if (ok) met++
                }
                w += 7
            }
            return if (total == 0) null else met * 100 / total
        }
        var total = 0
        var done = 0
        for (d in from..today) {
            if (!isScheduled(h, d)) continue
            val ok = isDone(h, d)
            if (d == today && !ok) continue
            total++
            if (ok) done++
        }
        return if (total == 0) null else done * 100 / total
    }

    fun totalDone(h: Habit): Int = h.entries.keys.count { isDone(h, it) }

    // ---------- today / progress ----------

    /** Whether the habit belongs in "today's habits" (planned) rather than the rest-day section. */
    fun isPlannedToday(h: Habit, day: Long): Boolean {
        if (isPaused(h, day) || day < h.createdDay) return false
        if (h.goal.type == GoalType.WEEKLY) {
            // Planned until the week's goal is met; once met, it stays visible only if done today.
            return isDone(h, day) || weekCount(h, weekStart(day), day) < h.goal.target.coerceAtLeast(1)
        }
        return isScheduled(h, day)
    }

    /** (done, planned) for a day, among habits that already existed that day. */
    fun dayProgress(habits: List<Habit>, day: Long): Pair<Int, Int> {
        var done = 0
        var total = 0
        for (h in habits) {
            if (!isPlannedToday(h, day)) continue
            total++
            if (isDone(h, day)) done++
        }
        return done to total
    }

    /** Percentage of planned habit-days that were done in [from]..[to]; null when nothing was planned. */
    fun rangeRate(habits: List<Habit>, from: Long, to: Long): Int? {
        var done = 0
        var total = 0
        for (d in from..to) {
            val (a, b) = dayProgress(habits, d)
            done += a; total += b
        }
        return if (total == 0) null else done * 100 / total
    }

    /**
     * Heatmap of the last [weeks] weeks (Monday-first columns, oldest first).
     * Each cell is the share (0–1) of planned habits done that day, or null for future/no-plan days.
     */
    fun heatmap(habits: List<Habit>, today: Long, weeks: Int = 15): List<List<Float?>> {
        val start = weekStart(today) - 7L * (weeks - 1)
        return (0 until weeks).map { w ->
            (0..6).map { i ->
                val d = start + 7L * w + i
                if (d > today) null else {
                    val (a, b) = dayProgress(habits, d)
                    if (b == 0) (if (a > 0) 1f else null) else a.toFloat() / b
                }
            }
        }
    }

    // ---------- notifications ----------

    enum class NotifyKind { DO, NUDGE }

    data class NotifyEvent(val at: LocalDateTime, val kind: NotifyKind)

    private fun canRemindOn(h: Habit, day: Long): Boolean {
        if (day < h.createdDay || isPaused(h, day)) return false
        return if (h.goal.type == GoalType.WEEKLY) dayOfWeek(day) in h.days else isScheduled(h, day)
    }

    /**
     * The next notification within 7 days on a planned day: either a "time to do it" (DO, several per day allowed)
     * or the "did you forget?" reminder (NUDGE). The same minute prefers NUDGE.
     */
    fun nextEvent(h: Habit, now: LocalDateTime, dayStartHour: Int): NotifyEvent? {
        val slots = h.doTimes.distinct().map { it to NotifyKind.DO } +
            listOfNotNull(h.nudgeMinutes?.let { it to NotifyKind.NUDGE })
        if (slots.isEmpty()) return null
        for (i in 0..7) {
            val date = now.toLocalDate().plusDays(i.toLong())
            val candidates = slots.map { (m, k) -> NotifyEvent(date.atStartOfDay().plusMinutes(m.toLong()), k) }
                .filter { it.at.isAfter(now) && canRemindOn(h, logicalDay(it.at, dayStartHour)) }
                .sortedWith(compareBy<NotifyEvent> { it.at }.thenByDescending { it.kind.ordinal })
            if (candidates.isNotEmpty()) return candidates.first()
        }
        return null
    }

    /** Backwards-compatible helper: the next notification time of any kind. */
    fun nextReminder(h: Habit, now: LocalDateTime, dayStartHour: Int): LocalDateTime? = nextEvent(h, now, dayStartHour)?.at

    /** Both kinds are sent only while today's goal is not done (and, for weekly goals, the week is not met). */
    fun shouldNotify(h: Habit, now: LocalDateTime, dayStartHour: Int): Boolean {
        val day = logicalDay(now, dayStartHour)
        if (!canRemindOn(h, day) || isDone(h, day)) return false
        if (h.goal.type == GoalType.WEEKLY && weekMet(h, weekStart(day))) return false
        return true
    }

    // ---------- detailed statistics (Premium) ----------

    /** Achievement rate per weekday (index 0 = Monday) over the last [days] days; null where nothing was planned. */
    fun weekdayRates(habits: List<Habit>, today: Long, days: Int = 84): List<Int?> {
        val done = IntArray(7)
        val total = IntArray(7)
        for (d in today - days + 1..today) {
            val (a, b) = dayProgress(habits, d)
            if (d == today && a < b) continue
            val i = dayOfWeek(d) - 1
            done[i] += a; total[i] += b
        }
        return (0..6).map { if (total[it] == 0) null else done[it] * 100 / total[it] }
    }

    /** Number of checks per 3-hour block of the day (8 buckets) from the recorded check times. */
    fun timeOfDay(habits: List<Habit>): List<Int> {
        val buckets = IntArray(8)
        for (h in habits) for (e in h.entries.values) {
            val t = e.time ?: continue
            if (e.value > 0) buckets[(t / 180).coerceIn(0, 7)]++
        }
        return buckets.toList()
    }

    /** Typical check time (median, minutes after midnight) for one habit, or null without data. */
    fun typicalTime(h: Habit): Int? {
        val times = h.entries.values.mapNotNull { e -> e.time.takeIf { e.value > 0 } }.sorted()
        return if (times.size < 3) null else times[times.size / 2]
    }

    /** Monthly achievement rates for the last [months] months (oldest first) as (yyyy*12+month-1, rate). */
    fun monthlyRates(habits: List<Habit>, today: Long, months: Int = 6): List<Pair<Int, Int?>> {
        val t = LocalDate.ofEpochDay(today)
        return (months - 1 downTo 0).map { back ->
            val m = t.minusMonths(back.toLong()).withDayOfMonth(1)
            val from = m.toEpochDay()
            val to = minOf(m.plusMonths(1).minusDays(1).toEpochDay(), today)
            (m.year * 12 + m.monthValue - 1) to rangeRate(habits, from, to)
        }
    }

    /** Rate over [from]..[to] for one habit (scheduled days only); null when nothing was planned. */
    fun habitRate(h: Habit, from: Long, to: Long): Int? {
        var total = 0
        var done = 0
        for (d in maxOf(from, h.createdDay)..to) {
            if (!isScheduled(h, d)) continue
            total++
            if (isDone(h, d)) done++
        }
        return if (total == 0) null else done * 100 / total
    }
}
