package com.okamejiiya.watashirhythm.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.okamejiiya.watashirhythm.domain.Emotion

/**
 * 2D placeholder faces drawn on top of the faceless avatar bodies (res/drawable/avatar_<id>.xml).
 * Coordinates are SVG path data around the face centre: eyes at x = ±8, mouth at y ≈ 10.
 * When real art exists (avatar_<id>_<emotion>.png) this overlay is not used.
 */
private class Part(val d: String, val color: Long, val stroke: Float = 0f, val alpha: Float = 1f) {
    val path: Path by lazy { PathParser().parsePathString(d).toPath() }
}

private const val INK = 0xFF2A1E1AL
private const val LIP = 0xFF9C5A4AL
private const val MOUTH = 0xFFB5524AL
private const val BLUSH = 0xFFF4A6A6L
private const val WATER = 0xFF7FC4F0L
private const val SKY = 0xFF6A7BA2L
private const val WHITE = 0xFFFFFFFFL

private val EYES = Part("M-10.4,0 a2.4,2.8 0 1,0 4.8,0 a2.4,2.8 0 1,0 -4.8,0 M5.6,0 a2.4,2.8 0 1,0 4.8,0 a2.4,2.8 0 1,0 -4.8,0", INK)
private val SHINE = Part("M-7.8,-1 a0.8,0.8 0 1,0 1.6,0 a0.8,0.8 0 1,0 -1.6,0 M8.2,-1 a0.8,0.8 0 1,0 1.6,0 a0.8,0.8 0 1,0 -1.6,0", WHITE)
private val EYES_ASIDE = Part("M-8.9,0.5 a2.4,2.6 0 1,0 4.8,0 a2.4,2.6 0 1,0 -4.8,0 M7.1,0.5 a2.4,2.6 0 1,0 4.8,0 a2.4,2.6 0 1,0 -4.8,0", INK)
private val EYES_HAPPY = Part("M-11,1 Q-8,-3 -5,1 M5,1 Q8,-3 11,1", INK, stroke = 1.5f)
private val EYES_SLEEPY = Part("M-11,0.5 Q-8,2.2 -5,0.5 M5,0.5 Q8,2.2 11,0.5", INK, stroke = 1.4f)
private val EYES_BLINK = Part("M-10.5,0.8 L-5.5,0.8 M5.5,0.8 L10.5,0.8", INK, stroke = 1.4f)
private val EYES_HALF = Part("M-10.4,-0.4 a2.4,2.4 0 0,0 4.8,0 Z M5.6,-0.4 a2.4,2.4 0 0,0 4.8,0 Z", INK)
private val LIDS = Part("M-11,-0.6 L-5,-0.6 M5,-0.6 L11,-0.6", INK, stroke = 1.3f)
private val BROWS_WORRIED = Part("M-11,-5 L-5,-7.5 M5,-7.5 L11,-5", INK, stroke = 1.1f)
private val BROWS_SMUG = Part("M-11,-5.5 L-5,-5.5 M5,-7 Q8,-9 11,-7", INK, stroke = 1.1f)
private val MOUTH_NEUTRAL = Part("M-4,10 Q0,11.5 4,10", LIP, stroke = 1.4f)
private val MOUTH_SMILE = Part("M-5,9 Q0,14 5,9", LIP, stroke = 1.5f)
private val MOUTH_OPEN = Part("M-5,9 Q0,17 5,9 Z", MOUTH)
private val MOUTH_WAVY = Part("M-3,11 q1.5,-1.5 3,0 q1.5,1.5 3,0", LIP, stroke = 1.3f)
private val MOUTH_FROWN = Part("M-3.5,12 Q0,9.5 3.5,12", LIP, stroke = 1.4f)
private val MOUTH_O = Part("M-1.4,11 a1.4,1.6 0 1,0 2.8,0 a1.4,1.6 0 1,0 -2.8,0", MOUTH)
private val MOUTH_SMIRK = Part("M-4,10.5 Q1,12 5,8.5", LIP, stroke = 1.4f)
private val CHEEKS = Part("M-16.5,6 a3.5,2 0 1,0 7,0 a3.5,2 0 1,0 -7,0 M9.5,6 a3.5,2 0 1,0 7,0 a3.5,2 0 1,0 -7,0", BLUSH, alpha = 0.6f)
private val CHEEKS_RED = Part("M-17,5.5 a4,2.5 0 1,0 8,0 a4,2.5 0 1,0 -8,0 M9,5.5 a4,2.5 0 1,0 8,0 a4,2.5 0 1,0 -8,0", BLUSH, alpha = 0.95f)
private val TEAR = Part("M10.5,2 q-2.4,4.6 0,6 q2.4,-1.4 0,-6 Z", WATER, alpha = 0.9f)
private val SWEAT = Part("M15,-9 q-1.6,3.2 0,4.2 q1.6,-1 0,-4.2 Z", WATER, alpha = 0.8f)
private val ZZ = Part("M16,-20 h4 l-4,4 h4 M22,-26 h3 l-3,3 h3", SKY, stroke = 1.1f)

