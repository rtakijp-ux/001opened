package com.okamejiiya.watashirhythm.ui

import android.text.format.DateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Date text in the user's language ("12月5日" / "Dec 5"). */
object Fmt {
    private fun pattern(skeleton: String): DateTimeFormatter {
        val locale = Locale.getDefault()
        return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }

    fun md(day: Long): String = LocalDate.ofEpochDay(day).format(pattern("MMMd"))
    fun mdw(day: Long): String = LocalDate.ofEpochDay(day).format(pattern("MMMdEEE"))
    fun ymd(day: Long): String = LocalDate.ofEpochDay(day).format(pattern("yMMMd"))
    fun ym(day: Long): String = LocalDate.ofEpochDay(day).format(pattern("yMMMM"))
    fun one(x: Double): String = String.format(Locale.getDefault(), "%.1f", x)
    fun two(x: Double): String = String.format(Locale.getDefault(), "%.2f", x)

    /** Accepts both "36.5" and "36,5". */
    fun parse(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()
}

fun todayEpochDay(): Long = LocalDate.now().toEpochDay()
