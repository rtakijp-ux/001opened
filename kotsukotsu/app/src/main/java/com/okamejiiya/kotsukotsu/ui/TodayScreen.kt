package com.okamejiiya.kotsukotsu.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.kotsukotsu.BuildConfig
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.FREE_HABIT_LIMIT
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.Habit
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.domain.HabitOps
import com.okamejiiya.kotsukotsu.domain.HabitSuggest
import kotlinx.coroutines.launch
import java.time.LocalDateTime

@Composable
fun TodayScreen(
    modifier: Modifier,
    state: AppState,
    now: LocalDateTime,
    today: Long,
    snackbar: SnackbarHostState,
    onAdd: (String) -> Unit,
    onOpen: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onReorder: () -> Unit,
    onPremium: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var recordFor by remember { mutableStateOf<Pair<Long, Boolean>?>(null) } // habitId, askValue
    var showLimit by remember { mutableStateOf(false) }
    val habits = state.habits
    val planned = habits.filter { HabitMath.isPlannedToday(it, today) }
    val paused = habits.filter { HabitMath.isPaused(it, today) }
    val rest = habits.filter { it !in planned && it !in paused }
    val (done, total) = HabitMath.dayProgress(habits, today)
    // First week: keep the screen about "today's check" only.
    val firstDay = habits.minOfOrNull { HabitMath.firstDay(it) } ?: today
    val beginner = today - firstDay < 7

    fun afterRecord(h: Habit) {
        val updated = HabitRepository.habit(h.id) ?: return
        if (!HabitMath.isDone(updated, today)) return
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("${h.emoji} 記録しました", actionLabel = "メモを残す", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) recordFor = h.id to false
        }
    }

    fun onCheck(h: Habit) {
        when (h.goal.type) {
            GoalType.AMOUNT -> recordFor = h.id to true
            else -> {
                HabitRepository.tapToday(h.id)
                afterRecord(h)
            }
        }
    }

    fun tryAdd(preset: String) {
        if (state.canAddHabit(BuildConfig.DEBUG)) onAdd(preset) else showLimit = true
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(java.time.LocalDate.ofEpochDay(today).format(JP_DATE), style = MaterialTheme.typography.titleMedium)
            if (state.dayStartHour > 0 && HabitMath.logicalDay(now, 0) != today) {
                Text(
                    "${state.dayStartHour}時まで前の日として記録します",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (habits.isEmpty()) {
            item { EmptyStart(onPick = { tryAdd(it) }) }
            return@LazyColumn
        }
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing(done, total, size = if (beginner) 96.dp else 112.dp)
                    HSpace(16.dp)
                    Column {
                        Text("今日の習慣", style = MaterialTheme.typography.titleMedium)
                        Text(
                            when {
                                total == 0 -> "今日は予定がありません"
                                done == total -> "今日の習慣はすべて達成！🎉"
                                else -> "あと ${total - done} 個"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (beginner) {
                            VSpace(4.dp)
                            Text(
                                "まずは今日のチェックだけでOK。続けると連続記録やグラフが育ちます",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        items(planned, key = { it.id }) { h ->
            HabitRow(h, today, beginner, onCheck = { onCheck(h) }, onOpen = { onOpen(h.id) },
                onMemo = { recordFor = h.id to (h.goal.type == GoalType.AMOUNT) },
                onEdit = { onEdit(h.id) }, onReorder = onReorder)
        }
        if (rest.isNotEmpty()) {
            item {
                VSpace(4.dp)
                Text("今日はお休み（やってもOK）", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(rest, key = { it.id }) { h ->
                HabitRow(h, today, beginner, onCheck = { onCheck(h) }, onOpen = { onOpen(h.id) },
                    onMemo = { recordFor = h.id to (h.goal.type == GoalType.AMOUNT) },
                    onEdit = { onEdit(h.id) }, onReorder = onReorder, faded = true)
            }
        }
        if (paused.isNotEmpty()) {
            item {
                VSpace(4.dp)
                Text("一時停止中（連続は途切れません）", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(paused, key = { it.id }) { h ->
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HabitIcon(h, 36.dp)
                        HSpace(12.dp)
                        Text(h.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { HabitRepository.updateHabit(h.id) { HabitOps.resume(it, today) } }) { Text("再開") }
                    }
                }
            }
        }
        item {
            VSpace(4.dp)
            OutlinedButton(onClick = { tryAdd("") }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                HSpace(6.dp)
                Text("習慣を追加")
            }
            if (!state.hasPremium(BuildConfig.DEBUG) && habits.size >= FREE_HABIT_LIMIT) {
                Text(
                    "無料版は${FREE_HABIT_LIMIT}個までです。⭐ プレミアムで無制限になります",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (habits.size > 1) {
                Text(
                    "長押しで並べ替え・一時停止・メモができます",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }

    recordFor?.let { (id, askValue) ->
        val h = state.habits.firstOrNull { it.id == id }
        if (h == null) recordFor = null else DayRecordDialog(
            h = h, day = today, askValue = askValue,
            onDismiss = { recordFor = null },
            onSave = { value, note ->
                HabitRepository.updateHabit(id) { old ->
                    val v = if (value != null) HabitOps.setValue(old, today, value) else old
                    HabitOps.setNote(v, today, note)
                }
                recordFor = null
            },
        )
    }
    if (showLimit) {
        ConfirmDialog(
            title = "無料版は${FREE_HABIT_LIMIT}個まで",
            text = "⭐ プレミアムにすると、習慣を無制限に追加できます。",
            confirm = "プレミアムを見る",
            onDismiss = { showLimit = false },
            onConfirm = { showLimit = false; onPremium() },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyStart(onPick: (String) -> Unit) {
    SectionCard {
        Text("最初の習慣を決めましょう", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        VSpace(6.dp)
        Text("タップするだけで追加できます。あとから名前や曜日を変えられます。", style = MaterialTheme.typography.bodyMedium)
        VSpace(12.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HabitSuggest.EXAMPLES.forEach { ex ->
                AssistChip(onClick = { onPick(ex) }, label = { Text("${HabitSuggest.emojiFor(ex)} $ex") })
            }
        }
        VSpace(8.dp)
        Button(onClick = { onPick("") }) { Text("自分で作る") }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HabitRow(
    h: Habit,
    today: Long,
    beginner: Boolean,
    onCheck: () -> Unit,
    onOpen: () -> Unit,
    onMemo: () -> Unit,
    onEdit: () -> Unit,
    onReorder: () -> Unit,
    faded: Boolean = false,
) {
    var menu by remember { mutableStateOf(false) }
    val done = HabitMath.isDone(h, today)
    val value = HabitMath.value(h, today)
    val streak = HabitMath.currentStreak(h, today)
    val color = h.color.asColor()
    Box {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .combinedClickable(onClick = onOpen, onLongClick = { menu = true })
                .padding(horizontal = 14.dp, vertical = if (beginner) 14.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HabitIcon(h, if (beginner) 48.dp else 42.dp)
            HSpace(12.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    h.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (faded && !done) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
                )
                val sub = buildList {
                    when (h.goal.type) {
                        GoalType.COUNT -> add("$value/${h.goal.target}回")
                        GoalType.AMOUNT -> add("$value/${h.goal.target}${h.goal.unit}")
                        GoalType.WEEKLY -> add("今週 ${HabitMath.weekCount(h, HabitMath.weekStart(today))}/${h.goal.target}回")
                        GoalType.CHECK -> Unit
                    }
                    if (streak >= (if (beginner) 2 else 1)) add("🔥 $streak${if (h.goal.type == GoalType.WEEKLY) "週" else "日"}連続")
                    h.entries[today]?.note?.takeIf { it.isNotBlank() }?.let { add("📝 $it") }
                }
                if (sub.isNotEmpty()) {
                    Text(sub.joinToString("  "), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!beginner) {
                    VSpace(4.dp)
                    WeekDots(h, today)
                }
            }
            HSpace(8.dp)
            val size = if (beginner) 52.dp else 44.dp
            Box(
                modifier = Modifier.size(size).clip(CircleShape)
                    .then(if (done) Modifier.background(color, CircleShape) else Modifier.border(2.dp, color, CircleShape))
                    .combinedClickable(onClick = onCheck, onLongClick = onMemo),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    done -> Icon(Icons.Default.Check, contentDescription = "達成済み（タップで取り消し）", tint = Color.White)
                    h.goal.type == GoalType.COUNT && value > 0 -> Text("$value", color = color, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    else -> Text(if (h.goal.type == GoalType.COUNT) "+1" else "", color = color, fontWeight = FontWeight.Bold)
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("ひとことメモ") }, onClick = { menu = false; onMemo() })
            DropdownMenuItem(text = { Text("並べ替え") }, onClick = { menu = false; onReorder() })
            DropdownMenuItem(
                text = { Text("一時停止（旅行中など）") },
                onClick = { menu = false; HabitRepository.updateHabit(h.id) { HabitOps.pause(it, today) } },
            )
            DropdownMenuItem(text = { Text("編集") }, onClick = { menu = false; onEdit() })
        }
    }
}
