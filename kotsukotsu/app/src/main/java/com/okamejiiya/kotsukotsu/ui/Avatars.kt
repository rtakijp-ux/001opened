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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.okamejiiya.kotsukotsu.domain.Avatar

/** Expression of the cheer character. */
enum class Mood { IDLE, HAPPY, CHEER }

/**
 * Original chibi-style cheer characters drawn with Canvas (no bitmap assets):
 * HINA (pink-haired girl with a side tail), SORA (blue-haired boy), MOCHI (round white cat), PIPPO (little robot).
 */
@Composable
fun AvatarView(avatar: Avatar, mood: Mood, size: Dp = 84.dp, modifier: Modifier = Modifier) {
    if (avatar == Avatar.NONE) return
    val t = rememberInfiniteTransition(label = "avatar")
    val bob by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (mood == Mood.CHEER) 500 else 1600, easing = LinearEasing), RepeatMode.Reverse),
        label = "bob",
    )
    val blink by t.animateFloat(
        initialValue = 0f, targetValue = 0f,
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 3800
            0f at 0; 0f at 3500; 1f at 3600; 0f at 3700
        }),
        label = "blink",
    )
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val lift = -bob * w * (if (mood == Mood.CHEER) 0.06f else 0.025f)
        translate(top = lift) {
            when (avatar) {
                Avatar.HINA -> drawHuman(Color(0xFFF48FB1), Color(0xFFD9668F), Color(0xFF7E57C2), mood, blink, girl = true)
                Avatar.SORA -> drawHuman(Color(0xFF5C8DF6), Color(0xFF3F6AD0), Color(0xFF26A69A), mood, blink, girl = false)
                Avatar.MOCHI -> drawCat(mood, blink)
                Avatar.PIPPO -> drawRobot(mood, blink)
                Avatar.NONE -> Unit
            }
        }
        if (mood == Mood.CHEER) drawSparkles(bob)
    }
}

private fun DrawScope.p(x: Float, y: Float) = Offset(size.width * x, size.height * y)
private fun DrawScope.sz(x: Float, y: Float) = Size(size.width * x, size.height * y)

private fun DrawScope.drawHuman(hair: Color, hairShade: Color, eye: Color, mood: Mood, blink: Float, girl: Boolean) {
    val skin = Color(0xFFFFE4D2)
    val outfit = if (girl) Color(0xFFFFF3B0) else Color(0xFFB9E4C9)
    // body
    drawRoundRect(outfit, p(0.30f, 0.74f), sz(0.40f, 0.30f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.12f))
    drawRect(skin, p(0.45f, 0.68f), sz(0.10f, 0.08f))
    // back hair
    drawOval(hairShade, p(0.17f, 0.10f), sz(0.66f, if (girl) 0.70f else 0.58f))
    if (girl) {
        // side tail with a ribbon
        drawOval(hair, p(0.74f, 0.30f), sz(0.18f, 0.36f))
        drawCircle(Color(0xFFFFD54F), size.width * 0.05f, p(0.78f, 0.30f))
    }
    // face
    drawOval(skin, p(0.24f, 0.22f), sz(0.52f, 0.50f))
    // bangs
    drawArc(hair, 180f, 180f, true, p(0.20f, 0.11f), sz(0.60f, 0.38f))
    val bangs = Path().apply {
        moveTo(size.width * 0.22f, size.height * 0.30f)
        val tips = listOf(0.30f to 0.40f, 0.38f to 0.31f, 0.46f to 0.41f, 0.54f to 0.31f, 0.62f to 0.40f, 0.70f to 0.31f, 0.78f to 0.36f)
        for ((x, y) in tips) lineTo(size.width * x, size.height * y)
        lineTo(size.width * 0.78f, size.height * 0.28f)
        close()
    }
    drawPath(bangs, hair)
    if (!girl) {
        // spiky top and one cowlick
        val spikes = Path().apply {
            moveTo(size.width * 0.26f, size.height * 0.20f)
            lineTo(size.width * 0.30f, size.height * 0.06f)
            lineTo(size.width * 0.40f, size.height * 0.15f)
            lineTo(size.width * 0.50f, size.height * 0.02f)
            lineTo(size.width * 0.58f, size.height * 0.14f)
            lineTo(size.width * 0.70f, size.height * 0.06f)
            lineTo(size.width * 0.74f, size.height * 0.20f)
            close()
        }
        drawPath(spikes, hair)
    } else {
        drawCircle(Color.White.copy(alpha = 0.35f), size.width * 0.05f, p(0.36f, 0.18f))
    }
    drawEyes(eye, mood, blink, y = 0.46f, gap = 0.20f)
    // blush
    drawOval(Color(0xFFFF8A80).copy(alpha = 0.45f), p(0.29f, 0.55f), sz(0.09f, 0.045f))
    drawOval(Color(0xFFFF8A80).copy(alpha = 0.45f), p(0.62f, 0.55f), sz(0.09f, 0.045f))
    drawMouth(mood, y = 0.60f)
}

