package com.okamejiiya.watashirhythm.ui

import android.annotation.SuppressLint
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.BodyMath
import com.okamejiiya.watashirhythm.domain.CharacterDef
import com.okamejiiya.watashirhythm.domain.Companion
import com.okamejiiya.watashirhythm.domain.CompanionMode
import com.okamejiiya.watashirhythm.domain.CyclePredictor
import com.okamejiiya.watashirhythm.domain.Emotion
import com.okamejiiya.watashirhythm.domain.Relationship
import com.okamejiiya.watashirhythm.domain.minAgeOn
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import kotlin.random.Random

/** Character scripts live in assets/characters/<lang>.json so they can be edited without touching code. */
@Composable
fun rememberCharacters(): List<CharacterDef> {
    val ctx = LocalContext.current
    val lang = LocalConfiguration.current.locales[0].language
    return remember(lang) {
        val file = if (lang == "ja") "characters/ja.json" else "characters/en.json"
        runCatching { ctx.assets.open(file).bufferedReader().use { Companion.parse(it.readText()) } }.getOrDefault(emptyList())
    }
}

/**
 * Placeholder art. To use real art, drop avatar_<id>.png (or .webp) into res/drawable and delete the
 * matching avatar_<id>.xml; the name stays the same so no code changes are needed.
 */
fun avatarRes(id: String): Int = when (id) {
    "ren" -> R.drawable.avatar_ren
    "minato" -> R.drawable.avatar_minato
    "hinata" -> R.drawable.avatar_hinata
    "saku" -> R.drawable.avatar_saku
    "leo" -> R.drawable.avatar_leo
    "yu" -> R.drawable.avatar_yu
    "elias" -> R.drawable.avatar_elias
    "aarav" -> R.drawable.avatar_aarav
    "rei" -> R.drawable.avatar_rei
    "tsukasa" -> R.drawable.avatar_tsukasa
    "kanade" -> R.drawable.avatar_kanade
    "marcus" -> R.drawable.avatar_marcus
    "haru" -> R.drawable.avatar_haru
    "rion" -> R.drawable.avatar_rion
    "nadia" -> R.drawable.avatar_nadia
    "mochimaru" -> R.drawable.avatar_mochimaru
    else -> R.drawable.avatar_mao
}

/**
 * Avatar with a facial expression. If real art exists as avatar_<id>_<emotion> (falling back to
 * avatar_<id>_neutral) it is shown with crop scaling; otherwise the faceless placeholder body gets
 * a drawn face. [alive] adds subtle breathing motion (or blinking on placeholder art), a soft
 * cross-fade when the expression changes, and a mood badge when falling back to neutral art.
 */
@SuppressLint("DiscouragedApi")
@Composable
fun Avatar(def: CharacterDef, size: Dp, modifier: Modifier = Modifier, emotion: Emotion = Emotion.NEUTRAL, alive: Boolean = false) {
    val ctx = LocalContext.current
    val desc = stringResource(R.string.avatar_desc, def.name)
    val accent = Color(def.color)
    val (art, hasExactEmotionArt) = remember(def.id, emotion) {
        val exact = ctx.resources.getIdentifier("avatar_${def.id}_${emotion.key}", "drawable", ctx.packageName).takeIf { it != 0 }
        if (exact != null) {
            exact to true
        } else {
            val neutral = ctx.resources.getIdentifier("avatar_${def.id}_${Emotion.NEUTRAL.key}", "drawable", ctx.packageName).takeIf { it != 0 }
            neutral to false
        }
    }
    var blink by remember { mutableStateOf(false) }
    if (alive && art == null) {
        LaunchedEffect(def.id) {
            while (true) {
                delay(Random.nextLong(2500, 5500))
                blink = true; delay(140); blink = false
            }
        }
    }
    val breath = if (alive && art != null) {
        val transition = rememberInfiniteTransition(label = "breath")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.028f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "breathScale",
        ).value
    } else {
        1f
    }
    Box(modifier = modifier.size(size)) {
        Crossfade(
            targetState = art to emotion,
            label = "face",
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .border(1.5.dp, accent.copy(alpha = 0.45f), CircleShape),
        ) { (res, e) ->
            Box(Modifier.size(size)) {
                if (res != null) {
                    Image(
                        painterResource(res),
                        contentDescription = desc,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer { scaleX = breath; scaleY = breath },
                    )
                } else {
                    Image(painterResource(avatarRes(def.id)), contentDescription = desc, modifier = Modifier.matchParentSize())
                    Canvas(Modifier.matchParentSize()) { drawFace(e, blink, mascot = def.id == "mochimaru") }
                }
            }
        }
        if (alive && art != null && !hasExactEmotionArt && emotion != Emotion.NEUTRAL) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(24.dp),
            ) {
                Canvas(Modifier.padding(3.dp)) { drawEmotionBadge(emotion, accent) }
            }
        }
    }
}

