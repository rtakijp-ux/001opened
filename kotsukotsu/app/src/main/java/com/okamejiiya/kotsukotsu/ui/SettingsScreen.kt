package com.okamejiiya.kotsukotsu.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.okamejiiya.kotsukotsu.BuildConfig
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.data.CsvExport
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.data.StateCodec
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.Avatar
import com.okamejiiya.kotsukotsu.domain.DarkMode
import com.okamejiiya.kotsukotsu.domain.PraiseStyle
import com.okamejiiya.kotsukotsu.domain.ThemeColor
import com.okamejiiya.kotsukotsu.reminder.Reminders
import com.okamejiiya.kotsukotsu.ui.theme.themeSwatch
import java.time.LocalDate

/** Languages offered in the app (native names, so they can be found in any language). "" = follow the system. */
val APP_LANGUAGES = listOf(
    "" to null, "en" to "English", "ja" to "日本語", "ko" to "한국어", "zh-CN" to "简体中文", "zh-TW" to "繁體中文",
    "es" to "Español", "fr" to "Français", "de" to "Deutsch",
)

/** Settings: "frequently used" (notifications, backup, cheer) and a folded "more". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(modifier: Modifier, state: AppState, onPremium: () -> Unit) {
    val context = LocalContext.current
    val premium = state.hasPremium(BuildConfig.DEBUG)
    var notifyOk by remember { mutableStateOf(Reminders.canNotify(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { notifyOk = Reminders.canNotify(context) }
    val requestNotify = rememberNotificationRequest { notifyOk = it }
    var asked by rememberSaveable { mutableStateOf(false) }
    var others by rememberSaveable { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var hourMenu by remember { mutableStateOf(false) }
    var langMenu by remember { mutableStateOf(false) }
    val msgExported = stringResource(R.string.toast_exported)
    val msgExportFailed = stringResource(R.string.toast_export_failed)
    val msgReadFailed = stringResource(R.string.toast_read_failed)
    val msgNotOurs = stringResource(R.string.toast_not_ours)
    val msgBroken = stringResource(R.string.toast_broken)
    val msgImported = stringResource(R.string.toast_imported)
    val msgImportFailed = stringResource(R.string.toast_import_failed)

    fun writeTo(uri: android.net.Uri?, text: () -> String) {
        if (uri == null) return
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(text().toByteArray()) } ?: error("no stream")
        }.isSuccess
        Toast.makeText(context, if (ok) msgExported else msgExportFailed, Toast.LENGTH_SHORT).show()
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        writeTo(uri) { HabitRepository.exportJson() }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        // BOM so spreadsheet apps read UTF-8 names correctly.
        writeTo(uri) { "\uFEFF" + CsvExport.build(HabitRepository.state.value) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
        if (text == null) {
            Toast.makeText(context, msgReadFailed, Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val check = runCatching { StateCodec.decode(text) }
        when {
            check.exceptionOrNull() is StateCodec.NotOurFileException -> Toast.makeText(context, msgNotOurs, Toast.LENGTH_LONG).show()
            check.isFailure -> Toast.makeText(context, msgBroken, Toast.LENGTH_LONG).show()
            else -> pendingImport = text
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.tab_settings), style = MaterialTheme.typography.titleLarge)
        if (HabitRepository.recoveredFromBrokenFile) {
            SectionCard { Text(stringResource(R.string.recovered_note), color = MaterialTheme.colorScheme.error) }
        }
        Text(stringResource(R.string.settings_common), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        SectionCard {
            Text(stringResource(R.string.notifications), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (notifyOk) R.string.notif_status_on else R.string.notif_status_off), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.notif_timing_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!notifyOk) {
                VSpace(6.dp)
                Button(onClick = {
                    if (!asked) { asked = true; requestNotify() } else {
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                    }
                }) { Text(stringResource(if (!asked) R.string.notif_allow else R.string.notif_open_settings)) }
            } else {
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }) { Text(stringResource(R.string.notif_sound_settings)) }
            }
        }
        SectionCard {
            Text(stringResource(R.string.backup), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.backup_text), style = MaterialTheme.typography.bodyMedium)
            VSpace(6.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exportLauncher.launch("kotsukotsu-backup-${LocalDate.now()}.json") }) { Text(stringResource(R.string.backup_export)) }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                    Text(stringResource(R.string.backup_import))
                }
            }
        }

        // ---- cheer: praise, confetti, avatar (each with its own voice), fallback style when NONE
        SectionCard {
            Text(stringResource(R.string.cheer_title), style = MaterialTheme.typography.titleMedium)
            SwitchRow(stringResource(R.string.cheer_praise), state.praiseOn) { on -> HabitRepository.update { it.copy(praiseOn = on) } }
            SwitchRow(stringResource(R.string.cheer_confetti), state.confettiOn) { on -> HabitRepository.update { it.copy(confettiOn = on) } }
            VSpace(6.dp)
            Text(stringResource(R.string.cheer_avatar), style = MaterialTheme.typography.titleSmall)
            VSpace(4.dp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Avatar.entries.forEach { a ->
                    val locked = a.premium && !premium
                    val selected = state.avatar == a
                    val tagRes = Praise.avatarTagline(a)
                    Column(
                        Modifier.border(if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                            .clickable { if (locked) onPremium() else HabitRepository.update { it.copy(avatar = a) } }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                            if (a == Avatar.NONE) Text("—") else AvatarView(a, if (selected) Mood.HAPPY else Mood.IDLE, 64.dp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(avatarName(a), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                            if (locked) { HSpace(2.dp); PremiumLock(12.dp) }
                        }
                        if (tagRes != null) {
                            Text(
                                stringResource(tagRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            if (state.avatar == Avatar.NONE) {
                VSpace(10.dp)
                Text(stringResource(R.string.cheer_style), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PraiseStyle.entries.forEach { st ->
                        val locked = st.premium && !premium
                        FilterChip(
                            selected = state.praiseStyle == st,
                            onClick = { if (locked) onPremium() else HabitRepository.update { it.copy(praiseStyle = st) } },
                            label = { Text(stringResource(Praise.styleName(st))) },
                            trailingIcon = if (locked) ({ PremiumLock(14.dp) }) else null,
                        )
                    }
                }
            }
            val sample = remember(state.avatar, state.praiseStyle) {
                Praise.line(context, state.avatar, state.praiseStyle, PraiseKind.DONE)
            }
            VSpace(6.dp)
            Text("“$sample”", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        TextButton(onClick = { others = !others }) {
            Icon(if (others) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
            HSpace(4.dp)
            Text(stringResource(R.string.settings_more))
        }
        if (others) {
            SectionCard {
                Text("⭐ " + stringResource(R.string.premium), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(if (premium) R.string.premium_active_short else R.string.premium_pitch_short), style = MaterialTheme.typography.bodyMedium)
                VSpace(6.dp)
                OutlinedButton(onClick = onPremium) { Text(stringResource(R.string.limit_see_premium)) }
            }
            SectionCard {
                Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
                val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
                val currentName = APP_LANGUAGES.firstOrNull { it.first.isNotEmpty() && current.startsWith(it.first) }?.second
                    ?: stringResource(R.string.language_system)
                Box {
                    OutlinedButton(onClick = { langMenu = true }) { Text(currentName) }
                    DropdownMenu(expanded = langMenu, onDismissRequest = { langMenu = false }) {
                        APP_LANGUAGES.forEach { (tag, name) ->
                            DropdownMenuItem(
                                text = { Text(name ?: stringResource(R.string.language_system)) },
                                onClick = {
                                    langMenu = false
                                    AppCompatDelegate.setApplicationLocales(
                                        if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
                                    )
                                },
                            )
                        }
                    }
                }
            }
            SectionCard {
                Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
                VSpace(6.dp)
                val darkNow = MaterialTheme.colorScheme.background.luminance() < 0.5f
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ThemeColor.entries.forEach { t ->
                        val locked = t.premium && !premium
                        Box(
                            Modifier.size(36.dp).background(themeSwatch(t, darkNow), CircleShape)
                                .border(
                                    if (state.theme == t) 3.dp else 1.dp,
                                    if (state.theme == t) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                    CircleShape,
                                )
                                .clickable { if (locked) onPremium() else HabitRepository.update { it.copy(theme = t) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (locked) Icon(
                                Icons.Default.Lock, contentDescription = stringResource(R.string.premium_tag), modifier = Modifier.size(14.dp),
                                tint = com.okamejiiya.kotsukotsu.ui.theme.contentColorOn(themeSwatch(t, darkNow)),
                            )
                        }
                    }
                }
                VSpace(8.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(DarkMode.SYSTEM to R.string.dark_system, DarkMode.LIGHT to R.string.dark_light, DarkMode.DARK to R.string.dark_dark).forEach { (m, res) ->
                        FilterChip(selected = state.darkMode == m, onClick = { HabitRepository.update { it.copy(darkMode = m) } },
                            label = { Text(stringResource(res)) })
                    }
                }
            }
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.shield_title), style = MaterialTheme.typography.titleMedium)
                            if (!premium) { HSpace(6.dp); PremiumTag() }
                        }
                        Text(stringResource(R.string.shield_text), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = state.streakShield, onCheckedChange = { on ->
                        if (!premium) onPremium() else HabitRepository.update { it.copy(streakShield = on) }
                    })
                }
            }
            SectionCard {
                Text(stringResource(R.string.day_start_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.day_start_text), style = MaterialTheme.typography.bodyMedium)
                VSpace(6.dp)
                Box {
                    OutlinedButton(onClick = { hourMenu = true }) {
                        Text(if (state.dayStartHour == 0) stringResource(R.string.day_start_midnight) else stringResource(R.string.day_start_hour, state.dayStartHour))
                    }
                    DropdownMenu(expanded = hourMenu, onDismissRequest = { hourMenu = false }) {
                        (0..5).forEach { hr ->
                            DropdownMenuItem(
                                text = { Text(if (hr == 0) stringResource(R.string.day_start_midnight) else stringResource(R.string.day_start_option, hr)) },
                                onClick = { hourMenu = false; HabitRepository.update { it.copy(dayStartHour = hr) } },
                            )
                        }
                    }
                }
            }
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.csv_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (!premium) PremiumTag()
                }
                Text(stringResource(R.string.csv_text), style = MaterialTheme.typography.bodyMedium)
                VSpace(6.dp)
                OutlinedButton(onClick = {
                    if (premium) csvLauncher.launch("kotsukotsu-${LocalDate.now()}.csv") else onPremium()
                }) { Text(stringResource(R.string.csv_export)) }
            }
            SectionCard {
                Text(stringResource(R.string.widget_settings_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.widget_settings_text), style = MaterialTheme.typography.bodyMedium)
            }
            SectionCard {
                Text(stringResource(R.string.about), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.about_version, stringResource(R.string.app_name), BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.about_privacy), style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    pendingImport?.let { text ->
        ConfirmDialog(
            title = stringResource(R.string.import_title),
            text = stringResource(R.string.import_text),
            confirm = stringResource(R.string.import_replace),
            onDismiss = { pendingImport = null },
            onConfirm = {
                pendingImport = null
                val ok = runCatching { HabitRepository.importJson(text) }.isSuccess
                Toast.makeText(context, if (ok) msgImported else msgImportFailed, Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun avatarName(a: Avatar): String = stringResource(
    when (a) {
        Avatar.NONE -> R.string.avatar_none
        Avatar.HINA -> R.string.avatar_hina
        Avatar.SORA -> R.string.avatar_sora
        Avatar.GOU -> R.string.avatar_gou
        Avatar.REIKA -> R.string.avatar_reika
        Avatar.PIPPO -> R.string.avatar_pippo
        Avatar.KORO -> R.string.avatar_koro
        Avatar.MOCHI -> R.string.avatar_mochi
        Avatar.MOYAPPI -> R.string.avatar_moyappi
        Avatar.BONYO -> R.string.avatar_bonyo
    },
)
