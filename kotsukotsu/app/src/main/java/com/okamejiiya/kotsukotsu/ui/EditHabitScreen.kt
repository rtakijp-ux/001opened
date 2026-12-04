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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.ALL_DAYS
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.DAY_NAMES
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
    var unit by rememberSaveable { mutableStateOf(original?.goal?.unit ?: "分") }
    var reminder by rememberSaveable { mutableStateOf(original?.reminderMinutes) }
    val hasAdvanced = original != null && (original.days != ALL_DAYS || original.goal.type != GoalType.CHECK || original.reminderMinutes != null)
    var advanced by rememberSaveable { mutableStateOf(hasAdvanced) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var notifyOk by rememberSaveable { mutableStateOf(Reminders.canNotify(context)) }
    val requestNotify = rememberNotificationRequest { notifyOk = it }

    val daySet = days.split(",").mapNotNull { it.toIntOrNull() }.toSet()
    val type = GoalType.valueOf(goalType)
    val shownEmoji = emoji ?: HabitSuggest.emojiFor(name)
    val shownColor = color ?: HabitSuggest.colorFor(name)
    val targetValue = target.toIntOrNull()?.coerceIn(1, 9999) ?: 0
    val canSave = name.isNotBlank() && (type == GoalType.WEEKLY || daySet.isNotEmpty()) &&
        (type == GoalType.CHECK || targetValue >= 1) && (type != GoalType.WEEKLY || targetValue in 1..7)

    fun save() {
        val goal = when (type) {
            GoalType.CHECK -> Goal()
            GoalType.AMOUNT -> Goal(type, targetValue, unit.trim().ifBlank { "分" })
            else -> Goal(type, targetValue)
        }
        val habitDays = if (type == GoalType.WEEKLY && daySet.isEmpty()) ALL_DAYS else daySet
        if (original == null) {
            val h = Habit(
                id = 0, name = name.trim(), emoji = shownEmoji, color = shownColor, days = habitDays,
                reminderMinutes = reminder, createdDay = HabitRepository.today(), goal = goal,
            )
            if (HabitRepository.addHabit(h)) onAdded(HabitRepository.newestHabitId() ?: 0, reminder != null) else onNeedPremium()
        } else {
            HabitRepository.updateHabit(original.id) {
                it.copy(name = name.trim(), emoji = shownEmoji, color = shownColor, days = habitDays, reminderMinutes = reminder, goal = goal)
            }
            onClose()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (original == null) "習慣を追加" else "習慣を編集") },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") }
                },
                actions = { TextButton(onClick = { save() }, enabled = canSave) { Text("保存") } },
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
                    label = { Text("名前（例: 読書 10分）") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            if (original == null && name.isBlank()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HabitSuggest.EXAMPLES.forEach { ex ->
                        AssistChip(onClick = { name = ex }, label = { Text("${HabitSuggest.emojiFor(ex)} $ex") })
                    }
                }
            }
            if (!advanced) {
                Text(
                    "毎日の習慣として保存します。アイコンと色は名前から選びます。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = { save() }, enabled = canSave, modifier = Modifier.fillMaxWidth()) { Text("保存") }

            TextButton(onClick = { advanced = !advanced }) {
                Icon(if (advanced) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
                HSpace(4.dp)
                Text(if (advanced) "詳しい設定を閉じる" else "もっと設定する（曜日・目標・アイコン・リマインダー）")
            }

            AnimatedVisibility(advanced) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // ---- goal (P3)
                    SectionCard {
                        Text("目標", style = MaterialTheme.typography.titleSmall)
                        VSpace(6.dp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                GoalType.CHECK to "やった／やらない",
                                GoalType.COUNT to "1日に◯回",
                                GoalType.AMOUNT to "数値（分・ページ）",
                                GoalType.WEEKLY to "週に◯回",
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
                                Text(
                                    when (type) {
                                        GoalType.COUNT -> "1日に"
                                        GoalType.WEEKLY -> "週に"
                                        else -> "1日に"
                                    },
                                )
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
                                        value = unit, onValueChange = { unit = it.take(6) }, singleLine = true,
                                        label = { Text("単位") }, modifier = Modifier.width(110.dp),
                                    )
                                } else Text("回")
                            }
                            if (type == GoalType.WEEKLY) {
                                Text(
                                    "好きな曜日に週${targetValue.coerceAtLeast(1)}回。連続記録は週単位で数えます",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // ---- days
                    SectionCard {
                        Text(if (type == GoalType.WEEKLY) "リマインダーを出す曜日" else "やる曜日", style = MaterialTheme.typography.titleSmall)
                        VSpace(6.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(ALL_DAYS to "毎日", WEEKDAYS to "平日", WEEKEND to "週末").forEach { (set, label) ->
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
                                    Text(DAY_NAMES[d - 1], color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        if (daySet.isEmpty() && type != GoalType.WEEKLY) {
                            Text("曜日を1つ以上選んでください", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    // ---- icon & color
                    SectionCard {
                        Text("アイコン", style = MaterialTheme.typography.titleSmall)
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
                        Text("色", style = MaterialTheme.typography.titleSmall)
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

                    // ---- reminder
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("リマインダー", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    reminder?.let { "毎回 ${minutesLabel(it)} ・まだ達成していない日だけ通知します" } ?: "通知しない",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Switch(checked = reminder != null, onCheckedChange = { on ->
                                if (on) {
                                    reminder = 20 * 60
                                    // つまずき防止: ask for permission right here.
                                    if (!Reminders.canNotify(context)) requestNotify()
                                } else reminder = null
                            })
                        }
                        if (reminder != null) {
                            OutlinedButton(onClick = { pickTime = true }) { Text("時刻: ${minutesLabel(reminder ?: 0)}") }
                            if (!notifyOk) {
                                VSpace(6.dp)
                                Text(
                                    "通知が許可されていないため、リマインダーは届きません",
                                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                                )
                                TextButton(onClick = { requestNotify() }) { Text("通知を許可する") }
                            }
                        }
                    }

                    if (original != null) {
                        OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("この習慣を削除", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            if (original != null && !advanced) {
                TextButton(onClick = { confirmDelete = true }) { Text("この習慣を削除", color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    if (pickTime) {
        TimePickDialog(reminder ?: (20 * 60), { pickTime = false }) { reminder = it; pickTime = false }
    }
    if (confirmDelete && original != null) {
        ConfirmDialog(
            title = "「${original.name}」を削除しますか？",
            text = "これまでの記録もすべて消えます。旅行などで休むだけなら、今日画面の長押しから「一時停止」が使えます。",
            confirm = "削除する",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                HabitRepository.deleteHabit(original.id)
                onDeleted()
            },
        )
    }
}
