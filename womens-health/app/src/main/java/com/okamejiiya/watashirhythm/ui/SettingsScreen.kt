package com.okamejiiya.watashirhythm.ui

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.okamejiiya.watashirhythm.BuildConfig
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.BodyMath
import com.okamejiiya.watashirhythm.domain.Mode
import com.okamejiiya.watashirhythm.domain.minAgeOn
import com.okamejiiya.watashirhythm.health.HealthSync
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(actions: Actions, state: AppState, onBack: () -> Unit, onSynced: (Long?) -> Unit) {
    BackHandler(onBack = onBack)
    val p = state.profile
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ModeSection(actions, state)
            GoalSection(actions, state)
            HealthSection(actions, state, onSynced)
            LockSection(actions, p.appLock)
            LanguageSection()
            SectionCard {
                Foldable(stringResource(R.string.advanced), "settings-advanced") {
                    AdvancedSection(actions, state, onBack)
                }
            }
            AboutSection()
        }
    }
}

@Composable
private fun ModeSection(actions: Actions, state: AppState) {
    SectionCard(stringResource(R.string.mode_title)) {
        val modes = listOf(
            Mode.NORMAL to (R.string.mode_normal to R.string.mode_normal_desc),
            Mode.AVOID to (R.string.mode_avoid to R.string.mode_avoid_desc),
            Mode.TTC to (R.string.mode_ttc to R.string.mode_ttc_desc),
            Mode.PREGNANT to (R.string.mode_pregnant to R.string.mode_pregnant_desc),
            Mode.POSTPARTUM to (R.string.mode_postpartum to R.string.mode_postpartum_desc),
        )
        modes.forEach { (m, res) ->
            Row(verticalAlignment = Alignment.Top) {
                RadioButton(selected = state.profile.mode == m, onClick = {
                    actions.update { it.copy(profile = it.profile.copy(mode = m, modeSince = todayEpochDay())) }
                })
                Column(Modifier.padding(top = 12.dp)) {
                    Text(stringResource(res.first), fontWeight = FontWeight.SemiBold)
                    Hint(stringResource(res.second))
                }
            }
        }
    }
}

@Composable
private fun GoalSection(actions: Actions, state: AppState) {
    val p = state.profile
    var height by rememberSaveable { mutableStateOf(p.heightCm?.let { Fmt.one(it) } ?: "") }
    var goal by rememberSaveable { mutableStateOf(p.goalWeightKg?.let { Fmt.one(it) } ?: "") }
    var askConsent by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val age = minAgeOn(p.birthYear, LocalDate.now().year)
    val h = Fmt.parse(height)
    val g = Fmt.parse(goal)
    val check = if (g != null) BodyMath.checkGoal(g, h, age, p.mode) else BodyMath.GoalCheck.OK

    fun apply(consent: Long?) {
        actions.update { it.copy(profile = it.profile.copy(heightCm = h, goalWeightKg = g, lowGoalConsentAt = consent)) }
        saved = true
    }

    SectionCard(stringResource(R.string.goal_title)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(height, { height = it; saved = false }, stringResource(R.string.height), "cm", Modifier.weight(1f))
            NumberField(goal, { goal = it; saved = false }, stringResource(R.string.goal_weight), "kg", Modifier.weight(1f))
        }
        GoalCheckMessage(check, consented = false)
        h?.let { hh -> Hint(stringResource(R.string.bmi_range_hint, Fmt.one(BodyMath.weightForBmi(18.5, hh)), Fmt.one(BodyMath.weightForBmi(25.0, hh)))) }
        Button(
            onClick = {
                when (check) {
                    BodyMath.GoalCheck.OK -> apply(null)
                    BodyMath.GoalCheck.NEEDS_CONSENT -> askConsent = true
                    else -> Unit
                }
            },
            enabled = check == BodyMath.GoalCheck.OK || check == BodyMath.GoalCheck.NEEDS_CONSENT,
        ) { Text(stringResource(R.string.save)) }
        if (saved) Hint(stringResource(R.string.saved))
    }
    if (askConsent) {
        LowGoalConsentDialog(onConfirm = { apply(System.currentTimeMillis()); askConsent = false }, onDismiss = { askConsent = false })
    }
}

