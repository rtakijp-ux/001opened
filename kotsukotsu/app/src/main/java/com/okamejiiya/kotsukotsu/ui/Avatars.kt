package com.okamejiiya.kotsukotsu.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.domain.Avatar

/** Expression / animation intensity of the cheer character. */
enum class Mood { IDLE, HAPPY, CHEER }

/**
 * Illustrated cheer character avatar rendered from high-resolution WebP artwork with mood-driven
 * motion (gentle breathing on IDLE, joyful bounce on HAPPY, celebratory sparkle burst on CHEER).
 *
 * - HINA: casual anime-style female (gentle & warm)
 * - SORA: casual anime-style male (chill & friendly buddy)
 * - GOU: strict male sports coach (stoic & passionate)
 * - REIKA: strict female mentor (cool & articulate)
 * - PIPPO: approachable companion robot (calm & encouraging)
 * - KORO: adorable picture-book puppy (earnest & pure)
 * - MOCHI: adorable picture-book kitten (laid-back & affectionate)
 * - MOYAPPI: weird-cute sprout-bean yuru-chara (surreal & quirky)
 * - BONYO: weird-cute squishy jelly yuru-chara (ultra-chill & goofy)
 */
@Composable
fun AvatarView(avatar: Avatar, mood: Mood, size: Dp = 84.dp, modifier: Modifier = Modifier) {
    val resId = avatarDrawable(avatar) ?: return
    val t = rememberInfiniteTransition(label = "avatar")
    val phase by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(
                durationMillis = when (mood) {
                    Mood.CHEER -> 480
                    Mood.HAPPY -> 1100
                    Mood.IDLE -> 1900
                },
                easing = FastOutSlowInEasing,
            ),
            RepeatMode.Reverse,
        ),
        label = "phase",
    )

    val ringColor = avatarRingColor(avatar)
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(resId),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (mood == Mood.CHEER) 3.dp else 2.dp)
                .graphicsLayer {
                    val bounce = when (mood) {
                        Mood.CHEER -> -phase * size.toPx() * 0.055f
                        Mood.HAPPY -> -phase * size.toPx() * 0.025f
                        Mood.IDLE -> -phase * size.toPx() * 0.012f
                    }
                    translationY = bounce
                    val s = when (mood) {
                        Mood.CHEER -> 1f + phase * 0.04f
                        Mood.HAPPY -> 1f + phase * 0.018f
                        Mood.IDLE -> 1f
                    }
                    scaleX = s
                    scaleY = s
                    rotationZ = when (mood) {
                        Mood.CHEER -> (phase - 0.5f) * 5f
                        Mood.HAPPY -> (phase - 0.5f) * 2.5f
                        Mood.IDLE -> 0f
                    }
                }
                .clip(CircleShape)
                .border(
                    width = if (mood == Mood.CHEER) 2.5.dp else 1.5.dp,
                    color = if (mood == Mood.CHEER) Color(0xFFFFC107) else ringColor,
                    shape = CircleShape,
                ),
        )
        if (mood == Mood.CHEER) {
            Canvas(Modifier.fillMaxSize()) { drawSparkles(phase) }
        }
    }
}

@DrawableRes
private fun avatarDrawable(avatar: Avatar): Int? = when (avatar) {
    Avatar.HINA -> R.drawable.avatar_hina
    Avatar.SORA -> R.drawable.avatar_sora
    Avatar.GOU -> R.drawable.avatar_gou
    Avatar.REIKA -> R.drawable.avatar_reika
    Avatar.PIPPO -> R.drawable.avatar_pippo
    Avatar.KORO -> R.drawable.avatar_koro
    Avatar.MOCHI -> R.drawable.avatar_mochi
    Avatar.MOYAPPI -> R.drawable.avatar_moyappi
    Avatar.BONYO -> R.drawable.avatar_bonyo
    Avatar.NONE -> null
}

private fun avatarRingColor(avatar: Avatar): Color = when (avatar) {
    Avatar.HINA -> Color(0xFFE6A98A)
    Avatar.SORA -> Color(0xFF7CA9D9)
    Avatar.GOU -> Color(0xFFE08B67)
    Avatar.REIKA -> Color(0xFFA28FD0)
    Avatar.PIPPO -> Color(0xFF6BC4B8)
    Avatar.KORO -> Color(0xFFE0BA67)
    Avatar.MOCHI -> Color(0xFFE69DB2)
    Avatar.MOYAPPI -> Color(0xFF93BA6A)
    Avatar.BONYO -> Color(0xFFC594DC)
    Avatar.NONE -> Color.Transparent
}

private fun DrawScope.drawSparkles(phase: Float) {
    val spots = listOf(0.09f to 0.16f, 0.91f to 0.14f, 0.08f to 0.80f, 0.92f to 0.78f)
    spots.forEachIndexed { i, (x, y) ->
        val s = size.width * (0.042f + 0.028f * (if (i % 2 == 0) phase else 1f - phase))
        val c = Offset(size.width * x, size.height * y)
        rotate(45f * phase, c) {
            drawLine(
                Color(0xFFFFC107),
                Offset(c.x - s, c.y),
                Offset(c.x + s, c.y),
                strokeWidth = size.width * 0.02f,
                cap = StrokeCap.Round,
            )
            drawLine(
                Color(0xFFFFC107),
                Offset(c.x, c.y - s),
                Offset(c.x, c.y + s),
                strokeWidth = size.width * 0.02f,
                cap = StrokeCap.Round,
            )
        }
    }
}
