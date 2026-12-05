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
import androidx.compose.ui.res.stringResource
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.ui.theme.contentColorOn
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.isMinutes
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.domain.HabitOps
import com.okamejiiya.kotsukotsu.domain.minutesLabel
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DetailScreen(habitId: Long, state: AppState, today: Long, recorder: Recorder, onBack: () -> Unit, onEdit: () -> Unit, onTimer: () -> Unit) {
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
    val locale = currentLocale()
    val shield = state.streakShield

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${h.emoji} ${h.name}", maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) } },
                actions = { IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.menu_edit)) } },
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
                    IconButton(onClick = { monthIndex-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.prev_month)) }
                    Text(formatDate(month.atDay(1).toEpochDay(), locale, "yMMMM"), modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium)
                    IconButton(
                        onClick = { monthIndex++ },
                        enabled = month.isBefore(YearMonth.from(todayDate)),
                    ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.next_month)) }
                }
                Row {
                    (1..7).forEach {
                        Text(dayName(it, locale, java.time.format.TextStyle.NARROW), modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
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
                                                    if (h.goal.type == GoalType.CHECK || weekly) recorder.record(h.id) { HabitRepository.updateHabit(h.id) { HabitOps.toggle(it, day) } }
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
                                                done -> contentColorOn(color)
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
                    stringResource(R.string.calendar_hint),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ---- stats
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox(stringResource(R.string.stat_current), "🔥 " + unitText(h, HabitMath.currentStreak(h, today, shield)), Modifier.weight(1f))
                StatBox(stringResource(R.string.stat_best), unitText(h, HabitMath.longestStreak(h, today, shield)), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox(stringResource(R.string.stat_rate30), HabitMath.rate30(h, today)?.let { "$it%" } ?: "—", Modifier.weight(1f))
                StatBox(stringResource(R.string.stat_total), HabitMath.totalDone(h).let { plural(R.plurals.n_times, it, it) }, Modifier.weight(1f))
            }

            // Free focus timer, only for goals counted in minutes (not ml, pages…).
            if (h.goal.isMinutes) {
                OutlinedButton(onClick = onTimer, modifier = Modifier.fillMaxWidth()) {
                    Text("⏱ " + stringResource(R.string.timer_open))
                }
            }

            // ---- info
            SectionCard {
                InfoRow(stringResource(R.string.info_started), formatDate(h.createdDay, locale, "yMMMd"))
                InfoRow(stringResource(R.string.goal_title), goalLabel(h.goal))
                if (!weekly) InfoRow(stringResource(R.string.days_title), daysLabel(h.days))
                InfoRow(stringResource(R.string.notif_do_title), h.doTimes.takeIf { it.isNotEmpty() }?.joinToString(" ") { minutesLabel(it) } ?: stringResource(R.string.none))
                InfoRow(stringResource(R.string.notif_nudge_title), h.nudgeMinutes?.let { minutesLabel(it) } ?: stringResource(R.string.none))
                InfoRow(stringResource(R.string.info_status), stringResource(if (h.isPausedNow) R.string.status_paused else R.string.status_active))
                VSpace(6.dp)
                OutlinedButton(onClick = {
                    HabitRepository.updateHabit(h.id) { if (it.isPausedNow) HabitOps.resume(it, today) else HabitOps.pause(it, today) }
                }) { Text(stringResource(if (h.isPausedNow) R.string.resume else R.string.pause_button)) }
            }

            // ---- notes (P5)
            val notes = HabitOps.notes(h)
            SectionCard {
                Text(stringResource(R.string.notes_title), style = MaterialTheme.typography.titleSmall)
                VSpace(6.dp)
                if (notes.isEmpty()) {
                    Text(
                        stringResource(R.string.notes_empty),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    notes.take(50).forEach { (day, note) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(formatDate(day, locale, "MMMd"), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 10.dp))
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
                recorder.afterChange(h.id, wasDone = HabitMath.isDone(h, day), day = day)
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
