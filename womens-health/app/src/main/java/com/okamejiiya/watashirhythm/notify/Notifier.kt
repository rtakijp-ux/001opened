package com.okamejiiya.watashirhythm.notify

import android.Manifest
import android.annotation.SuppressLint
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
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.okamejiiya.watashirhythm.MainActivity
import com.okamejiiya.watashirhythm.R
import com.okamejiiya.watashirhythm.data.Repository
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.CyclePredictor
import com.okamejiiya.watashirhythm.domain.Due
import com.okamejiiya.watashirhythm.domain.Mode
import com.okamejiiya.watashirhythm.domain.ReminderKind
import com.okamejiiya.watashirhythm.domain.Reminders
import com.okamejiiya.watashirhythm.domain.ageOn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Keeps exactly one alarm set: the next reminder (spec 3.6). Inexact alarms are used on purpose
 * (no exact-alarm permission); they may arrive a few minutes late.
 */
object Notifier {
    private const val CHANNEL = "reminders"
    private const val ACTION_FIRE = "com.okamejiiya.watashirhythm.REMINDER"
    const val ACTION_PILL_TAKEN = "com.okamejiiya.watashirhythm.PILL_TAKEN"
    private const val EXTRA_DAY = "day"
    private const val EXTRA_MINUTE = "minute"

    fun canPost(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun prediction(state: AppState, today: Long) =
        CyclePredictor.predict(state, today, ageOn(state.profile.birthYear, LocalDate.now().year))

    private fun alarmIntent(ctx: Context, due: Due?): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_FIRE)
        if (due != null) i.putExtra(EXTRA_DAY, due.day).putExtra(EXTRA_MINUTE, due.minute)
        return PendingIntent.getBroadcast(ctx, 1, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun reschedule(ctx: Context, state: AppState) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(alarmIntent(ctx, null))
        if (!state.profile.onboarded || !state.profile.reminders.enabled) return
        val now = LocalDateTime.now()
        val today = now.toLocalDate().toEpochDay()
        val due = Reminders.next(state, prediction(state, today), today, now.hour * 60 + now.minute).firstOrNull() ?: return
        val at = LocalDate.ofEpochDay(due.day).atTime(due.minute / 60, due.minute % 60)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(ctx, due))
    }

    internal fun fire(ctx: Context, day: Long, minute: Int) {
        val state = Repository.get(ctx).state.value
        val p = prediction(state, LocalDate.now().toEpochDay())
        Reminders.onDay(state, p, day)
            .filter { it.minute == minute && Reminders.stillNeeded(state, it) }
            .forEach { post(ctx, state, it) }
        reschedule(ctx, state)
    }

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, ctx.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    private fun text(ctx: Context, state: AppState, k: ReminderKind): String {
        if (state.profile.reminders.discreet) {
            return ctx.getString(
                when (k) {
                    ReminderKind.BBT -> R.string.notif_discreet_morning
                    ReminderKind.PILL, ReminderKind.PILL_LATE -> R.string.notif_discreet_time
                    ReminderKind.DAILY_LOG -> R.string.notif_discreet_log
                    else -> R.string.notif_discreet_plan
                },
            )
        }
        val mode = state.profile.mode
        return ctx.getString(
            when (k) {
                ReminderKind.PERIOD_SOON -> R.string.notif_period_soon
                ReminderKind.PERIOD_DAY -> R.string.notif_period_day
                ReminderKind.PMS -> R.string.notif_pms
                ReminderKind.FERTILE -> when (mode) {
                    Mode.TTC -> R.string.notif_fertile_ttc
                    Mode.AVOID -> R.string.notif_fertile_avoid
                    else -> R.string.notif_fertile
                }
                ReminderKind.BBT -> R.string.notif_bbt
                ReminderKind.PILL -> R.string.notif_pill
                ReminderKind.PILL_LATE -> R.string.notif_pill_late
                ReminderKind.PREG_TEST -> R.string.notif_preg_test
                ReminderKind.DAILY_LOG -> R.string.notif_daily
            },
        )
    }

    @SuppressLint("MissingPermission") // checked by canPost()
    private fun post(ctx: Context, state: AppState, due: Due) {
        if (!canPost(ctx)) return
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val title = ctx.getString(R.string.app_name)
        // What a locked screen shows, whatever the in-app setting.
        val hidden = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(ctx.getString(R.string.notif_discreet_log))
            .build()
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text(ctx, state, due.kind))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text(ctx, state, due.kind)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
        if (due.kind == ReminderKind.PILL || due.kind == ReminderKind.PILL_LATE) {
            val taken = PendingIntent.getBroadcast(
                ctx, 2, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_PILL_TAKEN).putExtra(EXTRA_DAY, due.day),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            b.addAction(0, ctx.getString(R.string.notif_pill_done), taken)
        }
        runCatching { NotificationManagerCompat.from(ctx).notify(notificationId(due.kind), b.build()) }
    }

    private fun notificationId(k: ReminderKind) = when (k) {
        ReminderKind.PILL_LATE -> 100 + ReminderKind.PILL.ordinal // replaces the first pill reminder
        else -> 100 + k.ordinal
    }

    internal suspend fun pillTaken(ctx: Context, day: Long) {
        val repo = Repository.get(ctx)
        repo.updateNow { s -> s.withLog(s.log(day).copy(pillTaken = true)) }
        NotificationManagerCompat.from(ctx).cancel(notificationId(ReminderKind.PILL))
        reschedule(ctx, repo.state.value)
    }

    internal fun dayOf(i: Intent) = i.getLongExtra(EXTRA_DAY, LocalDate.now().toEpochDay())
    internal fun minuteOf(i: Intent) = i.getIntExtra(EXTRA_MINUTE, -1)
    internal fun isFire(i: Intent) = i.action == ACTION_FIRE
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val ctx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when {
                    Notifier.isFire(intent) -> Notifier.fire(ctx, Notifier.dayOf(intent), Notifier.minuteOf(intent))
                    intent.action == Notifier.ACTION_PILL_TAKEN -> Notifier.pillTaken(ctx, Notifier.dayOf(intent))
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/** Alarms are cleared by a reboot or an update, and times move with the clock: set the next one again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val ctx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Notifier.reschedule(ctx, Repository.get(ctx).state.value)
            } finally {
                pending.finish()
            }
        }
    }
}
