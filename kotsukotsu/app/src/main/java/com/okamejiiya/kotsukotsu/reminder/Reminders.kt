package com.okamejiiya.kotsukotsu.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.okamejiiya.kotsukotsu.MainActivity
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.Habit
import com.okamejiiya.kotsukotsu.domain.HabitMath
import com.okamejiiya.kotsukotsu.domain.HabitMath.NotifyKind
import com.okamejiiya.kotsukotsu.domain.HabitOps
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Two kinds of notifications, each on its own channel so they can be tuned in the system settings:
 * - "time to do it" (DO): any number of times per habit
 * - "did you forget?" (NUDGE): one time per habit, only when the day's goal is not done
 * Each habit has one pending alarm for its next event. AlarmManager.setAndAllowWhileIdle is used (no exact-alarm
 * permission), so notifications may arrive a few minutes late. Alarms are re-registered after every change,
 * on boot, after app updates and on time / time-zone changes.
 */
object Reminders {
    const val CHANNEL_DO = "do_time"
    const val CHANNEL_NUDGE = "reminders"
    const val ACTION_FIRE = "com.okamejiiya.kotsukotsu.FIRE"
    const val ACTION_DONE = "com.okamejiiya.kotsukotsu.DONE"
    const val ACTION_SNOOZE = "com.okamejiiya.kotsukotsu.SNOOZE"
    const val ACTION_SNOOZE_FIRE = "com.okamejiiya.kotsukotsu.SNOOZE_FIRE"
    const val EXTRA_ID = "habitId"
    const val EXTRA_KIND = "kind"
    const val SNOOZE_MINUTES = 10

    fun requestCode(id: Long): Int = (id xor (id ushr 32)).toInt()
    private fun snoozeCode(id: Long): Int = requestCode(id) xor 0x5A5A0000

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val doCh = NotificationChannel(CHANNEL_DO, context.getString(R.string.channel_do), NotificationManager.IMPORTANCE_HIGH)
        doCh.description = context.getString(R.string.channel_do_desc)
        val nudge = NotificationChannel(CHANNEL_NUDGE, context.getString(R.string.channel_nudge), NotificationManager.IMPORTANCE_DEFAULT)
        nudge.description = context.getString(R.string.channel_nudge_desc)
        nm.createNotificationChannels(listOf(doCh, nudge))
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }

    private fun fireIntent(context: Context, id: Long, kind: NotifyKind?): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_ID, id)
        if (kind != null) i.putExtra(EXTRA_KIND, kind.name)
        return PendingIntent.getBroadcast(context, requestCode(id), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun schedule(context: Context, h: Habit, dayStartHour: Int) {
        val am = context.getSystemService(AlarmManager::class.java)
        val next = HabitMath.nextEvent(h, LocalDateTime.now(), dayStartHour)
        if (next == null) {
            am.cancel(fireIntent(context, h.id, null))
            return
        }
        val millis = next.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, fireIntent(context, h.id, next.kind))
    }

    fun snooze(context: Context, id: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val i = Intent(context, ReminderReceiver::class.java).setAction(ACTION_SNOOZE_FIRE).putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_KIND, NotifyKind.DO.name)
        val pi = PendingIntent.getBroadcast(context, snoozeCode(id), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L, pi)
    }

    fun cancel(context: Context, id: Long) {
        context.getSystemService(AlarmManager::class.java).cancel(fireIntent(context, id, null))
        context.getSystemService(NotificationManager::class.java).cancel(requestCode(id))
    }

    fun rescheduleAll(context: Context, state: AppState) {
        for (h in state.habits) schedule(context, h, state.dayStartHour)
    }

    fun show(context: Context, h: Habit, kind: NotifyKind) {
        if (!canNotify(context)) return
        val code = requestCode(h.id)
        val open = PendingIntent.getActivity(
            context, code,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun action(a: String, extraCode: Int) = PendingIntent.getBroadcast(
            context, code xor extraCode,
            Intent(context, ReminderReceiver::class.java).setAction(a).putExtra(EXTRA_ID, h.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val doneLabel = when (h.goal.type) {
            GoalType.COUNT -> context.getString(R.string.action_plus_one)
            GoalType.AMOUNT -> context.getString(R.string.action_fill)
            else -> context.getString(R.string.action_done)
        }
        val text = when (kind) {
            NotifyKind.DO -> context.getString(R.string.notif_do_text)
            NotifyKind.NUDGE -> context.getString(R.string.notif_nudge_text)
        }
        val n = NotificationCompat.Builder(context, if (kind == NotifyKind.DO) CHANNEL_DO else CHANNEL_NUDGE)
            .setSmallIcon(R.drawable.ic_stat_habit)
            .setContentTitle("${h.emoji} ${h.name}")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(0, doneLabel, action(ACTION_DONE, 0x0100))
            .addAction(0, context.getString(R.string.action_snooze, SNOOZE_MINUTES), action(ACTION_SNOOZE, 0x0200))
            .build()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        context.getSystemService(NotificationManager::class.java).notify(code, n)
    }
}

/** Fires notifications and handles the notification buttons without opening the app. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        HabitRepository.init(context)
        val id = intent.getLongExtra(Reminders.EXTRA_ID, -1L)
        val state = HabitRepository.state.value
        val habit = state.habits.firstOrNull { it.id == id } ?: return
        val nm = context.getSystemService(android.app.NotificationManager::class.java)
        when (intent.action) {
            Reminders.ACTION_FIRE, Reminders.ACTION_SNOOZE_FIRE -> {
                val kind = runCatching { NotifyKind.valueOf(intent.getStringExtra(Reminders.EXTRA_KIND) ?: "") }.getOrDefault(NotifyKind.NUDGE)
                if (HabitMath.shouldNotify(habit, LocalDateTime.now(), state.dayStartHour)) Reminders.show(context, habit, kind)
                if (intent.action == Reminders.ACTION_FIRE) Reminders.schedule(context, habit, state.dayStartHour)
            }
            Reminders.ACTION_DONE -> {
                val today = HabitRepository.today()
                val now = HabitRepository.nowMinutes()
                HabitRepository.updateHabit(id) { h ->
                    if (h.goal.type == GoalType.COUNT) HabitOps.add(h, today, 1, now) else HabitOps.complete(h, today, now)
                }
                nm.cancel(Reminders.requestCode(id))
            }
            Reminders.ACTION_SNOOZE -> {
                Reminders.snooze(context, id)
                nm.cancel(Reminders.requestCode(id))
            }
        }
    }
}

/** Re-registers notifications after boot, app updates and clock / time-zone changes. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        HabitRepository.init(context)
        Reminders.rescheduleAll(context, HabitRepository.state.value)
    }
}
