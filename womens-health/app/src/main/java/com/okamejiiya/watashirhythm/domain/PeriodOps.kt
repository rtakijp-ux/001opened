package com.okamejiiya.watashirhythm.domain

/**
 * Editing the list of periods. Periods are kept sorted by start and never overlap.
 * Days that are only one day apart are merged, so a forgotten day does not split a period in two.
 */
object PeriodOps {

    fun normalize(periods: List<Period>, typicalPeriod: Int, today: Long): List<Period> {
        val sorted = periods.sortedBy { it.start }
        val out = ArrayList<Period>()
        for (p in sorted) {
            val last = out.lastOrNull()
            if (last != null && p.start <= last.lastDay(typicalPeriod, today) + 2) {
                val end = when {
                    p.end == null -> null
                    last.end == null -> p.end
                    else -> maxOf(last.end, p.end)
                }
                out[out.size - 1] = Period(last.start, end)
            } else {
                out.add(p)
            }
        }
        return out
    }

    /** "My period started" on [day]. If a period ended just before, it continues instead. */
    fun start(periods: List<Period>, day: Long, typicalPeriod: Int, today: Long): List<Period> {
        if (periods.any { it.contains(day, typicalPeriod, today) && it.end == null }) return periods
        val inside = periods.firstOrNull { day >= it.start && it.end != null && day <= it.end }
        if (inside != null) return periods
        return normalize(periods + Period(day, null), typicalPeriod, today)
    }

    /** "My period ended" on [day]: closes the latest period that started on or before that day. */
    fun end(periods: List<Period>, day: Long, typicalPeriod: Int, today: Long): List<Period> {
        val target = periods.filter { it.start <= day }.maxByOrNull { it.start } ?: return periods
        return normalize(periods.map { if (it == target) Period(it.start, day) else it }, typicalPeriod, today)
    }

    /** Calendar editing: marks or unmarks a single day as a period day. */
    fun setDay(periods: List<Period>, day: Long, isPeriod: Boolean, typicalPeriod: Int, today: Long): List<Period> {
        // Ongoing periods are closed at their displayed last day so single-day edits behave predictably.
        val closed = periods.map { if (it.end == null && it.lastDay(typicalPeriod, today) < today) Period(it.start, it.lastDay(typicalPeriod, today)) else it }
        val hit = closed.firstOrNull { day >= it.start && day <= (it.end ?: today) }
        if (isPeriod) {
            if (hit != null) return closed
            return normalize(closed + Period(day, day), typicalPeriod, today)
        }
        if (hit == null) return closed
        val end = hit.end ?: today
        val rest = closed - hit
        val pieces = buildList {
            if (day > hit.start) add(Period(hit.start, day - 1))
            if (day < end) add(Period(day + 1, if (hit.end == null) null else end))
        }
        return (rest + pieces).sortedBy { it.start }
    }

    fun ongoing(periods: List<Period>, typicalPeriod: Int, today: Long): Period? =
        periods.lastOrNull { it.end == null && it.start <= today && today - it.start < 15 }
}
