package com.okamejiiya.kotsukotsu.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.okamejiiya.kotsukotsu.domain.Avatar

/** Expression of the cheer character. */
enum class Mood { IDLE, HAPPY, CHEER }

/**
 * Original vector cheer characters drawn with Compose Canvas (no bitmap assets):
 * - HINA: casual anime-style female (warm honey-brown bob, cardigan, gentle smile)
 * - SORA: casual anime-style male (fluffy slate-blue hair, hoodie, relaxed grin)
 * - GOU: strict male coach (swept-back dark hair, red headband, track jacket, determined gaze)
 * - REIKA: strict female mentor (sleek dark ponytail, glasses, navy blazer, cool composure)
 * - PIPPO: approachable companion robot (ivory & mint dome, glowing cyan LED visor, heart core)
 * - KORO: Chiikawa-style adorable puppy (plump cream silhouette, floppy caramel ears, coral collar)
 * - MOCHI: Chiikawa-style adorable kitten (plump white mochi silhouette, apricot spot, tiny paws)
 * - MOYAPPI: weird-cute sprout-bean yuru-chara (lumpy lime body, uneven googly eyes, wiggling sprout)
 * - BONYO: weird-cute squishy blob yuru-chara (lavender jelly body, sleepy wide eyes, pouty lips)
 */
@Composable
fun AvatarView(avatar: Avatar, mood: Mood, size: Dp = 84.dp, modifier: Modifier = Modifier) {
    if (avatar == Avatar.NONE) return
    val t = rememberInfiniteTransition(label = "avatar")
    val bob by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(if (mood == Mood.CHEER) 480 else 1700, easing = LinearEasing),
            RepeatMode.Reverse,
        ),
        label = "bob",
    )
    val blink by t.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 3900
            0f at 0; 0f at 3600; 1f at 3700; 0f at 3800
        }),
        label = "blink",
    )
    Canvas(modifier.size(size)) {
        val w = this.size.width
        // Soft pastel backdrop circle so every character reads cleanly in both light and dark themes.
        drawCircle(backdropColor(avatar), radius = w * 0.46f, center = p(0.5f, 0.54f))
        val lift = -bob * w * (if (mood == Mood.CHEER) 0.05f else 0.02f)
        translate(top = lift) {
            when (avatar) {
                Avatar.HINA -> drawHina(mood, blink)
                Avatar.SORA -> drawSora(mood, blink)
                Avatar.GOU -> drawGou(mood, blink)
                Avatar.REIKA -> drawReika(mood, blink)
                Avatar.PIPPO -> drawPippo(mood, blink, bob)
                Avatar.KORO -> drawKoro(mood, blink, bob)
                Avatar.MOCHI -> drawMochi(mood, blink, bob)
                Avatar.MOYAPPI -> drawMoyappi(mood, blink, bob)
                Avatar.BONYO -> drawBonyo(mood, blink, bob)
                Avatar.NONE -> Unit
            }
        }
        if (mood == Mood.CHEER) drawSparkles(bob)
    }
}

private fun backdropColor(avatar: Avatar): Color = when (avatar) {
    Avatar.HINA -> Color(0xFFFFE0D6).copy(alpha = 0.32f)
    Avatar.SORA -> Color(0xFFD0E8FF).copy(alpha = 0.30f)
    Avatar.GOU -> Color(0xFFFFD8C2).copy(alpha = 0.28f)
    Avatar.REIKA -> Color(0xFFE0D4F7).copy(alpha = 0.30f)
    Avatar.PIPPO -> Color(0xFFCFF4F0).copy(alpha = 0.30f)
    Avatar.KORO -> Color(0xFFFFF0C8).copy(alpha = 0.34f)
    Avatar.MOCHI -> Color(0xFFFFE2EC).copy(alpha = 0.34f)
    Avatar.MOYAPPI -> Color(0xFFDCF2C0).copy(alpha = 0.32f)
    Avatar.BONYO -> Color(0xFFEBD6FA).copy(alpha = 0.32f)
    Avatar.NONE -> Color.Transparent
}

private val WARM_LINE = Color(0xFF42312B)
private val COOL_LINE = Color(0xFF2B3440)
private val SKIN_LIGHT = Color(0xFFFFE8D8)
private val SKIN_WARM = Color(0xFFF6D4BC)
private val BLUSH_PINK = Color(0xFFFF8A96)

private fun DrawScope.p(x: Float, y: Float) = Offset(size.width * x, size.height * y)
private fun DrawScope.sz(x: Float, y: Float) = Size(size.width * x, size.height * y)
private fun DrawScope.stroke(widthFrac: Float) =
    Stroke(width = size.width * widthFrac, cap = StrokeCap.Round, join = StrokeJoin.Round)

