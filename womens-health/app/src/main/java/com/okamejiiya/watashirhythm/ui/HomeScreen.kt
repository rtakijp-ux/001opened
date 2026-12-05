package com.okamejiiya.watashirhythm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.BodyMath
import com.okamejiiya.watashirhythm.domain.CyclePredictor
import com.okamejiiya.watashirhythm.domain.CyclePredictor.Notice
import com.okamejiiya.watashirhythm.domain.CyclePredictor.Phase
import com.okamejiiya.watashirhythm.domain.HomeCard
import com.okamejiiya.watashirhythm.domain.Mode
import com.okamejiiya.watashirhythm.domain.PregnancyMath
import kotlin.math.abs

@Composable
fun HomeScreen(
    actions: Actions,
    state: AppState,
    p: CyclePredictor.Prediction,
    steps: Long?,
    modifier: Modifier,
    onEdit: (Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val today = todayEpochDay()
    val profile = state.profile
    var reconfirm by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(Fmt.mdw(today), style = MaterialTheme.typography.titleLarge)

        // Fixed cycle: propose (never apply) a new length when the records disagree.
        CyclePredictor.fixedCycleSuggestion(profile, p)?.let { proposal ->
            SectionCard(container = MaterialTheme.colorScheme.tertiaryContainer) {
                Text(stringResource(R.string.fixed_suggest, Fmt.one(p.observedMean ?: proposal.toDouble()), profile.fixedCycle ?: 0, proposal))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { actions.update { it.copy(profile = it.profile.copy(fixedCycle = proposal, declinedSuggestion = null)) } }) {
                        Text(stringResource(R.string.fixed_accept, proposal))
                    }
                    TextButton(onClick = { actions.update { it.copy(profile = it.profile.copy(declinedSuggestion = proposal)) } }) {
                        Text(stringResource(R.string.fixed_keep))
                    }
                }
            }
        }

        if (BodyMath.isLowGoal(profile.goalWeightKg, profile.heightCm) && BodyMath.consentExpired(profile.lowGoalConsentAt, System.currentTimeMillis())) {
            SectionCard(container = MaterialTheme.colorScheme.errorContainer) {
                Text(stringResource(R.string.consent_again))
                TextButton(onClick = { reconfirm = true }) { Text(stringResource(R.string.consent_review)) }
            }
        }

        profile.homeCards.forEach { card ->
            when (card) {
                HomeCard.QUICK -> QuickInputCard(actions, state, onFull = { onEdit(today) })
                HomeCard.CYCLE -> when (profile.mode) {
                    Mode.PREGNANT -> PregnancyCard(state, p)
                    Mode.POSTPARTUM -> SectionCard(stringResource(R.string.mode_postpartum)) { Text(stringResource(R.string.postpartum_body)) }
                    else -> CycleCard(state, p)
                }
                HomeCard.TODAY -> TodayCard(state, steps, onEdit = { onEdit(today) })
                HomeCard.WEIGHT -> WeightCard(state, onOpenSettings)
                HomeCard.TIP -> ModeTipCard(profile.mode)
            }
        }
        Hint(stringResource(R.string.disclaimer_short))
    }

    if (reconfirm) {
        LowGoalConsentDialog(
            onConfirm = { actions.update { it.copy(profile = it.profile.copy(lowGoalConsentAt = System.currentTimeMillis())) }; reconfirm = false },
            onDismiss = { reconfirm = false; onOpenSettings() },
        )
    }
}

