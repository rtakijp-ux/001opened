package com.okamejiiya.kotsukotsu.data

import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.domain.minutesLabel
import java.time.LocalDate

/** Premium: all records as CSV (one row per habit and day) for spreadsheets. */
object CsvExport {
    fun build(state: AppState): String {
        val sb = StringBuilder("date,habit,value,target,unit,done,time,note\n")
        val rows = state.habits.flatMap { h -> h.entries.map { (day, e) -> Triple(day, h, e) } }.sortedWith(compareBy({ it.first }, { it.second.id }))
        for ((day, h, e) in rows) {
            sb.append(LocalDate.ofEpochDay(day)).append(',')
                .append(q(h.name)).append(',')
                .append(e.value).append(',')
                .append(h.goal.dailyTarget).append(',')
                .append(q(h.goal.unit)).append(',')
                .append(if (HabitMath.isDone(h, day)) 1 else 0).append(',')
                .append(e.time?.let { minutesLabel(it) } ?: "").append(',')
                .append(q(e.note)).append('\n')
        }
        return sb.toString()
    }

    private fun q(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
}
