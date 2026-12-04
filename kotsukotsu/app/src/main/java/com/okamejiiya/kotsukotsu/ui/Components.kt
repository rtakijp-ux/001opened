package com.okamejiiya.kotsukotsu.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.kotsukotsu.domain.Habit
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.domain.minutesLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val JP_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.JAPAN)
val JP_SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d (E)", Locale.JAPAN)
val JP_FULL: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.JAPAN)

fun dayText(day: Long, f: DateTimeFormatter = JP_SHORT): String = LocalDate.ofEpochDay(day).format(f)

fun Long.asColor(): Color = Color(this.toInt())

@Composable
fun HabitIcon(h: Habit, size: Dp = 44.dp) {
    Box(
        modifier = Modifier.size(size).background(h.color.asColor().copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(h.emoji, fontSize = (size.value * 0.5f).sp) }
}

@Composable
fun ProgressRing(done: Int, total: Int, size: Dp = 120.dp) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val color = MaterialTheme.colorScheme.primary
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
            drawArc(track, 0f, 360f, false, style = stroke)
            if (total > 0) drawArc(color, -90f, 360f * done / total, false, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$done / $total", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("達成", style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Last 7 days as small dots (filled = done, ring = planned but not done, faint = rest day). */
@Composable
fun WeekDots(h: Habit, today: Long) {
    val color = h.color.asColor()
    val faint = MaterialTheme.colorScheme.surfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (d in today - 6..today) {
            val done = HabitMath.isDone(h, d)
            val planned = HabitMath.isPlannedToday(h, d)
            Box(
                Modifier.size(10.dp)
                    .then(
                        when {
                            done -> Modifier.background(color, CircleShape)
                            planned -> Modifier.border(1.5.dp, color.copy(alpha = 0.6f), CircleShape)
                            else -> Modifier.background(faint, CircleShape)
                        },
                    ),
            )
        }
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) { Column(Modifier.padding(16.dp)) { content() } }
}

@Composable
fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Heatmap: columns are weeks (oldest first), rows Monday–Sunday. */
@Composable
fun Heatmap(cells: List<List<Float?>>) {
    val base = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceVariant
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf("月", "", "水", "", "金", "", "日").forEach {
                    Box(Modifier.size(width = 14.dp, height = 14.dp), contentAlignment = Alignment.Center) {
                        Text(it, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            for (week in cells) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (v in week) {
                        val c = when {
                            v == null -> empty.copy(alpha = 0.4f)
                            v <= 0f -> empty
                            else -> base.copy(alpha = 0.25f + 0.75f * v.coerceIn(0f, 1f))
                        }
                        Box(Modifier.size(14.dp).background(c, RoundedCornerShape(3.dp)))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("少", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { v ->
                Box(
                    Modifier.size(10.dp).background(
                        if (v == 0f) empty else base.copy(alpha = 0.25f + 0.75f * v), RoundedCornerShape(2.dp),
                    ),
                )
            }
            Text("多", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickDialog(initialMinutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val st = rememberTimePickerState(initialMinutes / 60, initialMinutes % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(st.hour * 60 + st.minute) }) { Text("決定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
        text = { TimePicker(state = st) },
    )
}

/** P1: "毎日◯時に知らせますか？" — shown once after adding a habit. */
@Composable
fun ReminderOfferDialog(habitName: String, onDismiss: () -> Unit, onNeverAsk: () -> Unit, onAccept: (Int) -> Unit) {
    var minutes by remember { mutableStateOf(20 * 60) }
    var picking by remember { mutableStateOf(false) }
    val request = rememberNotificationRequest { onAccept(minutes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${minutesLabel(minutes)}に知らせますか？") },
        text = {
            Column {
                Text("「$habitName」をまだやっていない日だけ、通知でお知らせします。")
                TextButton(onClick = { picking = true }) { Text("時刻を変える（いまは ${minutesLabel(minutes)}）") }
                TextButton(onClick = onNeverAsk) { Text("今後は聞かない") }
            }
        },
        confirmButton = { TextButton(onClick = { request() }) { Text("知らせる") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("いいえ") } },
    )
    if (picking) TimePickDialog(minutes, { picking = false }) { minutes = it; picking = false }
}

/** Value + note for one day (amount goals, counts, and P5 notes). */
@Composable
fun DayRecordDialog(
    h: Habit,
    day: Long,
    askValue: Boolean,
    onDismiss: () -> Unit,
    onSave: (value: Int?, note: String) -> Unit,
) {
    val entry = h.entries[day]
    var valueText by remember { mutableStateOf(entry?.value?.takeIf { it > 0 }?.toString() ?: if (askValue) h.goal.target.toString() else "") }
    var note by remember { mutableStateOf(entry?.note.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${h.emoji} ${dayText(day)}") },
        text = {
            Column {
                if (askValue) {
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { t -> valueText = t.filter { it.isDigit() }.take(5) },
                        label = { Text("記録（目標 ${h.goal.target}${h.goal.unit.ifBlank { "回" }}）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("ひとことメモ（なくてもOK）") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(if (askValue) valueText.toIntOrNull() ?: 0 else null, note) }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))
