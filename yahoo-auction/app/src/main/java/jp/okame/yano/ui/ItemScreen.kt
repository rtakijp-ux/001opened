package jp.okame.yano.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import jp.okame.yano.AppViewModel
import jp.okame.yano.MainActivity
import jp.okame.yano.core.Judged
import jp.okame.yano.notify.EndAlarm
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 商品ページを開き、「☆ ウォッチ追加」でページ上のウォッチボタンを押す（共通コア yano-core.js を使う）。 */
@Composable
fun ItemScreen(vm: AppViewModel, j: Judged, activity: MainActivity) {
    var status by remember(j.item.id) { mutableStateOf("") }
    var loaded by remember(j.item.id) { mutableStateOf(false) }
    var busy by remember(j.item.id) { mutableStateOf(false) }
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val onWatch: (String, String, String) -> Unit = remember(j.item.id) {
        { result, detail, end ->
                activity.runOnUiThread {
                    busy = false
                    val endTime = j.endTime ?: end.toLongOrNull()
                    vm.lastLog?.event(System.currentTimeMillis(), "ウォッチ ${j.item.id}: $result / $detail / 終了日時${if (endTime != null) "○" else "×"}")
                    status = when (result) {
                        "added" -> "✓ 追加しました"
                        "already" -> "✓ すでにウォッチ済みです"
                        "notfound" -> "⚠ ウォッチのボタンが見つかりません。ページ上で直接押してください。"
                        else -> "⚠ 未確認です（マイオク → ウォッチリストで確認してください）"
                    }
                    if ((result == "added" || result == "already") && vm.prefs.notifyBeforeEnd && endTime != null) {
                        if (EndAlarm.schedule(activity, j.item.id, j.item.title, j.item.url, endTime)) {
                            status += "\n終了15分前（" + SimpleDateFormat("M/d HH:mm", Locale.JAPAN).format(Date(endTime - EndAlarm.LEAD_MS)) + "）にお知らせします"
                            if (Build.VERSION.SDK_INT >= 33) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    if (vm.prefs.debugLog) status += "\n[ログ] $detail"
                }
        }
    }
    val web = remember(j.item.id) {
        MainActivity.newWebView(activity).apply {
            addJavascriptInterface(WatchBridge(onWatch), "YanoBridge")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    loaded = true
                }
            }
        }
    }
    DisposableEffect(web) {
        web.loadUrl(j.item.url)
        onDispose { web.destroy() }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Bar(j.item.title, { vm.back() }) {
            IconButton(onClick = {
                runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(j.item.url))) }
            }) { Icon(Icons.Filled.Share, "ブラウザで開く") }
        }
        AndroidView(factory = { web }, modifier = Modifier.weight(1f).fillMaxWidth())
        Surface(tonalElevation = 3.dp) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        enabled = loaded && !busy,
                        onClick = {
                            busy = true
                            status = "ウォッチのボタンを探しています…"
                            web.evaluateJavascript(watchScript(activity, vm), null)
                        },
                    ) { Text("☆ ウォッチ追加") }
                    if (!loaded) Text("　読み込み中…", fontSize = 13.sp)
                }
                if (status.isNotEmpty()) Text(status, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun watchScript(activity: MainActivity, vm: AppViewModel): String {
    val core = activity.assets.open("yano-core.js").bufferedReader().use { it.readText() }
    val rules = JSONObject.quote(vm.prefs.rules().raw)
    return core + """
;(function () {
  var r = JSON.parse($rules);
  try {
    YanoCore.clickWatch(document, r, function (res) {
      var end = YanoCore.findEndTime(document.body.innerText || '', r, Date.now());
      YanoBridge.onWatch(res.status, res.detail, end == null ? '' : String(end));
    });
  } catch (e) { YanoBridge.onWatch('error', String(e), ''); }
})();
"""
}

/** WebView の JavaScript からウォッチ結果を受け取る口。 */
class WatchBridge(private val onResult: (String, String, String) -> Unit) {
    @JavascriptInterface
    fun onWatch(result: String, detail: String, end: String) = onResult(result, detail, end)
}
