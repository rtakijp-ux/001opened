package jp.okame.yano.notify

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
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import jp.okame.yano.MainActivity
import jp.okame.yano.R
import org.json.JSONObject

/** P6: ウォッチした「自動延長なし」商品の終了 15 分前に知らせる（端末内の予定だけ。通信はしない）。 */
object EndAlarm {
    const val LEAD_MS = 15 * 60_000L
    private const val CHANNEL = "ending"

    private fun prefs(c: Context) = c.getSharedPreferences("yano_alarms", Context.MODE_PRIVATE)

    fun schedule(c: Context, id: String, title: String, url: String, endTime: Long): Boolean {
        val at = endTime - LEAD_MS
        if (at <= System.currentTimeMillis()) return false
        prefs(c).edit().putString(id, JSONObject().put("t", title).put("u", url).put("e", endTime).toString()).apply()
        set(c, id, title, url, at)
        return true
    }

    private fun set(c: Context, id: String, title: String, url: String, at: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        // 正確なアラームの権限は求めず、省電力中でも数分以内に鳴る方式を使う。
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(c, id, title, url))
    }

    private fun pending(c: Context, id: String, title: String, url: String): PendingIntent {
        val i = Intent(c, EndAlarmReceiver::class.java).putExtra("id", id).putExtra("title", title).putExtra("url", url)
        return PendingIntent.getBroadcast(c, id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** 端末の再起動後に予定を戻す。 */
    fun restore(c: Context) {
        val now = System.currentTimeMillis()
        val e = prefs(c).edit()
        for ((id, v) in prefs(c).all) {
            val o = runCatching { JSONObject(v as String) }.getOrNull() ?: continue
            val at = o.getLong("e") - LEAD_MS
            if (at <= now) e.remove(id) else set(c, id, o.getString("t"), o.getString("u"), at)
        }
        e.apply()
    }

    @SuppressLint("MissingPermission") // 直前で POST_NOTIFICATIONS を確認している
    fun notify(c: Context, id: String, title: String, url: String) {
        prefs(c).edit().remove(id).apply()
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "終了間近のお知らせ", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            c, id.hashCode(),
            Intent(c, MainActivity::class.java).setData(Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("まもなく終了（自動延長なし）")
            .setContentText(title)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(c).notify(id.hashCode(), n)
    }
}

class EndAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> EndAlarm.restore(context)
            else -> EndAlarm.notify(
                context,
                intent.getStringExtra("id") ?: return,
                intent.getStringExtra("title").orEmpty(),
                intent.getStringExtra("url") ?: return,
            )
        }
    }
}