// ---------------------------------------------------------------------------
// 1. HINA — ゆるめで万人受けするアニメ調の女性キャラ
// ---------------------------------------------------------------------------
private fun DrawScope.drawHina(mood: Mood, blink: Float) {
    val hair = Color(0xFFA96D52)
    val hairDark = Color(0xFF834F3A)
    val hairHighlight = Color(0xFFD69F83)
    val cardigan = Color(0xFFFDF2D6)
    val innerTop = Color(0xFF9ACBB5)
    val line = WARM_LINE

    // Back bob hair silhouette
    val backHair = Path().apply {
        moveTo(size.width * 0.20f, size.height * 0.56f)
        cubicTo(size.width * 0.14f, size.height * 0.20f, size.width * 0.30f, size.height * 0.12f, size.width * 0.50f, size.height * 0.12f)
        cubicTo(size.width * 0.70f, size.height * 0.12f, size.width * 0.86f, size.height * 0.20f, size.width * 0.80f, size.height * 0.56f)
        quadraticTo(size.width * 0.84f, size.height * 0.72f, size.width * 0.72f, size.height * 0.76f)
        lineTo(size.width * 0.28f, size.height * 0.76f)
        quadraticTo(size.width * 0.16f, size.height * 0.72f, size.width * 0.20f, size.height * 0.56f)
        close()
    }
    drawPath(backHair, hairDark)
    drawPath(backHair, line, style = stroke(0.022f))

    // Shoulders & cozy cardigan
    drawRoundRect(cardigan, p(0.28f, 0.73f), sz(0.44f, 0.22f), CornerRadius(size.width * 0.14f))
    drawRoundRect(line, p(0.28f, 0.73f), sz(0.44f, 0.22f), CornerRadius(size.width * 0.14f), style = stroke(0.02f))
    // Inner sage top V-neck
    val vNeck = Path().apply {
        moveTo(size.width * 0.42f, size.height * 0.73f)
        lineTo(size.width * 0.50f, size.height * 0.88f)
        lineTo(size.width * 0.58f, size.height * 0.73f)
        close()
    }
    drawPath(vNeck, innerTop)
    drawPath(vNeck, line, style = stroke(0.014f))
    // Neck
    drawRoundRect(SKIN_LIGHT, p(0.455f, 0.67f), sz(0.09f, 0.09f), CornerRadius(size.width * 0.04f))

    // Ears
    drawCircle(SKIN_LIGHT, size.width * 0.048f, p(0.24f, 0.50f))
    drawCircle(SKIN_LIGHT, size.width * 0.048f, p(0.76f, 0.50f))

    // Soft chibi face contour
    val face = Path().apply {
        moveTo(size.width * 0.25f, size.height * 0.44f)
        cubicTo(size.width * 0.25f, size.height * 0.24f, size.width * 0.75f, size.height * 0.24f, size.width * 0.75f, size.height * 0.44f)
        cubicTo(size.width * 0.75f, size.height * 0.65f, size.width * 0.62f, size.height * 0.72f, size.width * 0.50f, size.height * 0.72f)
        cubicTo(size.width * 0.38f, size.height * 0.72f, size.width * 0.25f, size.height * 0.65f, size.width * 0.25f, size.height * 0.44f)
        close()
    }
    drawPath(face, SKIN_LIGHT)
    drawPath(face, line, style = stroke(0.02f))

    // Layered bangs + side locks
    val bangs = Path().apply {
        moveTo(size.width * 0.20f, size.height * 0.44f)
        cubicTo(size.width * 0.19f, size.height * 0.16f, size.width * 0.34f, size.height * 0.12f, size.width * 0.50f, size.height * 0.12f)
        cubicTo(size.width * 0.66f, size.height * 0.12f, size.width * 0.81f, size.height * 0.16f, size.width * 0.80f, size.height * 0.44f)
        // right side lock
        quadraticTo(size.width * 0.78f, size.height * 0.58f, size.width * 0.72f, size.height * 0.62f)
        quadraticTo(size.width * 0.74f, size.height * 0.46f, size.width * 0.70f, size.height * 0.35f)
        // soft curved fringe tufts
        lineTo(size.width * 0.62f, size.height * 0.42f)
        lineTo(size.width * 0.56f, size.height * 0.33f)
        lineTo(size.width * 0.48f, size.height * 0.43f)
        lineTo(size.width * 0.41f, size.height * 0.33f)
        lineTo(size.width * 0.32f, size.height * 0.41f)
        quadraticTo(size.width * 0.26f, size.height * 0.46f, size.width * 0.28f, size.height * 0.62f)
        quadraticTo(size.width * 0.22f, size.height * 0.58f, size.width * 0.20f, size.height * 0.44f)
        close()
    }
    drawPath(bangs, hair)
    drawPath(bangs, line, style = stroke(0.02f))

    // Hair highlight band (angel ring)
    drawArc(hairHighlight.copy(alpha = 0.65f), 205f, 45f, false, p(0.28f, 0.18f), sz(0.44f, 0.22f), style = stroke(0.024f))
    drawArc(hairHighlight.copy(alpha = 0.55f), 270f, 35f, false, p(0.28f, 0.18f), sz(0.44f, 0.22f), style = stroke(0.02f))

    // Cute pastel yellow hair clip
    drawRoundRect(Color(0xFFFFD56B), p(0.66f, 0.29f), sz(0.09f, 0.038f), CornerRadius(size.width * 0.02f))
    drawRoundRect(line, p(0.66f, 0.29f), sz(0.09f, 0.038f), CornerRadius(size.width * 0.02f), style = stroke(0.012f))

    // Gentle eyebrows
    drawArc(hairDark, 200f, 140f, false, p(0.32f, 0.39f), sz(0.11f, 0.04f), style = stroke(0.014f))
    drawArc(hairDark, 200f, 140f, false, p(0.57f, 0.39f), sz(0.11f, 0.04f), style = stroke(0.014f))

    // Warm anime eyes
    drawAnimeEyes(
        topIris = Color(0xFF5D3A29),
        bottomIris = Color(0xFFD99559),
        mood = mood,
        blink = blink,
        y = 0.50f,
        gap = 0.22f,
        lash = true,
    )
    // Soft blush
    drawOval(BLUSH_PINK.copy(alpha = 0.38f), p(0.28f, 0.57f), sz(0.10f, 0.048f))
    drawOval(BLUSH_PINK.copy(alpha = 0.38f), p(0.62f, 0.57f), sz(0.10f, 0.048f))
    drawWarmMouth(mood, y = 0.62f)
}

// ---------------------------------------------------------------------------
// 2. SORA — ゆるめで万人受けするアニメ調の男性キャラ
// ---------------------------------------------------------------------------
private fun DrawScope.drawSora(mood: Mood, blink: Float) {
    val hair = Color(0xFF4F6D9A)
    val hairDark = Color(0xFF395175)
    val hairHighlight = Color(0xFF8AA8D6)
    val hoodie = Color(0xFFE3EEF8)
    val hoodieAccent = Color(0xFF5D8AA8)
    val line = COOL_LINE

    // Back tousled hair
    drawOval(hairDark, p(0.21f, 0.14f), sz(0.58f, 0.54f))
    drawOval(line, p(0.21f, 0.14f), sz(0.58f, 0.54f), style = stroke(0.02f))

    // Hoodie shoulders
    drawRoundRect(hoodie, p(0.26f, 0.73f), sz(0.48f, 0.22f), CornerRadius(size.width * 0.14f))
    drawRoundRect(line, p(0.26f, 0.73f), sz(0.48f, 0.22f), CornerRadius(size.width * 0.14f), style = stroke(0.02f))
    // Hoodie collar & drawstrings
    drawArc(hoodieAccent, 0f, 180f, false, p(0.37f, 0.69f), sz(0.26f, 0.12f), style = stroke(0.024f))
    drawLine(hoodieAccent, p(0.44f, 0.78f), p(0.43f, 0.90f), strokeWidth = size.width * 0.016f, cap = StrokeCap.Round)
    drawLine(hoodieAccent, p(0.56f, 0.78f), p(0.57f, 0.90f), strokeWidth = size.width * 0.016f, cap = StrokeCap.Round)
    // Neck
    drawRoundRect(SKIN_LIGHT, p(0.45f, 0.67f), sz(0.10f, 0.09f), CornerRadius(size.width * 0.04f))

    // Ears
    drawCircle(SKIN_LIGHT, size.width * 0.048f, p(0.24f, 0.50f))
    drawCircle(line, size.width * 0.048f, p(0.24f, 0.50f), style = stroke(0.016f))
    drawCircle(SKIN_LIGHT, size.width * 0.048f, p(0.76f, 0.50f))
    drawCircle(line, size.width * 0.048f, p(0.76f, 0.50f), style = stroke(0.016f))

    // Face
    val face = Path().apply {
        moveTo(size.width * 0.25f, size.height * 0.43f)
        cubicTo(size.width * 0.25f, size.height * 0.24f, size.width * 0.75f, size.height * 0.24f, size.width * 0.75f, size.height * 0.43f)
        cubicTo(size.width * 0.74f, size.height * 0.64f, size.width * 0.61f, size.height * 0.72f, size.width * 0.50f, size.height * 0.72f)
        cubicTo(size.width * 0.39f, size.height * 0.72f, size.width * 0.26f, size.height * 0.64f, size.width * 0.25f, size.height * 0.43f)
        close()
    }
    drawPath(face, SKIN_LIGHT)
    drawPath(face, line, style = stroke(0.02f))

    // Soft fluffy anime boy hair + cute ahoge
    val hairTop = Path().apply {
        moveTo(size.width * 0.22f, size.height * 0.44f)
        cubicTo(size.width * 0.18f, size.height * 0.20f, size.width * 0.32f, size.height * 0.13f, size.width * 0.46f, size.height * 0.12f)
        // relaxed ahoge
        quadraticTo(size.width * 0.52f, size.height * 0.04f, size.width * 0.58f, size.height * 0.11f)
        cubicTo(size.width * 0.72f, size.height * 0.13f, size.width * 0.82f, size.height * 0.22f, size.width * 0.78f, size.height * 0.44f)
        lineTo(size.width * 0.72f, size.height * 0.36f)
        lineTo(size.width * 0.66f, size.height * 0.44f)
        lineTo(size.width * 0.58f, size.height * 0.32f)
        lineTo(size.width * 0.49f, size.height * 0.43f)
        lineTo(size.width * 0.42f, size.height * 0.32f)
        lineTo(size.width * 0.34f, size.height * 0.42f)
        lineTo(size.width * 0.28f, size.height * 0.35f)
        close()
    }
    drawPath(hairTop, hair)
    drawPath(hairTop, line, style = stroke(0.02f))
    drawArc(hairHighlight.copy(alpha = 0.55f), 210f, 55f, false, p(0.30f, 0.18f), sz(0.40f, 0.18f), style = stroke(0.02f))

    // Friendly relaxed eyebrows
    drawLine(hairDark, p(0.33f, 0.41f), p(0.43f, 0.40f), strokeWidth = size.width * 0.018f, cap = StrokeCap.Round)
    drawLine(hairDark, p(0.57f, 0.40f), p(0.67f, 0.41f), strokeWidth = size.width * 0.018f, cap = StrokeCap.Round)

    drawAnimeEyes(
        topIris = Color(0xFF28596B),
        bottomIris = Color(0xFF66B3BA),
        mood = mood,
        blink = blink,
        y = 0.50f,
        gap = 0.22f,
        lash = false,
    )
    drawOval(BLUSH_PINK.copy(alpha = 0.25f), p(0.29f, 0.57f), sz(0.08f, 0.04f))
    drawOval(BLUSH_PINK.copy(alpha = 0.25f), p(0.63f, 0.57f), sz(0.08f, 0.04f))
    drawWarmMouth(mood, y = 0.62f)
}

