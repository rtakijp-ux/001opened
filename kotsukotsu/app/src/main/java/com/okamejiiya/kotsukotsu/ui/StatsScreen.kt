package com.okamejiiya.kotsukotsu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.domain.minutesLabel
import java.time.format.TextStyle

/** Premium: detailed statistics (weekday, time of day, months, per habit). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(state: AppState, today: Long, premium: Boolean, onBack: () -> Unit, onPremium: () -> Unit) {
    val locale = currentLocale()
    val habits = state.habits
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stats_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Text(stringResource(R.string.stats_weekday), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.stats_weekday_note), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                VSpace(8.dp)
                BarChart((1..7).map { dayName(it, locale) }, HabitMath.weekdayRates(habits, today))
            }
            if (!premium) {
                // Weekday stats are free; the deeper analysis is a Premium preview.
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.stats_more_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        PremiumTag()
                    }
                    Text(stringResource(R.string.stats_locked), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    VSpace(8.dp)
                    androidx.compose.material3.Button(onClick = onPremium) { Text(stringResource(R.string.limit_see_premium)) }
                }
            } else {
                SectionCard {
                    Text(stringResource(R.string.stats_time), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.stats_time_note), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    VSpace(8.dp)
                    val tod = HabitMath.timeOfDay(habits)
                    BarChart((0..7).map { stringResource(R.string.hour_short, it * 3) }, tod, maxValue = tod.maxOrNull()?.coerceAtLeast(1) ?: 1)
                }
                SectionCard {
                    Text(stringResource(R.string.stats_months), style = MaterialTheme.typography.titleSmall)
                    VSpace(8.dp)
                    val months = HabitMath.monthlyRates(habits, today, 6)
                    BarChart(months.map { (m, _) ->
                        java.time.Month.of(m % 12 + 1).getDisplayName(TextStyle.SHORT, locale)
                    }, months.map { it.second })
                }
                SectionCard {
                    Text(stringResource(R.string.stats_habits), style = MaterialTheme.typography.titleSmall)
                    VSpace(6.dp)
                    habits.forEach { h ->
                        val r90 = HabitMath.habitRate(h, today - 89, today)
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            HabitIcon(h, 30.dp)
                            HSpace(10.dp)
                            Column(Modifier.weight(1f)) {
                                Text(h.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val typical = HabitMath.typicalTime(h)
                                Text(
                                    stringResource(R.string.stats_since, formatDate(HabitMath.firstDay(h), locale, "yMMMd")) +
                                        (typical?.let { "  ·  " + stringResource(R.string.stats_usual_time, minutesLabel(it)) } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Text(stringResource(R.string.rate90_short, r90?.let { "$it%" } ?: "—"), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
