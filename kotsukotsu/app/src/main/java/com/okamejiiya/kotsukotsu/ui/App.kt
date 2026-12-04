package com.okamejiiya.kotsukotsu.ui

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.okamejiiya.kotsukotsu.billing.BillingManager
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.reminder.Reminders
import kotlinx.coroutines.delay
import java.time.LocalDateTime

/** Simple string-based navigation stack, saved across configuration changes. */
private sealed interface Route {
    data object Tabs : Route
    data class Edit(val id: Long?, val preset: String) : Route
    data class Detail(val id: Long) : Route
    data object Premium : Route
    data object Reorder : Route

    fun encode(): String = when (this) {
        Tabs -> "tabs"
        is Edit -> "edit:${id ?: ""}:$preset"
        is Detail -> "detail:$id"
        Premium -> "premium"
        Reorder -> "reorder"
    }

    companion object {
        fun decode(s: String): Route = when {
            s.startsWith("edit:") -> {
                val rest = s.removePrefix("edit:")
                val idPart = rest.substringBefore(":")
                Edit(idPart.toLongOrNull(), rest.substringAfter(":", ""))
            }
            s.startsWith("detail:") -> Detail(s.removePrefix("detail:").toLong())
            s == "premium" -> Premium
            s == "reorder" -> Reorder
            else -> Tabs
        }
    }
}

class Nav(private val get: () -> List<String>, private val set: (List<String>) -> Unit) {
    fun openEdit(id: Long?, preset: String = "") = push(Route.Edit(id, preset).encode())
    fun openDetail(id: Long) = push(Route.Detail(id).encode())
    fun openPremium() = push(Route.Premium.encode())
    fun openReorder() = push(Route.Reorder.encode())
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

@Composable
fun KotsuRoot(billing: BillingManager) {
    val state by HabitRepository.state.collectAsStateWithLifecycle()
    var stackText by rememberSaveable { mutableStateOf("tabs") }
    val stack = stackText.split("\n")
    val nav = remember { Nav({ stackText.split("\n") }, { stackText = it.joinToString("\n") }) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }

    // Keep "today" fresh: every 30 seconds and whenever the app comes back to the front (P2 day boundary too).
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = LocalDateTime.now()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { now = LocalDateTime.now() }
    val today = HabitMath.logicalDay(now, state.dayStartHour)

    // P1: offer a reminder once after adding a habit with the easy form.
    var offerReminderFor by rememberSaveable { mutableStateOf<Long?>(null) }

    val route = Route.decode(stack.last())
    BackHandler(enabled = stack.size > 1) { nav.back() }

    when (route) {
        is Route.Edit -> EditHabitScreen(
            habitId = route.id,
            preset = route.preset,
            state = state,
            onClose = { nav.back() },
            onDeleted = { nav.backToTabs() },
            onAdded = { id, hasReminder ->
                nav.back()
                if (!hasReminder && state.askReminderAfterAdd) offerReminderFor = id
            },
            onNeedPremium = { nav.back(); nav.openPremium() },
        )
        is Route.Detail -> DetailScreen(
            habitId = route.id,
            state = state,
            today = today,
            onBack = { nav.back() },
            onEdit = { nav.openEdit(route.id) },
        )
        Route.Premium -> PremiumScreen(state = state, billing = billing, onBack = { nav.back() })
        Route.Reorder -> ReorderScreen(state = state, onBack = { nav.back() })
        Route.Tabs -> Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0, onClick = { tab = 0 },
                        icon = { Icon(Icons.Default.Home, contentDescription = null) }, label = { Text("今日") },
                    )
                    NavigationBarItem(
                        selected = tab == 1, onClick = { tab = 1 },
                        icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) }, label = { Text("記録") },
                    )
                    NavigationBarItem(
                        selected = tab == 2, onClick = { tab = 2 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) }, label = { Text("設定") },
                    )
                }
            },
        ) { padding ->
            val m = Modifier.padding(padding)
            when (tab) {
                0 -> TodayScreen(
                    modifier = m, state = state, now = now, today = today, snackbar = snackbar,
                    onAdd = { preset -> nav.openEdit(null, preset) },
                    onOpen = { nav.openDetail(it) },
                    onEdit = { nav.openEdit(it) },
                    onReorder = { nav.openReorder() },
                    onPremium = { nav.openPremium() },
                )
                1 -> RecordsScreen(modifier = m, state = state, today = today)
                else -> SettingsScreen(modifier = m, state = state, onPremium = { nav.openPremium() })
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
                HabitRepository.updateHabit(id) { it.copy(reminderMinutes = minutes) }
                offerReminderFor = null
            },
        )
    }
}