// ---------------------------------------------------------------------------
// 3. GOU — 厳しく指導してくれそうな男性キャラ（鬼コーチ）
// ---------------------------------------------------------------------------
private fun DrawScope.drawGou(mood: Mood, blink: Float) {
    val hair = Color(0xFF2F323A)
    val jacket = Color(0xFF334155)
    val headband = Color(0xFFD64545)
    val line = COOL_LINE

    // Broad athletic track jacket
    drawRoundRect(jacket, p(0.20f, 0.72f), sz(0.60f, 0.24f), CornerRadius(size.width * 0.12f))
    drawRoundRect(line, p(0.20f, 0.72f), sz(0.60f, 0.24f), CornerRadius(size.width * 0.12f), style = stroke(0.022f))
    // White track stripes & collar
    drawLine(Color.White.copy(alpha = 0.85f), p(0.26f, 0.75f), p(0.26f, 0.94f), strokeWidth = size.width * 0.025f, cap = StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.85f), p(0.74f, 0.75f), p(0.74f, 0.94f), strokeWidth = size.width * 0.025f, cap = StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.7f), p(0.50f, 0.76f), p(0.50f, 0.94f), strokeWidth = size.width * 0.015f)
    // Whistle lanyard
    drawArc(Color(0xFFE2E8F0), 20f, 140f, false, p(0.40f, 0.70f), sz(0.20f, 0.14f), style = stroke(0.014f))
    drawCircle(Color(0xFFCBD5E1), size.width * 0.032f, p(0.50f, 0.84f))
    drawCircle(line, size.width * 0.032f, p(0.50f, 0.84f), style = stroke(0.012f))

    // Sturdy neck
    drawRoundRect(SKIN_WARM, p(0.43f, 0.66f), sz(0.14f, 0.10f), CornerRadius(size.width * 0.03f))

    // Ears
    drawCircle(SKIN_WARM, size.width * 0.05f, p(0.24f, 0.50f))
    drawCircle(line, size.width * 0.05f, p(0.24f, 0.50f), style = stroke(0.018f))
    drawCircle(SKIN_WARM, size.width * 0.05f, p(0.76f, 0.50f))
    drawCircle(line, size.width * 0.05f, p(0.76f, 0.50f), style = stroke(0.018f))

    // Stronger square-ish chibi jaw
    val face = Path().apply {
        moveTo(size.width * 0.25f, size.height * 0.36f)
        lineTo(size.width * 0.75f, size.height * 0.36f)
        lineTo(size.width * 0.74f, size.height * 0.58f)
        quadraticTo(size.width * 0.70f, size.height * 0.71f, size.width * 0.50f, size.height * 0.72f)
        quadraticTo(size.width * 0.30f, size.height * 0.71f, size.width * 0.26f, size.height * 0.58f)
        close()
    }
    drawPath(face, SKIN_WARM)
    drawPath(face, line, style = stroke(0.022f))

    // Spiky swept-back short hair
    val hairPath = Path().apply {
        moveTo(size.width * 0.23f, size.height * 0.42f)
        lineTo(size.width * 0.20f, size.height * 0.24f)
        lineTo(size.width * 0.29f, size.height * 0.13f)
        lineTo(size.width * 0.38f, size.height * 0.18f)
        lineTo(size.width * 0.48f, size.height * 0.08f)
        lineTo(size.width * 0.58f, size.height * 0.16f)
        lineTo(size.width * 0.70f, size.height * 0.12f)
        lineTo(size.width * 0.80f, size.height * 0.24f)
        lineTo(size.width * 0.77f, size.height * 0.42f)
        lineTo(size.width * 0.73f, size.height * 0.33f)
        lineTo(size.width * 0.27f, size.height * 0.33f)
        close()
    }
    drawPath(hairPath, hair)
    drawPath(hairPath, line, style = stroke(0.02f))

    // Red coach headband
    drawRoundRect(headband, p(0.22f, 0.27f), sz(0.56f, 0.075f), CornerRadius(size.width * 0.03f))
    drawRoundRect(line, p(0.22f, 0.27f), sz(0.56f, 0.075f), CornerRadius(size.width * 0.03f), style = stroke(0.016f))

    // Thick determined angled eyebrows
    drawLine(hair, p(0.31f, 0.40f), p(0.45f, 0.435f), strokeWidth = size.width * 0.032f, cap = StrokeCap.Round)
    drawLine(hair, p(0.69f, 0.40f), p(0.55f, 0.435f), strokeWidth = size.width * 0.032f, cap = StrokeCap.Round)

    // Sharp focused eyes (stays composed on HAPPY, proud grin on CHEER)
    if (blink > 0.5f) {
        drawLine(line, p(0.33f, 0.50f), p(0.44f, 0.50f), strokeWidth = size.width * 0.024f, cap = StrokeCap.Round)
        drawLine(line, p(0.56f, 0.50f), p(0.67f, 0.50f), strokeWidth = size.width * 0.024f, cap = StrokeCap.Round)
    } else {
        for (cx in listOf(0.39f, 0.61f)) {
            drawRoundRect(Color.White, p(cx - 0.055f, 0.46f), sz(0.11f, 0.075f), CornerRadius(size.width * 0.03f))
            drawCircle(Color(0xFF4A2511), size.width * 0.032f, p(cx, 0.498f))
            drawCircle(Color.White, size.width * 0.011f, p(cx - 0.012f, 0.486f))
            drawLine(line, p(cx - 0.058f, 0.46f), p(cx + 0.058f, 0.46f), strokeWidth = size.width * 0.022f, cap = StrokeCap.Round)
        }
    }

    // Stern mouth on IDLE, confident grin on HAPPY / CHEER
    when (mood) {
        Mood.IDLE -> drawLine(Color(0xFF7A3E36), p(0.43f, 0.625f), p(0.57f, 0.62f), strokeWidth = size.width * 0.022f, cap = StrokeCap.Round)
        Mood.HAPPY -> drawArc(Color(0xFF7A3E36), 15f, 150f, false, p(0.42f, 0.59f), sz(0.16f, 0.06f), style = stroke(0.022f))
        Mood.CHEER -> {
            drawArc(Color.White, 0f, 180f, true, p(0.41f, 0.59f), sz(0.18f, 0.09f))
            drawArc(line, 0f, 180f, true, p(0.41f, 0.59f), sz(0.18f, 0.09f), style = stroke(0.018f))
        }
    }
}

