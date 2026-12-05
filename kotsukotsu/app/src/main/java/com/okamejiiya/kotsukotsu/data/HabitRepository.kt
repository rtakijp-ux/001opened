package com.okamejiiya.kotsukotsu.data

import android.content.Context
import android.util.Log
import com.okamejiiya.kotsukotsu.BuildConfig
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.Avatar
import com.okamejiiya.kotsukotsu.domain.Gift
import com.okamejiiya.kotsukotsu.domain.GrowthRules
import com.okamejiiya.kotsukotsu.domain.Habit
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.domain.HabitOps
import com.okamejiiya.kotsukotsu.reminder.Reminders
import com.okamejiiya.kotsukotsu.widget.TodayWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDateTime

/** Single source of truth shared by the screens, reminders and the widget. Stored in filesDir/state.json. */
object HabitRepository {
    private const val TAG = "HabitRepository"
    private lateinit var appContext: Context
    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    /** True when state.json could not be read and was moved aside (shown once in Settings). */
    var recoveredFromBrokenFile = false
        private set

    fun init(context: Context) {
        synchronized(lock) {
            if (::appContext.isInitialized) return
            appContext = context.applicationContext
            _state.value = load()
        }
    }

    private val file: File get() = File(appContext.filesDir, "state.json")

    private fun load(): AppState {
        val f = file
        if (!f.exists()) return AppState()
        return try {
            StateCodec.decode(f.readText())
        } catch (e: Exception) {
            Log.w(TAG, "state.json unreadable, moved aside", e)
            f.renameTo(File(appContext.filesDir, "state.broken.json"))
            recoveredFromBrokenFile = true
            AppState()
        }
    }

    private fun save(s: AppState) {
        val tmp = File(appContext.filesDir, "state.json.tmp")
        tmp.writeText(StateCodec.encode(s))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    /** Applies [change], saves, and refreshes reminders and the widget when anything changed. */
    fun update(change: (AppState) -> AppState) {
        val before: AppState
        val after: AppState
        synchronized(lock) {
            before = _state.value
            after = change(before)
            if (after == before) return
            _state.value = after
            save(after)
        }
        scope.launch {
            runCatching { Reminders.rescheduleAll(appContext, after) }.onFailure { Log.w(TAG, "reschedule", it) }
            runCatching { TodayWidget.refresh(appContext) }.onFailure { Log.w(TAG, "widget", it) }
        }
    }

    fun today(): Long = HabitMath.logicalDay(LocalDateTime.now(), _state.value.dayStartHour)

    fun habit(id: Long): Habit? = _state.value.habits.firstOrNull { it.id == id }

    fun updateHabit(id: Long, change: (Habit) -> Habit) = update { s ->
        s.copy(habits = s.habits.map { if (it.id == id) change(it) else it })
    }

    /** Adds a habit if the free limit allows it. Returns false when Premium is needed. */
    fun addHabit(h: Habit): Boolean {
        var added = false
        update { s ->
            if (!s.canAddHabit(BuildConfig.DEBUG)) s else {
                added = true
                val id = (s.habits.maxOfOrNull { it.id } ?: 0L) + 1
                s.copy(habits = s.habits + h.copy(id = id))
            }
        }
        return added
    }

    fun newestHabitId(): Long? = _state.value.habits.maxOfOrNull { it.id }

    fun deleteHabit(id: Long) {
        Reminders.cancel(appContext, id)
        update { s -> s.copy(habits = s.habits.filterNot { it.id == id }) }
    }

    /** Minutes after midnight now, stored with each check for time-of-day statistics and coaching. */
    fun nowMinutes(): Int = LocalDateTime.now().let { it.hour * 60 + it.minute }

    fun tapToday(id: Long) = updateHabit(id) { HabitOps.tap(it, today(), nowMinutes()) }

    fun move(from: Int, to: Int) = update { s -> s.copy(habits = HabitOps.move(s.habits, from, to)) }

    /** Brings buddy growth up to today (gifts for reached goals, regression for idle days). */
    fun settleGrowth(): GrowthRules.Settled? {
        var result: GrowthRules.Settled? = null
        update { s -> GrowthRules.settle(s, today()).also { result = it }.let { s.copy(growth = it.growth) } }
        return result
    }

    /** Gives a gift to a buddy. Returns null when the gift is not in the inventory. */
    fun feed(avatar: Avatar, gift: Gift): GrowthRules.Fed? {
        var result: GrowthRules.Fed? = null
        update { s -> GrowthRules.feed(s.growth, avatar, gift)?.also { result = it }?.let { s.copy(growth = it.growth) } ?: s }
        return result
    }

    fun setPremium(purchased: Boolean) = update { it.copy(premium = purchased) }

    /** Backup export: habits and settings only (purchases stay with Google Play). */
    fun exportJson(): String = StateCodec.encode(_state.value, forBackup = true)

    /** Backup import replaces all habits. Throws for files from other apps or broken files. */
    fun importJson(text: String) {
        val imported = StateCodec.decode(text)
        update { s ->
            s.copy(
                habits = imported.habits, dayStartHour = imported.dayStartHour,
                praiseOn = imported.praiseOn, confettiOn = imported.confettiOn, praiseStyle = imported.praiseStyle,
                avatar = imported.avatar, theme = imported.theme, darkMode = imported.darkMode,
                streakShield = imported.streakShield, coachGoal = imported.coachGoal, growth = imported.growth,
            )
        }
    }
}
