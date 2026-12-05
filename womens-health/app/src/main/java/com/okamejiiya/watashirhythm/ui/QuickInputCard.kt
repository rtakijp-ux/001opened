package com.okamejiiya.watashirhythm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.DayLog
import com.okamejiiya.watashirhythm.domain.LhResult
import com.okamejiiya.watashirhythm.domain.Mode
import com.okamejiiya.watashirhythm.domain.Mucus
import com.okamejiiya.watashirhythm.domain.PeriodOps
import com.okamejiiya.watashirhythm.domain.QuickInput
import com.okamejiiya.watashirhythm.domain.SexLog
import com.okamejiiya.watashirhythm.domain.Symptom

fun quickLabel(q: QuickInput): Int = when (q) {
    QuickInput.PERIOD -> R.string.q_period
    QuickInput.BBT -> R.string.q_bbt
    QuickInput.WEIGHT -> R.string.q_weight
    QuickInput.MOOD -> R.string.q_mood
    QuickInput.SYMPTOMS -> R.string.q_symptoms
    QuickInput.PILL -> R.string.q_pill
    QuickInput.MUCUS -> R.string.q_mucus
    QuickInput.LH -> R.string.q_lh
    QuickInput.SEX -> R.string.q_sex
    QuickInput.FULL -> R.string.q_full
}

private fun done(q: QuickInput, l: DayLog): Boolean = when (q) {
    QuickInput.PERIOD -> false
    QuickInput.BBT -> l.bbtC != null
    QuickInput.WEIGHT -> l.weightKg != null
    QuickInput.MOOD -> l.mood != null
    QuickInput.SYMPTOMS -> l.symptoms.isNotEmpty()
    QuickInput.PILL -> l.pillTaken == true
    QuickInput.MUCUS -> l.mucus != Mucus.NONE
    QuickInput.LH -> l.lh != LhResult.NONE
    QuickInput.SEX -> l.sex != SexLog.NONE
    QuickInput.FULL -> false
}