// ---------------------------------------------------------------------------
// 4. REIKA — 厳しく指導してくれそうな女性キャラ（クール教官）
// ---------------------------------------------------------------------------
private fun DrawScope.drawReika(mood: Mood, blink: Float) {
    val hair = Color(0xFF3A3054)
    val hairLight = Color(0xFF6B5B8E)
    val blazer = Color(0xFF28354E)
    val ribbon = Color(0xFFC63D55)
    val line = COOL_LINE

    // High sleek ponytail behind
    val pony = Path().apply {
        moveTo(size.width * 0.66f, size.height * 0.22f)
        cubicTo(size.width * 0.90f, size.height * 0.24f, size.width * 0.92f, size.height * 0.54f, size.width * 0.80f, size.height * 0.72f)
        quadraticTo(size.width * 0.74f, size.height * 0.56f, size.width * 0.72f, size.height * 0.36f)
        close()
    }
    drawPath(pony, hair)
    drawPath(pony, line, style = stroke(0.02f))
    drawCircle(ribbon, size.width * 0.042f, p(0.71f, 0.24f))

    // Crisp navy blazer & white collared shirt
    drawRoundRect(blazer, p(0.26f, 0.73f), sz(0.48f, 0.22f), CornerRadius(size.width * 0.12f))
    drawRoundRect(line, p(0.26f, 0.73f), sz(0.48f, 0.22f), CornerRadius(size.width * 0.12f), style = stroke(0.02f))
    val shirt = Path().apply {
        moveTo(size.width * 0.40f, size.height * 0.73f)
        lineTo(size.width * 0.50f, size.height * 0.91f)
        lineTo(size.width * 0.60f, size.height * 0.73f)
        close()
    }
    drawPath(shirt, Color.White)
    drawPath(shirt, line, style = stroke(0.014f))
    // Crimson ribbon tie
    drawCircle(ribbon, size.width * 0.03f, p(0.50f, 0.79f))
    drawLine(ribbon, p(0.50f, 0.80f), p(0.46f, 0.88f), strokeWidth = size.width * 0.022f, cap = StrokeCap.Round)
    drawLine(ribbon, p(0.50f, 0.80f), p(0.54f, 0.88f), strokeWidth = size.width * 0.022f, cap = StrokeCap.Round)

    // Neck
    drawRoundRect(SKIN_LIGHT, p(0.455f, 0.67f), sz(0.09f, 0.09f), CornerRadius(size.width * 0.04f))

    // Face
    val face = Path().apply {
        moveTo(size.width * 0.26f, size.height * 0.43f)
        cubicTo(size.width * 0.26f, size.height * 0.24f, size.width * 0.74f, size.height * 0.24f, size.width * 0.74f, size.height * 0.43f)
        cubicTo(size.width * 0.73f, size.height * 0.63f, size.width * 0.60f, size.height * 0.72f, size.width * 0.50f, size.height * 0.72f)
        cubicTo(size.width * 0.40f, size.height * 0.72f, size.width * 0.27f, size.height * 0.63f, size.width * 0.26f, size.height * 0.43f)
        close()
    }
    drawPath(face, SKIN_LIGHT)
    drawPath(face, line, style = stroke(0.02f))

    // Sleek parted bangs & framing locks
    val bangs = Path().apply {
        moveTo(size.width * 0.22f, size.height * 0.48f)
        cubicTo(size.width * 0.20f, size.height * 0.16f, size.width * 0.35f, size.height * 0.12f, size.width * 0.50f, size.height * 0.12f)
        cubicTo(size.width * 0.65f, size.height * 0.12f, size.width * 0.80f, size.height * 0.16f, size.width * 0.78f, size.height * 0.48f)
        lineTo(size.width * 0.72f, size.height * 0.62f)
        lineTo(size.width * 0.72f, size.height * 0.34f)
        quadraticTo(size.width * 0.56f, size.height * 0.38f, size.width * 0.42f, size.height * 0.30f)
        lineTo(size.width * 0.28f, size.height * 0.40f)
        lineTo(size.width * 0.28f, size.height * 0.62f)
        close()
    }
    drawPath(bangs, hair)
    drawPath(bangs, line, style = stroke(0.02f))
    drawArc(hairLight.copy(alpha = 0.55f), 210f, 50f, false, p(0.30f, 0.18f), sz(0.40f, 0.18f), style = stroke(0.018f))

    // Sharp poised eyebrows
    drawLine(hair, p(0.32f, 0.415f), p(0.44f, 0.43f), strokeWidth = size.width * 0.016f, cap = StrokeCap.Round)
    drawLine(hair, p(0.68f, 0.415f), p(0.56f, 0.43f), strokeWidth = size.width * 0.016f, cap = StrokeCap.Round)

    // Cool sharp eyes
    if (blink > 0.5f) {
        drawLine(line, p(0.33f, 0.50f), p(0.44f, 0.50f), strokeWidth = size.width * 0.02f, cap = StrokeCap.Round)
        drawLine(line, p(0.56f, 0.50f), p(0.67f, 0.50f), strokeWidth = size.width * 0.02f, cap = StrokeCap.Round)
    } else {
        for (cx in listOf(0.39f, 0.61f)) {
            drawOval(Color(0xFF2D2345), p(cx - 0.045f, 0.46f), sz(0.09f, 0.085f))
            drawOval(Color(0xFF7B61B8), p(cx - 0.032f, 0.488f), sz(0.064f, 0.048f))
            drawCircle(Color.White, size.width * 0.013f, p(cx - 0.013f, 0.478f))
            drawLine(line, p(cx - 0.052f, 0.462f), p(cx + 0.052f, 0.462f), strokeWidth = size.width * 0.02f, cap = StrokeCap.Round)
        }
    }

    // Stylish rectangular glasses with subtle glint
    val frame = Color(0xFF334155)
    drawRoundRect(Color.White.copy(alpha = 0.22f), p(0.305f, 0.445f), sz(0.165f, 0.105f), CornerRadius(size.width * 0.025f))
    drawRoundRect(Color.White.copy(alpha = 0.22f), p(0.53f, 0.445f), sz(0.165f, 0.105f), CornerRadius(size.width * 0.025f))
    drawRoundRect(frame, p(0.305f, 0.445f), sz(0.165f, 0.105f), CornerRadius(size.width * 0.025f), style = stroke(0.016f))
    drawRoundRect(frame, p(0.53f, 0.445f), sz(0.165f, 0.105f), CornerRadius(size.width * 0.025f), style = stroke(0.016f))
    drawLine(frame, p(0.47f, 0.49f), p(0.53f, 0.49f), strokeWidth = size.width * 0.016f)
    // Glint
    drawLine(Color.White.copy(alpha = 0.75f), p(0.33f, 0.47f), p(0.36f, 0.51f), strokeWidth = size.width * 0.012f, cap = StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.75f), p(0.555f, 0.47f), p(0.585f, 0.51f), strokeWidth = size.width * 0.012f, cap = StrokeCap.Round)

    // Composed subtle smirk
    when (mood) {
        Mood.IDLE -> drawLine(Color(0xFF9C4A5B), p(0.45f, 0.625f), p(0.55f, 0.625f), strokeWidth = size.width * 0.018f, cap = StrokeCap.Round)
        else -> drawArc(Color(0xFF9C4A5B), 15f, 145f, false, p(0.44f, 0.595f), sz(0.12f, 0.05f), style = stroke(0.018f))
    }
}

