package com.okamejiiya.kotsukotsu.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.domain.HabitOps
import kotlinx.coroutines.delay

/** Premium: focus timer for minute-based habits. Counts down the rest of today's target and records the minutes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerScreen(habitId: Long, state: AppState, recorder: Recorder, onBack: () -> Unit) {
    val h = state.habits.firstOrNull { it.id == habitId }
    if (h == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val today = HabitRepository.today()
    val remainingTarget = (h.goal.dailyTarget - HabitMath.value(h, today)).coerceAtLeast(1)
    var goalSeconds by rememberSaveable { mutableLongStateOf(remainingTarget * 60L) }
    var elapsed by rememberSaveable { mutableLongStateOf(0L) }
    var running by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val view = LocalView.current
    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(running) {
        while (running) {
            delay(1000)
            elapsed++
            if (elapsed >= goalSeconds) running = false
        }
    }
    fun save() {
        val minutes = ((elapsed + 30) / 60).toInt()
        if (minutes > 0) recorder.record(h.id) { HabitRepository.updateHabit(h.id) { HabitOps.add(it, today, minutes, HabitRepository.nowMinutes()) } }
        saved = true
        elapsed = 0
        running = false
    }
    val left = (goalSeconds - elapsed).coerceAtLeast(0)
    val color = h.color.asColor()
    val track = MaterialTheme.colorScheme.surfaceVariant

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${h.emoji} ${h.name}") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.timer_today, HabitMath.value(h, today), h.goal.dailyTarget, h.goal.unit), style = MaterialTheme.typography.titleMedium)
            Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(240.dp)) {
                    val st = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(track, 0f, 360f, false, style = st)
                    drawArc(color, -90f, 360f * (elapsed.toFloat() / goalSeconds.coerceAtLeast(1)), false, style = st)
                }
                Text("%d:%02d".format(left / 60, left % 60), fontSize = 48.sp, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(-5, +5).forEach { d ->
                    OutlinedButton(onClick = { goalSeconds = (goalSeconds + d * 60).coerceIn(60, 6 * 3600) }, enabled = !running) {
                        Text(if (d > 0) "+5" else "−5")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { running = !running; saved = false }) {
                    Text(stringResource(if (running) R.string.timer_pause else R.string.timer_start))
                }
                OutlinedButton(onClick = { save() }, enabled = elapsed >= 30) { Text(stringResource(R.string.timer_save)) }
            }
            if (elapsed >= goalSeconds && !saved) Text(stringResource(R.string.timer_finished), style = MaterialTheme.typography.titleMedium)
            if (saved) Text(stringResource(R.string.snack_recorded), color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.timer_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
