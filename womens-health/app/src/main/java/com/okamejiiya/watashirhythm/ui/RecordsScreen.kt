package com.okamejiiya.watashirhythm.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.BodyMath
import com.okamejiiya.watashirhythm.domain.CyclePredictor

@Composable
fun RecordsScreen(state: AppState, p: CyclePredictor.Prediction, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WeightChartCard(state, p.today)
        CycleStatsCard(state, p)
    }
}

@Composable
private fun WeightChartCard(state: AppState, today: Long) {
    val from = today - 89
    val pts = state.logs.values.filter { it.day >= from && it.weightKg != null }.map { it.day to it.weightKg!! }.sortedBy { it.first }
    SectionCard(stringResource(R.string.weight_chart_title)) {
        if (pts.size < 2) {
            Text(stringResource(R.string.chart_waiting)); return@SectionCard
        }
        val ma = BodyMath.movingAverage(pts)
        val goal = state.profile.goalWeightKg
        val values = pts.map { it.second } + listOfNotNull(goal)
        val lo = values.min() - 0.5
        val hi = values.max() + 0.5
        val dot = Palette.weight.copy(alpha = 0.45f)
        Canvas(Modifier.fillMaxWidth().height(180.dp)) {
            fun x(d: Long) = (d - from).toFloat() / 89f * size.width
            fun y(v: Double) = (size.height * (1 - (v - lo) / (hi - lo))).toFloat()
            if (goal != null) drawLine(Palette.fertile, Offset(0f, y(goal)), Offset(size.width, y(goal)), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            pts.forEach { (d, v) -> drawCircle(dot, 5f, Offset(x(d), y(v))) }
            ma.zipWithNext().forEach { (a, b) -> drawLine(Palette.weight, Offset(x(a.first), y(a.second)), Offset(x(b.first), y(b.second)), strokeWidth = 6f) }
        }
        Row {
            Text(Fmt.md(from), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            Text(Fmt.md(today), style = MaterialTheme.typography.labelSmall)
        }
        Hint(stringResource(R.string.weight_chart_hint))
    }
}

@Composable
private fun CycleStatsCard(state: AppState, p: CyclePredictor.Prediction) {
    SectionCard(stringResource(R.string.cycle_stats_title)) {
        if (p.history.isEmpty()) {
            Text(stringResource(R.string.chart_waiting)); return@SectionCard
        }
        Text(stringResource(R.string.stat_cycle, Fmt.one(p.meanCycle)))
        if (p.cyclesUsed >= 3) Text(stringResource(R.string.stat_sd, Fmt.one(p.cycleSd)))
        else Hint(stringResource(R.string.stat_sd_waiting))
        val finished = state.periods.filter { it.end != null }
        if (finished.isNotEmpty()) {
            val avgLen = finished.takeLast(6).map { (it.end!! - it.start + 1).toDouble() }.average()
            Text(stringResource(R.string.stat_period_len, Fmt.one(avgLen)))
        }
        Text(stringResource(R.string.stat_luteal, Fmt.one(p.lutealMean), p.lutealLearned))
        Text(stringResource(R.string.stat_count, p.history.size))
        Hint(stringResource(R.string.stat_hint))
    }
}
