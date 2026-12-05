package com.okamejiiya.kotsukotsu.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.domain.ALL_DAYS
import com.okamejiiya.kotsukotsu.domain.Goal
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.Habit
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.domain.WEEKDAYS
import com.okamejiiya.kotsukotsu.domain.WEEKEND
import com.okamejiiya.kotsukotsu.domain.minutesLabel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.random.Random

// ---------- localized formatting ----------

@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

/** A date in the user's language, e.g. "Friday, December 4" / "12月4日 金曜日". */
fun formatDate(day: Long, locale: Locale, skeleton: String = "MMMMdEEEE"): String =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale))

fun dayName(isoDay: Int, locale: Locale, style: TextStyle = TextStyle.SHORT): String =
    DayOfWeek.of(isoDay).getDisplayName(style, locale)

@Composable
fun daysLabel(days: Set<Int>): String {
    val locale = currentLocale()
    return when (days) {
        ALL_DAYS -> stringResource(R.string.days_every)
        WEEKDAYS -> stringResource(R.string.days_weekdays)
        WEEKEND -> stringResource(R.string.days_weekend)
        else -> days.sorted().joinToString(" ") { dayName(it, locale) }
    }
}

@Composable
fun goalLabel(g: Goal): String = when (g.type) {
    GoalType.CHECK -> stringResource(R.string.goal_check)
    GoalType.COUNT -> plural(R.plurals.goal_count_label, g.target, g.target)
    GoalType.AMOUNT -> stringResource(R.string.goal_amount_label, g.target, g.unit)
    GoalType.WEEKLY -> plural(R.plurals.goal_weekly_label, g.target, g.target)
}

@Composable
fun streakText(h: Habit, n: Int): String =
    if (h.goal.type == GoalType.WEEKLY) stringResource(R.string.streak_weeks, n) else stringResource(R.string.streak_days, n)

@Composable
fun unitText(h: Habit, n: Int): String =
    if (h.goal.type == GoalType.WEEKLY) plural(R.plurals.n_weeks, n, n) else plural(R.plurals.n_days, n, n)

fun Long.asColor(): Color = Color(this.toInt())