@Composable
private fun HealthSection(actions: Actions, state: AppState, onSynced: (Long?) -> Unit) {
    val scope = rememberCoroutineScope()
    val availability = remember { actions.healthAvailability() }
    var grantedCount by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    val syncedText = stringResource(R.string.hc_synced)
    LaunchedEffect(state.profile.healthConnect) {
        if (availability == HealthSync.Availability.AVAILABLE) grantedCount = actions.healthGranted().size
    }
    SectionCard(stringResource(R.string.hc_title)) {
        Hint(stringResource(R.string.hc_desc))
        when (availability) {
            HealthSync.Availability.UNAVAILABLE -> Text(stringResource(R.string.hc_unavailable))
            HealthSync.Availability.NEEDS_UPDATE -> Text(stringResource(R.string.hc_needs_update))
            HealthSync.Availability.AVAILABLE -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.hc_use), Modifier.weight(1f))
                    Switch(checked = state.profile.healthConnect, onCheckedChange = { on ->
                        actions.update { it.copy(profile = it.profile.copy(healthConnect = on)) }
                        if (on) actions.requestHealthPermissions()
                    })
                }
                if (state.profile.healthConnect) {
                    if (grantedCount == 0) {
                        Text(stringResource(R.string.hc_no_permission), color = Palette.warn)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { actions.requestHealthPermissions() }) { Text(stringResource(R.string.hc_permissions)) }
                        Button(onClick = {
                            scope.launch {
                                val r = actions.syncNow()
                                onSynced(r?.stepsToday)
                                message = r?.let { String.format(syncedText, it.changedDays) }
                            }
                        }) { Text(stringResource(R.string.hc_sync_now)) }
                    }
                    message?.let { Hint(it) }
                    state.profile.lastHealthSync?.let { Hint(stringResource(R.string.hc_last_sync, java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)))) }
                }
            }
        }
    }
}

@Composable
private fun LockSection(actions: Actions, enabled: Boolean) {
    val context = LocalContext.current
    val can = remember {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }
    SectionCard(stringResource(R.string.lock_title)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.lock_desc), Modifier.weight(1f))
            Switch(checked = enabled, enabled = can || enabled, onCheckedChange = { on ->
                actions.update { it.copy(profile = it.profile.copy(appLock = on)) }
            })
        }
        if (!can) Hint(stringResource(R.string.lock_unavailable))
    }
}

@Composable
private fun LanguageSection() {
    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    SectionCard(stringResource(R.string.language)) {
        val options = listOf("" to stringResource(R.string.language_system), "ja" to "日本語", "en" to "English")
        options.forEach { (tag, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = current == tag, onClick = {
                    AppCompatDelegate.setApplicationLocales(if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag))
                })
                Text(label)
            }
        }
    }
}

@Composable
private fun AdvancedSection(actions: Actions, state: AppState, onBack: () -> Unit) {
    val p = state.profile
    var cycle by rememberSaveable { mutableStateOf(p.typicalCycle?.toString() ?: "") }
    var period by rememberSaveable { mutableStateOf(p.typicalPeriod.toString()) }
    var birth by rememberSaveable { mutableStateOf(p.birthYear?.toString() ?: "") }
    var pickDue by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    NumberField(cycle, { cycle = it.filter(Char::isDigit) }, stringResource(R.string.typical_cycle), stringResource(R.string.unit_days), Modifier.fillMaxWidth())
    Hint(stringResource(R.string.typical_cycle_hint))
    NumberField(period, { period = it.filter(Char::isDigit) }, stringResource(R.string.typical_period), stringResource(R.string.unit_days), Modifier.fillMaxWidth())
    NumberField(birth, { birth = it.filter(Char::isDigit).take(4) }, stringResource(R.string.birth_year), modifier = Modifier.fillMaxWidth())
    Button(onClick = {
        actions.update {
            it.copy(profile = it.profile.copy(
                typicalCycle = cycle.toIntOrNull()?.coerceIn(15, 60),
                typicalPeriod = period.toIntOrNull()?.coerceIn(2, 10) ?: it.profile.typicalPeriod,
                birthYear = birth.toIntOrNull()?.takeIf { y -> y in 1920..LocalDate.now().year } ?: it.profile.birthYear,
            ))
        }
    }) { Text(stringResource(R.string.save)) }

    if (p.mode == Mode.PREGNANT) {
        OutlinedButton(onClick = { pickDue = true }) {
            Text(p.dueDateOverride?.let { stringResource(R.string.due_date, Fmt.ymd(it)) } ?: stringResource(R.string.set_due_date))
        }
    }

    Text(stringResource(R.string.data_title), style = MaterialTheme.typography.titleSmall)
    Hint(stringResource(R.string.data_desc))
    TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete_all), color = MaterialTheme.colorScheme.error) }

    if (pickDue) {
        DatePickDialog(p.dueDateOverride ?: todayEpochDay(), null, onPick = { d ->
            actions.update { it.copy(profile = it.profile.copy(dueDateOverride = d)) }; pickDue = false
        }, onDismiss = { pickDue = false })
    }
    if (confirmDelete) {
        ConfirmDialog(
            stringResource(R.string.delete_all), stringResource(R.string.delete_all_body), stringResource(R.string.delete),
            onConfirm = { confirmDelete = false; actions.deleteEverything(); onBack() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun AboutSection() {
    SectionCard(stringResource(R.string.about)) {
        Text(stringResource(R.string.version, BuildConfig.VERSION_NAME))
        Text(stringResource(R.string.disclaimer_long), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.sources), style = MaterialTheme.typography.bodySmall)
    }
}
