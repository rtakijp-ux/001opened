package com.okamejiiya.kotsukotsu.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.okamejiiya.kotsukotsu.MainActivity
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.HabitMath
import java.time.LocalDateTime

/** P6: today's progress and the remaining habits. Tapping a habit records it without opening the app. */
class TodayWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        HabitRepository.init(context)
        provideContent {
            val state by HabitRepository.state.collectAsState()
            GlanceTheme { Content(state) }
        }
    }

    @Composable
    private fun Content(state: AppState) {
        val ctx = LocalContext.current
        val today = HabitMath.logicalDay(LocalDateTime.now(), state.dayStartHour)
        val (done, total) = HabitMath.dayProgress(state.habits, today)
        val remaining = state.habits.filter { HabitMath.isPlannedToday(it, today) && !HabitMath.isDone(it, today) }
        Column(
            modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(16.dp).padding(12.dp),
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    ctx.getString(R.string.widget_title),
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp),
                )
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    "$done / $total",
                    style = TextStyle(color = GlanceTheme.colors.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp),
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            when {
                state.habits.isEmpty() -> Text(
                    ctx.getString(R.string.widget_empty),
                    modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                )
                remaining.isEmpty() -> Text(
                    if (total > 0) ctx.getString(R.string.widget_all_done) else ctx.getString(R.string.widget_rest_day),
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
                )
                else -> LazyColumn {
                    items(remaining, itemId = { it.id }) { h ->
                        val progress = when (h.goal.type) {
                            GoalType.COUNT -> "  ${HabitMath.value(h, today)}/${h.goal.target}"
                            GoalType.AMOUNT -> "  ${HabitMath.value(h, today)}/${h.goal.target}${h.goal.unit}"
                            else -> ""
                        }
                        Row(
                            modifier = GlanceModifier.fillMaxWidth().padding(vertical = 4.dp)
                                .clickable(actionRunCallback<MarkDoneAction>(actionParametersOf(HabitIdKey to h.id))),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("○", style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 18.sp))
                            Spacer(GlanceModifier.width(8.dp))
                            Text(
                                "${h.emoji} ${h.name}$progress",
                                maxLines = 1,
                                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        val HabitIdKey = ActionParameters.Key<Long>("habitId")

        suspend fun refresh(context: Context) {
            TodayWidget().updateAll(context)
        }
    }
}

/** Widget tap (P6): CHECK/WEEKLY are marked done, COUNT adds one, AMOUNT is filled up to the target. */
class MarkDoneAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        HabitRepository.init(context)
        val id = parameters[TodayWidget.HabitIdKey] ?: return
        val today = HabitRepository.today()
        val now = HabitRepository.nowMinutes()
        HabitRepository.updateHabit(id) { h ->
            if (h.goal.type == GoalType.COUNT) com.okamejiiya.kotsukotsu.domain.HabitOps.add(h, today, 1, now)
            else com.okamejiiya.kotsukotsu.domain.HabitOps.complete(h, today, now)
        }
        TodayWidget().updateAll(context)
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}
