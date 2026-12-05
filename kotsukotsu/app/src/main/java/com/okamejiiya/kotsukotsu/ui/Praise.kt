package com.okamejiiya.kotsukotsu.ui

import android.content.Context
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.domain.Avatar
import com.okamejiiya.kotsukotsu.domain.PraiseStyle
import kotlin.random.Random

/** What happened, so the right kind of praise can be picked. */
enum class PraiseKind { DONE, ALL_DONE, STREAK, IDLE }

/** Streak lengths that get a special message. */
val STREAK_MILESTONES = setOf(3, 7, 14, 21, 30, 50, 66, 100, 150, 200, 365, 500, 1000)

object Praise {
    private fun arrayForAvatar(avatar: Avatar, kind: PraiseKind): Int? = when (avatar) {
        Avatar.NONE -> null
        Avatar.HINA -> when (kind) {
            PraiseKind.DONE -> R.array.praise_hina_done
            PraiseKind.ALL_DONE -> R.array.praise_hina_all
            PraiseKind.STREAK -> R.array.praise_hina_streak
            PraiseKind.IDLE -> R.array.praise_hina_idle
        }
        Avatar.SORA -> when (kind) {
            PraiseKind.DONE -> R.array.praise_sora_done
            PraiseKind.ALL_DONE -> R.array.praise_sora_all
            PraiseKind.STREAK -> R.array.praise_sora_streak
            PraiseKind.IDLE -> R.array.praise_sora_idle
        }
        Avatar.GOU -> when (kind) {
            PraiseKind.DONE -> R.array.praise_gou_done
            PraiseKind.ALL_DONE -> R.array.praise_gou_all
            PraiseKind.STREAK -> R.array.praise_gou_streak
            PraiseKind.IDLE -> R.array.praise_gou_idle
        }
        Avatar.REIKA -> when (kind) {
            PraiseKind.DONE -> R.array.praise_reika_done
            PraiseKind.ALL_DONE -> R.array.praise_reika_all
            PraiseKind.STREAK -> R.array.praise_reika_streak
            PraiseKind.IDLE -> R.array.praise_reika_idle
        }
        Avatar.PIPPO -> when (kind) {
            PraiseKind.DONE -> R.array.praise_pippo_done
            PraiseKind.ALL_DONE -> R.array.praise_pippo_all
            PraiseKind.STREAK -> R.array.praise_pippo_streak
            PraiseKind.IDLE -> R.array.praise_pippo_idle
        }
        Avatar.KORO -> when (kind) {
            PraiseKind.DONE -> R.array.praise_koro_done
            PraiseKind.ALL_DONE -> R.array.praise_koro_all
            PraiseKind.STREAK -> R.array.praise_koro_streak
            PraiseKind.IDLE -> R.array.praise_koro_idle
        }
        Avatar.MOCHI -> when (kind) {
            PraiseKind.DONE -> R.array.praise_mochi_done
            PraiseKind.ALL_DONE -> R.array.praise_mochi_all
            PraiseKind.STREAK -> R.array.praise_mochi_streak
            PraiseKind.IDLE -> R.array.praise_mochi_idle
        }
        Avatar.MOYAPPI -> when (kind) {
            PraiseKind.DONE -> R.array.praise_moyappi_done
            PraiseKind.ALL_DONE -> R.array.praise_moyappi_all
            PraiseKind.STREAK -> R.array.praise_moyappi_streak
            PraiseKind.IDLE -> R.array.praise_moyappi_idle
        }
        Avatar.BONYO -> when (kind) {
            PraiseKind.DONE -> R.array.praise_bonyo_done
            PraiseKind.ALL_DONE -> R.array.praise_bonyo_all
            PraiseKind.STREAK -> R.array.praise_bonyo_streak
            PraiseKind.IDLE -> R.array.praise_bonyo_idle
        }
    }

    private fun arrayForStyle(style: PraiseStyle, kind: PraiseKind): Int = when (style) {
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

    /**
     * Picks a line in the active character's unique voice.
     * When [avatar] is [Avatar.NONE], falls back to [fallbackStyle].
     * STREAK lines contain %1$d for the streak length (unit-agnostic for daily and weekly habits).
     */
    fun line(
        context: Context,
        avatar: Avatar,
        fallbackStyle: PraiseStyle,
        kind: PraiseKind,
        streak: Int = 0,
        seed: Int? = null,
    ): String {
        val arrayRes = arrayForAvatar(avatar, kind) ?: arrayForStyle(fallbackStyle, kind)
        val lines = context.resources.getStringArray(arrayRes)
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

    fun avatarTagline(avatar: Avatar): Int? = when (avatar) {
        Avatar.NONE -> null
        Avatar.HINA -> R.string.avatar_tag_hina
        Avatar.SORA -> R.string.avatar_tag_sora
        Avatar.GOU -> R.string.avatar_tag_gou
        Avatar.REIKA -> R.string.avatar_tag_reika
        Avatar.PIPPO -> R.string.avatar_tag_pippo
        Avatar.KORO -> R.string.avatar_tag_koro
        Avatar.MOCHI -> R.string.avatar_tag_mochi
        Avatar.MOYAPPI -> R.string.avatar_tag_moyappi
        Avatar.BONYO -> R.string.avatar_tag_bonyo
    }

    /** Tone prompt for Gemini Nano so on-device AI coaching matches the active character's voice. */
    fun coachStyleHint(avatar: Avatar, fallbackStyle: PraiseStyle): String = when (avatar) {
        Avatar.HINA -> "warm, gentle, and reassuring like a kind older sister"
        Avatar.SORA -> "casual, relaxed, and friendly like a laid-back best buddy"
        Avatar.GOU -> "firm, passionate, and no-excuses like a tough but caring sports coach"
        Avatar.REIKA -> "cool, crisp, polite, and strict like a sharp intellectual mentor"
        Avatar.PIPPO -> "calm, analytical, non-emotional yet warmly encouraging like a friendly companion robot"
        Avatar.KORO -> "pure, earnest, and adorably cheerful like an enthusiastic little puppy"
        Avatar.MOCHI -> "laid-back, slightly aloof yet affectionate like a cozy cat"
        Avatar.MOYAPPI -> "quirky, surreal, and mysteriously wise like a weird-cute forest creature"
        Avatar.BONYO -> "ultra-chill, goofy, and delightfully laid-back like a squishy relaxed mascot"
        Avatar.NONE -> when (fallbackStyle) {
            PraiseStyle.GENTLE -> "gentle and warm"
            PraiseStyle.ENERGETIC -> "energetic and cheerful, with exclamation marks"
            PraiseStyle.BUTLER -> "polite like a devoted butler"
            PraiseStyle.COACH -> "like a firm but caring sports coach"
            PraiseStyle.POET -> "poetic, with a short nature metaphor"
        }
    }
}
