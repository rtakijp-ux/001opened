package com.okamejiiya.watashirhythm.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.BodyMath
import com.okamejiiya.watashirhythm.domain.Companion
import com.okamejiiya.watashirhythm.domain.CompanionMode
import com.okamejiiya.watashirhythm.domain.Emotion
import com.okamejiiya.watashirhythm.domain.Relationship
import com.okamejiiya.watashirhythm.domain.RewardEvent
import com.okamejiiya.watashirhythm.domain.RewardState
import com.okamejiiya.watashirhythm.domain.Rewards
import com.okamejiiya.watashirhythm.domain.Spend
import com.okamejiiya.watashirhythm.domain.SpendKind
import com.okamejiiya.watashirhythm.domain.minAgeOn
import kotlinx.coroutines.delay
import java.time.LocalDate

private val BRONZE = Color(0xFFB87333)
private val SILVER = Color(0xFF9AA4AE)
private val GOLD = Color(0xFFE5A100)
private val TICKET = Color(0xFF7B6CD9)

@Composable
private fun Coin(color: Color, label: String, count: Int, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.size(16.dp)) { drawCircle(color); drawCircle(Color.White.copy(alpha = 0.35f), radius = size.minDimension / 4) }
        Text("$label $count", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Balances(r: RewardState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Coin(BRONZE, stringResource(R.string.coin_bronze), r.bronze)
        Coin(SILVER, stringResource(R.string.coin_silver), r.silver)
        Coin(GOLD, stringResource(R.string.coin_gold), r.gold)
        Coin(TICKET, stringResource(R.string.ticket), r.tickets)
    }
}

/** Home card: coins, tickets, streak, and what happened yesterday (spec 4.5, 4.5.1). */
@Composable
fun RewardsCard(state: AppState, onOpen: () -> Unit) {
    val today = todayEpochDay()
    val r = Rewards.compute(state, today)
    SectionCard(stringResource(R.string.rewards_title)) {
        Balances(r)
        Text(stringResource(R.string.streak_line, r.streak, r.bestStreak), style = MaterialTheme.typography.titleMedium)
        val y = r.log.filter { it.day == today - 1 }
        when {
            r.log.any { it.day == today && it.event == RewardEvent.WELCOME_BACK } -> Text(stringResource(R.string.rew_welcome_back))
            y.any { it.event == RewardEvent.REST_USED } -> Hint(stringResource(R.string.rew_rest_used))
            y.any { it.event == RewardEvent.CARE_DAY } -> Hint(stringResource(R.string.rew_care_day))
        }
        Hint(stringResource(if (r.recordedToday) R.string.rew_today_done else R.string.rew_today_todo))
        if (r.tickets >= Rewards.MAX_TICKETS) Hint(stringResource(R.string.rew_tickets_full), Palette.warn)
        OutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.rew_open)) }
    }
}

private fun costText(k: SpendKind, b: String, s: String, g: String, t: String): String = buildList {
    if (k.bronze > 0) add("$b ×${k.bronze}")
    if (k.silver > 0) add("$s ×${k.silver}")
    if (k.gold > 0) add("$g ×${k.gold}")
    if (k.tickets > 0) add("$t ×${k.tickets}")
}.joinToString(" ")

private fun spendName(k: SpendKind) = when (k) {
    SpendKind.SNACK -> R.string.spend_snack
    SpendKind.FEAST -> R.string.spend_feast
    SpendKind.PRESENT -> R.string.spend_present
    SpendKind.TICKET_FOOD -> R.string.spend_ticket_food
}

