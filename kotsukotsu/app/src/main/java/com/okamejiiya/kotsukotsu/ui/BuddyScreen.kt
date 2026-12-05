package com.okamejiiya.kotsukotsu.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.kotsukotsu.BuildConfig
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.Avatar
import com.okamejiiya.kotsukotsu.domain.Bond
import com.okamejiiya.kotsukotsu.domain.BuddyMood
import com.okamejiiya.kotsukotsu.domain.Gift
import com.okamejiiya.kotsukotsu.domain.Growth
import com.okamejiiya.kotsukotsu.domain.GrowthRules
import com.okamejiiya.kotsukotsu.domain.Keepsake
import kotlinx.coroutines.delay
import kotlin.random.Random

private val STAGE_HEARTS = listOf("🤍", "💛", "🧡", "💗", "💖")

/** The buddy with its growth shown: dimmed with a tear when sad, a thought bubble when lonely, a heart for the bond stage. */
@Composable
fun BuddyAvatar(avatar: Avatar, growth: Growth, mood: Mood, size: Dp, modifier: Modifier = Modifier) {
    val buddyMood = GrowthRules.mood(growth)
    val bond = growth.bonds[avatar] ?: Bond()
    Box(modifier) {
        AvatarView(
            avatar, if (buddyMood == BuddyMood.SAD && mood != Mood.CHEER) Mood.IDLE else mood, size,
            Modifier.alpha(if (buddyMood == BuddyMood.SAD && mood != Mood.CHEER) 0.6f else 1f),
        )
        val corner = when (buddyMood) {
            BuddyMood.SAD -> "💧"
            BuddyMood.LONELY -> "💭"
            BuddyMood.HAPPY -> null
        }
        if (corner != null && mood != Mood.CHEER) Text(corner, fontSize = (size.value / 5).sp, modifier = Modifier.align(Alignment.TopEnd))
        Text(STAGE_HEARTS[GrowthRules.stage(bond)], fontSize = (size.value / 6).sp, modifier = Modifier.align(Alignment.BottomEnd))
    }
}

/** "🎁 3" under the buddy on the Today screen (or a small "raise me" hint). */
@Composable
fun GiftBadge(count: Int) {
    Text(
        if (count > 0) "🎁 $count" else stringResource(R.string.buddy_tap),
        style = MaterialTheme.typography.labelMedium,
        color = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (count > 0) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
    )
}

@Composable
fun giftName(g: Gift): String = stringResource(
    when (g) {
        Gift.RICE_BALL -> R.string.gift_rice_ball
        Gift.COOKIE -> R.string.gift_cookie
        Gift.PICTURE_BOOK -> R.string.gift_picture_book
        Gift.FLOWER -> R.string.gift_flower
        Gift.PUZZLE -> R.string.gift_puzzle
        Gift.MUSIC_BOX -> R.string.gift_music_box
        Gift.CAKE -> R.string.gift_cake
        Gift.TELESCOPE -> R.string.gift_telescope
        Gift.STAR_JAR -> R.string.gift_star_jar
    },
)

private fun keepsakeRes(k: Keepsake): Int = when (k) {
    Keepsake.CLOVER -> R.string.ks_clover
    Keepsake.ACORN -> R.string.ks_acorn
    Keepsake.SHELL -> R.string.ks_shell
    Keepsake.GEM -> R.string.ks_gem
    Keepsake.LETTER -> R.string.ks_letter
    Keepsake.DRAWING -> R.string.ks_drawing
    Keepsake.FLOWER_CROWN -> R.string.ks_flower_crown
    Keepsake.BALLOON -> R.string.ks_balloon
    Keepsake.FEATHER -> R.string.ks_feather
    Keepsake.MAPLE -> R.string.ks_maple
    Keepsake.RIBBON -> R.string.ks_ribbon
    Keepsake.BELL -> R.string.ks_bell
    Keepsake.SNOWFLAKE -> R.string.ks_snowflake
    Keepsake.RAINBOW -> R.string.ks_rainbow
    Keepsake.MOON -> R.string.ks_moon
    Keepsake.TREASURE_MAP -> R.string.ks_treasure_map
}