private fun tipRes(t: Companion.Tip): Int = when (t) {
    Companion.Tip.PERIOD_IRON -> R.string.tip_period_iron
    Companion.Tip.PMS -> R.string.tip_pms
    Companion.Tip.FOLATE -> R.string.tip_ttc
    Companion.Tip.WEIGHT_UP -> R.string.tip_weight_up
    Companion.Tip.PROTEIN -> R.string.tip_protein
    Companion.Tip.SLEEP -> R.string.tip_sleep
    Companion.Tip.VEG_FIRST -> R.string.tip_veg_first
    Companion.Tip.AVOID -> R.string.tip_avoid
    Companion.Tip.PREGNANT -> R.string.tip_pregnant
    Companion.Tip.POSTPARTUM -> R.string.tip_postpartum
}

private fun ageNow(state: AppState) = minAgeOn(state.profile.birthYear, LocalDate.now().year)
private fun lowGoal(state: AppState) = BodyMath.isLowGoal(state.profile.goalWeightKg, state.profile.heightCm)

/** Home card: the chosen character reacts to today, then passes on one researched tip in their own voice. */
@Composable
fun CompanionCard(actions: Actions, state: AppState, p: CyclePredictor.Prediction, onOpenSettings: () -> Unit) {
    val all = rememberCharacters()
    val profile = state.profile
    val (def, blocked) = Companion.active(all, profile, ageNow(state), lowGoal(state))
    if (def == null) return
    val chosen = all.firstOrNull { it.id == profile.characterId }
    var seed by rememberSaveable { mutableIntStateOf((System.currentTimeMillis() / 60_000L).toInt()) }
    val situation = Companion.situation(state, p, LocalTime.now().hour)
    val you = stringResource(R.string.nickname_default)
    val rel = if (def.mode == CompanionMode.OTOME) profile.relationship else Relationship.FRIEND
    val said = Companion.say(def, situation, rel, seed, profile.nickname, you)
    val say = said.text
    val intro = Companion.stripTag(Companion.line(def, "advice_intro", rel, seed / 3, profile.nickname, you))
    val outro = Companion.stripTag(Companion.line(def, "advice_outro", rel, seed / 5, profile.nickname, you))
    var askName by rememberSaveable { mutableStateOf(false) }
    val tipKind = Companion.tip(situation, profile.mode)
    val tip = Companion.tipText(def, tipKind, rel) ?: stringResource(tipRes(tipKind))
    val accent = Color(def.color)

    SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(def, 84.dp, emotion = said.emotion, alive = true)
            Column(Modifier.weight(1f)) {
                Text(def.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
                Text(def.type, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (say.isNotBlank()) Bubble(say)
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (intro.isNotBlank()) Text(intro, fontWeight = FontWeight.SemiBold)
                Text(tip)
                if (outro.isNotBlank()) Text(outro, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (blocked != null && chosen != null) {
            Hint(
                stringResource(
                    if (blocked == Companion.Block.AGE) R.string.companion_paused_age else R.string.companion_paused_care,
                    chosen.name, def.name,
                ),
            )
        }
        if (profile.nickname.isBlank()) {
            TextButton(onClick = { askName = true }) { Text(stringResource(R.string.nickname_set, def.name)) }
        }
        Row {
            TextButton(onClick = { seed++ }) { Text(stringResource(R.string.another_line)) }
            TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.companion_change)) }
        }
    }
    if (askName) NicknameDialog(actions, profile.nickname, onDone = { askName = false })
}

