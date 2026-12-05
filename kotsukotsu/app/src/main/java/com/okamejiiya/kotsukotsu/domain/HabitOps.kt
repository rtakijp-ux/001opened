package com.okamejiiya.kotsukotsu.domain

/** Pure edits on a habit's records. */
object HabitOps {

    /** Calendar/check toggle: done → cleared (the note is kept), not done → reaches the daily target. */
    fun toggle(h: Habit, day: Long, time: Int? = null): Habit =
        if (HabitMath.isDone(h, day)) setValue(h, day, 0) else setValue(h, day, h.goal.dailyTarget, time)

    /** "+1" for COUNT goals; once done, the next tap starts over (undo). */
    fun tap(h: Habit, day: Long, time: Int? = null): Habit = when (h.goal.type) {
        GoalType.COUNT -> {
            val v = HabitMath.value(h, day)
            if (v >= h.goal.dailyTarget) setValue(h, day, 0) else setValue(h, day, v + 1, time)
        }
        else -> toggle(h, day, time)
    }

    /** Adds [amount] to a day (notification button, widget, focus timer). */
    fun add(h: Habit, day: Long, amount: Int, time: Int? = null): Habit =
        setValue(h, day, HabitMath.value(h, day) + amount, time)

    /** Raises a day to its target if it is below it. */
    fun complete(h: Habit, day: Long, time: Int? = null): Habit =
        setValue(h, day, maxOf(HabitMath.value(h, day), h.goal.dailyTarget), time)

    /** Sets the value for a day. Recording a day before the start day moves the start day back. */
    fun setValue(h: Habit, day: Long, value: Int, time: Int? = null): Habit {
        val old = h.entries[day]
        val note = old?.note.orEmpty()
        val keepTime = if (value > 0) time ?: old?.time else null
        val entries = if (value <= 0 && note.isBlank()) h.entries - day
        else h.entries + (day to Entry(value.coerceAtLeast(0), note, keepTime))
        val created = if (value > 0 && day < h.createdDay) day else h.createdDay
        return h.copy(entries = entries, createdDay = created)
    }

    fun setNote(h: Habit, day: Long, note: String): Habit {
        val old = h.entries[day] ?: Entry(0, "")
        val trimmed = note.trim()
        val entries = if (old.value <= 0 && trimmed.isEmpty()) h.entries - day
        else h.entries + (day to old.copy(note = trimmed))
        return h.copy(entries = entries)
    }

    /** P4: pause from today. Paused days are skipped by streaks and rates. */
    fun pause(h: Habit, today: Long): Habit =
        if (h.isPausedNow) h else h.copy(pauses = h.pauses + Pause(today, null))

    /** P4: resume today (the pause ends yesterday; a pause started today disappears). */
    fun resume(h: Habit, today: Long): Habit {
        val pauses = h.pauses.mapNotNull { p ->
            if (p.end != null) p else if (today - 1 < p.start) null else p.copy(end = today - 1)
        }
        return h.copy(pauses = pauses)
    }

    fun move(list: List<Habit>, from: Int, to: Int): List<Habit> {
        if (from !in list.indices || to !in list.indices || from == to) return list
        val m = list.toMutableList()
        val item = m.removeAt(from)
        m.add(to, item)
        return m
    }

    /** Notes for the detail screen, newest first. */
    fun notes(h: Habit): List<Pair<Long, String>> =
        h.entries.filter { it.value.note.isNotBlank() }.map { it.key to it.value.note }.sortedByDescending { it.first }
}