// ---------------------------------------------------------------------------
// 5. PIPPO — 感情的ではないけど親しみを持てるロボットキャラ
// ---------------------------------------------------------------------------
private fun DrawScope.drawPippo(mood: Mood, blink: Float, bob: Float) {
    val shell = Color(0xFFF4F7F8)
    val mint = Color(0xFF7FD1C8)
    val visor = Color(0xFF1E293B)
    val led = Color(0xFF5EEAD4)
    val line = COOL_LINE

    // Stubby antenna
    drawLine(line, p(0.50f, 0.21f), p(0.50f, 0.11f), strokeWidth = size.width * 0.028f, cap = StrokeCap.Round)
    val bulbColor = when (mood) {
        Mood.IDLE -> Color(0xFFFCD34D)
        Mood.HAPPY -> Color(0xFF5EEAD4)
        Mood.CHEER -> Color(0xFFFF8A80)
    }
    drawCircle(bulbColor, size.width * 0.048f, p(0.50f, 0.095f))
    drawCircle(line, size.width * 0.048f, p(0.50f, 0.095f), style = stroke(0.018f))

    // Cute rounded mini arms
    val armLift = if (mood == Mood.CHEER) -0.06f * bob else 0f
    drawOval(mint, p(0.16f, 0.72f + armLift), sz(0.13f, 0.16f))
    drawOval(line, p(0.16f, 0.72f + armLift), sz(0.13f, 0.16f), style = stroke(0.02f))
    drawOval(mint, p(0.71f, 0.72f + armLift), sz(0.13f, 0.16f))
    drawOval(line, p(0.71f, 0.72f + armLift), sz(0.13f, 0.16f), style = stroke(0.02f))

    // Rounded ceramic body
    drawRoundRect(shell, p(0.28f, 0.69f), sz(0.44f, 0.25f), CornerRadius(size.width * 0.16f))
    drawRoundRect(line, p(0.28f, 0.69f), sz(0.44f, 0.25f), CornerRadius(size.width * 0.16f), style = stroke(0.022f))
    // Chest indicator pod
    drawRoundRect(visor, p(0.41f, 0.76f), sz(0.18f, 0.11f), CornerRadius(size.width * 0.05f))
    drawCircle(led.copy(alpha = 0.65f + 0.35f * bob), size.width * 0.028f, p(0.50f, 0.815f))

    // Side ear-pods
    drawRoundRect(mint, p(0.10f, 0.38f), sz(0.10f, 0.20f), CornerRadius(size.width * 0.05f))
    drawRoundRect(line, p(0.10f, 0.38f), sz(0.10f, 0.20f), CornerRadius(size.width * 0.05f), style = stroke(0.02f))
    drawRoundRect(mint, p(0.80f, 0.38f), sz(0.10f, 0.20f), CornerRadius(size.width * 0.05f))
    drawRoundRect(line, p(0.80f, 0.38f), sz(0.10f, 0.20f), CornerRadius(size.width * 0.05f), style = stroke(0.02f))

    // Smooth dome head
    drawRoundRect(shell, p(0.17f, 0.20f), sz(0.66f, 0.52f), CornerRadius(size.width * 0.24f))
    drawRoundRect(line, p(0.17f, 0.20f), sz(0.66f, 0.52f), CornerRadius(size.width * 0.24f), style = stroke(0.024f))
    // Glossy visor screen
    drawRoundRect(visor, p(0.24f, 0.29f), sz(0.52f, 0.34f), CornerRadius(size.width * 0.14f))
    drawArc(Color.White.copy(alpha = 0.22f), 200f, 55f, false, p(0.27f, 0.31f), sz(0.42f, 0.14f), style = stroke(0.02f))

    // Calm friendly LED eyes
    if (mood == Mood.CHEER) {
        for (cx in listOf(0.39f, 0.61f)) {
            val s = size.width * 0.045f
            val c = p(cx, 0.45f)
            drawLine(led, Offset(c.x - s, c.y), Offset(c.x + s, c.y), strokeWidth = size.width * 0.026f, cap = StrokeCap.Round)
            drawLine(led, Offset(c.x, c.y - s), Offset(c.x, c.y + s), strokeWidth = size.width * 0.026f, cap = StrokeCap.Round)
        }
    } else if (mood == Mood.HAPPY || blink > 0.5f) {
        for (cx in listOf(0.39f, 0.61f)) {
            val path = Path().apply {
                moveTo(size.width * (cx - 0.05f), size.height * 0.47f)
                quadraticTo(size.width * cx, size.height * 0.40f, size.width * (cx + 0.05f), size.height * 0.47f)
            }
            drawPath(path, led, style = stroke(0.028f))
        }
    } else {
        drawRoundRect(led, p(0.345f, 0.40f), sz(0.08f, 0.10f), CornerRadius(size.width * 0.04f))
        drawRoundRect(led, p(0.575f, 0.40f), sz(0.08f, 0.10f), CornerRadius(size.width * 0.04f))
    }

    // Minimalist LED mouth
    when (mood) {
        Mood.IDLE -> drawLine(led, p(0.45f, 0.545f), p(0.55f, 0.545f), strokeWidth = size.width * 0.022f, cap = StrokeCap.Round)
        else -> drawArc(led, 15f, 150f, false, p(0.43f, 0.51f), sz(0.14f, 0.065f), style = stroke(0.024f))
    }
}

