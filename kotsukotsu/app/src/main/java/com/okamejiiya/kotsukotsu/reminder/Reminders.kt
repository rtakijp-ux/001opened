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
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Reminders use AlarmManager.setAndAllowWhileIdle (no exact-alarm permission), so they may arrive a few minutes late.
 * They are re-registered after every change, on boot, after app updates and on time/time-zone changes.
 */
object Reminders {
    const val CHANNEL_ID = "reminders"
    const val ACTION_REMIND = "com.okamejiiya.kotsukotsu.REMIND"
    const val ACTION_DONE = "com.okamejiiya.kotsukotsu.DONE"
    const val EXTRA_ID = "habitId"

    fun requestCode(id: Long): Int = (id xor (id ushr 32)).toInt()

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL_ID, "習慣のリマインダー", NotificationManager.IMPORTANCE_DEFAULT)
        ch.description = "まだ達成していない習慣を、指定した時刻にお知らせします"
        nm.createNotificationChannel(ch)
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }

    private fun remindIntent(context: Context, id: Long): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND).putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            context, requestCode(id), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun schedule(context: Context, h: Habit, dayStartHour: Int) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = remindIntent(context, h.id)
        val next = HabitMath.nextReminder(h, LocalDateTime.now(), dayStartHour)
        if (next == null) {
            am.cancel(pi)
            return
        }
        val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
    }

    fun cancel(context: Context, id: Long) {
        context.getSystemService(AlarmManager::class.java).cancel(remindIntent(context, id))
        context.getSystemService(NotificationManager::class.java).cancel(requestCode(id))
    }

    fun rescheduleAll(context: Context, state: AppState) {
        for (h in state.habits) schedule(context, h, state.dayStartHour)
    }

    fun showReminder(context: Context, h: Habit) {
        if (!canNotify(context)) return
        val open = PendingIntent.getActivity(
            context, requestCode(h.id),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val done = PendingIntent.getBroadcast(
            context, requestCode(h.id),
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_DONE).putExtra(EXTRA_ID, h.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val actionLabel = when (h.goal.type) {
            GoalType.COUNT -> "1回やった"
            GoalType.AMOUNT -> "目標まで達成"
            else -> "達成した"
        }
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_habit)
            .setContentTitle("${h.emoji} ${h.name}")
            .setContentText("今日はまだ記録がありません。コツコツいきましょう")
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, actionLabel, done)
            .build()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        context.getSystemService(NotificationManager::class.java).notify(requestCode(h.id), n)
    }
}

/** Fires at reminder time, and handles the notification's "達成した" button without opening the app. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        HabitRepository.init(context)
        val id = intent.getLongExtra(Reminders.EXTRA_ID, -1L)
        val state = HabitRepository.state.value
        val habit = state.habits.firstOrNull { it.id == id } ?: return
        when (intent.action) {
            Reminders.ACTION_REMIND -> {
                if (HabitMath.shouldNotify(habit, LocalDateTime.now(), state.dayStartHour)) {
                    Reminders.showReminder(context, habit)
                }
                Reminders.schedule(context, habit, state.dayStartHour)
            }
            Reminders.ACTION_DONE -> {
                val today = HabitRepository.today()
                HabitRepository.updateHabit(id) { h ->
                    when (h.goal.type) {
                        GoalType.COUNT -> com.okamejiiya.kotsukotsu.domain.HabitOps.setValue(h, today, HabitMath.value(h, today) + 1)
                        else -> com.okamejiiya.kotsukotsu.domain.HabitOps.setValue(h, today, maxOf(h.goal.dailyTarget, HabitMath.value(h, today)))
                    }
                }
                context.getSystemService(android.app.NotificationManager::class.java).cancel(Reminders.requestCode(id))
            }
        }
    }
}

/** Re-registers reminders after boot, app updates and clock / time-zone changes. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        HabitRepository.init(context)
        Reminders.rescheduleAll(context, HabitRepository.state.value)
    }
}