/** Exchange coins and tickets for the current character's friendship (spec 4.5 育成, 4.5.1 使い道). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RewardsScreen(actions: Actions, state: AppState, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val today = todayEpochDay()
    val r = Rewards.compute(state, today)
    val all = rememberCharacters()
    val profile = state.profile
    val age = minAgeOn(profile.birthYear, LocalDate.now().year)
    val (def, _) = Companion.active(all, profile, age, BodyMath.isLowGoal(profile.goalWeightKg, profile.heightCm))
    var happy by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var seed by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(happy, seed) { if (happy) { delay(3500); happy = false } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.rewards_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Balances(r)
                Text(stringResource(R.string.streak_line, r.streak, r.bestStreak))
            }
            if (def != null) {
                val points = r.affinity[def.id] ?: 0
                val (lv, into) = Rewards.level(points)
                val you = stringResource(R.string.nickname_default)
                val rel = if (def.mode == CompanionMode.OTOME) profile.relationship else Relationship.FRIEND
                val thanksGeneric = stringResource(R.string.rew_thanks_generic, def.name)
                val levelUpText = stringResource(R.string.rew_level_up, def.name, lv + 1)
                SectionCard(stringResource(R.string.rew_friend_title)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(def, 84.dp, emotion = if (happy) Emotion.HAPPY else Emotion.SMILE, alive = true)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(def.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(def.color))
                            Text(stringResource(R.string.rew_level, lv, Rewards.MAX_LEVEL))
                            LinearProgressIndicator(
                                progress = { into / Rewards.POINTS_PER_LEVEL.toFloat() },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (lv == Rewards.MAX_LEVEL) Hint(stringResource(R.string.rew_max))
                        }
                    }
                    message?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    SpendKind.entries.forEach { k ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(spendName(k)), fontWeight = FontWeight.SemiBold)
                                Hint(
                                    costText(k, stringResource(R.string.coin_bronze), stringResource(R.string.coin_silver), stringResource(R.string.coin_gold), stringResource(R.string.ticket)) +
                                        "  →  " + stringResource(R.string.rew_affinity_plus, k.affinity),
                                )
                            }
                            Button(
                                enabled = r.canAfford(k) && lv < Rewards.MAX_LEVEL,
                                onClick = {
                                    val levelUp = Rewards.level(points + k.affinity).first > lv
                                    actions.update { it.copy(profile = it.profile.copy(spends = it.profile.spends + Spend(today, k, def.id))) }
                                    seed++
                                    val line = Companion.line(def, "thanks", rel, seed, profile.nickname, you).let(Companion::stripTag)
                                    message = (line.ifBlank { thanksGeneric }) + if (levelUp) "\n" + levelUpText else ""
                                    happy = true
                                },
                            ) { Text(stringResource(R.string.rew_give)) }
                        }
                    }
                }
            }
            SectionCard {
                Foldable(stringResource(R.string.rew_rules_title), "rew-rules") {
                    Text(stringResource(R.string.rew_rules_coins))
                    Text(stringResource(R.string.rew_rules_tickets, Rewards.START_TICKETS, Rewards.MAX_TICKETS, Rewards.REST_PER_WEEK))
                    Text(stringResource(R.string.rew_rules_care))
                }
                Foldable(stringResource(R.string.rew_history), "rew-history") {
                    val items = r.log.filter { it.event != RewardEvent.SPENT }.take(30)
                    if (items.isEmpty()) Hint(stringResource(R.string.rew_history_empty))
                    items.forEach { e ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(Fmt.md(e.day), Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodySmall)
                            Text(stringResource(eventText(e.event), e.amount), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private fun eventText(e: RewardEvent) = when (e) {
    RewardEvent.BRONZE -> R.string.ev_bronze
    RewardEvent.SILVER -> R.string.ev_silver
    RewardEvent.GOLD_WEEK -> R.string.ev_gold_week
    RewardEvent.GOLD_MONTH -> R.string.ev_gold_month
    RewardEvent.TICKET_START -> R.string.ev_ticket_start
    RewardEvent.TICKET_WEEK -> R.string.ev_ticket_week
    RewardEvent.TICKET_MONTH -> R.string.ev_ticket_month
    RewardEvent.TICKET_FULL -> R.string.ev_ticket_full
    RewardEvent.REST_USED -> R.string.ev_rest_used
    RewardEvent.CARE_DAY -> R.string.ev_care_day
    RewardEvent.STREAK_RESET -> R.string.ev_streak_reset
    RewardEvent.WELCOME_BACK -> R.string.ev_welcome_back
    RewardEvent.SPENT -> R.string.ev_spent
}
