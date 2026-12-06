package com.okamejiiya.watashirhythm.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.Flow
import com.okamejiiya.watashirhythm.domain.LhResult
import com.okamejiiya.watashirhythm.domain.Mode
import com.okamejiiya.watashirhythm.domain.Mucus
import com.okamejiiya.watashirhythm.domain.SexLog
import com.okamejiiya.watashirhythm.domain.Symptom

/** Record one day. Common items first; the rest is folded under "Record more" (spec 10). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayEditorScreen(actions: Actions, state: AppState, day: Long, onClose: () -> Unit) {
    val today = todayEpochDay()
    val orig = state.log(day)
    val wasPeriod = state.periods.any { it.contains(day, state.profile.typicalPeriod, today) }

    var isPeriod by rememberSaveable(day) { mutableStateOf(wasPeriod) }
    var flow by rememberSaveable(day) { mutableStateOf(orig.flow) }
    var bbt by rememberSaveable(day) { mutableStateOf(orig.bbtC?.let { Fmt.two(it) } ?: "") }
    var disturbed by rememberSaveable(day) { mutableStateOf(orig.bbtDisturbed) }
    var weight by rememberSaveable(day) { mutableStateOf(orig.weightKg?.let { Fmt.one(it) } ?: "") }
    var fat by rememberSaveable(day) { mutableStateOf(orig.bodyFatPct?.let { Fmt.one(it) } ?: "") }
    var mood by rememberSaveable(day) { mutableStateOf(orig.mood) }
    var symptoms by rememberSaveable(day) { mutableStateOf(orig.symptoms.map { it.name }) }
    var mucus by rememberSaveable(day) { mutableStateOf(orig.mucus) }
    var lh by rememberSaveable(day) { mutableStateOf(orig.lh) }
    var sex by rememberSaveable(day) { mutableStateOf(orig.sex) }
    var pill by rememberSaveable(day) { mutableStateOf(orig.pillTaken) }
    var preg by rememberSaveable(day) { mutableStateOf(orig.pregnancyTest) }
    var note by rememberSaveable(day) { mutableStateOf(orig.note) }

    val bbtVal = Fmt.parse(bbt)
    val bbtBad = bbt.isNotBlank() && (bbtVal == null || bbtVal !in 34.0..42.0)
    val wVal = Fmt.parse(weight)
    val wBad = weight.isNotBlank() && (wVal == null || wVal !in 20.0..300.0)
    val fVal = Fmt.parse(fat)
    val fBad = fat.isNotBlank() && (fVal == null || fVal !in 2.0..75.0)

    fun save() {
        val flowSaved = when {
            isPeriod && (flow == Flow.NONE || flow == Flow.SPOTTING) -> Flow.MEDIUM
            !isPeriod && flow != Flow.SPOTTING -> Flow.NONE
            else -> flow
        }
        val log = orig.copy(
            flow = flowSaved,
            bbtC = bbtVal, bbtDisturbed = disturbed && bbtVal != null,
            weightKg = wVal, bodyFatPct = fVal,
            mood = mood, symptoms = symptoms.mapNotNull { n -> Symptom.entries.firstOrNull { it.name == n } }.toSet(),
            mucus = mucus, lh = lh, sex = sex, pillTaken = pill, pregnancyTest = preg, note = note.trim(),
        )
        actions.saveDay(log, if (isPeriod != wasPeriod) isPeriod else null)
        onClose()
    }

    BackHandler(onBack = onClose)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Fmt.mdw(day)) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.profile.mode != Mode.PREGNANT) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.period_day), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(checked = isPeriod, onCheckedChange = { isPeriod = it; if (it && flow == Flow.NONE) flow = Flow.MEDIUM })
                }
                if (isPeriod) {
                    ChoiceChips(
                        listOf(Flow.LIGHT to stringResource(R.string.flow_light), Flow.MEDIUM to stringResource(R.string.flow_medium),
                            Flow.HEAVY to stringResource(R.string.flow_heavy), Flow.VERY_HEAVY to stringResource(R.string.flow_very_heavy)),
                        flow, { flow = it ?: Flow.MEDIUM }, allowNone = false,
                    )
                }
            }

            Text(stringResource(R.string.bbt_label), style = MaterialTheme.typography.titleMedium)
            NumberField(bbt, { bbt = it }, stringResource(R.string.bbt_field), "℃", Modifier.fillMaxWidth(), isError = bbtBad)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = disturbed, onCheckedChange = { disturbed = it })
                Text(stringResource(R.string.bbt_disturbed), style = MaterialTheme.typography.bodyMedium)
            }

            Text(stringResource(R.string.mood_label), style = MaterialTheme.typography.titleMedium)
            ChoiceChips(listOf(1 to "😣", 2 to "😕", 3 to "🙂", 4 to "😊", 5 to "😄"), mood, { mood = it })
            MultiChips(symptomOptions(), symptoms.toSet(), { symptoms = it.toList() })

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(weight, { weight = it }, stringResource(R.string.weight), "kg", Modifier.weight(1f), isError = wBad)
                NumberField(fat, { fat = it }, stringResource(R.string.body_fat), "%", Modifier.weight(1f), isError = fBad)
            }

            Foldable(stringResource(R.string.record_more), "more-$day") {
                if (!isPeriod) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = flow == Flow.SPOTTING, onCheckedChange = { flow = if (it) Flow.SPOTTING else Flow.NONE })
                        Text(stringResource(R.string.spotting))
                    }
                }
                Text(stringResource(R.string.mucus_label), style = MaterialTheme.typography.titleSmall)
                ChoiceChips(
                    listOf(Mucus.DRY to stringResource(R.string.mucus_dry), Mucus.STICKY to stringResource(R.string.mucus_sticky),
                        Mucus.CREAMY to stringResource(R.string.mucus_creamy), Mucus.WATERY to stringResource(R.string.mucus_watery),
                        Mucus.EGG_WHITE to stringResource(R.string.mucus_egg_white)),
                    mucus, { mucus = it ?: Mucus.NONE },
                )
                Text(stringResource(R.string.lh_label), style = MaterialTheme.typography.titleSmall)
                ChoiceChips(
                    listOf(LhResult.NEGATIVE to stringResource(R.string.lh_negative), LhResult.POSITIVE to stringResource(R.string.lh_positive),
                        LhResult.PEAK to stringResource(R.string.lh_peak)),
                    lh, { lh = it ?: LhResult.NONE },
                )
                Hint(stringResource(R.string.lh_hint))
                Text(stringResource(R.string.sex_label), style = MaterialTheme.typography.titleSmall)
                ChoiceChips(
                    listOf(SexLog.PROTECTED to stringResource(R.string.sex_protected), SexLog.UNPROTECTED to stringResource(R.string.sex_unprotected)),
                    sex, { sex = it ?: SexLog.NONE },
                )
                Text(stringResource(R.string.pill_label), style = MaterialTheme.typography.titleSmall)
                ChoiceChips(listOf(true to stringResource(R.string.pill_taken), false to stringResource(R.string.pill_missed)), pill, { pill = it })
                Text(stringResource(R.string.preg_test_label), style = MaterialTheme.typography.titleSmall)
                ChoiceChips(listOf(false to stringResource(R.string.preg_negative), true to stringResource(R.string.preg_positive)), preg, { preg = it })
                OutlinedTextField(note, { note = it.take(500) }, label = { Text(stringResource(R.string.note)) }, modifier = Modifier.fillMaxWidth())
            }

            Button(onClick = ::save, enabled = !bbtBad && !wBad && !fBad, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save)) }
        }
    }
}

@Composable
private fun symptomOptions(): List<Pair<String, String>> = listOf(
    Symptom.CRAMPS to R.string.sym_cramps, Symptom.HEADACHE to R.string.sym_headache, Symptom.BACKACHE to R.string.sym_backache,
    Symptom.BREAST_TENDERNESS to R.string.sym_breast, Symptom.BLOATING to R.string.sym_bloating, Symptom.ACNE to R.string.sym_acne,
    Symptom.FATIGUE to R.string.sym_fatigue, Symptom.IRRITABLE to R.string.sym_irritable, Symptom.LOW_MOOD to R.string.sym_low_mood,
    Symptom.CRAVINGS to R.string.sym_cravings,
).map { (s, r) -> s.name to stringResource(r) }
