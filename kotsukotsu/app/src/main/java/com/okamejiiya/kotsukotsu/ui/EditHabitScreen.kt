package com.okamejiiya.kotsukotsu.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.InputChip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.ALL_DAYS
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.MAX_DO_TIMES
import com.okamejiiya.kotsukotsu.domain.Goal
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.Habit
import com.okamejiiya.kotsukotsu.domain.HabitSuggest
import com.okamejiiya.kotsukotsu.domain.WEEKDAYS
import com.okamejiiya.kotsukotsu.domain.WEEKEND
import com.okamejiiya.kotsukotsu.domain.minutesLabel
import com.okamejiiya.kotsukotsu.reminder.Reminders

/**
 * P1: easy add = type a name (or tap an example) and save. Icon and color follow the name, days default to "every day".
 * "もっと設定する" opens days, goal type (P3), icon, color and reminder.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditHabitScreen(
    habitId: Long?,
    preset: String,
    state: AppState,
    onClose: () -> Unit,
    onDeleted: () -> Unit,
    onAdded: (id: Long, hasReminder: Boolean) -> Unit,
    onNeedPremium: () -> Unit,
) {
    val context = LocalContext.current
    val original: Habit? = habitId?.let { id -> state.habits.firstOrNull { it.id == id } }
    var name by rememberSaveable { mutableStateOf(original?.name ?: preset) }
    var emoji by rememberSaveable { mutableStateOf(original?.emoji) } // null = follow the name
    var color by rememberSaveable { mutableStateOf(original?.color) }
    var days by rememberSaveable { mutableStateOf((original?.days ?: ALL_DAYS).sorted().joinToString(",")) }
    var goalType by rememberSaveable { mutableStateOf((original?.goal?.type ?: GoalType.CHECK).name) }
    var target by rememberSaveable { mutableStateOf((original?.goal?.target ?: 1).toString()) }
    val defaultUnit = stringResource(R.string.unit_default)
    var unit by rememberSaveable { mutableStateOf(original?.goal?.unit ?: defaultUnit) }
    var doTimes by rememberSaveable { mutableStateOf((original?.doTimes ?: emptyList()).joinToString(",")) }
    var reminder by rememberSaveable { mutableStateOf(original?.nudgeMinutes) }
    val hasAdvanced = original != null && (original.days != ALL_DAYS || original.goal.type != GoalType.CHECK || original.hasNotifications)
    var advanced by rememberSaveable { mutableStateOf(hasAdvanced) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var pickDoTime by rememberSaveable { mutableStateOf<Int?>(null) } // index to edit, -1 = add
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var notifyOk by rememberSaveable { mutableStateOf(Reminders.canNotify(context)) }
    val requestNotify = rememberNotificationRequest { notifyOk = it }
    val examples = stringArrayResource(R.array.habit_examples)

    val daySet = days.split(",").mapNotNull { it.toIntOrNull() }.toSet()
    val doList = doTimes.split(",").mapNotNull { it.toIntOrNull() }.distinct().sorted()
    val locale = currentLocale()
    val type = GoalType.valueOf(goalType)
    val shownEmoji = emoji ?: HabitSuggest.emojiFor(name)
    val shownColor = color ?: HabitSuggest.colorFor(name)
    val targetValue = target.toIntOrNull()?.coerceIn(1, 9999) ?: 0
    val canSave = name.isNotBlank() && (type == GoalType.WEEKLY || daySet.isNotEmpty()) &&
        (type == GoalType.CHECK || targetValue >= 1) && (type != GoalType.WEEKLY || targetValue in 1..7)

    fun save() {
        val goal = when (type) {
            GoalType.CHECK -> Goal()
            GoalType.AMOUNT -> Goal(type, targetValue, unit.trim().ifBlank { defaultUnit })
            else -> Goal(type, targetValue)
        }
        val habitDays = if (type == GoalType.WEEKLY && daySet.isEmpty()) ALL_DAYS else daySet
        if (original == null) {
            val h = Habit(
                id = 0, name = name.trim(), emoji = shownEmoji, color = shownColor, days = habitDays,
                doTimes = doList, nudgeMinutes = reminder, createdDay = HabitRepository.today(), goal = goal,
            )
            if (HabitRepository.addHabit(h)) onAdded(HabitRepository.newestHabitId() ?: 0, reminder != null || doList.isNotEmpty()) else onNeedPremium()
        } else {
            HabitRepository.updateHabit(original.id) {
                it.copy(name = name.trim(), emoji = shownEmoji, color = shownColor, days = habitDays, doTimes = doList, nudgeMinutes = reminder, goal = goal)
            }
            onClose()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (original == null) R.string.add_habit else R.string.edit_habit)) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
                },
                actions = { TextButton(onClick = { save() }, enabled = canSave) { Text(stringResource(R.string.save)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).background(shownColor.asColor().copy(alpha = 0.18f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text(shownEmoji, fontSize = 26.sp) }
                HSpace(12.dp)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.name_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            if (original == null && name.isBlank()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    examples.forEach { ex ->
                        AssistChip(onClick = { name = ex }, label = { Text("${HabitSuggest.emojiFor(ex)} $ex") })
                    }
                }
            }
            if (!advanced) {
                Text(
                    stringResource(R.string.easy_note),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = { save() }, enabled = canSave, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save)) }

            TextButton(onClick = { advanced = !advanced }) {
                Icon(if (advanced) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
                HSpace(4.dp)
                Text(stringResource(if (advanced) R.string.advanced_close else R.string.advanced_open))
            }

            AnimatedVisibility(advanced) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // ---- goal (P3)
                    SectionCard {
                        Text(stringResource(R.string.goal_title), style = MaterialTheme.typography.titleSmall)
                        VSpace(6.dp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                GoalType.CHECK to stringResource(R.string.goal_check),
                                GoalType.COUNT to stringResource(R.string.goal_count),
                                GoalType.AMOUNT to stringResource(R.string.goal_amount),
                                GoalType.WEEKLY to stringResource(R.string.goal_weekly),
                            ).forEach { (t, label) ->
                                FilterChip(selected = type == t, onClick = {
                                    goalType = t.name
                                    if (t == GoalType.COUNT && targetValue < 2) target = "2"
                                    if (t == GoalType.AMOUNT && targetValue < 2) target = "30"
                                    if (t == GoalType.WEEKLY && targetValue !in 1..7) target = "3"
                                }, label = { Text(label) })
                            }
                        }
                        if (type != GoalType.CHECK) {
                            VSpace(6.dp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(if (type == GoalType.WEEKLY) R.string.per_week else R.string.per_day))
                                HSpace(8.dp)
                                OutlinedTextField(
                                    value = target,
                                    onValueChange = { t -> target = t.filter { it.isDigit() }.take(4) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.width(90.dp),
                                )
                                HSpace(8.dp)
                                if (type == GoalType.AMOUNT) {
                                    OutlinedTextField(
                                        value = unit, onValueChange = { unit = it.take(12) }, singleLine = true,
                                        label = { Text(stringResource(R.string.unit)) }, modifier = Modifier.width(140.dp),
                                    )
                                } else Text(stringResource(R.string.times_suffix))
                            }
                            if (type == GoalType.WEEKLY) {
                                Text(
                                    stringResource(R.string.weekly_note, targetValue.coerceAtLeast(1)),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // ---- days
                    SectionCard {
                        Text(stringResource(if (type == GoalType.WEEKLY) R.string.days_title_weekly else R.string.days_title), style = MaterialTheme.typography.titleSmall)
                        VSpace(6.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(ALL_DAYS to stringResource(R.string.days_every), WEEKDAYS to stringResource(R.string.days_weekdays), WEEKEND to stringResource(R.string.days_weekend)).forEach { (set, label) ->
                                FilterChip(selected = daySet == set, onClick = { days = set.sorted().joinToString(",") }, label = { Text(label) })
                            }
                        }
                        VSpace(6.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            (1..7).forEach { d ->
                                val on = d in daySet
                                Box(
                                    Modifier.size(38.dp).then(
                                        if (on) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                                        else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                                    ).clickable {
                                        val next = if (on) daySet - d else daySet + d
                                        days = next.sorted().joinToString(",")
                                    },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(dayName(d, locale, java.time.format.TextStyle.NARROW), color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        if (daySet.isEmpty() && type != GoalType.WEEKLY) {
                            Text(stringResource(R.string.days_required), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    // ---- icon & color
                    SectionCard {
                        Text(stringResource(R.string.icon), style = MaterialTheme.typography.titleSmall)
                        VSpace(6.dp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            HabitSuggest.EMOJIS.forEach { e ->
                                Box(
                                    Modifier.size(40.dp).then(
                                        if (e == shownEmoji) Modifier.background(shownColor.asColor().copy(alpha = 0.25f), CircleShape) else Modifier,
                                    ).clickable { emoji = e },
                                    contentAlignment = Alignment.Center,
                                ) { Text(e, fontSize = 22.sp) }
                            }
                        }
                        VSpace(10.dp)
                        Text(stringResource(R.string.color), style = MaterialTheme.typography.titleSmall)
                        VSpace(6.dp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HabitSuggest.COLORS.forEach { c ->
                                Box(
                                    Modifier.size(34.dp).background(c.asColor(), CircleShape)
                                        .then(if (c == shownColor) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                        .clickable { color = c },
                                )
                            }
                        }
                    }

                    // ---- notifications: "time to do it" (several) and "did you forget?"
                    SectionCard {
                        Text(stringResource(R.string.notif_do_title), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.notif_do_desc), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        VSpace(6.dp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            doList.forEachIndexed { i, m ->
                                InputChip(
                                    selected = true,
                                    onClick = { pickDoTime = i },
                                    label = { Text(minutesLabel(m)) },
                                    trailingIcon = {
                                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.remove),
                                            modifier = Modifier.size(18.dp).clickable {
                                                doTimes = (doList - m).joinToString(",")
                                            })
                                    },
                                )
                            }
                            if (doList.size < MAX_DO_TIMES) {
                                AssistChip(onClick = { pickDoTime = -1 }, label = { Text(stringResource(R.string.notif_add_time)) })
                            }
                        }
                        VSpace(12.dp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.notif_nudge_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    reminder?.let { stringResource(R.string.notif_nudge_on, minutesLabel(it)) } ?: stringResource(R.string.notif_off),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Switch(checked = reminder != null, onCheckedChange = { on ->
                                if (on) {
                                    reminder = 21 * 60
                                    if (!Reminders.canNotify(context)) requestNotify()
                                } else reminder = null
                            })
                        }
                        if (reminder != null) {
                            OutlinedButton(onClick = { pickTime = true }) { Text(stringResource(R.string.time_button, minutesLabel(reminder ?: 0))) }
                        }
                        if ((reminder != null || doList.isNotEmpty()) && !notifyOk) {
                            VSpace(6.dp)
                            Text(stringResource(R.string.notif_blocked), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { requestNotify() }) { Text(stringResource(R.string.notif_allow)) }
                        }
                    }

                    if (original != null) {
                        OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.delete_habit), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            if (original != null && !advanced) {
                TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete_habit), color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    pickDoTime?.let { idx ->
        TimePickDialog(if (idx >= 0) doList.getOrElse(idx) { 8 * 60 } else 8 * 60, { pickDoTime = null }) { m ->
            val list = doList.toMutableList()
            if (idx >= 0 && idx < list.size) list[idx] = m else list += m
            doTimes = list.distinct().sorted().take(MAX_DO_TIMES).joinToString(",")
            if (!Reminders.canNotify(context)) requestNotify()
            pickDoTime = null
        }
    }
    if (pickTime) {
        TimePickDialog(reminder ?: (21 * 60), { pickTime = false }) { reminder = it; pickTime = false }
    }
    if (confirmDelete && original != null) {
        ConfirmDialog(
            title = stringResource(R.string.delete_title, original.name),
            text = stringResource(R.string.delete_text),
            confirm = stringResource(R.string.delete),
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                HabitRepository.deleteHabit(original.id)
                onDeleted()
            },
        )
    }
}