/** Big buttons for the things logged most often; each saves in one or two taps (spec 2.1). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickInputCard(actions: Actions, state: AppState, onFull: () -> Unit) {
    val today = todayEpochDay()
    val log = state.log(today)
    var open by rememberSaveable { mutableStateOf<QuickInput?>(null) }
    val ongoing = PeriodOps.ongoing(state.periods, state.profile.typicalPeriod, today)

    SectionCard(stringResource(R.string.quick_title)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.profile.quickButtons.forEach { q ->
                if (q == QuickInput.PERIOD && state.profile.mode == Mode.PREGNANT) return@forEach
                val label = when {
                    q == QuickInput.PERIOD && ongoing == null -> stringResource(R.string.period_started)
                    q == QuickInput.PERIOD -> stringResource(R.string.period_ended)
                    else -> stringResource(quickLabel(q))
                }
                FilledTonalButton(
                    onClick = {
                        when (q) {
                            QuickInput.PERIOD -> if (ongoing == null) actions.periodStarted(today) else actions.periodEnded(today)
                            QuickInput.PILL -> actions.saveDay(log.copy(pillTaken = if (log.pillTaken == true) null else true), null)
                            QuickInput.FULL -> onFull()
                            else -> open = q
                        }
                    },
                    modifier = Modifier.widthIn(min = 96.dp),
                ) {
                    Text((if (done(q, log)) "✓ " else "") + label, textAlign = TextAlign.Center)
                }
            }
        }
    }

    open?.let { q ->
        QuickDialog(q, log, onSave = { actions.saveDay(it, null); open = null }, onDismiss = { open = null })
    }
}

@Composable
private fun QuickDialog(q: QuickInput, log: DayLog, onSave: (DayLog) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(when (q) {
        QuickInput.BBT -> log.bbtC?.let { Fmt.two(it) } ?: ""
        QuickInput.WEIGHT -> log.weightKg?.let { Fmt.one(it) } ?: ""
        else -> ""
    }) }
    var disturbed by remember { mutableStateOf(log.bbtDisturbed) }
    var symptoms by remember { mutableStateOf(log.symptoms) }
    val value = Fmt.parse(text)
    val valid = when (q) {
        QuickInput.BBT -> value != null && value in 34.0..42.0
        QuickInput.WEIGHT -> value != null && value in 20.0..300.0
        else -> true
    }
    val needsSave = q == QuickInput.BBT || q == QuickInput.WEIGHT || q == QuickInput.SYMPTOMS

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(quickLabel(q))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (q) {
                    QuickInput.BBT -> {
                        NumberField(text, { text = it }, stringResource(R.string.bbt_field), "℃", Modifier.fillMaxWidth(), isError = text.isNotBlank() && !valid)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = disturbed, onCheckedChange = { disturbed = it })
                            Text(stringResource(R.string.bbt_disturbed), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    QuickInput.WEIGHT -> NumberField(text, { text = it }, stringResource(R.string.weight), "kg", Modifier.fillMaxWidth(), isError = text.isNotBlank() && !valid)
                    QuickInput.MOOD -> ChoiceChips(listOf(1 to "😣", 2 to "😕", 3 to "🙂", 4 to "😊", 5 to "😄"), log.mood, { onSave(log.copy(mood = it)) })
                    QuickInput.SYMPTOMS -> MultiChips(symptomChoices(), symptoms, { symptoms = it })
                    QuickInput.MUCUS -> ChoiceChips(
                        listOf(Mucus.DRY to stringResource(R.string.mucus_dry), Mucus.STICKY to stringResource(R.string.mucus_sticky),
                            Mucus.CREAMY to stringResource(R.string.mucus_creamy), Mucus.WATERY to stringResource(R.string.mucus_watery),
                            Mucus.EGG_WHITE to stringResource(R.string.mucus_egg_white)),
                        log.mucus.takeIf { it != Mucus.NONE }, { onSave(log.copy(mucus = it ?: Mucus.NONE)) },
                    )
                    QuickInput.LH -> {
                        ChoiceChips(
                            listOf(LhResult.NEGATIVE to stringResource(R.string.lh_negative), LhResult.POSITIVE to stringResource(R.string.lh_positive),
                                LhResult.PEAK to stringResource(R.string.lh_peak)),
                            log.lh.takeIf { it != LhResult.NONE }, { onSave(log.copy(lh = it ?: LhResult.NONE)) },
                        )
                        Hint(stringResource(R.string.lh_hint))
                    }
                    QuickInput.SEX -> ChoiceChips(
                        listOf(SexLog.PROTECTED to stringResource(R.string.sex_protected), SexLog.UNPROTECTED to stringResource(R.string.sex_unprotected)),
                        log.sex.takeIf { it != SexLog.NONE }, { onSave(log.copy(sex = it ?: SexLog.NONE)) },
                    )
                    else -> Unit
                }
            }
        },
        confirmButton = {
            if (needsSave) TextButton(enabled = valid, onClick = {
                onSave(when (q) {
                    QuickInput.BBT -> log.copy(bbtC = value, bbtDisturbed = disturbed)
                    QuickInput.WEIGHT -> log.copy(weightKg = value)
                    else -> log.copy(symptoms = symptoms)
                })
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(if (needsSave) R.string.cancel else R.string.close)) } },
        modifier = Modifier.padding(8.dp),
    )
}

@Composable
fun symptomChoices(): List<Pair<Symptom, String>> = listOf(
    Symptom.CRAMPS to R.string.sym_cramps, Symptom.HEADACHE to R.string.sym_headache, Symptom.BACKACHE to R.string.sym_backache,
    Symptom.BREAST_TENDERNESS to R.string.sym_breast, Symptom.BLOATING to R.string.sym_bloating, Symptom.ACNE to R.string.sym_acne,
    Symptom.FATIGUE to R.string.sym_fatigue, Symptom.IRRITABLE to R.string.sym_irritable, Symptom.LOW_MOOD to R.string.sym_low_mood,
    Symptom.CRAVINGS to R.string.sym_cravings,
).map { (s, r) -> s to stringResource(r) }