@Composable
private fun CycleCard(state: AppState, p: CyclePredictor.Prediction) {
    val mode = state.profile.mode
    SectionCard(container = MaterialTheme.colorScheme.primaryContainer) {
        if (p.cycleStart == null || p.nextPeriod == null) {
            Text(stringResource(R.string.no_period_yet))
            return@SectionCard
        }
        Text(stringResource(R.string.cycle_day, p.cycleDay ?: 0), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        p.phase?.let { Text(stringResource(phaseLabel(it)), color = MaterialTheme.colorScheme.primary) }
        val until = (p.nextPeriod - p.today).toInt()
        Text(
            stringResource(R.string.next_period, Fmt.md(p.nextPeriod), Fmt.md(p.nextPeriod - p.range), Fmt.md(p.nextPeriod + p.range)),
            style = MaterialTheme.typography.bodyLarge,
        )
        when {
            until > 0 -> Hint(pluralStringResource(R.plurals.in_days, until, until))
            p.phase == Phase.LATE -> Text(pluralStringResource(R.plurals.late_days, -until, -until), color = Palette.warn)
            else -> Unit
        }
        if (p.fertileStart != null && p.fertileEnd != null && p.fertileEnd >= p.today) {
            when (mode) {
                Mode.AVOID -> {
                    Text(stringResource(R.string.fertile_avoid, Fmt.md(p.fertileStart), Fmt.md(p.fertileEnd)), color = Palette.warn, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.not_contraception), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                }
                Mode.TTC -> {
                    Text(stringResource(R.string.fertile_ttc, Fmt.md(p.fertileStart), Fmt.md(p.fertileEnd)), color = Palette.fertile, fontWeight = FontWeight.SemiBold)
                    if (p.peakStart != null && p.peakEnd != null) Text(stringResource(R.string.peak_ttc, Fmt.md(p.peakStart), Fmt.md(p.peakEnd)), color = Palette.fertile)
                    Hint(stringResource(R.string.ttc_timing))
                }
                else -> Text(stringResource(R.string.fertile_normal, Fmt.md(p.fertileStart), Fmt.md(p.fertileEnd)))
            }
        }
        if (p.ovulationConfirmed && p.ovulation != null) Hint(stringResource(R.string.ovulation_confirmed, Fmt.md(p.ovulation)))
        else if (p.fixed) Hint(stringResource(R.string.fixed_in_use, p.meanCycle.toInt()))
        else Hint(stringResource(if (p.cyclesUsed < 3) R.string.learning_early else R.string.learning_ok))
        CyclePredictor.lastError(state)?.takeIf { p.cycleDay != null && p.cycleDay <= 10 && it != 0 }?.let { err ->
            Hint(
                if (err < 0) pluralStringResource(R.plurals.came_earlier, abs(err), abs(err))
                else pluralStringResource(R.plurals.came_later, err, err)
            )
        }
        p.notices.forEach { Text(stringResource(noticeText(it)), color = Palette.warn, style = MaterialTheme.typography.bodyMedium) }
    }
}

fun phaseLabel(ph: Phase): Int = when (ph) {
    Phase.PERIOD -> R.string.phase_period
    Phase.FOLLICULAR -> R.string.phase_follicular
    Phase.FERTILE -> R.string.phase_fertile
    Phase.LUTEAL -> R.string.phase_luteal
    Phase.LATE -> R.string.phase_late
}

fun noticeText(n: Notice): Int = when (n) {
    Notice.SHORT_CYCLES -> R.string.notice_short
    Notice.LONG_CYCLES -> R.string.notice_long
    Notice.LONG_PERIOD -> R.string.notice_long_period
    Notice.IRREGULAR -> R.string.notice_irregular
    Notice.NO_PERIOD_90 -> R.string.notice_no_period
    Notice.LONG_HIGH_PHASE -> R.string.notice_high_phase
}

@Composable
private fun PregnancyCard(state: AppState, p: CyclePredictor.Prediction) {
    SectionCard(stringResource(R.string.mode_pregnant), container = MaterialTheme.colorScheme.primaryContainer) {
        val lmp = state.periods.lastOrNull()?.start
        val due = state.profile.dueDateOverride ?: lmp?.let { PregnancyMath.dueDate(it, p.meanCycle) }
        if (due == null) {
            Text(stringResource(R.string.pregnant_need_date))
            return@SectionCard
        }
        val (w, d) = PregnancyMath.weeksAndDays(due, p.today)
        Text(stringResource(R.string.pregnant_weeks, w, d), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.due_date, Fmt.ymd(due)))
        val h = state.profile.heightCm
        val pre = state.logs.values.filter { it.weightKg != null && (lmp == null || it.day <= lmp + 14) }.maxByOrNull { it.day }?.weightKg
        if (h != null && pre != null) {
            BodyMath.pregnancyGainRangeKg(BodyMath.bmi(pre, h))?.let { (lo, hi) ->
                Text(stringResource(R.string.gain_range, Fmt.one(lo), Fmt.one(hi)))
            } ?: Text(stringResource(R.string.gain_individual))
        }
        Hint(stringResource(R.string.pregnant_hint))
    }
}

