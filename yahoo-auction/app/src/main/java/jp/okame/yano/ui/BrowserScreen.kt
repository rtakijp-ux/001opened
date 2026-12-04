package jp.okame.yano.ui

import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import jp.okame.yano.AppViewModel
import jp.okame.yano.MainActivity
import jp.okame.yano.Screen

@Composable
fun BrowserScreen(vm: AppViewModel, activity: MainActivity) {
    var bannerClosed by rememberSaveable { mutableStateOf(false) }
    val savedCount = remember(vm.settingsTick, vm.screen) { vm.saved.all().size }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Bar("自動延長なし抽出", null) {
            if (vm.prefs.debugLog) IconButton(onClick = { vm.go(Screen.LOG) }) { Icon(Icons.AutoMirrored.Filled.List, "動作ログ") }
            IconButton(onClick = { vm.go(Screen.SAVED) }) { Icon(Icons.Filled.Star, "保存した検索") }
            IconButton(onClick = { vm.showGuide = true }) { Icon(Icons.Filled.Info, "使い方") }
            IconButton(onClick = { vm.go(Screen.SETTINGS) }) { Icon(Icons.Filled.Settings, "詳しい設定") }
        }
        if (savedCount > 0 && !bannerClosed && !vm.running) {
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("保存した検索が${savedCount}件あります", Modifier.weight(1f), fontSize = 14.sp)
                    TextButton(onClick = { vm.go(Screen.SAVED) }) { Text("新着を確認") }
                    TextButton(onClick = { bannerClosed = true }) { Text("閉じる") }
                }
            }
        }
        AndroidView(
            factory = { (activity.browser.parent as? ViewGroup)?.removeView(activity.browser); activity.browser },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        BottomPanel(vm, activity)
    }
}

@Composable
private fun BottomPanel(vm: AppViewModel, activity: MainActivity) {
    Surface(tonalElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            vm.message?.let { msg ->
                Text(msg, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                // 動作ログをオフにしていても、うまくいかなかったときは記録を見られるようにする
                if (!vm.running && vm.lastLog != null && !vm.prefs.debugLog) {
                    TextButton(onClick = { vm.go(Screen.LOG) }) { Text("原因を見る（動作ログ）") }
                }
            }
            val p = vm.progress
            if (vm.running && p != null) {
                Text(p.phase, fontWeight = FontWeight.Bold)
                if (p.total > 0) LinearProgressIndicator(progress = { p.done.toFloat() / p.total }, Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (p.phase.startsWith("自動延長")) "${p.done} / ${p.total}件　なし ${p.nashi}件" + (if (p.unknown > 0) "・確認できず ${p.unknown}件" else "")
                        else "${p.done}件 集めました",
                        Modifier.weight(1f), fontSize = 13.sp,
                    )
                    OutlinedButton(onClick = { vm.cancel() }) { Text("中止") }
                }
                if (vm.prefs.debugLog && vm.liveLog.isNotEmpty()) MonoLines(vm.liveLog)
            } else {
                Button(
                    onClick = {
                        if (!vm.pageLoaded) {
                            vm.message = "ページの読み込みが終わってから押してください"
                        } else {
                            val url = activity.browser.url ?: vm.pageUrl
                            activity.readDom { html -> vm.start(url, html) }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("自動延長なしを探す", fontSize = 17.sp) }
                Text(
                    "${vm.prefs.range.label}・${vm.prefs.estimate()}",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                if (vm.results.isNotEmpty()) {
                    Row {
                        TextButton(onClick = { vm.go(Screen.RESULTS) }) { Text("前回の結果を見る") }
                        Spacer(Modifier.weight(1f))
                        if (vm.prefs.debugLog && vm.lastLog != null) TextButton(onClick = { vm.go(Screen.LOG) }) { Text("動作ログ") }
                    }
                } else if (vm.prefs.debugLog && vm.lastLog != null) {
                    TextButton(onClick = { vm.go(Screen.LOG) }) { Text("動作ログを見る") }
                }
            }
        }
    }
}
