package com.okamejiiya.kotsukotsu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.kotsukotsu.BuildConfig
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.Badge
import com.okamejiiya.kotsukotsu.domain.Badges
import com.okamejiiya.kotsukotsu.domain.HabitMath

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordsScreen(modifier: Modifier, state: AppState, today: Long, onStats: () -> Unit, onCoach: () -> Unit) {
    val habits = state.habits
    val shield = state.streakShield
    val premium = state.hasPremium(BuildConfig.DEBUG)
    val firstDay = habits.minOfOrNull { HabitMath.firstDay(it) }
    val recordedDays = habits.flatMap { h -> h.entries.keys.filter { HabitMath.isDone(h, it) } }.toSet().size
    // Beginner-first: wait for about 3 days of data before showing charts.
    val enoughData = firstDay != null && (today - firstDay >= 2 || recordedDays >= 3)

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.tab_records), style = MaterialTheme.typography.titleLarge)
        if (!enoughData) {
            SectionCard {
                Text("📈 " + stringResource(R.string.records_wait_title), style = MaterialTheme.typography.titleMedium)
                VSpace(6.dp)
                Text(stringResource(R.string.records_wait_text), style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            val thisWeek = HabitMath.weekStart(today)
            val thisRate = HabitMath.rangeRate(habits, thisWeek, today)
            val lastRate = HabitMath.rangeRate(habits, thisWeek - 7, thisWeek - 1)
            val diff = if (thisRate != null && lastRate != null) thisRate - lastRate else null
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatBox(
                    stringResource(R.string.records_week_rate),
                    (thisRate?.let { "$it%" } ?: "—") + (diff?.let { if (it >= 0) "  (+$it)" else "  ($it)" } ?: ""),
                    Modifier.weight(1f),
                )
                StatBox(stringResource(R.string.records_total), habits.sumOf { HabitMath.totalDone(it) }.let { plural(R.plurals.n_times, it, it) }, Modifier.weight(1f))
            }
            val bestHabit = habits.maxByOrNull { HabitMath.longestStreak(it, today, shield) }
            if (bestHabit != null) {
                StatBox(
                    stringResource(R.string.stat_best),
                    unitText(bestHabit, HabitMath.longestStreak(bestHabit, today, shield)) + "  ${bestHabit.emoji} ${bestHabit.name}",
                    Modifier.fillMaxWidth(),
                )
            }
            if (diff != null) {
                Text(
                    if (diff >= 0) plural(R.plurals.records_up, diff, diff) else plural(R.plurals.records_down, -diff, -diff),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SectionCard {
                Text(stringResource(R.string.records_15weeks), style = MaterialTheme.typography.titleSmall)
                VSpace(8.dp)
                Row(Modifier.horizontalScroll(rememberScrollState())) { Heatmap(HabitMath.heatmap(habits, today, 15)) }
            }
            SectionCard {
                Text(stringResource(R.string.records_per_habit), style = MaterialTheme.typography.titleSmall)
                VSpace(6.dp)
                habits.forEach { h ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        HabitIcon(h, 32.dp)
                        HSpace(10.dp)
                        Column(Modifier.weight(1f)) {
                            Text(h.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "🔥 " + unitText(h, HabitMath.currentStreak(h, today, shield)) + " / " +
                                    stringResource(R.string.best_short, unitText(h, HabitMath.longestStreak(h, today, shield))) +
                                    if (h.isPausedNow) "  " + stringResource(R.string.status_paused) else "",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text(stringResource(R.string.rate30_short, HabitMath.rate30(h, today)?.let { "$it%" } ?: "—"),
                            style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // coach & detailed stats (both open for everyone; Premium parts are locked inside the screens)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            OutlinedButton(onClick = onCoach, modifier = Modifier.weight(1f), contentPadding = pad) {
                Text("🤖 " + stringResource(R.string.coach_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(onClick = onStats, modifier = Modifier.weight(1f), contentPadding = pad) {
                Text("📊 " + stringResource(R.string.stats_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // badges
        val earned = Badges.earned(state, today)
        SectionCard {
            Text(stringResource(R.string.badges_title, earned.size, Badge.entries.size), style = MaterialTheme.typography.titleSmall)
            VSpace(8.dp)
            // Always a clean 4-column grid, whatever the screen width.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Badge.entries.chunked(4).forEach { rowBadges ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowBadges.forEach { b ->
                            val got = b in earned
                            Column(
                                Modifier.weight(1f)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.alpha(if (got) 1f else 0.4f)) {
                                    Text(if (got) b.emoji else "🔒", fontSize = 26.sp)
                                }
                                Text(
                                    badgeName(b), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (got) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                )
                            }
                        }
                        repeat(4 - rowBadges.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
fun badgeName(b: Badge): String = when (b) {
    Badge.FIRST_CHECK -> stringResource(R.string.badge_first)
    Badge.STREAK_3, Badge.STREAK_7, Badge.STREAK_21, Badge.STREAK_30, Badge.STREAK_66, Badge.STREAK_100, Badge.STREAK_365 ->
        stringResource(R.string.badge_streak, b.threshold)
    Badge.TOTAL_50, Badge.TOTAL_100, Badge.TOTAL_500, Badge.TOTAL_1000 -> stringResource(R.string.badge_total, b.threshold)
    Badge.PERFECT_WEEK -> stringResource(R.string.badge_perfect_week)
    Badge.NOTES_10 -> stringResource(R.string.badge_notes, b.threshold)
    Badge.EARLY_BIRD -> stringResource(R.string.badge_early, b.threshold)
    Badge.MULTI_5 -> stringResource(R.string.badge_multi, b.threshold)
}
