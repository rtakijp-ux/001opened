package com.okamejiiya.watashirhythm.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.data.Repository
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.CyclePredictor
import com.okamejiiya.watashirhythm.domain.DayLog
import com.okamejiiya.watashirhythm.domain.PeriodOps
import com.okamejiiya.watashirhythm.domain.ageOn
import com.okamejiiya.watashirhythm.health.HealthSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate

/** All state changes go through here so Health Connect stays in step with what the user records. */
class Actions(
    private val repo: Repository,
    private val sync: HealthSync,
    private val scope: CoroutineScope,
    val requestHealthPermissions: () -> Unit,
) {
    val state get() = repo.state

    fun update(change: (AppState) -> AppState) = repo.update(change)

    fun saveDay(log: DayLog, periodDay: Boolean?) {
        val today = todayEpochDay()
        repo.update { s ->
            var next = s.withLog(log)
            if (periodDay != null) next = next.copy(periods = PeriodOps.setDay(next.periods, log.day, periodDay, s.profile.typicalPeriod, today))
            next
        }
        exportAfter(log, periodsChanged = periodDay != null)
    }

    fun periodStarted(day: Long) {
        val today = todayEpochDay()
        repo.update { s -> s.copy(periods = PeriodOps.start(s.periods, day, s.profile.typicalPeriod, today)) }
        exportAfter(null, periodsChanged = true)
    }

    fun periodEnded(day: Long) {
        val today = todayEpochDay()
        repo.update { s -> s.copy(periods = PeriodOps.end(s.periods, day, s.profile.typicalPeriod, today)) }
        exportAfter(null, periodsChanged = true)
    }

    private fun exportAfter(log: DayLog?, periodsChanged: Boolean) {
        if (!repo.state.value.profile.healthConnect || sync.availability() != HealthSync.Availability.AVAILABLE) return
        scope.launch {
            if (log != null) sync.exportDay(log)
            if (periodsChanged) sync.exportPeriods(repo.state.value, todayEpochDay())
        }
    }

    /** Pulls other apps' data in; returns steps today when available. */
    suspend fun syncNow(): HealthSync.Imported? {
        if (sync.availability() != HealthSync.Availability.AVAILABLE) return null
        val imported = sync.import(repo.state.value, todayEpochDay())
        repo.update { imported.state }
        return imported
    }

    fun healthAvailability() = sync.availability()
    suspend fun healthGranted() = sync.granted()

    fun deleteEverything() = repo.deleteEverything()
}

enum class Tab { HOME, BODY, RECORDS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(actions: Actions) {
    val state by actions.state.collectAsStateWithLifecycle()
    if (!state.profile.onboarded) {
        OnboardingScreen(actions)
        return
    }
    var tab by rememberSaveable { mutableStateOf(Tab.valueOf(state.profile.startTab.name)) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var rewards by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var steps by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(state.profile.healthConnect) {
        if (state.profile.healthConnect) steps = actions.syncNow()?.stepsToday
    }

    val today = todayEpochDay()
    val age = ageOn(state.profile.birthYear, LocalDate.now().year)
    val prediction = CyclePredictor.predict(state, today, age)

    editing?.let { day ->
        DayEditorScreen(actions, state, day, onClose = { editing = null })
        return
    }
    if (rewards) {
        RewardsScreen(actions, state, onBack = { rewards = false })
        return
    }
    if (settings) {
        SettingsScreen(actions, state, onBack = { settings = false }, onSynced = { steps = it })
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = { settings = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(tab == Tab.HOME, { tab = Tab.HOME }, { Icon(Icons.Filled.Home, null) }, label = { Text(stringResource(R.string.tab_home)) })
                NavigationBarItem(tab == Tab.BODY, { tab = Tab.BODY }, { Icon(Icons.Filled.DateRange, null) }, label = { Text(stringResource(R.string.tab_body)) })
                NavigationBarItem(tab == Tab.RECORDS, { tab = Tab.RECORDS }, { Icon(Icons.AutoMirrored.Filled.List, null) }, label = { Text(stringResource(R.string.tab_records)) })
            }
        },
    ) { pad ->
        val m = Modifier.padding(pad)
        when (tab) {
            Tab.HOME -> HomeScreen(actions, state, prediction, steps, m, onEdit = { editing = it }, onOpenSettings = { settings = true }, onOpenRewards = { rewards = true })
            Tab.BODY -> BodyScreen(state, prediction, m, onEdit = { editing = it })
            Tab.RECORDS -> RecordsScreen(state, prediction, m)
        }
    }
}
