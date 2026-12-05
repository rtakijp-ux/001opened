package com.okamejiiya.kotsukotsu.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.okamejiiya.kotsukotsu.BuildConfig
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.billing.BillingManager
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.Avatar
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.reminder.Reminders
import com.okamejiiya.kotsukotsu.ui.theme.KotsuTheme
import kotlinx.coroutines.delay
import java.time.LocalDateTime

/** Simple string-based navigation stack, saved across configuration changes. */
private sealed interface Route {
    data object Tabs : Route
    data class Edit(val id: Long?, val preset: String) : Route
    data class Detail(val id: Long) : Route
    data object Premium : Route
    data object Reorder : Route
    data object Coach : Route
    data object Stats : Route
    data class Timer(val id: Long) : Route
    data object Buddy : Route

    fun encode(): String = when (this) {
        Tabs -> "tabs"
        is Edit -> "edit:${id ?: ""}:$preset"
        is Detail -> "detail:$id"
        Premium -> "premium"
        Reorder -> "reorder"
        Coach -> "coach"
        Stats -> "stats"
        is Timer -> "timer:$id"
        Buddy -> "buddy"
    }

    companion object {
        fun decode(s: String): Route = when {
            s.startsWith("edit:") -> {
                val rest = s.removePrefix("edit:")
                Edit(rest.substringBefore(":").toLongOrNull(), rest.substringAfter(":", ""))
            }
            s.startsWith("detail:") -> Detail(s.removePrefix("detail:").toLong())
            s.startsWith("timer:") -> Timer(s.removePrefix("timer:").toLong())
            s == "premium" -> Premium
            s == "reorder" -> Reorder
            s == "coach" -> Coach
            s == "stats" -> Stats
            s == "buddy" -> Buddy
            else -> Tabs
        }
    }
}

class Nav(private val get: () -> List<String>, private val set: (List<String>) -> Unit) {
    fun openEdit(id: Long?, preset: String = "") = push(Route.Edit(id, preset).encode())
    fun openDetail(id: Long) = push(Route.Detail(id).encode())
    fun openPremium() = push(Route.Premium.encode())
    fun openReorder() = push(Route.Reorder.encode())
    fun openCoach() = push(Route.Coach.encode())
    fun openStats() = push(Route.Stats.encode())
    fun openTimer(id: Long) = push(Route.Timer(id).encode())
    fun openBuddy() = push(Route.Buddy.encode())
    fun back() { val s = get(); if (s.size > 1) set(s.dropLast(1)) }
    fun backToTabs() = set(listOf("tabs"))
    private fun push(r: String) = set(get() + r)
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Asks for the notification permission on Android 13+; calls back with whether notifications can be shown. */
@Composable
fun rememberNotificationRequest(onResult: (Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onResult(granted && Reminders.canNotify(context))
    }
    return {
        if (Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(context)) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else onResult(Reminders.canNotify(context))
    }
}

/** A cheer shown after a habit is completed. */
data class Cheer(val text: String, val mood: Mood, val serial: Int)

/** Shared helpers for screens that record habits. */
class Recorder(
    private val today: () -> Long,
    private val onCheer: (Cheer) -> Unit,
    private val context: Context,
    private val state: () -> AppState,
) {
    private var serial = 0

    /** Call after changing a habit; shows praise when it just became done, plus any gifts earned for the buddies. */
    fun afterChange(id: Long, wasDone: Boolean, day: Long = today()) {
        val gifts = HabitRepository.settleGrowth()?.newGifts.orEmpty()
        val giftText = if (gifts.isEmpty()) null else context.getString(R.string.gift_received, gifts.joinToString(" ") { it.emoji })
        fun giftOnly() { if (giftText != null) onCheer(Cheer(giftText, Mood.CHEER, ++serial)) }
        if (wasDone || day != today()) return giftOnly()
        val s = state()
        val eff = s.effective(BuildConfig.DEBUG)
        val h = HabitRepository.habit(id) ?: return giftOnly()
        if (!HabitMath.isDone(h, day) || !s.praiseOn) return giftOnly()
        val streak = HabitMath.currentStreak(h, day, eff.streakShield)
        val (done, total) = HabitMath.dayProgress(HabitRepository.state.value.habits, day)
        val kind = when {
            streak in STREAK_MILESTONES -> PraiseKind.STREAK
            total > 0 && done == total -> PraiseKind.ALL_DONE
            else -> PraiseKind.DONE
        }
        val line = Praise.line(context, eff.avatar, eff.praiseStyle, kind, streak)
        val text = listOfNotNull(line.ifBlank { null }, giftText).joinToString("\n")
        onCheer(Cheer(text, if (kind == PraiseKind.DONE && giftText == null) Mood.HAPPY else Mood.CHEER, ++serial))
    }

    fun record(id: Long, change: () -> Unit) {
        val wasDone = HabitRepository.habit(id)?.let { HabitMath.isDone(it, today()) } ?: true
        change()
        afterChange(id, wasDone)
    }
}

@Composable
fun KotsuRoot(billing: BillingManager) {
    val raw by HabitRepository.state.collectAsStateWithLifecycle()
    val state = raw.effective(BuildConfig.DEBUG).copy(premium = raw.premium, devPremium = raw.devPremium)
    KotsuTheme(state.theme, state.darkMode) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Root(raw, state, billing)
        }
    }
}

