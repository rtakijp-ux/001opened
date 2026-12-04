package com.okamejiiya.blackcam.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/** Text burned into the video (P7). */
object OverlayText {
    fun format(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        latitude: Double? = null,
        longitude: Double? = null,
        speedMps: Float? = null,
    ): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        sdf.timeZone = timeZone
        val sb = StringBuilder(sdf.format(Date(millis)))
        if (speedMps != null && speedMps >= 0f) {
            sb.append("  ").append((speedMps * 3.6f).roundToInt()).append(" km/h")
        }
        if (latitude != null && longitude != null) {
            sb.append("  ").append(coordinate(latitude, 'N', 'S')).append(' ').append(coordinate(longitude, 'E', 'W'))
        }
        return sb.toString()
    }

    private fun coordinate(v: Double, pos: Char, neg: Char): String =
        "%.4f%c".format(Locale.US, abs(v), if (v >= 0) pos else neg)

    /**
     * Corner of the encoded frame that appears as the bottom-left corner after the player applies the
     * rotation [hintDegrees] (clockwise). Returns (rightSide, topSide) in frame coordinates.
     */
    fun frameCornerForDisplayBottomLeft(hintDegrees: Int): Pair<Boolean, Boolean> = when (((hintDegrees % 360) + 360) % 360) {
        90 -> Pair(true, false)   // bottom-right of the frame
        180 -> Pair(true, true)   // top-right
        270 -> Pair(false, true)  // top-left
        else -> Pair(false, false) // bottom-left
    }
}