@Composable
private fun TodayCard(state: AppState, steps: Long?, onEdit: () -> Unit) {
    val log = state.log(todayEpochDay())
    SectionCard(stringResource(R.string.today_check)) {
        val parts = buildList {
            log.bbtC?.let { add(stringResource(R.string.bbt_value, Fmt.two(it))) }
            log.weightKg?.let { add(stringResource(R.string.weight_value, Fmt.one(it))) }
            if (log.symptoms.isNotEmpty() || log.mood != null) add(stringResource(R.string.mood_logged))
            steps?.let { add(stringResource(R.string.steps_value, it)) }
        }
        Text(if (parts.isEmpty()) stringResource(R.string.nothing_logged) else parts.joinToString(" ・ "))
        Button(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.log_today)) }
    }
}

@Composable
private fun WeightCard(state: AppState, onOpenSettings: () -> Unit) {
    val profile = state.profile
    val weights = state.logs.values.mapNotNull { l -> l.weightKg?.let { l.day to it } }
    if (weights.isEmpty() && profile.goalWeightKg == null) return
    SectionCard(stringResource(R.string.weight_title)) {
        val latest = weights.maxByOrNull { it.first }
        if (latest == null) {
            Text(stringResource(R.string.weight_none)); return@SectionCard
        }
        val avg = BodyMath.movingAverage(weights).last().second
        Text(stringResource(R.string.weight_latest, Fmt.one(latest.second), Fmt.one(avg)))
        profile.heightCm?.let { Text(stringResource(R.string.bmi_value, Fmt.one(BodyMath.bmi(latest.second, it)))) }
        val goal = profile.goalWeightKg
        if (goal != null && profile.mode in setOf(Mode.NORMAL, Mode.AVOID)) {
            val low = BodyMath.isLowGoal(goal, profile.heightCm)
            val diff = avg - goal
            if (diff > 0.05) {
                Text(stringResource(R.string.goal_left, Fmt.one(goal), Fmt.one(diff)))
                val weeks = BodyMath.weeksToGoal(avg, goal, low)
                Hint(stringResource(R.string.goal_pace, Fmt.one(BodyMath.maxWeeklyLossKg(avg, low)), weeks))
            } else {
                Text(stringResource(R.string.goal_reached), color = Palette.fertile)
            }
            if (low) Hint(stringResource(R.string.low_goal_coach))
        } else if (goal != null) {
            Hint(stringResource(R.string.goal_paused))
        } else {
            TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.set_goal)) }
        }
    }
}

@Composable
private fun ModeTipCard(mode: Mode) {
    val res = when (mode) {
        Mode.TTC -> R.string.tip_ttc
        Mode.AVOID -> R.string.tip_avoid
        Mode.PREGNANT -> R.string.tip_pregnant
        Mode.POSTPARTUM -> R.string.tip_postpartum
        Mode.NORMAL -> R.string.tip_normal
    }
    SectionCard(stringResource(R.string.tip_title), container = MaterialTheme.colorScheme.secondaryContainer) {
        Text(stringResource(res))
    }
}