// ---------------------------------------------------------------------------
// 6. KORO — ちいかわ等の愛らしさのある犬キャラ
// ---------------------------------------------------------------------------
private fun DrawScope.drawKoro(mood: Mood, blink: Float, bob: Float) {
    val fur = Color(0xFFFFFAF0)
    val earColor = Color(0xFFE5B887)
    val collar = Color(0xFFEF7B7B)
    val line = WARM_LINE

    // Tiny wagging tail on right
    rotate(if (mood == Mood.CHEER) 18f * (bob - 0.5f) else 8f * (bob - 0.5f), p(0.76f, 0.74f)) {
        drawOval(fur, p(0.74f, 0.66f), sz(0.13f, 0.08f))
        drawOval(line, p(0.74f, 0.66f), sz(0.13f, 0.08f), style = stroke(0.024f))
    }

    // Floppy round puppy ears
    rotate(-14f, p(0.24f, 0.34f)) {
        drawOval(earColor, p(0.11f, 0.28f), sz(0.19f, 0.30f))
        drawOval(line, p(0.11f, 0.28f), sz(0.19f, 0.30f), style = stroke(0.026f))
    }
    rotate(14f, p(0.76f, 0.34f)) {
        drawOval(earColor, p(0.70f, 0.28f), sz(0.19f, 0.30f))
        drawOval(line, p(0.70f, 0.28f), sz(0.19f, 0.30f), style = stroke(0.026f))
    }

    // Plump Chiikawa-like marshmallow body+head silhouette
    val body = Path().apply {
        moveTo(size.width * 0.22f, size.height * 0.46f)
        cubicTo(size.width * 0.21f, size.height * 0.18f, size.width * 0.79f, size.height * 0.18f, size.width * 0.78f, size.height * 0.46f)
        cubicTo(size.width * 0.82f, size.height * 0.70f, size.width * 0.76f, size.height * 0.88f, size.width * 0.64f, size.height * 0.89f)
        lineTo(size.width * 0.36f, size.height * 0.89f)
        cubicTo(size.width * 0.24f, size.height * 0.88f, size.width * 0.18f, size.height * 0.70f, size.width * 0.22f, size.height * 0.46f)
        close()
    }
    drawPath(body, fur)
    drawPath(body, line, style = stroke(0.028f))

    // Cute stubby paws
    val pawY = if (mood == Mood.CHEER) 0.65f - 0.04f * bob else 0.71f
    drawOval(fur, p(0.25f, pawY), sz(0.13f, 0.11f))
    drawOval(line, p(0.25f, pawY), sz(0.13f, 0.11f), style = stroke(0.024f))
    drawOval(fur, p(0.62f, pawY), sz(0.13f, 0.11f))
    drawOval(line, p(0.62f, pawY), sz(0.13f, 0.11f), style = stroke(0.024f))

    // Little coral collar & gold bell
    drawArc(collar, 20f, 140f, false, p(0.32f, 0.63f), sz(0.36f, 0.10f), style = stroke(0.035f))
    drawCircle(Color(0xFFFFD54F), size.width * 0.036f, p(0.50f, 0.73f))
    drawCircle(line, size.width * 0.036f, p(0.50f, 0.73f), style = stroke(0.016f))

    // Glossy Chiikawa-style round eyes
    drawMascotEyes(mood, blink, y = 0.45f, gap = 0.24f, line = line)

    // Tiny button nose & ω muzzle
    drawOval(line, p(0.475f, 0.495f), sz(0.05f, 0.035f))
    drawArc(line, 0f, 180f, false, p(0.435f, 0.515f), sz(0.065f, 0.048f), style = stroke(0.02f))
    drawArc(line, 0f, 180f, false, p(0.50f, 0.515f), sz(0.065f, 0.048f), style = stroke(0.02f))
    if (mood != Mood.IDLE) {
        drawOval(Color(0xFFFF8A96), p(0.472f, 0.555f), sz(0.056f, 0.052f))
        drawOval(line, p(0.472f, 0.555f), sz(0.056f, 0.052f), style = stroke(0.014f))
    }
    // Rosy oval cheeks
    drawOval(BLUSH_PINK.copy(alpha = 0.55f), p(0.25f, 0.51f), sz(0.11f, 0.06f))
    drawOval(BLUSH_PINK.copy(alpha = 0.55f), p(0.64f, 0.51f), sz(0.11f, 0.06f))
}

// ---------------------------------------------------------------------------
// 7. MOCHI — ちいかわ等の愛らしさのある猫キャラ
// ---------------------------------------------------------------------------
private fun DrawScope.drawMochi(mood: Mood, blink: Float, bob: Float) {
    val fur = Color(0xFFFFFFFF)
    val patch = Color(0xFFFFCFA3)
    val innerEar = Color(0xFFFFB7C5)
    val line = WARM_LINE

    // Curled cat tail peeking on right
    val tail = Path().apply {
        moveTo(size.width * 0.74f, size.height * 0.80f)
        cubicTo(size.width * 0.92f, size.height * 0.78f, size.width * 0.92f, size.height * 0.58f, size.width * 0.82f, size.height * 0.60f)
    }
    drawPath(tail, line, style = stroke(0.065f))
    drawPath(tail, fur, style = stroke(0.032f))

    // Cute rounded cat ears
    for (left in listOf(true, false)) {
        val xBaseOuter = if (left) 0.23f else 0.77f
        val xBaseInner = if (left) 0.42f else 0.58f
        val xTip = if (left) 0.25f else 0.75f
        val ear = Path().apply {
            moveTo(size.width * xBaseOuter, size.height * 0.36f)
            quadraticTo(size.width * xTip, size.height * 0.12f, size.width * xBaseInner, size.height * 0.24f)
            close()
        }
        drawPath(ear, if (!left) patch else fur)
        drawPath(ear, line, style = stroke(0.026f))
        val inner = Path().apply {
            moveTo(size.width * (xBaseOuter + if (left) 0.04f else -0.04f), size.height * 0.32f)
            quadraticTo(size.width * xTip, size.height * 0.19f, size.width * (xBaseInner + if (left) -0.04f else 0.04f), size.height * 0.26f)
            close()
        }
        drawPath(inner, innerEar)
    }

    // Plump mochi silhouette
    val body = Path().apply {
        moveTo(size.width * 0.20f, size.height * 0.49f)
        cubicTo(size.width * 0.19f, size.height * 0.20f, size.width * 0.81f, size.height * 0.20f, size.width * 0.80f, size.height * 0.49f)
        cubicTo(size.width * 0.83f, size.height * 0.74f, size.width * 0.74f, size.height * 0.88f, size.width * 0.50f, size.height * 0.89f)
        cubicTo(size.width * 0.26f, size.height * 0.88f, size.width * 0.17f, size.height * 0.74f, size.width * 0.20f, size.height * 0.49f)
        close()
    }
    drawPath(body, fur)
    // Soft apricot forehead spot
    drawOval(patch, p(0.55f, 0.25f), sz(0.20f, 0.14f))
    drawPath(body, line, style = stroke(0.028f))

    // Tiny tucked paws
    val pawLift = if (mood == Mood.CHEER) -0.04f * bob else 0f
    drawOval(fur, p(0.32f, 0.74f + pawLift), sz(0.13f, 0.10f))
    drawOval(line, p(0.32f, 0.74f + pawLift), sz(0.13f, 0.10f), style = stroke(0.024f))
    drawOval(fur, p(0.55f, 0.74f + pawLift), sz(0.13f, 0.10f))
    drawOval(line, p(0.55f, 0.74f + pawLift), sz(0.13f, 0.10f), style = stroke(0.024f))

    // Glossy round eyes
    drawMascotEyes(mood, blink, y = 0.47f, gap = 0.25f, line = line)

    // Tiny pink triangle nose & ω mouth
    drawCircle(Color(0xFFFF8FA3), size.width * 0.018f, p(0.50f, 0.525f))
    drawArc(line, 0f, 180f, false, p(0.435f, 0.53f), sz(0.065f, 0.048f), style = stroke(0.02f))
    drawArc(line, 0f, 180f, false, p(0.50f, 0.53f), sz(0.065f, 0.048f), style = stroke(0.02f))
    if (mood != Mood.IDLE) {
        drawOval(Color(0xFFFF8A96), p(0.475f, 0.57f), sz(0.05f, 0.045f))
    }
    // Cute short whiskers
    for ((wy, dy) in listOf(0.51f to -0.015f, 0.56f to 0.015f)) {
        drawLine(line, p(0.15f, wy + dy), p(0.26f, wy), strokeWidth = size.width * 0.014f, cap = StrokeCap.Round)
        drawLine(line, p(0.85f, wy + dy), p(0.74f, wy), strokeWidth = size.width * 0.014f, cap = StrokeCap.Round)
    }
    drawOval(BLUSH_PINK.copy(alpha = 0.55f), p(0.25f, 0.53f), sz(0.10f, 0.055f))
    drawOval(BLUSH_PINK.copy(alpha = 0.55f), p(0.65f, 0.53f), sz(0.10f, 0.055f))
}

