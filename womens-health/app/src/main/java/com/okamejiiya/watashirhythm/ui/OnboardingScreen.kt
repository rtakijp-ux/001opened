package com.okamejiiya.watashirhythm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.domain.BodyMath
import com.okamejiiya.watashirhythm.domain.DayLog
import com.okamejiiya.watashirhythm.domain.MainGoal
import com.okamejiiya.watashirhythm.domain.Mode
import com.okamejiiya.watashirhythm.domain.Period
import com.okamejiiya.watashirhythm.domain.minAgeOn
import java.time.LocalDate

/** First start: only the few questions needed (spec 10). Everything else can be set later. */
@Composable
fun OnboardingScreen(actions: Actions) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var birthYear by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf("") }
    var lastStart by rememberSaveable { mutableStateOf<Long?>(null) }
    var knowsCycle by rememberSaveable { mutableStateOf(false) }
    var cycle by rememberSaveable { mutableIntStateOf(28) }
    var goal by rememberSaveable { mutableStateOf(MainGoal.HEALTH) }
    var height by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var goalWeight by rememberSaveable { mutableStateOf("") }
    var consentAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var askConsent by rememberSaveable { mutableStateOf(false) }
    var pickDate by rememberSaveable { mutableStateOf(false) }

    val year = LocalDate.now().year
    val by = birthYear.toIntOrNull()?.takeIf { it in 1920..year }
    val tooYoung = by != null && year - by < 13
    val today = todayEpochDay()

    fun finish() {
        val h = Fmt.parse(height)
        val w = Fmt.parse(weight)
        val gw = Fmt.parse(goalWeight)
        actions.update { s ->
            val mode = when (goal) { MainGoal.TTC -> Mode.TTC; MainGoal.AVOID -> Mode.AVOID; else -> Mode.NORMAL }
            val tp = s.profile.typicalPeriod
            var next = s.copy(
                profile = s.profile.copy(
                    onboarded = true, startedOn = today, birthYear = by, nickname = nickname.trim(), typicalCycle = if (knowsCycle) cycle else null, mainGoal = goal,
                    mode = mode, modeSince = today, heightCm = h,
                    goalWeightKg = gw, lowGoalConsentAt = if (gw != null && BodyMath.isLowGoal(gw, h)) consentAt else null,
                ),
                periods = lastStart?.let { st -> listOf(Period(st, if (today - st >= tp) st + tp - 1 else null)) } ?: emptyList(),
            )
            if (w != null) next = next.withLog(next.log(today).copy(weightKg = w))
            next
        }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.onb_step, step + 1, 3), style = MaterialTheme.typography.labelLarge)
        when (step) {
            0 -> {
                Text(stringResource(R.string.onb_welcome), style = MaterialTheme.typography.bodyLarge)
                SectionCard {
                    Text(stringResource(R.string.onb_privacy))
                }
                NumberField(birthYear, { birthYear = it.filter(Char::isDigit).take(4) }, stringResource(R.string.birth_year), modifier = Modifier.fillMaxWidth())
                if (tooYoung) Text(stringResource(R.string.onb_too_young), color = MaterialTheme.colorScheme.error)
                OutlinedTextField(
                    value = nickname, onValueChange = { nickname = it.take(NICK_MAX) }, singleLine = true,
                    label = { Text(stringResource(R.string.onb_nickname)) },
                    placeholder = { Text(stringResource(R.string.nickname_example)) },
                    supportingText = { Text(stringResource(R.string.nickname_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = { step = 1 }, enabled = by != null && !tooYoung, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.next)) }
            }
            1 -> {
                Text(stringResource(R.string.onb_q_last), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(lastStart?.let { Fmt.ymd(it) } ?: stringResource(R.string.pick_date))
                }
                TextButton(onClick = { lastStart = null }) { Text(stringResource(R.string.onb_dont_remember)) }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.onb_q_cycle), style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = !knowsCycle, onCheckedChange = { knowsCycle = !it })
                    Text(stringResource(R.string.onb_cycle_unknown))
                }
                if (knowsCycle) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { cycle = (cycle - 1).coerceAtLeast(15) }) { Text("−") }
                        Text(stringResource(R.string.days_n, cycle), style = MaterialTheme.typography.titleLarge)
                        OutlinedButton(onClick = { cycle = (cycle + 1).coerceAtMost(60) }) { Text("+") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { step = 0 }) { Text(stringResource(R.string.back)) }
                    Button(onClick = { step = 2 }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.next)) }
                }
            }
            else -> {
                Text(stringResource(R.string.onb_q_goal), style = MaterialTheme.typography.titleMedium)
                ChoiceChips(
                    listOf(
                        MainGoal.HEALTH to stringResource(R.string.goal_health),
                        MainGoal.DIET to stringResource(R.string.goal_diet),
                        MainGoal.TTC to stringResource(R.string.goal_ttc),
                        MainGoal.AVOID to stringResource(R.string.goal_avoid),
                    ),
                    goal, { goal = it ?: MainGoal.HEALTH }, allowNone = false,
                )
                Hint(stringResource(R.string.onb_goal_hint))
                if (goal == MainGoal.DIET) {
                    NumberField(height, { height = it }, stringResource(R.string.height), "cm", Modifier.fillMaxWidth())
                    NumberField(weight, { weight = it }, stringResource(R.string.weight_now), "kg", Modifier.fillMaxWidth())
                    NumberField(goalWeight, { goalWeight = it; consentAt = null }, stringResource(R.string.goal_weight_optional), "kg", Modifier.fillMaxWidth())
                }
                val age = minAgeOn(by, year)
                val gw = Fmt.parse(goalWeight)
                val check = if (goal == MainGoal.DIET && gw != null) BodyMath.checkGoal(gw, Fmt.parse(height), age, Mode.NORMAL) else BodyMath.GoalCheck.OK
                GoalCheckMessage(check, consented = consentAt != null)
                val canFinish = check == BodyMath.GoalCheck.OK || (check == BodyMath.GoalCheck.NEEDS_CONSENT && consentAt != null)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { step = 1 }) { Text(stringResource(R.string.back)) }
                    Button(
                        onClick = { if (check == BodyMath.GoalCheck.NEEDS_CONSENT && consentAt == null) askConsent = true else finish() },
                        enabled = canFinish || check == BodyMath.GoalCheck.NEEDS_CONSENT,
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.start)) }
                }
            }
        }
    }

    if (pickDate) {
        DatePickDialog(initial = lastStart ?: today, maxDay = today, onPick = { lastStart = it; pickDate = false }, onDismiss = { pickDate = false })
    }
    if (askConsent) {
        LowGoalConsentDialog(onConfirm = { consentAt = System.currentTimeMillis(); askConsent = false; finish() }, onDismiss = { askConsent = false })
    }
}

@Composable
fun GoalCheckMessage(check: BodyMath.GoalCheck, consented: Boolean) {
    val res = when (check) {
        BodyMath.GoalCheck.OK -> null
        BodyMath.GoalCheck.NEEDS_CONSENT -> if (consented) null else R.string.goal_needs_consent
        BodyMath.GoalCheck.BLOCKED_FLOOR -> R.string.goal_blocked_floor
        BodyMath.GoalCheck.BLOCKED_MINOR -> R.string.goal_blocked_minor
        BodyMath.GoalCheck.BLOCKED_MODE -> R.string.goal_blocked_mode
        BodyMath.GoalCheck.NEED_HEIGHT -> R.string.goal_need_height
    }
    if (res != null) Text(stringResource(res), color = if (check == BodyMath.GoalCheck.NEEDS_CONSENT) Palette.warn else MaterialTheme.colorScheme.error)
}