private fun parts(e: Emotion, blink: Boolean, mascot: Boolean): List<Part> {
    val openEyes = if (blink) listOf(EYES_BLINK) else listOf(EYES, SHINE)
    val cheeks = if (mascot) listOf(CHEEKS) else emptyList()
    return when (e) {
        Emotion.NEUTRAL -> cheeks + openEyes + MOUTH_NEUTRAL
        Emotion.SMILE -> cheeks + openEyes + MOUTH_SMILE
        Emotion.HAPPY -> listOf(CHEEKS, EYES_HAPPY, MOUTH_OPEN)
        Emotion.SHY -> listOf(CHEEKS_RED) + (if (blink) listOf(EYES_BLINK) else listOf(EYES_ASIDE)) + MOUTH_WAVY + SWEAT
        Emotion.WORRIED -> cheeks + BROWS_WORRIED + openEyes + MOUTH_FROWN
        Emotion.TEARY -> listOf(CHEEKS) + BROWS_WORRIED + EYES + SHINE + TEAR + MOUTH_SMILE
        Emotion.SLEEPY -> cheeks + EYES_SLEEPY + MOUTH_O + ZZ
        Emotion.SMUG -> cheeks + BROWS_SMUG + (if (blink) listOf(EYES_BLINK) else listOf(EYES_HALF, LIDS)) + MOUTH_SMIRK
    }
}

/** Draws [e] on a canvas of any size, matching the 100×100 viewport of the avatar bodies. */
fun DrawScope.drawFace(e: Emotion, blink: Boolean, mascot: Boolean) {
    val k = size.minDimension / 100f
    val centre = if (mascot) Offset(50f, 58f) else Offset(50f, 46f)
    val faceScale = if (mascot) 1.25f else 1f
    scale(k, pivot = Offset.Zero) {
        translate(centre.x, centre.y) {
            scale(faceScale, pivot = Offset.Zero) {
                parts(e, blink, mascot).forEach { p ->
                    val c = Color(p.color).copy(alpha = p.alpha)
                    if (p.stroke > 0f) drawPath(p.path, c, style = Stroke(width = p.stroke, cap = StrokeCap.Round))
                    else drawPath(p.path, c)
                }
            }
        }
    }
}

private const val GOLD = 0xFFE5A100L
private const val ROSE = 0xFFE05A7AL

private val BADGE_SPARKLE = Part("M12,4 L13.8,10.2 L20,12 L13.8,13.8 L12,20 L10.2,13.8 L4,12 L10.2,10.2 Z", GOLD)
private val BADGE_NOTE = Part("M11,16.5 a2.2,1.8 0 1,1 -4.4,0 a2.2,1.8 0 1,1 4.4,0 M11,16.5 L11,7 L17,5.5 L17,14.5 M17,14.5 a2.2,1.8 0 1,1 -4.4,0 a2.2,1.8 0 1,1 4.4,0", ROSE, stroke = 1.6f)
private val BADGE_HEART = Part("M12,18.5 C12,18.5 5.5,14 5.5,9.5 C5.5,7 7.5,5.5 9.5,5.5 C10.8,5.5 11.6,6.3 12,7.2 C12.4,6.3 13.2,5.5 14.5,5.5 C16.5,5.5 18.5,7 18.5,9.5 C18.5,14 12,18.5 12,18.5 Z", ROSE)
private val BADGE_DROP = Part("M12,5 C12,5 7.5,11 7.5,14.2 A4.5,4.5 0 1,0 16.5,14.2 C16.5,11 12,5 12,5 Z", WATER)
private val BADGE_TEARS = Part("M9,6 C9,6 6,10.5 6,13 A3,3 0 1,0 12,13 C12,10.5 9,6 9,6 Z M15.5,9.5 C15.5,9.5 13.2,13 13.2,15 A2.3,2.3 0 1,0 17.8,15 C17.8,13 15.5,9.5 15.5,9.5 Z", WATER)
private val BADGE_ZZZ = Part("M6.5,14.5 h5 l-5,5 h5 M13,6.5 h4.5 l-4.5,4.5 h4.5", SKY, stroke = 1.8f)
private val BADGE_STAR = Part("M12,4.5 L14.1,9.5 L19.5,10 L15.4,13.5 L16.6,18.8 L12,16 L7.4,18.8 L8.6,13.5 L4.5,10 L9.9,9.5 Z", GOLD)

/** Draws a small 24×24 emotion emblem for illustrated portraits that do not yet have per-emotion art. */
fun DrawScope.drawEmotionBadge(e: Emotion, accent: Color) {
    val part = when (e) {
        Emotion.NEUTRAL -> return
        Emotion.SMILE -> BADGE_NOTE
        Emotion.HAPPY -> BADGE_SPARKLE
        Emotion.SHY -> BADGE_HEART
        Emotion.WORRIED -> BADGE_DROP
        Emotion.TEARY -> BADGE_TEARS
        Emotion.SLEEPY -> BADGE_ZZZ
        Emotion.SMUG -> BADGE_STAR
    }
    val k = size.minDimension / 24f
    scale(k, pivot = Offset.Zero) {
        val color = if (e == Emotion.SMUG) accent else Color(part.color)
        if (part.stroke > 0f) drawPath(part.path, color, style = Stroke(width = part.stroke, cap = StrokeCap.Round))
        else drawPath(part.path, color)
    }
}

