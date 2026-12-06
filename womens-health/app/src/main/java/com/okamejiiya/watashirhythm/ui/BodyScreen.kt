package com.okamejiiya.watashirhythm.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.CyclePredictor
import com.okamejiiya.watashirhythm.domain.Mode
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
fun BodyScreen(state: AppState, p: CyclePredictor.Prediction, modifier: Modifier, onEdit: (Long) -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CalendarCard(state, p, onEdit)
        BbtCard(state, p)
        HistoryCard(p)
    }
}

@Composable
private fun CalendarCard(state: AppState, p: CyclePredictor.Prediction, onEdit: (Long) -> Unit) {
    val today = p.today
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val month = LocalDate.ofEpochDay(today).withDayOfMonth(1).plusMonths(offset.toLong())
    val tp = state.profile.typicalPeriod
    val showFertile = state.profile.mode != Mode.PREGNANT
    val predicted = buildSet {
        if (state.profile.mode != Mode.PREGNANT) p.futurePeriods.forEach { s -> for (i in 0 until tp) add(s + i) }
    }

    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { offset-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.prev_month)) }
            Text(Fmt.ym(month.toEpochDay()), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            IconButton(onClick = { offset++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_month)) }
        }
        val firstDow = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        Row {
            (0 until 7).forEach { i ->
                Text(
                    firstDow.plus(i.toLong()).getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        val lead = ((month.dayOfWeek.value - firstDow.value) + 7) % 7
        val days = month.lengthOfMonth()
        val cells = lead + days
        val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            Row {
                for (c in 0 until 7) {
                    val idx = r * 7 + c - lead
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (idx in 0 until days) {
                            val day = month.plusDays(idx.toLong()).toEpochDay()
                            DayCell(
                                day = day,
                                isPeriod = state.periods.any { it.contains(day, tp, today) },
                                isPredicted = day > today && day in predicted,
                                isFertile = showFertile && day >= (p.cycleStart ?: Long.MAX_VALUE) && p.isFertile(day),
                                isPeak = showFertile && state.profile.mode == Mode.TTC && p.isPeak(day),
                                isOvulation = showFertile && day == p.ovulation,
                                hasLog = state.logs.containsKey(day),
                                isToday = day == today,
                                enabled = day <= today,
                                onClick = { onEdit(day) },
                            )
                        }
                    }
                }
            }
        }
        Legend()
    }
}

@Composable
private fun DayCell(
    day: Long, isPeriod: Boolean, isPredicted: Boolean, isFertile: Boolean, isPeak: Boolean, isOvulation: Boolean,
    hasLog: Boolean, isToday: Boolean, enabled: Boolean, onClick: () -> Unit,
) {
    val bg = when {
        isPeriod -> Palette.period
        isPeak -> Palette.peak
        isFertile -> Palette.fertileSoft
        else -> Color.Transparent
    }
    var m = Modifier.fillMaxSize().clip(CircleShape).background(bg)
    if (isPredicted && !isPeriod) m = m.border(2.dp, Palette.period, CircleShape)
    if (isToday) m = m.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
    if (enabled) m = m.clickable(onClick = onClick)
    Box(m, contentAlignment = Alignment.Center) {
        Text(
            LocalDate.ofEpochDay(day).dayOfMonth.toString(),
            color = if (isPeriod) Color.White else if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        if (isOvulation) Box(Modifier.align(Alignment.TopEnd).size(7.dp).clip(CircleShape).background(Palette.ovulation))
        if (hasLog) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
    }
}

@Composable
private fun Legend() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LegendItem(Palette.period, false, stringResource(R.string.legend_period))
        LegendItem(Palette.period, true, stringResource(R.string.legend_predicted))
        LegendItem(Palette.fertileSoft, false, stringResource(R.string.legend_fertile))
        LegendItem(Palette.ovulation, false, stringResource(R.string.legend_ovulation))
        Hint(stringResource(R.string.calendar_tap_hint))
    }
}

@Composable
private fun LegendItem(color: Color, outline: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val m = Modifier.size(14.dp).clip(CircleShape)
        Box(if (outline) m.border(2.dp, color, CircleShape) else m.background(color))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun BbtCard(state: AppState, p: CyclePredictor.Prediction) {
    val start = p.cycleStart ?: return
    val points = (start..p.today).mapNotNull { d -> state.logs[d]?.takeIf { it.bbtC != null }?.let { d to it } }
    SectionCard(stringResource(R.string.bbt_title)) {
        if (points.size < 2) {
            Text(stringResource(R.string.bbt_empty))
            return@SectionCard
        }
        val temps = points.map { it.second.bbtC!! }
        val lo = (temps.min() - 0.1)
        val hi = (temps.max() + 0.1)
        val len = (p.today - start + 1).coerceAtLeast(points.last().first - start + 1).toFloat()
        val ov = if (p.ovulationConfirmed) p.ovulation else null
        val lineColor = MaterialTheme.colorScheme.primary
        val grid = MaterialTheme.colorScheme.outlineVariant
        Canvas(Modifier.fillMaxWidth().height(160.dp)) {
            fun x(d: Long) = ((d - start).toFloat() + 0.5f) / len * size.width
            fun y(t: Double) = (size.height * (1 - (t - lo) / (hi - lo))).toFloat()
            // reference line at 36.5 °C when in range
            if (36.5 in lo..hi) drawLine(grid, Offset(0f, y(36.5)), Offset(size.width, y(36.5)), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            if (ov != null) {
                drawLine(Palette.ovulation, Offset(x(ov), 0f), Offset(x(ov), size.height), strokeWidth = 3f)
                // coverline: highest of the 6 readings before the shift
                val before = points.filter { it.first <= ov && !it.second.bbtDisturbed }.takeLast(6).map { it.second.bbtC!! }
                if (before.isNotEmpty()) {
                    val cl = before.max()
                    drawLine(Palette.fertile, Offset(0f, y(cl)), Offset(size.width, y(cl)), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 6f)))
                }
            }
            val valid = points.filter { !it.second.bbtDisturbed }
            valid.zipWithNext().forEach { (a, b) ->
                drawLine(lineColor, Offset(x(a.first), y(a.second.bbtC!!)), Offset(x(b.first), y(b.second.bbtC!!)), strokeWidth = 4f)
            }
            points.forEach { (d, l) ->
                drawCircle(if (l.bbtDisturbed) grid else lineColor, radius = 6f, center = Offset(x(d), y(l.bbtC!!)))
            }
        }
        Row {
            Text(Fmt.two(lo), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            Text(Fmt.two(hi), style = MaterialTheme.typography.labelSmall)
        }
        Hint(stringResource(if (ov != null) R.string.bbt_shift_found else R.string.bbt_how))
    }
}

@Composable
private fun HistoryCard(p: CyclePredictor.Prediction) {
    if (p.history.isEmpty()) return
    SectionCard(stringResource(R.string.history_title)) {
        p.history.takeLast(12).reversed().forEach { c ->
            Row {
                Text(Fmt.ymd(c.start), Modifier.weight(1f))
                Text(stringResource(R.string.days_n, c.length))
                if (c.ovulation != null) Text("  " + stringResource(R.string.ov_day_short, (c.ovulation - c.start + 1).toInt()), color = Palette.fertile)
            }
        }
    }
}