/** Lines in each buddy's own voice: thanks for a gift, or lonely/sad when habits are skipped. */
object BuddyLines {
    private fun thanks(a: Avatar): Int? = when (a) {
        Avatar.NONE -> null
        Avatar.HINA -> R.array.thanks_hina
        Avatar.SORA -> R.array.thanks_sora
        Avatar.GOU -> R.array.thanks_gou
        Avatar.REIKA -> R.array.thanks_reika
        Avatar.PIPPO -> R.array.thanks_pippo
        Avatar.KORO -> R.array.thanks_koro
        Avatar.MOCHI -> R.array.thanks_mochi
        Avatar.MOYAPPI -> R.array.thanks_moyappi
        Avatar.BONYO -> R.array.thanks_bonyo
    }

    private fun lonely(a: Avatar): Int? = when (a) {
        Avatar.NONE -> null
        Avatar.HINA -> R.array.lonely_hina
        Avatar.SORA -> R.array.lonely_sora
        Avatar.GOU -> R.array.lonely_gou
        Avatar.REIKA -> R.array.lonely_reika
        Avatar.PIPPO -> R.array.lonely_pippo
        Avatar.KORO -> R.array.lonely_koro
        Avatar.MOCHI -> R.array.lonely_mochi
        Avatar.MOYAPPI -> R.array.lonely_moyappi
        Avatar.BONYO -> R.array.lonely_bonyo
    }

    private fun pick(context: Context, res: Int?, seed: Int?): String {
        val lines = res?.let { context.resources.getStringArray(it) } ?: return ""
        if (lines.isEmpty()) return ""
        return lines[(if (seed != null) Random(seed) else Random.Default).nextInt(lines.size)]
    }

