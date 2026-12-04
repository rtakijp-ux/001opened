package com.okamejiiya.kotsukotsu.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.okamejiiya.kotsukotsu.BuildConfig
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.data.StateCodec
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.reminder.Reminders
import java.time.LocalDate

/** Settings split into "よく使う" (notifications, backup) and a folded "その他". */
@Composable
fun SettingsScreen(modifier: Modifier, state: AppState, onPremium: () -> Unit) {
    val context = LocalContext.current
    var notifyOk by remember { mutableStateOf(Reminders.canNotify(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { notifyOk = Reminders.canNotify(context) }
    val requestNotify = rememberNotificationRequest { notifyOk = it }
    var asked by rememberSaveable { mutableStateOf(false) }
    var others by rememberSaveable { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var hourMenu by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(HabitRepository.exportJson().toByteArray()) } ?: error("no stream")
        }.isSuccess
        Toast.makeText(context, if (ok) "書き出しました" else "書き出せませんでした", Toast.LENGTH_SHORT).show()
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
        if (text == null) {
            Toast.makeText(context, "ファイルを読めませんでした", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        // Validate before asking to replace.
        val check = runCatching { StateCodec.decode(text) }
        when {
            check.exceptionOrNull() is StateCodec.NotOurFileException ->
                Toast.makeText(context, "コツコツ習慣のバックアップではないため読み込めません", Toast.LENGTH_LONG).show()
            check.isFailure -> Toast.makeText(context, "ファイルが壊れているため読み込めません", Toast.LENGTH_LONG).show()
            else -> pendingImport = text
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("設定", style = MaterialTheme.typography.titleLarge)
        if (HabitRepository.recoveredFromBrokenFile) {
            SectionCard {
                Text(
                    "保存データが読めなかったため、空の状態で起動しました（元のファイルは state.broken.json として残しています）。バックアップがあれば読み込んでください。",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Text("よく使う", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        SectionCard {
            Text("通知", style = MaterialTheme.typography.titleMedium)
            Text(
                if (notifyOk) "許可されています。リマインダーはまだ達成していない日だけ届きます" else "許可されていません。リマインダーは届きません",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!notifyOk) {
                VSpace(6.dp)
                Button(onClick = {
                    if (!asked) { asked = true; requestNotify() } else {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    }
                }) { Text(if (!asked) "通知を許可する" else "通知の設定を開く") }
            }
        }
        SectionCard {
            Text("バックアップ", style = MaterialTheme.typography.titleMedium)
            Text(
                "習慣と記録をファイルに書き出せます。機種変更のときは、新しいスマホで「読み込む」を選んでください（今のデータと置き換わります）。",
                style = MaterialTheme.typography.bodyMedium,
            )
            VSpace(6.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exportLauncher.launch("kotsukotsu-backup-${LocalDate.now()}.json") }) { Text("書き出す") }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("読み込む") }
            }
        }

        TextButton(onClick = { others = !others }) {
            Icon(if (others) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
            HSpace(4.dp)
            Text("その他（プレミアム・1日の区切り・ウィジェットなど）")
        }
        if (others) {
            SectionCard {
                Text("⭐ プレミアム", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (state.hasPremium(BuildConfig.DEBUG)) "有効です。習慣を無制限に追加できます" else "習慣が無制限に。購入の復元もこちらから",
                    style = MaterialTheme.typography.bodyMedium,
                )
                VSpace(6.dp)
                OutlinedButton(onClick = onPremium) { Text("プレミアムを見る") }
            }
            SectionCard {
                Text("1日の区切り", style = MaterialTheme.typography.titleMedium)
                Text(
                    "夜ふかしの日に、深夜のチェックを前の日として記録できます。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                VSpace(6.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { hourMenu = true }) {
                        Text(if (state.dayStartHour == 0) "0時（ふつう）" else "${state.dayStartHour}時")
                    }
                    DropdownMenu(expanded = hourMenu, onDismissRequest = { hourMenu = false }) {
                        (0..5).forEach { hr ->
                            DropdownMenuItem(
                                text = { Text(if (hr == 0) "0時（ふつう）" else "${hr}時（${hr}時までは前の日）") },
                                onClick = {
                                    hourMenu = false
                                    HabitRepository.update { it.copy(dayStartHour = hr) }
                                },
                            )
                        }
                    }
                }
            }
            SectionCard {
                Text("ホーム画面ウィジェット", style = MaterialTheme.typography.titleMedium)
                Text(
                    "ホーム画面の何もないところを長押し →「ウィジェット」→「コツコツ習慣」を選んで置きます。今日の残りの習慣が並び、タップするだけで達成にできます。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            SectionCard {
                Text("このアプリについて", style = MaterialTheme.typography.titleMedium)
                Text("コツコツ習慣 バージョン ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）", style = MaterialTheme.typography.bodyMedium)
                Text("通信はせず、データはこの端末の中だけに保存します（購入の確認のみ Google Play を使います）。", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    pendingImport?.let { text ->
        ConfirmDialog(
            title = "今のデータと置き換えますか？",
            text = "読み込むと、いまの習慣と記録はすべてバックアップの内容に置き換わります。",
            confirm = "置き換える",
            onDismiss = { pendingImport = null },
            onConfirm = {
                pendingImport = null
                val ok = runCatching { HabitRepository.importJson(text) }.isSuccess
                Toast.makeText(context, if (ok) "読み込みました" else "読み込めませんでした", Toast.LENGTH_SHORT).show()
            },
        )
    }
}
