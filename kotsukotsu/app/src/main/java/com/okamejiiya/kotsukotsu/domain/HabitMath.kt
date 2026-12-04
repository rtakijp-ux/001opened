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
    fun currentStreak(h: Habit, today: Long): Int {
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
        while (d >= first) {
            if (isDone(h, d)) n++ else if (isScheduled(h, d)) break
            d--
        }
        return n
    }

    /** Longest streak with the same rules. Today not being done yet never breaks it. */
    fun longestStreak(h: Habit, today: Long): Int {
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
        for (d in firstDay(h)..today) {
            if (isDone(h, d)) {
                run++; best = maxOf(best, run)
            } else if (isScheduled(h, d) && d != today) run = 0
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

    // ---------- reminders ----------

    private fun canRemindOn(h: Habit, day: Long): Boolean {
        if (day < h.createdDay || isPaused(h, day)) return false
        return if (h.goal.type == GoalType.WEEKLY) dayOfWeek(day) in h.days else isScheduled(h, day)
    }

    /** The next reminder time within 7 days, on a day the habit is planned. */
    fun nextReminder(h: Habit, now: LocalDateTime, dayStartHour: Int): LocalDateTime? {
        val minutes = h.reminderMinutes ?: return null
        for (i in 0..7) {
            val at = now.toLocalDate().plusDays(i.toLong()).atStartOfDay().plusMinutes(minutes.toLong())
            if (!at.isAfter(now)) continue
            if (canRemindOn(h, logicalDay(at, dayStartHour))) return at
        }
        return null
    }

    /** Remind only when today's goal is not done yet (and, for weekly goals, the week is not met). */
    fun shouldNotify(h: Habit, now: LocalDateTime, dayStartHour: Int): Boolean {
        val day = logicalDay(now, dayStartHour)
        if (!canRemindOn(h, day) || isDone(h, day)) return false
        if (h.goal.type == GoalType.WEEKLY && weekMet(h, weekStart(day))) return false
        return true
    }
}