    fun thanksLine(context: Context, a: Avatar): String = pick(context, thanks(a), null)
    fun lonelyLine(context: Context, a: Avatar, seed: Int): String = pick(context, lonely(a), seed)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuddyScreen(state: AppState, onBack: () -> Unit, onPremium: () -> Unit) {
    val context = LocalContext.current
    val premium = state.hasPremium(BuildConfig.DEBUG)
    val growth = state.growth
    val avatar = state.avatar
    val bond = growth.bonds[avatar] ?: Bond()
    val buddyMood = GrowthRules.mood(growth)
    var reaction by remember { mutableStateOf<String?>(null) }
    var reactionSerial by remember { mutableIntStateOf(0) }
    LaunchedEffect(reactionSerial) {
        if (reaction != null) {
            delay(4000)
            reaction = null
        }
    }
    val idle = remember(avatar, buddyMood) {
        when (buddyMood) {
            BuddyMood.HAPPY -> Praise.line(context, avatar, state.praiseStyle, PraiseKind.IDLE, seed = HabitRepository.today().toInt())
            else -> BuddyLines.lonelyLine(context, avatar, HabitRepository.today().toInt())
        }
    }
    val name = avatarName(avatar)
    val levelUpText = stringResource(R.string.buddy_level_up, name)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.buddy_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (avatar == Avatar.NONE) {
                SectionCard { Text(stringResource(R.string.buddy_none), style = MaterialTheme.typography.bodyMedium) }
            } else {
                // ---- the buddy, its words and its growth
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BuddyAvatar(avatar, growth, if (reaction != null) Mood.CHEER else Mood.HAPPY, 120.dp)
                        HSpace(12.dp)
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                STAGE_HEARTS[GrowthRules.stage(bond)] + " " + stageName(GrowthRules.stage(bond)),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            )
                            VSpace(4.dp)
                            Text(
                                stringResource(
                                    when (buddyMood) {
                                        BuddyMood.HAPPY -> R.string.mood_happy
                                        BuddyMood.LONELY -> R.string.mood_lonely
                                        BuddyMood.SAD -> R.string.mood_sad
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (buddyMood == BuddyMood.SAD) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    VSpace(8.dp)
                    Box(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)).padding(12.dp),
                    ) {
                        Text(reaction ?: idle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    VSpace(10.dp)
                    Meter("🧠 " + stringResource(R.string.buddy_smart), bond.smart)
                    VSpace(6.dp)
                    Meter("💗 " + stringResource(R.string.buddy_heart), bond.heart)
                }

                // ---- gifts to give
                SectionCard {
                    Text(stringResource(R.string.gifts_title, growth.giftCount), style = MaterialTheme.typography.titleSmall)
                    VSpace(6.dp)
                    val owned = Gift.entries.filter { (growth.inventory[it] ?: 0) > 0 }
                    if (owned.isEmpty()) {
                        Text(stringResource(R.string.gifts_empty), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(stringResource(R.string.gift_give_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        VSpace(6.dp)
                        Grid(owned, 4) { g ->
                            val n = growth.inventory[g] ?: 0
                            Column(
                                Modifier.fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp))
                                    .clickable {
                                        val fed = HabitRepository.feed(avatar, g) ?: return@clickable
                                        val parts = mutableListOf(BuddyLines.thanksLine(context, avatar))
                                        if (fed.levelUp) parts += levelUpText
                                        fed.keepsake?.let { k ->
                                            parts += context.getString(R.string.keepsake_got, name, k.emoji + " " + context.getString(keepsakeRes(k)))
                                        }
                                        reaction = parts.filter { it.isNotBlank() }.joinToString("\n")
                                        reactionSerial++
                                    }
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(g.emoji, fontSize = 28.sp)
                                Text("×$n", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(giftName(g), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(
                                        g.smart.takeIf { it > 0 }?.let { "🧠+$it" },
                                        g.heart.takeIf { it > 0 }?.let { "💗+$it" },
                                    ).joinToString(" "),
                                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // ---- all buddies (switch who you are raising)
            SectionCard {
                Text(stringResource(R.string.buddy_friends), style = MaterialTheme.typography.titleSmall)
                VSpace(6.dp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Avatar.entries.filter { it != Avatar.NONE }.forEach { a ->
                        val locked = a.premium && !premium
                        val b = growth.bonds[a] ?: Bond()
                        val selected = a == avatar
                        Column(
                            Modifier.border(
                                if (selected) 2.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(14.dp),
                            ).clickable { if (locked) onPremium() else HabitRepository.update { it.copy(avatar = a) } }.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BuddyAvatar(a, growth, Mood.IDLE, 56.dp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(avatarName(a), style = MaterialTheme.typography.labelMedium)
                                if (locked) { HSpace(2.dp); PremiumLock(12.dp) }
                            }
                            Text(
                                stringResource(R.string.buddy_level, (GrowthRules.level(b.smart) + GrowthRules.level(b.heart)) / 2),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // ---- keepsake album and gift collection (to complete)
            SectionCard {
                Text(stringResource(R.string.album_title, growth.keepsakes.size, Keepsake.entries.size), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.album_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                VSpace(6.dp)
                Grid(Keepsake.entries, 4) { k ->
                    val giver = growth.keepsakes[k]
                    Column(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(if (giver != null) k.emoji else "❔", fontSize = 24.sp, modifier = Modifier.alpha(if (giver != null) 1f else 0.5f))
                        Text(
                            if (giver != null) stringResource(keepsakeRes(k)) else "？",
                            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        )
                        if (giver != null) Text(avatarName(giver), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                VSpace(10.dp)
                Text(stringResource(R.string.collection_title, growth.discovered.size, Gift.entries.size), style = MaterialTheme.typography.titleSmall)
                VSpace(4.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Gift.entries.forEach { g ->
                        Text(if (g in growth.discovered) g.emoji else "❔", fontSize = 22.sp,
                            modifier = Modifier.alpha(if (g in growth.discovered) 1f else 0.4f))
                    }
                }
            }

            // ---- how it works
            var rules by remember { mutableStateOf(false) }
            TextButton(onClick = { rules = !rules }) { Text(stringResource(R.string.buddy_rules_title)) }
            AnimatedVisibility(rules, enter = fadeIn() + slideInVertically(), exit = fadeOut()) {
                SectionCard { Text(stringResource(R.string.buddy_rules), style = MaterialTheme.typography.bodySmall) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Meter(label: String, points: Int) {
    val level = GrowthRules.level(points)
    val floor = GrowthRules.LEVELS[level - 1]
    val next = GrowthRules.toNext(points)
    val frac = if (next == null) 1f else (points - floor).toFloat() / (points - floor + next)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.buddy_level, level), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(8.dp))
        Text(
            if (next == null) stringResource(R.string.buddy_max) else stringResource(R.string.buddy_next, next),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun stageName(stage: Int): String = stringResource(
    when (stage) {
        0 -> R.string.stage_0
        1 -> R.string.stage_1
        2 -> R.string.stage_2
        3 -> R.string.stage_3
        else -> R.string.stage_4
    },
)

/** Simple fixed-column grid inside a scrolling column. */
@Composable
private fun <T> Grid(items: List<T>, columns: Int, cell: @Composable (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { Box(Modifier.weight(1f)) { cell(it) } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
