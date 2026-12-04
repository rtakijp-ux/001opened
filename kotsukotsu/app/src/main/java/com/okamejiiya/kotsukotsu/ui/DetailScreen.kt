package com.okamejiiya.kotsukotsu.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.DAY_NAMES
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.domain.HabitOps
import com.okamejiiya.kotsukotsu.domain.daysLabel
import com.okamejiiya.kotsukotsu.domain.minutesLabel
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DetailScreen(habitId: Long, state: AppState, today: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val h = state.habits.firstOrNull { it.id == habitId }
    if (h == null) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onBack() }
        return
    }
    val todayDate = LocalDate.ofEpochDay(today)
    var monthIndex by rememberSaveable { mutableLongStateOf(YearMonth.from(todayDate).let { it.year * 12L + it.monthValue - 1 }) }
    val month = YearMonth.of((monthIndex / 12).toInt(), (monthIndex % 12).toInt() + 1)
    var dialogDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val color = h.color.asColor()
    val weekly = h.goal.type == GoalType.WEEKLY
    val unitWord = if (weekly) "週" else "日"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${h.emoji} ${h.name}", maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") } },
                actions = { IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "編集") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---- calendar
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { monthIndex-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "前の月") }
                    Text("${month.year}年${month.monthValue}月", modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium)
                    IconButton(
                        onClick = { monthIndex++ },
                        enabled = month.isBefore(YearMonth.from(todayDate)),
                    ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "次の月") }
                }
                Row {
                    DAY_NAMES.forEach {
                        Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val first = month.atDay(1)
                val offset = first.dayOfWeek.value - 1
                val cells = offset + month.lengthOfMonth()
                val rows = (cells + 6) / 7
                for (r in 0 until rows) {
                    Row {
                        for (c in 0..6) {
                            val idx = r * 7 + c - offset
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                                if (idx in 0 until month.lengthOfMonth()) {
                                    val day = first.plusDays(idx.toLong()).toEpochDay()
                                    val done = HabitMath.isDone(h, day)
                                    val partial = !done && HabitMath.value(h, day) > 0
                                    val planned = HabitMath.isScheduled(h, day)
                                    val future = day > today
                                    val hasNote = h.entries[day]?.note?.isNotBlank() == true
                                    Box(
                                        Modifier.fillMaxSize().then(
                                            when {
                                                done -> Modifier.background(color, CircleShape)
                                                partial -> Modifier.background(color.copy(alpha = 0.35f), CircleShape)
                                                planned && !future -> Modifier.border(1.dp, color.copy(alpha = 0.5f), CircleShape)
                                                else -> Modifier
                                            },
                                        ).then(
                                            if (future) Modifier else Modifier.combinedClickable(
                                                onClick = {
                                                    if (h.goal.type == GoalType.CHECK || weekly) HabitRepository.updateHabit(h.id) { HabitOps.toggle(it, day) }
                                                    else dialogDay = day
                                                },
                                                onLongClick = { dialogDay = day },
                                            ),
                                        ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            "${idx + 1}${if (hasNote) "·" else ""}",
                                            fontSize = 13.sp,
                                            fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                done -> Color.White
                                                future -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                                HabitMath.isPaused(h, day) -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                else -> MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Text(
                    "日付をタップで付け外し（付け忘れた日もOK）。長押しでメモ",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ---- stats
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("いまの連続", "🔥 ${HabitMath.currentStreak(h, today)}$unitWord", Modifier.weight(1f))
                StatBox("最長の連続", "${HabitMath.longestStreak(h, today)}$unitWord", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox("30日の達成率", HabitMath.rate30(h, today)?.let { "$it%" } ?: "—", Modifier.weight(1f))
                StatBox("合計回数", "${HabitMath.totalDone(h)}回", Modifier.weight(1f))
            }

            // ---- info
            SectionCard {
                InfoRow("始めた日", dayText(h.createdDay, JP_FULL))
                InfoRow("目標", h.goal.label)
                if (!weekly) InfoRow("やる曜日", daysLabel(h.days))
                InfoRow("リマインダー", h.reminderMinutes?.let { minutesLabel(it) } ?: "なし")
                InfoRow("状態", if (h.isPausedNow) "一時停止中" else "続けています")
                VSpace(6.dp)
                OutlinedButton(onClick = {
                    HabitRepository.updateHabit(h.id) { if (it.isPausedNow) HabitOps.resume(it, today) else HabitOps.pause(it, today) }
                }) { Text(if (h.isPausedNow) "再開する" else "一時停止する（連続は途切れません）") }
            }

            // ---- notes (P5)
            val notes = HabitOps.notes(h)
            SectionCard {
                Text("ふりかえりメモ", style = MaterialTheme.typography.titleSmall)
                VSpace(6.dp)
                if (notes.isEmpty()) {
                    Text(
                        "達成したあとに「メモを残す」から、ひとこと書けます",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    notes.take(50).forEach { (day, note) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(dayText(day), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 10.dp))
                            Text(note, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    dialogDay?.let { day ->
        DayRecordDialog(
            h = h, day = day, askValue = h.goal.type == GoalType.COUNT || h.goal.type == GoalType.AMOUNT,
            onDismiss = { dialogDay = null },
            onSave = { value, note ->
                HabitRepository.updateHabit(h.id) { old ->
                    val v = if (value != null) HabitOps.setValue(old, day, value) else old
                    HabitOps.setNote(v, day, note)
                }
                dialogDay = null
            },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}