// ---------- building blocks ----------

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
            Text("$done / $total", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.ring_done), style = MaterialTheme.typography.labelMedium)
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
                Modifier.size(10.dp).then(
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
            Text(value, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Quantity string (one/other…) so "1 day" / "2 days" read correctly in every language. */
@Composable
fun plural(id: Int, count: Int, vararg args: Any): String =
    androidx.compose.ui.platform.LocalContext.current.resources.getQuantityString(id, count, *args)

/** "🔒 Premium" tag shown next to locked options. */
@Composable
fun PremiumTag() {
    Row(
        Modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = MaterialTheme.colorScheme.onSecondaryContainer
        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(12.dp), tint = c)
        Spacer(Modifier.width(3.dp))
        Text(stringResource(R.string.premium_tag), fontSize = 11.sp, color = c, maxLines = 1, softWrap = false)
    }
}

/** Small lock used inside buttons and chips (never wraps, so it cannot blow up a button's height in long languages). */
@Composable
fun PremiumLock(size: androidx.compose.ui.unit.Dp = 16.dp) {
    Icon(Icons.Default.Lock, contentDescription = stringResource(R.string.premium_tag), modifier = Modifier.size(size))
}

/** Heatmap: columns are weeks (oldest first), rows Monday–Sunday. */
@Composable
fun Heatmap(cells: List<List<Float?>>) {
    val base = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val locale = currentLocale()
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                (1..7).forEach { d ->
                    Box(Modifier.size(width = 18.dp, height = 14.dp), contentAlignment = Alignment.Center) {
                        Text(if (d % 2 == 1) dayName(d, locale, TextStyle.NARROW) else "", fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            Text(stringResource(R.string.heatmap_less), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { v ->
                Box(Modifier.size(10.dp).background(if (v == 0f) empty else base.copy(alpha = 0.25f + 0.75f * v), RoundedCornerShape(2.dp)))
            }
            Text(stringResource(R.string.heatmap_more), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Simple bar chart with labels under each bar; values are 0–100 or null. */
@Composable
fun BarChart(labels: List<String>, values: List<Int?>, maxValue: Int = 100, height: Dp = 120.dp) {
    val bar = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    Row(Modifier.fillMaxWidth().height(height + 34.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(v?.toString() ?: "–", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.fillMaxWidth().height(height).background(track.copy(alpha = 0.4f), RoundedCornerShape(6.dp)), contentAlignment = Alignment.BottomCenter) {
                    val frac = ((v ?: 0).toFloat() / maxValue.coerceAtLeast(1)).coerceIn(0f, 1f)
                    if (frac > 0f) Box(Modifier.fillMaxWidth().height(height * frac).background(bar, RoundedCornerShape(6.dp)))
                }
                Text(labels.getOrElse(i) { "" }, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

// ---------- dialogs ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickDialog(initialMinutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val context = LocalContext.current
    val st = rememberTimePickerState(initialMinutes / 60, initialMinutes % 60, is24Hour = DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(st.hour * 60 + st.minute) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        text = { TimePicker(state = st) },
    )
}

/** "Remind you at 20:00?" — shown once after adding a habit (forgot-reminder). */
@Composable
fun ReminderOfferDialog(habitName: String, onDismiss: () -> Unit, onNeverAsk: () -> Unit, onAccept: (Int) -> Unit) {
    var minutes by remember { mutableStateOf(20 * 60) }
    var picking by remember { mutableStateOf(false) }
    val request = rememberNotificationRequest { onAccept(minutes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.offer_title, minutesLabel(minutes))) },
        text = {
            Column {
                Text(stringResource(R.string.offer_text, habitName))
                TextButton(onClick = { picking = true }) { Text(stringResource(R.string.offer_change_time, minutesLabel(minutes))) }
                TextButton(onClick = onNeverAsk) { Text(stringResource(R.string.offer_never)) }
            }
        },
        confirmButton = { TextButton(onClick = { request() }) { Text(stringResource(R.string.offer_yes)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.offer_no)) } },
    )
    if (picking) TimePickDialog(minutes, { picking = false }) { minutes = it; picking = false }
}

/** Value + note for one day (amount goals, counts, and reflection notes). */
@Composable
fun DayRecordDialog(
    h: Habit,
    day: Long,
    askValue: Boolean,
    onDismiss: () -> Unit,
    onSave: (value: Int?, note: String) -> Unit,
) {
    val entry = h.entries[day]
    val locale = currentLocale()
    var valueText by remember { mutableStateOf(entry?.value?.takeIf { it > 0 }?.toString() ?: if (askValue) h.goal.target.toString() else "") }
    var note by remember { mutableStateOf(entry?.note.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${h.emoji} ${formatDate(day, locale, "MMMdEEE")}") },
        text = {
            Column {
                if (askValue) {
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { t -> valueText = t.filter { it.isDigit() }.take(5) },
                        label = {
                            Text(
                                if (h.goal.type == GoalType.AMOUNT) stringResource(R.string.record_value_amount, h.goal.target, h.goal.unit)
                                else stringResource(R.string.record_value_count, h.goal.target),
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text(stringResource(R.string.record_note)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(if (askValue) valueText.toIntOrNull() ?: 0 else null, note) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---------- celebration ----------

/** Falling confetti for about 1.8 s. */
@Composable
fun Confetti(trigger: Int) {
    if (trigger == 0) return
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) { progress.animateTo(1f, tween(1800, easing = LinearEasing)) }
    val pieces = remember(trigger) {
        val r = Random(trigger)
        List(60) { floatArrayOf(r.nextFloat(), r.nextFloat() * 0.3f, 0.6f + r.nextFloat() * 0.8f, r.nextFloat() * 360f, r.nextInt(6).toFloat()) }
    }
    val colors = listOf(Color(0xFFFF6F61), Color(0xFFFFC107), Color(0xFF4CAF50), Color(0xFF29B6F6), Color(0xFFAB47BC), Color(0xFFFF8A65))
    if (progress.value >= 1f) return
    Canvas(Modifier.fillMaxSize()) {
        val t = progress.value
        for (pc in pieces) {
            val x = size.width * (pc[0] + 0.05f * kotlin.math.sin((t * 8 + pc[3]).toDouble()).toFloat())
            val y = size.height * (-0.1f + (pc[1] + t * pc[2]))
            rotate(pc[3] + t * 540f, androidx.compose.ui.geometry.Offset(x, y)) {
                drawRect(colors[pc[4].toInt()].copy(alpha = 1f - t * 0.6f), androidx.compose.ui.geometry.Offset(x - 6f, y - 3f),
                    androidx.compose.ui.geometry.Size(12f, 6f))
            }
        }
    }
}
