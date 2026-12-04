package com.okamejiiya.kotsukotsu.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.HabitMath

@Composable
fun RecordsScreen(modifier: Modifier, state: AppState, today: Long) {
    val habits = state.habits
    val firstDay = habits.minOfOrNull { HabitMath.firstDay(it) }
    val recordedDays = habits.flatMap { h -> h.entries.keys.filter { HabitMath.isDone(h, it) } }.toSet().size
    // Beginner-first: wait for about 3 days of data before showing charts.
    val enoughData = firstDay != null && (today - firstDay >= 2 || recordedDays >= 3)

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("記録", style = MaterialTheme.typography.titleLarge)
        if (!enoughData) {
            SectionCard {
                Text("📈 記録がたまると、ここにグラフが出ます", style = MaterialTheme.typography.titleMedium)
                VSpace(6.dp)
                Text(
                    "3日ほど続けると、今週の達成率やヒートマップ、習慣ごとの連続記録が見られるようになります。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            return@Column
        }
        val thisWeek = HabitMath.weekStart(today)
        val thisRate = HabitMath.rangeRate(habits, thisWeek, today)
        val lastRate = HabitMath.rangeRate(habits, thisWeek - 7, thisWeek - 1)
        val diff = if (thisRate != null && lastRate != null) thisRate - lastRate else null
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox(
                "今週の達成率",
                (thisRate?.let { "$it%" } ?: "—") + (diff?.let { if (it >= 0) "  (+$it)" else "  ($it)" } ?: ""),
                Modifier.weight(1f),
            )
            StatBox("チェック合計", "${habits.sumOf { HabitMath.totalDone(it) }}回", Modifier.weight(1f))
        }
        StatBox(
            "最長の連続",
            habits.maxByOrNull { HabitMath.longestStreak(it, today) }?.let { h ->
                "${HabitMath.longestStreak(h, today)}${if (h.goal.type == GoalType.WEEKLY) "週" else "日"}（${h.emoji} ${h.name}）"
            } ?: "—",
            Modifier.fillMaxWidth(),
        )
        if (diff != null) {
            Text(
                if (diff >= 0) "先週より ${diff}ポイント上がっています。いい調子です" else "先週より ${-diff}ポイント下がっています。できる日から少しずつ",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionCard {
            Text("直近15週", style = MaterialTheme.typography.titleSmall)
            VSpace(8.dp)
            Row(Modifier.horizontalScroll(rememberScrollState())) { Heatmap(HabitMath.heatmap(habits, today, 15)) }
        }
        SectionCard {
            Text("習慣ごと", style = MaterialTheme.typography.titleSmall)
            VSpace(6.dp)
            habits.forEach { h ->
                val unit = if (h.goal.type == GoalType.WEEKLY) "週" else "日"
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    HabitIcon(h, 32.dp)
                    HSpace(10.dp)
                    Column(Modifier.weight(1f)) {
                        Text(h.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "🔥 ${HabitMath.currentStreak(h, today)}$unit / 最高 ${HabitMath.longestStreak(h, today)}$unit" +
                                if (h.isPausedNow) "（一時停止中）" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(HabitMath.rate30(h, today)?.let { "30日 $it%" } ?: "30日 —", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