/** Small dialog to set what the characters call you (also editable in Settings). */
@Composable
fun NicknameDialog(actions: Actions, current: String, onDone: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.nickname)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(NICK_MAX) }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.nickname_example)) }, modifier = Modifier.fillMaxWidth(),
                )
                Hint(stringResource(R.string.nickname_hint))
            }
        },
        confirmButton = {
            TextButton(onClick = { actions.update { it.copy(profile = it.profile.copy(nickname = text.trim())) }; onDone() }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.cancel)) } },
    )
}

const val NICK_MAX = 12

@Composable
private fun Bubble(text: String) {
    Surface(shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp), color = MaterialTheme.colorScheme.surface) {
        Text(text, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

/** Settings: coach or romance mode, the character, boyfriend or friend, and what they call you. */
@Composable
fun CompanionSection(actions: Actions, state: AppState) {
    val all = rememberCharacters()
    val p = state.profile
    val age = ageNow(state)
    val low = lowGoal(state)
    var nick by rememberSaveable { mutableStateOf(p.nickname) }

    SectionCard(stringResource(R.string.companion_title)) {
        Hint(stringResource(R.string.companion_desc))
        OutlinedTextField(
            value = nick,
            onValueChange = { v ->
                nick = v.take(NICK_MAX)
                actions.update { it.copy(profile = it.profile.copy(nickname = nick.trim())) }
            },
            label = { Text(stringResource(R.string.nickname)) },
            placeholder = { Text(stringResource(R.string.nickname_example)) },
            supportingText = { Text(stringResource(R.string.nickname_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        listOf(CompanionMode.COACH to R.string.companion_coach, CompanionMode.OTOME to R.string.companion_otome).forEach { (m, res) ->
            Row(
                Modifier.fillMaxWidth().clickable { selectMode(actions, m) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = p.companionMode == m, onClick = { selectMode(actions, m) })
                Text(stringResource(res))
            }
        }
        if (p.companionMode == CompanionMode.OTOME) Hint(stringResource(R.string.companion_otome_desc))

        Text(stringResource(R.string.companion_pick), style = MaterialTheme.typography.titleSmall)
        all.filter { it.mode == p.companionMode }.forEach { c ->
            val b = Companion.block(c, age, p.mode, low)
            val selectable = b != Companion.Block.AGE
            val selected = (p.characterId ?: defaultFor(p.companionMode)) == c.id
            Row(
                Modifier.fillMaxWidth().alpha(if (selectable) 1f else 0.45f)
                    .clickable(enabled = selectable) { actions.update { it.copy(profile = it.profile.copy(characterId = c.id)) } }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(selected = selected, enabled = selectable, onClick = { actions.update { it.copy(profile = it.profile.copy(characterId = c.id)) } })
                Avatar(c, 52.dp, emotion = if (selected) Emotion.SMILE else Emotion.NEUTRAL)
                Column(Modifier.weight(1f)) {
                    Text(c.name, fontWeight = FontWeight.SemiBold)
                    Text(c.type, style = MaterialTheme.typography.bodySmall)
                    when (b) {
                        Companion.Block.AGE -> Text(stringResource(R.string.companion_adult_only), style = MaterialTheme.typography.bodySmall, color = Palette.warn)
                        Companion.Block.CARE_PERIOD -> Text(stringResource(R.string.companion_care_badge), style = MaterialTheme.typography.bodySmall, color = Palette.warn)
                        null -> Unit
                    }
                }
            }
        }
        if (p.companionMode == CompanionMode.OTOME) {
            Text(stringResource(R.string.relationship), style = MaterialTheme.typography.titleSmall)
            ChoiceChips(
                listOf(Relationship.LOVER to stringResource(R.string.rel_lover), Relationship.FRIEND to stringResource(R.string.rel_friend)),
                selected = p.relationship,
                onSelect = { r -> if (r != null) actions.update { it.copy(profile = it.profile.copy(relationship = r)) } },
                allowNone = false,
            )
        }
        Hint(stringResource(R.string.companion_guard))
    }
}

private fun defaultFor(m: CompanionMode) = if (m == CompanionMode.OTOME) Companion.DEFAULT_OTOME else Companion.DEFAULT_COACH

private fun selectMode(actions: Actions, m: CompanionMode) = actions.update {
    if (it.profile.companionMode == m) it else it.copy(profile = it.profile.copy(companionMode = m, characterId = defaultFor(m)))
}
