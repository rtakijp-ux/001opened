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