private fun DrawScope.drawEyes(iris: Color, mood: Mood, blink: Float, y: Float, gap: Float) {
    val cxL = 0.5f - gap / 2
    val cxR = 0.5f + gap / 2
    if (mood != Mood.IDLE || blink > 0.5f) {
        // ^ ^ happy / closed eyes
        val stroke = Stroke(width = size.width * 0.025f, cap = StrokeCap.Round)
        for (cx in listOf(cxL, cxR)) {
            val path = Path().apply {
                moveTo(size.width * (cx - 0.05f), size.height * (y + 0.02f))
                quadraticTo(size.width * cx, size.height * (y - 0.05f), size.width * (cx + 0.05f), size.height * (y + 0.02f))
            }
            drawPath(path, Color(0xFF3A2A40), style = stroke)
        }
        return
    }
    for (cx in listOf(cxL, cxR)) {
        drawOval(Color(0xFF2E2238), p(cx - 0.045f, y - 0.06f), sz(0.09f, 0.12f))
        drawOval(iris, p(cx - 0.035f, y - 0.01f), sz(0.07f, 0.06f))
        drawCircle(Color.White, size.width * 0.018f, p(cx - 0.015f, y - 0.03f))
        drawCircle(Color.White.copy(alpha = 0.8f), size.width * 0.008f, p(cx + 0.02f, y + 0.025f))
    }
}

private fun DrawScope.drawMouth(mood: Mood, y: Float) {
    if (mood == Mood.IDLE) {
        drawArc(Color(0xFF8D4A4A), 20f, 140f, false, p(0.45f, y - 0.03f), sz(0.10f, 0.05f),
            style = Stroke(width = size.width * 0.018f, cap = StrokeCap.Round))
    } else {
        drawArc(Color(0xFFB0413E), 0f, 180f, true, p(0.43f, y - 0.035f), sz(0.14f, 0.09f))
        drawArc(Color(0xFFFF8A80), 20f, 140f, true, p(0.46f, y), sz(0.08f, 0.04f))
    }
}

private fun DrawScope.drawCat(mood: Mood, blink: Float) {
    val fur = Color(0xFFFFFBF5)
    val line = Color(0xFFBCAAA4)
    // ears
    for (left in listOf(true, false)) {
        val x0 = if (left) 0.20f else 0.80f
        val x1 = if (left) 0.40f else 0.60f
        val tip = if (left) 0.22f else 0.78f
        val ear = Path().apply {
            moveTo(size.width * x0, size.height * 0.42f)
            lineTo(size.width * tip, size.height * 0.10f)
            lineTo(size.width * x1, size.height * 0.30f)
            close()
        }
        drawPath(ear, fur)
        drawPath(ear, line, style = Stroke(width = size.width * 0.015f))
    }
    // body (mochi)
    drawOval(fur, p(0.12f, 0.24f), sz(0.76f, 0.66f))
    drawOval(line, p(0.12f, 0.24f), sz(0.76f, 0.66f), style = Stroke(width = size.width * 0.015f))
    // patch
    drawOval(Color(0xFFFFCC80), p(0.56f, 0.30f), sz(0.20f, 0.16f))
    drawEyes(Color(0xFF6D4C41), mood, blink, y = 0.52f, gap = 0.24f)
    // ω mouth
    val stroke = Stroke(width = size.width * 0.018f, cap = StrokeCap.Round)
    drawArc(Color(0xFF6D4C41), 0f, 180f, false, p(0.43f, 0.57f), sz(0.07f, 0.05f), style = stroke)
    drawArc(Color(0xFF6D4C41), 0f, 180f, false, p(0.50f, 0.57f), sz(0.07f, 0.05f), style = stroke)
    if (mood != Mood.IDLE) drawOval(Color(0xFFFF8A80), p(0.47f, 0.62f), sz(0.06f, 0.06f))
    // whiskers
    for ((y, dy) in listOf(0.58f to -0.02f, 0.62f to 0.02f)) {
        drawLine(line, p(0.14f, y + dy), p(0.32f, y), strokeWidth = size.width * 0.01f)
        drawLine(line, p(0.86f, y + dy), p(0.68f, y), strokeWidth = size.width * 0.01f)
    }
    drawOval(Color(0xFFFF8A80).copy(alpha = 0.45f), p(0.24f, 0.60f), sz(0.09f, 0.045f))
    drawOval(Color(0xFFFF8A80).copy(alpha = 0.45f), p(0.67f, 0.60f), sz(0.09f, 0.045f))
}

