package com.okamejiiya.kotsukotsu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.okamejiiya.kotsukotsu.BuildConfig
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.ai.OnDeviceAi
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.Avatar
import com.okamejiiya.kotsukotsu.domain.Coach
import com.okamejiiya.kotsukotsu.domain.Insight
import com.okamejiiya.kotsukotsu.domain.PraiseStyle
import com.okamejiiya.kotsukotsu.domain.minutesLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Coach: rule-based advice from the records (free: today's tip; Premium: all tips), plus Premium on-device AI
 * (Gemini Nano via ML Kit) that writes personal coaching from the same facts and the user's goal. Nothing leaves the device.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachScreen(state: AppState, today: Long, onBack: () -> Unit, onPremium: () -> Unit) {
    val premium = state.hasPremium(BuildConfig.DEBUG)
    val insights = remember(state, today) { Coach.insights(state, today, state.streakShield) }
    val aiStatus by OnDeviceAi.status.collectAsStateWithLifecycle()
    val downloaded by OnDeviceAi.downloadedBytes.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var goal by rememberSaveable { mutableStateOf(state.coachGoal) }
    var question by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf("") }
    var thinking by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    val locale = currentLocale()
    LaunchedEffect(Unit) { OnDeviceAi.refresh() }

    fun ask(q: String?) {
        job?.cancel()
        answer = ""
        failed = false
        thinking = true
        val prompt = Coach.prompt(state.copy(coachGoal = goal), today, locale.getDisplayLanguage(Locale.ENGLISH), styleHint(state.praiseStyle), q)
        job = scope.launch {
            try {
                OnDeviceAi.ask(prompt).collect { answer = it }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                failed = true
            } finally {
                thinking = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.coach_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val shown = if (premium) insights else insights.take(1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.avatar != Avatar.NONE) {
                    AvatarView(state.avatar, Mood.HAPPY, 84.dp)
                    HSpace(10.dp)
                }
                Column(
                    Modifier.weight(1f).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp)).padding(12.dp),
                ) {
                    Text(shown.firstOrNull()?.let { insightText(it) } ?: stringResource(R.string.coach_hello),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }

            SectionCard {
                Text(stringResource(R.string.coach_tips), style = MaterialTheme.typography.titleSmall)
                VSpace(6.dp)
                shown.drop(1).forEach { Text("• " + insightText(it), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
                if (shown.size <= 1) Text(stringResource(R.string.coach_tips_more_soon), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!premium && insights.size > 1) {
                    VSpace(6.dp)
                    OutlinedButton(onClick = onPremium) { Text(stringResource(R.string.coach_more_premium, insights.size - 1)); HSpace(6.dp); PremiumTag() }
                }
            }

            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.coach_ai_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    if (!premium) PremiumTag()
                }
                Text(stringResource(R.string.coach_ai_desc), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                VSpace(8.dp)
                if (!premium) {
                    Button(onClick = onPremium) { Text(stringResource(R.string.limit_see_premium)) }
                } else {
                    OutlinedTextField(
                        value = goal, onValueChange = { goal = it.take(200) }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.coach_goal_label)) },
                        placeholder = { Text(stringResource(R.string.coach_goal_hint)) },
                    )
                    if (goal != state.coachGoal) {
                        OutlinedButton(onClick = { HabitRepository.update { it.copy(coachGoal = goal.trim()) } }) { Text(stringResource(R.string.save)) }
                    }
                    VSpace(8.dp)
                    when (aiStatus) {
                        OnDeviceAi.Status.CHECKING -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.padding(4.dp)); HSpace(8.dp); Text(stringResource(R.string.coach_ai_checking))
                        }
                        OnDeviceAi.Status.UNAVAILABLE -> Text(stringResource(R.string.coach_ai_unavailable), style = MaterialTheme.typography.bodyMedium)
                        OnDeviceAi.Status.DOWNLOADABLE -> {
                            Text(stringResource(R.string.coach_ai_download_text), style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { scope.launch { OnDeviceAi.download() } }) { Text(stringResource(R.string.coach_ai_download)) }
                        }
                        OnDeviceAi.Status.DOWNLOADING -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.padding(4.dp)); HSpace(8.dp)
                            Text(stringResource(R.string.coach_ai_downloading, downloaded / (1024 * 1024)))
                        }
                        OnDeviceAi.Status.AVAILABLE -> {
                            Button(onClick = { ask(null) }, enabled = !thinking) { Text(stringResource(R.string.coach_ai_today)) }
                            VSpace(6.dp)
                            OutlinedTextField(
                                value = question, onValueChange = { question = it.take(300) }, modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.coach_ai_question)) },
                                placeholder = { Text(stringResource(R.string.coach_ai_question_hint)) },
                            )
                            OutlinedButton(onClick = { ask(question) }, enabled = !thinking && question.isNotBlank()) {
                                Text(stringResource(R.string.coach_ai_ask))
                            }
                        }
                    }
                    if (thinking && answer.isEmpty()) {
                        VSpace(6.dp)
                        Text(stringResource(R.string.coach_ai_thinking), style = MaterialTheme.typography.bodySmall)
                    }
                    if (answer.isNotEmpty()) {
                        VSpace(8.dp)
                        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(12.dp)) {
                            Text(answer, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(stringResource(R.string.coach_ai_disclaimer), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (failed) Text(stringResource(R.string.coach_ai_failed), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun styleHint(s: PraiseStyle): String = when (s) {
    PraiseStyle.GENTLE -> "gentle and warm"
    PraiseStyle.ENERGETIC -> "energetic and cheerful, with exclamation marks"
    PraiseStyle.BUTLER -> "polite like a devoted butler"
    PraiseStyle.COACH -> "like a firm but caring sports coach"
    PraiseStyle.POET -> "poetic, with a short nature metaphor"
}

@Composable
fun insightText(i: Insight): String = when (i) {
    is Insight.NothingYet -> stringResource(R.string.ins_nothing)
    is Insight.TodayLeft -> stringResource(R.string.ins_today_left, i.left, i.total)
    Insight.AllDoneToday -> stringResource(R.string.ins_all_done)
    is Insight.NearRecord -> stringResource(R.string.ins_near_record, i.habit.name, i.best - i.current + 1)
    is Insight.NewRecord -> stringResource(R.string.ins_new_record, i.habit.name, i.current)
    is Insight.Slipping -> stringResource(R.string.ins_slipping, i.habit.name, i.before, i.recent)
    is Insight.TooHard -> stringResource(R.string.ins_too_hard, i.habit.name, i.rate)
    is Insight.Strong -> stringResource(R.string.ins_strong, i.habit.name, i.rate)
    is Insight.WeakDay -> stringResource(R.string.ins_weak_day, dayName(i.weekday, currentLocale(), java.time.format.TextStyle.FULL), i.rate)
    is Insight.SuggestTime -> stringResource(R.string.ins_suggest_time, i.habit.name, minutesLabel(i.minutes))
    is Insight.LongPause -> stringResource(R.string.ins_long_pause, i.habit.name, i.days.toInt())
    Insight.GettingStarted -> stringResource(R.string.ins_getting_started)
}
