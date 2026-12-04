package com.okamejiiya.kotsukotsu.ui

import android.content.Context
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.domain.PraiseStyle
import kotlin.random.Random

/** What happened, so the right kind of praise can be picked. */
enum class PraiseKind { DONE, ALL_DONE, STREAK, IDLE }

/** Streak lengths that get a special message. */
val STREAK_MILESTONES = setOf(3, 7, 14, 21, 30, 50, 66, 100, 150, 200, 365, 500, 1000)

object Praise {
    private fun arrayFor(style: PraiseStyle, kind: PraiseKind): Int = when (style) {
        PraiseStyle.GENTLE -> when (kind) {
            PraiseKind.DONE -> R.array.praise_gentle_done
            PraiseKind.ALL_DONE -> R.array.praise_gentle_all
            PraiseKind.STREAK -> R.array.praise_gentle_streak
            PraiseKind.IDLE -> R.array.praise_gentle_idle
        }
        PraiseStyle.ENERGETIC -> when (kind) {
            PraiseKind.DONE -> R.array.praise_energetic_done
            PraiseKind.ALL_DONE -> R.array.praise_energetic_all
            PraiseKind.STREAK -> R.array.praise_energetic_streak
            PraiseKind.IDLE -> R.array.praise_energetic_idle
        }
        PraiseStyle.BUTLER -> when (kind) {
            PraiseKind.DONE -> R.array.praise_butler_done
            PraiseKind.ALL_DONE -> R.array.praise_butler_all
            PraiseKind.STREAK -> R.array.praise_butler_streak
            PraiseKind.IDLE -> R.array.praise_butler_idle
        }
        PraiseStyle.COACH -> when (kind) {
            PraiseKind.DONE -> R.array.praise_coach_done
            PraiseKind.ALL_DONE -> R.array.praise_coach_all
            PraiseKind.STREAK -> R.array.praise_coach_streak
            PraiseKind.IDLE -> R.array.praise_coach_idle
        }
        PraiseStyle.POET -> when (kind) {
            PraiseKind.DONE -> R.array.praise_poet_done
            PraiseKind.ALL_DONE -> R.array.praise_poet_all
            PraiseKind.STREAK -> R.array.praise_poet_streak
            PraiseKind.IDLE -> R.array.praise_poet_idle
        }
    }

    /** A random line; STREAK lines contain %1$d for the streak length. */
    fun line(context: Context, style: PraiseStyle, kind: PraiseKind, streak: Int = 0, seed: Int? = null): String {
        val lines = context.resources.getStringArray(arrayFor(style, kind))
        if (lines.isEmpty()) return ""
        val r = if (seed != null) Random(seed) else Random.Default
        val text = lines[r.nextInt(lines.size)]
        return if (kind == PraiseKind.STREAK) runCatching { String.format(text, streak) }.getOrDefault(text) else text
    }

    fun styleName(style: PraiseStyle): Int = when (style) {
        PraiseStyle.GENTLE -> R.string.style_gentle
        PraiseStyle.ENERGETIC -> R.string.style_energetic
        PraiseStyle.BUTLER -> R.string.style_butler
        PraiseStyle.COACH -> R.string.style_coach
        PraiseStyle.POET -> R.string.style_poet
    }
}