// ---------------------------------------------------------------------------
// 8. MOYAPPI — キモカワゆるキャラ1（芽の生えた不思議な豆生き物）
// ---------------------------------------------------------------------------
private fun DrawScope.drawMoyappi(mood: Mood, blink: Float, bob: Float) {
    val bodyColor = Color(0xFFC5E082)
    val leafColor = Color(0xFF6BBF59)
    val line = Color(0xFF334224)

    // Wiggling sprout on top
    rotate(10f * (bob - 0.5f), p(0.50f, 0.24f)) {
        drawLine(line, p(0.50f, 0.25f), p(0.50f, 0.12f), strokeWidth = size.width * 0.026f, cap = StrokeCap.Round)
        val leafL = Path().apply {
            moveTo(size.width * 0.50f, size.height * 0.14f)
            quadraticTo(size.width * 0.36f, size.height * 0.04f, size.width * 0.35f, size.height * 0.14f)
            quadraticTo(size.width * 0.42f, size.height * 0.18f, size.width * 0.50f, size.height * 0.14f)
            close()
        }
        val leafR = Path().apply {
            moveTo(size.width * 0.50f, size.height * 0.14f)
            quadraticTo(size.width * 0.64f, size.height * 0.04f, size.width * 0.65f, size.height * 0.14f)
            quadraticTo(size.width * 0.58f, size.height * 0.18f, size.width * 0.50f, size.height * 0.14f)
            close()
        }
        drawPath(leafL, leafColor); drawPath(leafL, line, style = stroke(0.018f))
        drawPath(leafR, leafColor); drawPath(leafR, line, style = stroke(0.018f))
    }

    // Tiny noodle arms sticking out weirdly
    val wave = 0.05f * (bob - 0.5f)
    val armL = Path().apply {
        moveTo(size.width * 0.24f, size.height * 0.58f)
        quadraticTo(size.width * 0.12f, size.height * (0.52f + wave), size.width * 0.10f, size.height * (0.62f - wave))
    }
    val armR = Path().apply {
        moveTo(size.width * 0.76f, size.height * 0.58f)
        quadraticTo(size.width * 0.88f, size.height * (0.52f - wave), size.width * 0.90f, size.height * (0.62f + wave))
    }
    drawPath(armL, line, style = stroke(0.032f))
    drawPath(armR, line, style = stroke(0.032f))

    // Stubby little legs
    drawLine(line, p(0.41f, 0.83f), p(0.39f, 0.92f), strokeWidth = size.width * 0.032f, cap = StrokeCap.Round)
    drawLine(line, p(0.59f, 0.83f), p(0.61f, 0.92f), strokeWidth = size.width * 0.032f, cap = StrokeCap.Round)

    // Lumpy asymmetric bean/moss silhouette
    val lumpy = Path().apply {
        moveTo(size.width * 0.24f, size.height * 0.44f)
        cubicTo(size.width * 0.20f, size.height * 0.22f, size.width * 0.42f, size.height * 0.19f, size.width * 0.52f, size.height * 0.22f)
        cubicTo(size.width * 0.70f, size.height * 0.18f, size.width * 0.82f, size.height * 0.30f, size.width * 0.78f, size.height * 0.52f)
        cubicTo(size.width * 0.82f, size.height * 0.76f, size.width * 0.68f, size.height * 0.86f, size.width * 0.50f, size.height * 0.85f)
        cubicTo(size.width * 0.30f, size.height * 0.86f, size.width * 0.18f, size.height * 0.74f, size.width * 0.24f, size.height * 0.44f)
        close()
    }
    drawPath(lumpy, bodyColor)
    drawPath(lumpy, line, style = stroke(0.028f))

    // Hilariously uneven googly eyes (left slightly larger than right!)
    if (blink > 0.5f) {
        drawLine(line, p(0.31f, 0.46f), p(0.43f, 0.46f), strokeWidth = size.width * 0.024f, cap = StrokeCap.Round)
        drawLine(line, p(0.57f, 0.48f), p(0.68f, 0.48f), strokeWidth = size.width * 0.024f, cap = StrokeCap.Round)
    } else {
        drawCircle(Color.White, size.width * 0.072f, p(0.37f, 0.46f))
        drawCircle(line, size.width * 0.072f, p(0.37f, 0.46f), style = stroke(0.022f))
        drawCircle(Color.White, size.width * 0.058f, p(0.63f, 0.48f))
        drawCircle(line, size.width * 0.058f, p(0.63f, 0.48f), style = stroke(0.022f))
        val pupilR = if (mood == Mood.CHEER) size.width * 0.026f else size.width * 0.020f
        drawCircle(line, pupilR, p(0.38f, 0.455f))
        drawCircle(line, pupilR, p(0.618f, 0.485f))
    }

    // Oddly earnest pink cheek dots
    drawOval(BLUSH_PINK.copy(alpha = 0.55f), p(0.26f, 0.56f), sz(0.08f, 0.045f))
    drawOval(BLUSH_PINK.copy(alpha = 0.55f), p(0.66f, 0.57f), sz(0.08f, 0.045f))

    // Quirky wavy "3"-ish / deadpan mouth
    when (mood) {
        Mood.IDLE -> {
            val m = Path().apply {
                moveTo(size.width * 0.43f, size.height * 0.61f)
                quadraticTo(size.width * 0.47f, size.height * 0.58f, size.width * 0.50f, size.height * 0.61f)
                quadraticTo(size.width * 0.53f, size.height * 0.64f, size.width * 0.57f, size.height * 0.60f)
            }
            drawPath(m, line, style = stroke(0.022f))
        }
        else -> {
            drawOval(Color(0xFFE57373), p(0.45f, 0.58f), sz(0.10f, 0.08f))
            drawOval(line, p(0.45f, 0.58f), sz(0.10f, 0.08f), style = stroke(0.022f))
        }
    }
}

