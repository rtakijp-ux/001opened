package com.okamejiiya.kotsukotsu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.ui.theme.contentColorOn
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.domain.HabitOps
import java.time.LocalDate
import java.time.YearMonth

/**
 * Calendar tab: check off achievements per habit on a month calendar.
 * "All" shows every habit's dots per day and opens a checklist for a day; a single habit toggles days directly.
 */
@Composable
fun CalendarScreen(modifier: Modifier, state: AppState, today: Long, recorder: Recorder) {
    val locale = currentLocale()
    val todayDate = LocalDate.ofEpochDay(today)
    var monthIndex by rememberSaveable { mutableLongStateOf(YearMonth.from(todayDate).let { it.year * 12L + it.monthValue - 1 }) }
    val month = YearMonth.of((monthIndex / 12).toInt(), (monthIndex % 12).toInt() + 1)
    var selected by rememberSaveable { mutableLongStateOf(-1L) } // -1 = all habits
    var dayDialog by rememberSaveable { mutableStateOf<Long?>(null) }
    var valueDialog by rememberSaveable { mutableStateOf<Long?>(null) }
    var valueHabit by rememberSaveable { mutableLongStateOf(-1L) }
    val habits = state.habits
    val single = habits.firstOrNull { it.id == selected }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.tab_calendar), style = MaterialTheme.typography.titleLarge)
        if (habits.isEmpty()) {
            SectionCard { Text(stringResource(R.string.calendar_empty)) }
            return@Column
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = single == null, onClick = { selected = -1L }, label = { Text(stringResource(R.string.calendar_all)) })
            habits.forEach { h ->
                FilterChip(selected = single?.id == h.id, onClick = { selected = h.id }, label = { Text("${h.emoji} ${h.name}", maxLines = 1) })
            }
        }
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { monthIndex-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.prev_month)) }
                Text(formatDate(month.atDay(1).toEpochDay(), locale, "yMMMM"), modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { monthIndex++ }, enabled = month.isBefore(YearMonth.from(todayDate))) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.next_month))
                }
            }
            Row {
                (1..7).forEach {
                    Text(dayName(it, locale, java.time.format.TextStyle.NARROW), modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val first = month.atDay(1)
            val offset = first.dayOfWeek.value - 1
            val rows = (offset + month.lengthOfMonth() + 6) / 7
            for (r in 0 until rows) {
                Row {
                    for (c in 0..6) {
                        val idx = r * 7 + c - offset
                        Box(Modifier.weight(1f).aspectRatio(if (single == null) 0.8f else 1f).padding(2.dp), contentAlignment = Alignment.Center) {
                            if (idx in 0 until month.lengthOfMonth()) {
                                val day = first.plusDays(idx.toLong()).toEpochDay()
                                if (single == null) AllDayCell(state, day, today, idx + 1) { dayDialog = day }
                                else {
                                    val h = single
                                    val done = HabitMath.isDone(h, day)
                                    val partial = !done && HabitMath.value(h, day) > 0
                                    val planned = HabitMath.isScheduled(h, day)
                                    val future = day > today
                                    val color = h.color.asColor()
                                    Box(
                                        Modifier.fillMaxSize().then(
                                            when {
                                                done -> Modifier.background(color, CircleShape)
                                                partial -> Modifier.background(color.copy(alpha = 0.35f), CircleShape)
                                                planned && !future -> Modifier.border(1.dp, color.copy(alpha = 0.5f), CircleShape)
                                                else -> Modifier
                                            },
                                        ).then(if (future) Modifier else Modifier.clickable {
                                            if (h.goal.type == GoalType.COUNT || h.goal.type == GoalType.AMOUNT) { valueHabit = h.id; valueDialog = day }
                                            else recorder.record(h.id) { HabitRepository.updateHabit(h.id) { HabitOps.toggle(it, day) } }
                                        }),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("${idx + 1}", fontSize = 13.sp,
                                            fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                done -> contentColorOn(color)
                                                future -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                                else -> MaterialTheme.colorScheme.onSurface
                                            })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text(
                stringResource(if (single == null) R.string.calendar_all_hint else R.string.calendar_single_hint),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (single != null) {
            val from = month.atDay(1).toEpochDay()
            val to = minOf(month.atEndOfMonth().toEpochDay(), today)
            val doneCount = (from..to).count { HabitMath.isDone(single, it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox(stringResource(R.string.calendar_month_done), plural(R.plurals.n_times, doneCount, doneCount), Modifier.weight(1f))
                StatBox(stringResource(R.string.calendar_month_rate),
                    (if (from <= to) HabitMath.habitRate(single, from, to) else null)?.let { "$it%" } ?: "—", Modifier.weight(1f))
            }
        } else {
            // legend
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                habits.forEach { h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(h.color.asColor(), CircleShape))
                        HSpace(4.dp)
                        Text(h.name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
    }

    dayDialog?.let { day ->
        AlertDialog(
            onDismissRequest = { dayDialog = null },
            title = { Text(formatDate(day, locale, "MMMdEEE")) },
            text = {
                Column {
                    habits.forEach { h ->
                        val done = HabitMath.isDone(h, day)
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (h.goal.type == GoalType.COUNT || h.goal.type == GoalType.AMOUNT) { valueHabit = h.id; valueDialog = day }
                                else recorder.record(h.id) { HabitRepository.updateHabit(h.id) { HabitOps.toggle(it, day) } }
                            }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = done, onCheckedChange = null)
                            Text("${h.emoji} ${h.name}", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val v = HabitMath.value(h, day)
                            if (h.goal.type == GoalType.COUNT || h.goal.type == GoalType.AMOUNT) {
                                Text("$v/${h.goal.target}", style = MaterialTheme.typography.labelMedium)
                            } else if (!HabitMath.isPlannedToday(h, day) && !done) {
                                Text(stringResource(R.string.calendar_rest), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dayDialog = null }) { Text(stringResource(R.string.close)) } },
        )
    }
    valueDialog?.let { day ->
        val h = habits.firstOrNull { it.id == valueHabit }
        if (h != null) DayRecordDialog(
            h = h, day = day, askValue = true,
            onDismiss = { valueDialog = null },
            onSave = { value, note ->
                recorder.record(h.id) {
                    HabitRepository.updateHabit(h.id) { old -> HabitOps.setNote(HabitOps.setValue(old, day, value ?: 0), day, note) }
                }
                valueDialog = null
            },
        )
    }
}

@Composable
private fun AllDayCell(state: AppState, day: Long, today: Long, dom: Int, onClick: () -> Unit) {
    val future = day > today
    val (done, total) = HabitMath.dayProgress(state.habits, day)
    val doneHabits = state.habits.filter { HabitMath.isDone(it, day) }
    val bg = when {
        future || total == 0 -> Color.Transparent
        done >= total -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
        done > 0 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        else -> Color.Transparent
    }
    Column(
        Modifier.fillMaxSize().background(bg, RoundedCornerShape(8.dp))
            .then(if (day == today) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier)
            .then(if (future) Modifier else Modifier.clickable(onClick = onClick))
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("$dom", fontSize = 12.sp, fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
            color = if (future) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else MaterialTheme.colorScheme.onSurface)
        // up to 6 colored dots, one per completed habit
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            doneHabits.take(3).forEach { Box(Modifier.size(6.dp).background(it.color.asColor(), CircleShape)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            doneHabits.drop(3).take(3).forEach { Box(Modifier.size(6.dp).background(it.color.asColor(), CircleShape)) }
        }
        if (!future && total > 0) Text("$done/$total", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
