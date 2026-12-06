package com.okamejiiya.watashirhythm.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.Mode
import com.okamejiiya.watashirhythm.domain.ReminderSettings
import com.okamejiiya.watashirhythm.notify.Notifier

private fun hhmm(min: Int) = "%d:%02d".format(min / 60, min % 60)

/** Settings → Reminders (spec 3.6). Off until the user turns it on; the common ones are pre-selected. */
@Composable
fun RemindersSection(actions: Actions, state: AppState) {
    val ctx = LocalContext.current
    val r = state.profile.reminders
    var denied by rememberSaveable { mutableStateOf(false) }
    fun set(change: (ReminderSettings) -> ReminderSettings) =
        actions.update { it.copy(profile = it.profile.copy(reminders = change(it.profile.reminders))) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        denied = !ok
        if (ok) set { it.copy(enabled = true) }
    }

    SectionCard(stringResource(R.string.rem_title)) {
        ToggleRow(stringResource(R.string.rem_enable), r.enabled) { on ->
            if (on && Build.VERSION.SDK_INT >= 33 && !Notifier.canPost(ctx)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else set { it.copy(enabled = on) }
        }
        if (denied) Hint(stringResource(R.string.rem_denied), Palette.warn)
        if (!r.enabled) {
            Hint(stringResource(R.string.rem_off_hint))
            return@SectionCard
        }
        val cycleModes = state.profile.mode in setOf(Mode.NORMAL, Mode.AVOID, Mode.TTC)
        if (cycleModes) {
            ToggleRow(stringResource(R.string.rem_period), r.period) { v -> set { it.copy(period = v) } }
            ToggleRow(stringResource(R.string.rem_pms), r.pms) { v -> set { it.copy(pms = v) } }
            ToggleRow(stringResource(R.string.rem_fertile), r.fertile) { v -> set { it.copy(fertile = v) } }
            if (state.profile.mode != Mode.NORMAL) ToggleRow(stringResource(R.string.rem_preg_test), r.pregTest) { v -> set { it.copy(pregTest = v) } }
            TimeRow(stringResource(R.string.rem_general_time), r.generalMinute) { m -> set { it.copy(generalMinute = m) } }
            ToggleRow(stringResource(R.string.rem_bbt), r.bbt) { v -> set { it.copy(bbt = v) } }
            if (r.bbt) TimeRow(stringResource(R.string.rem_bbt_time), r.bbtMinute) { m -> set { it.copy(bbtMinute = m) } }
        } else {
            Hint(stringResource(R.string.rem_paused_mode))
        }
        if (state.profile.mode != Mode.PREGNANT) {
            ToggleRow(stringResource(R.string.rem_pill), r.pill) { v -> set { it.copy(pill = v) } }
            if (r.pill) {
                TimeRow(stringResource(R.string.rem_pill_time), r.pillMinute) { m -> set { it.copy(pillMinute = m) } }
                ToggleRow(stringResource(R.string.rem_pill_late), r.pillLateMinutes > 0) { v -> set { it.copy(pillLateMinutes = if (v) 120 else 0) } }
            }
        }
        ToggleRow(stringResource(R.string.rem_daily), r.dailyLog) { v -> set { it.copy(dailyLog = v) } }
        if (r.dailyLog) TimeRow(stringResource(R.string.rem_daily_time), r.dailyLogMinute) { m -> set { it.copy(dailyLogMinute = m) } }
        Foldable(stringResource(R.string.rem_privacy_title), "rem-privacy") {
            ToggleRow(stringResource(R.string.rem_discreet), r.discreet) { v -> set { it.copy(discreet = v) } }
            Hint(stringResource(R.string.rem_discreet_hint))
        }
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeRow(label: String, minute: Int, onPick: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = { open = true }) { Text(hhmm(minute)) }
    }
    if (open) {
        val tp = rememberTimePickerState(initialHour = minute / 60, initialMinute = minute % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            text = { Column { TimePicker(tp) } },
            confirmButton = { TextButton(onClick = { onPick(tp.hour * 60 + tp.minute); open = false }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