// ---------------------------------------------------------------------------
// 9. BONYO — キモカワゆるキャラ2（ぷにぷに脱力系ゼリー生物）
// ---------------------------------------------------------------------------
private fun DrawScope.drawBonyo(mood: Mood, blink: Float, bob: Float) {
    val jelly = Color(0xFFD8B8F0)
    val jellyLip = Color(0xFFF59AB0)
    val line = Color(0xFF3E294D)

    // Two squishy antenna nubs on top
    val sway = 0.03f * (bob - 0.5f)
    drawLine(line, p(0.38f, 0.27f), p(0.33f + sway, 0.14f), strokeWidth = size.width * 0.028f, cap = StrokeCap.Round)
    drawCircle(jelly, size.width * 0.042f, p(0.33f + sway, 0.13f))
    drawCircle(line, size.width * 0.042f, p(0.33f + sway, 0.13f), style = stroke(0.022f))
    drawLine(line, p(0.62f, 0.27f), p(0.67f - sway, 0.14f), strokeWidth = size.width * 0.028f, cap = StrokeCap.Round)
    drawCircle(jelly, size.width * 0.042f, p(0.67f - sway, 0.13f))
    drawCircle(line, size.width * 0.042f, p(0.67f - sway, 0.13f), style = stroke(0.022f))

    // Squishy melting pudding/octopus blob body
    val blob = Path().apply {
        moveTo(size.width * 0.20f, size.height * 0.60f)
        cubicTo(size.width * 0.18f, size.height * 0.24f, size.width * 0.82f, size.height * 0.24f, size.width * 0.80f, size.height * 0.60f)
        // Squishy wavy bottom skirt
        cubicTo(size.width * 0.88f, size.height * 0.78f, size.width * 0.84f, size.height * 0.88f, size.width * 0.72f, size.height * 0.86f)
        quadraticTo(size.width * 0.62f, size.height * 0.90f, size.width * 0.50f, size.height * 0.86f)
        quadraticTo(size.width * 0.38f, size.height * 0.90f, size.width * 0.28f, size.height * 0.86f)
        cubicTo(size.width * 0.16f, size.height * 0.88f, size.width * 0.12f, size.height * 0.78f, size.width * 0.20f, size.height * 0.60f)
        close()
    }
    drawPath(blob, jelly)
    drawPath(blob, line, style = stroke(0.028f))

    // Shiny jelly highlight on dome
    drawOval(Color.White.copy(alpha = 0.55f), p(0.30f, 0.30f), sz(0.11f, 0.055f))

    // Wide-set sleepy half-lidded eyes
    for (cx in listOf(0.35f, 0.65f)) {
        if (blink > 0.5f) {
            drawLine(line, p(cx - 0.055f, 0.52f), p(cx + 0.055f, 0.52f), strokeWidth = size.width * 0.024f, cap = StrokeCap.Round)
        } else if (mood == Mood.CHEER) {
            // Surprisingly wide awake sparkles when cheering!
            drawCircle(Color.White, size.width * 0.055f, p(cx, 0.51f))
            drawCircle(line, size.width * 0.055f, p(cx, 0.51f), style = stroke(0.02f))
            drawCircle(line, size.width * 0.028f, p(cx, 0.51f))
            drawCircle(Color.White, size.width * 0.014f, p(cx - 0.012f, 0.495f))
        } else {
            drawArc(Color.White, 0f, 180f, true, p(cx - 0.055f, 0.46f), sz(0.11f, 0.10f))
            drawArc(line, 0f, 180f, true, p(cx - 0.055f, 0.46f), sz(0.11f, 0.10f), style = stroke(0.02f))
            drawCircle(line, size.width * 0.02f, p(cx, 0.525f))
            // Heavy sleepy eyelid line
            drawLine(line, p(cx - 0.065f, 0.505f), p(cx + 0.065f, 0.505f), strokeWidth = size.width * 0.024f, cap = StrokeCap.Round)
        }
    }

    // Funny plump lips (tarako-kuchibiru / pouty duck-like cute lips)
    if (mood == Mood.IDLE) {
        drawOval(jellyLip, p(0.43f, 0.59f), sz(0.14f, 0.075f))
        drawOval(line, p(0.43f, 0.59f), sz(0.14f, 0.075f), style = stroke(0.02f))
        drawLine(line, p(0.44f, 0.628f), p(0.56f, 0.628f), strokeWidth = size.width * 0.016f, cap = StrokeCap.Round)
    } else {
        drawOval(jellyLip, p(0.42f, 0.58f), sz(0.16f, 0.10f))
        drawOval(line, p(0.42f, 0.58f), sz(0.16f, 0.10f), style = stroke(0.02f))
        drawOval(Color(0xFF7B2D42), p(0.455f, 0.605f), sz(0.09f, 0.05f))
    }

    // Tiny blush dots
    drawCircle(BLUSH_PINK.copy(alpha = 0.55f), size.width * 0.03f, p(0.26f, 0.60f))
    drawCircle(BLUSH_PINK.copy(alpha = 0.55f), size.width * 0.03f, p(0.74f, 0.60f))
}

// ---------------------------------------------------------------------------
// Shared eye/mouth/sparkle helpers
// ---------------------------------------------------------------------------
private fun DrawScope.drawAnimeEyes(
    topIris: Color,
    bottomIris: Color,
    mood: Mood,
    blink: Float,
    y: Float,
    gap: Float,
    lash: Boolean,
) {
    val cxL = 0.5f - gap / 2
    val cxR = 0.5f + gap / 2
    if (mood == Mood.CHEER || blink > 0.5f) {
        val st = stroke(0.024f)
        for (cx in listOf(cxL, cxR)) {
            val path = Path().apply {
                moveTo(size.width * (cx - 0.052f), size.height * (y + 0.015f))
                quadraticTo(size.width * cx, size.height * (y - 0.05f), size.width * (cx + 0.052f), size.height * (y + 0.015f))
            }
            drawPath(path, WARM_LINE, style = st)
        }
        return
    }
    for (cx in listOf(cxL, cxR)) {
        // Sclera
        drawOval(Color.White, p(cx - 0.052f, y - 0.055f), sz(0.104f, 0.115f))
        // Iris
        drawOval(topIris, p(cx - 0.042f, y - 0.048f), sz(0.084f, 0.102f))
        drawOval(bottomIris, p(cx - 0.032f, y - 0.002f), sz(0.064f, 0.050f))
        // Catchlights
        drawCircle(Color.White, size.width * 0.017f, p(cx - 0.015f, y - 0.022f))
        drawCircle(Color.White.copy(alpha = 0.85f), size.width * 0.008f, p(cx + 0.018f, y + 0.026f))
        // Upper eyelid arc
        drawArc(WARM_LINE, 195f, 150f, false, p(cx - 0.056f, y - 0.060f), sz(0.112f, 0.075f), style = stroke(if (lash) 0.024f else 0.02f))
    }
}

private fun DrawScope.drawMascotEyes(mood: Mood, blink: Float, y: Float, gap: Float, line: Color) {
    val cxL = 0.5f - gap / 2
    val cxR = 0.5f + gap / 2
    if (mood == Mood.CHEER || blink > 0.5f) {
        val st = stroke(0.026f)
        for (cx in listOf(cxL, cxR)) {
            val path = Path().apply {
                moveTo(size.width * (cx - 0.048f), size.height * (y + 0.015f))
                quadraticTo(size.width * cx, size.height * (y - 0.045f), size.width * (cx + 0.048f), size.height * (y + 0.015f))
            }
            drawPath(path, line, style = st)
        }
        return
    }
    for (cx in listOf(cxL, cxR)) {
        drawCircle(line, size.width * 0.048f, p(cx, y))
        drawCircle(Color.White, size.width * 0.019f, p(cx - 0.014f, y - 0.016f))
        drawCircle(Color.White.copy(alpha = 0.85f), size.width * 0.009f, p(cx + 0.016f, y + 0.018f))
    }
}

private fun DrawScope.drawWarmMouth(mood: Mood, y: Float) {
    when (mood) {
        Mood.IDLE -> drawArc(
            Color(0xFF9E524E), 20f, 140f, false,
            p(0.45f, y - 0.025f), sz(0.10f, 0.045f),
            style = stroke(0.018f),
        )
        Mood.HAPPY -> drawArc(
            Color(0xFF9E524E), 10f, 160f, false,
            p(0.43f, y - 0.03f), sz(0.14f, 0.065f),
            style = stroke(0.02f),
        )
        Mood.CHEER -> {
            drawArc(Color(0xFFC44D4B), 0f, 180f, true, p(0.43f, y - 0.03f), sz(0.14f, 0.09f), style = Fill)
            drawArc(Color(0xFFFF9AA2), 20f, 140f, true, p(0.455f, y + 0.005f), sz(0.09f, 0.045f), style = Fill)
        }
    }
}

private fun DrawScope.drawSparkles(phase: Float) {
    val spots = listOf(0.09f to 0.19f, 0.91f to 0.16f, 0.07f to 0.72f, 0.93f to 0.66f)
    spots.forEachIndexed { i, (x, y) ->
        val s = size.width * (0.038f + 0.028f * (if (i % 2 == 0) phase else 1 - phase))
        val c = p(x, y)
        rotate(45f * phase, c) {
            drawLine(Color(0xFFFFC107), Offset(c.x - s, c.y), Offset(c.x + s, c.y), strokeWidth = size.width * 0.018f, cap = StrokeCap.Round)
            drawLine(Color(0xFFFFC107), Offset(c.x, c.y - s), Offset(c.x, c.y + s), strokeWidth = size.width * 0.018f, cap = StrokeCap.Round)
        }
    }
}