@Composable
private fun Root(raw: AppState, state: AppState, billing: BillingManager) {
    val context = LocalContext.current
    var stackText by rememberSaveable { mutableStateOf("tabs") }
    val stack = stackText.split("\n")
    val nav = remember { Nav({ stackText.split("\n") }, { stackText = it.joinToString("\n") }) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val premium = state.hasPremium(BuildConfig.DEBUG)

    // Keep "today" fresh: every 30 seconds and whenever the app comes back to the front.
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = LocalDateTime.now()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { now = LocalDateTime.now() }
    val today = HabitMath.logicalDay(now, state.dayStartHour)
    // Buddy growth: hand out gifts for finished days and apply regression for idle days.
    LaunchedEffect(today) { HabitRepository.settleGrowth() }

    var cheer by remember { mutableStateOf<Cheer?>(null) }
    var confetti by remember { mutableIntStateOf(0) }
    val recorder = remember(today) {
        Recorder({ today }, { c ->
            cheer = c
            if (HabitRepository.state.value.confettiOn) confetti++
        }, context, { HabitRepository.state.value })
    }
    LaunchedEffect(cheer?.serial) {
        if (cheer != null) {
            delay(2800)
            cheer = null
        }
    }

    var offerReminderFor by rememberSaveable { mutableStateOf<Long?>(null) }

    val route = Route.decode(stack.last())
    BackHandler(enabled = stack.size > 1) { nav.back() }

    Box(Modifier.fillMaxSize()) {
        when (route) {
            is Route.Edit -> EditHabitScreen(
                habitId = route.id,
                preset = route.preset,
                state = state,
                onClose = { nav.back() },
                onDeleted = { nav.backToTabs() },
                onAdded = { id, hasNotif ->
                    nav.back()
                    if (!hasNotif && state.askReminderAfterAdd) offerReminderFor = id
                },
                onNeedPremium = { nav.back(); nav.openPremium() },
            )
            is Route.Detail -> DetailScreen(
                habitId = route.id, state = state, today = today, recorder = recorder,
                onBack = { nav.back() }, onEdit = { nav.openEdit(route.id) },
                onTimer = { nav.openTimer(route.id) },
            )
            Route.Premium -> PremiumScreen(state = raw, billing = billing, onBack = { nav.back() })
            Route.Reorder -> ReorderScreen(state = state, onBack = { nav.back() })
            Route.Coach -> CoachScreen(state = state, today = today, onBack = { nav.back() }, onPremium = { nav.openPremium() })
            Route.Stats -> StatsScreen(state = state, today = today, premium = premium, onBack = { nav.back() }, onPremium = { nav.openPremium() })
            is Route.Timer -> TimerScreen(habitId = route.id, state = state, recorder = recorder, onBack = { nav.back() })
            Route.Buddy -> BuddyScreen(state = state, onBack = { nav.back() }, onPremium = { nav.openPremium() })
            Route.Tabs -> Scaffold(
                snackbarHost = { SnackbarHost(snackbar) },
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Default.Home, null) }, label = { Text(stringResource(R.string.tab_today)) })
                        NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Default.DateRange, null) }, label = { Text(stringResource(R.string.tab_calendar)) })
                        NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.AutoMirrored.Filled.List, null) }, label = { Text(stringResource(R.string.tab_records)) })
                        NavigationBarItem(tab == 3, { tab = 3 }, { Icon(Icons.Default.Settings, null) }, label = { Text(stringResource(R.string.tab_settings)) })
                    }
                },
            ) { padding ->
                val m = Modifier.padding(padding)
                when (tab) {
                    0 -> TodayScreen(
                        modifier = m, state = state, now = now, today = today, snackbar = snackbar, recorder = recorder,
                        onAdd = { preset -> nav.openEdit(null, preset) },
                        onOpen = { nav.openDetail(it) },
                        onEdit = { nav.openEdit(it) },
                        onReorder = { nav.openReorder() },
                        onPremium = { nav.openPremium() },
                        onCoach = { nav.openCoach() },
                        onBuddy = { nav.openBuddy() },
                    )
                    1 -> CalendarScreen(modifier = m, state = state, today = today, recorder = recorder)
                    2 -> RecordsScreen(modifier = m, state = state, today = today,
                        onStats = { nav.openStats() }, onCoach = { nav.openCoach() })
                    else -> SettingsScreen(modifier = m, state = state, onPremium = { nav.openPremium() })
                }
            }
        }

        Confetti(confetti)

        AnimatedVisibility(
            visible = cheer != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 96.dp),
        ) {
            val c = cheer
            if (c != null) {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { cheer = null },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    elevation = CardDefaults.cardElevation(6.dp),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (state.avatar != Avatar.NONE) AvatarView(state.avatar, c.mood, 64.dp)
                        else Text("🎉", style = MaterialTheme.typography.headlineMedium)
                        HSpace(12.dp)
                        Text(c.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
    }

    offerReminderFor?.let { id ->
        ReminderOfferDialog(
            habitName = state.habits.firstOrNull { it.id == id }?.name.orEmpty(),
            onDismiss = { offerReminderFor = null },
            onNeverAsk = {
                HabitRepository.update { it.copy(askReminderAfterAdd = false) }
                offerReminderFor = null
            },
            onAccept = { minutes ->
                HabitRepository.updateHabit(id) { it.copy(nudgeMinutes = minutes) }
                offerReminderFor = null
            },
        )
    }
}

@Composable
fun HSpace(w: androidx.compose.ui.unit.Dp) = androidx.compose.foundation.layout.Spacer(Modifier.width(w))

@Composable
fun VSpace(h: androidx.compose.ui.unit.Dp) = androidx.compose.foundation.layout.Spacer(Modifier.height(h))