private fun DrawScope.drawRobot(mood: Mood, blink: Float) {
    val body = Color(0xFF90A4AE)
    val dark = Color(0xFF263238)
    val glow = Color(0xFF4DD0E1)
    // antenna
    drawLine(body, p(0.5f, 0.20f), p(0.5f, 0.08f), strokeWidth = size.width * 0.03f)
    drawCircle(if (mood == Mood.IDLE) Color(0xFFFFB74D) else Color(0xFFFF5252), size.width * 0.05f, p(0.5f, 0.07f))
    // body + head
    drawRoundRect(body, p(0.32f, 0.72f), sz(0.36f, 0.26f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.08f))
    drawCircle(glow.copy(alpha = 0.8f), size.width * 0.04f, p(0.5f, 0.84f))
    drawRoundRect(body, p(0.16f, 0.20f), sz(0.68f, 0.54f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.16f))
    drawRoundRect(dark, p(0.24f, 0.30f), sz(0.52f, 0.34f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.10f))
    // ears
    drawRoundRect(body, p(0.08f, 0.38f), sz(0.10f, 0.18f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.04f))
    drawRoundRect(body, p(0.82f, 0.38f), sz(0.10f, 0.18f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.04f))
    if (mood != Mood.IDLE || blink > 0.5f) {
        val stroke = Stroke(width = size.width * 0.03f, cap = StrokeCap.Round)
        for (cx in listOf(0.40f, 0.60f)) {
            val path = Path().apply {
                moveTo(size.width * (cx - 0.05f), size.height * 0.48f)
                quadraticTo(size.width * cx, size.height * 0.40f, size.width * (cx + 0.05f), size.height * 0.48f)
            }
            drawPath(path, glow, style = stroke)
        }
    } else {
        drawOval(glow, p(0.35f, 0.39f), sz(0.09f, 0.12f))
        drawOval(glow, p(0.56f, 0.39f), sz(0.09f, 0.12f))
    }
    drawArc(glow, 0f, 180f, mood != Mood.IDLE, p(0.44f, 0.52f), sz(0.12f, 0.07f),
        style = if (mood == Mood.IDLE) Stroke(width = size.width * 0.02f, cap = StrokeCap.Round) else androidx.compose.ui.graphics.drawscope.Fill)
    drawOval(Color(0xFFFF8A80).copy(alpha = 0.55f), p(0.25f, 0.53f), sz(0.08f, 0.04f))
    drawOval(Color(0xFFFF8A80).copy(alpha = 0.55f), p(0.67f, 0.53f), sz(0.08f, 0.04f))
}

private fun DrawScope.drawSparkles(phase: Float) {
    val spots = listOf(0.08f to 0.20f, 0.90f to 0.16f, 0.06f to 0.70f, 0.92f to 0.64f)
    spots.forEachIndexed { i, (x, y) ->
        val s = size.width * (0.04f + 0.03f * (if (i % 2 == 0) phase else 1 - phase))
        val c = p(x, y)
        rotate(45f * phase, c) {
            drawLine(Color(0xFFFFC107), Offset(c.x - s, c.y), Offset(c.x + s, c.y), strokeWidth = size.width * 0.015f, cap = StrokeCap.Round)
            drawLine(Color(0xFFFFC107), Offset(c.x, c.y - s), Offset(c.x, c.y + s), strokeWidth = size.width * 0.015f, cap = StrokeCap.Round)
        }
    }
}
