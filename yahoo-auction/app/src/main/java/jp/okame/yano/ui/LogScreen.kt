package jp.okame.yano.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.okame.yano.AppViewModel
import jp.okame.yano.core.RunLog
import kotlinx.coroutines.delay

private val mono = FontFamily.Monospace

/**
 * デバッグ用の動作ログ画面（一時機能）。
 * 1 枚目「要約」に収集・判定・不明の内訳・打ち切り理由、2 枚目「詳細」に 1 行 1 件の記録を出す。
 */
@Composable
fun LogScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableIntStateOf(1) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(vm.running) {
        while (vm.running) {
            delay(1000)
            tick++
        }
        tick++
    }
    val log = vm.lastLog
    val savedText = remember(log) { if (log == null) vm.savedLogText() else null }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Bar("動作ログ（デバッグ用）", { vm.back() }) {
            val text = log?.asText() ?: savedText
            if (text != null) {
                TextButton(onClick = { copy(ctx, text) }) { Text("コピー") }
                TextButton(onClick = {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "動作ログを送る"))
                }) { Text("共有") }
            }
        }
        if (log == null) {
            Column(Modifier.padding(12.dp).verticalScroll(rememberScrollState())) {
                if (savedText == null) Text("まだログがありません。「自動延長なしを探す」を押すと記録されます。")
                else {
                    Text("前回（アプリを開き直す前）のログ", fontWeight = FontWeight.Bold)
                    Text(savedText, fontFamily = mono, fontSize = 10.sp, lineHeight = 12.sp)
                }
            }
            return@Column
        }
        TabRow(selectedTabIndex = tab) {
            Tab(tab == 0, { tab = 0 }, text = { Text("① 要約") })
            Tab(tab == 1, { tab = 1 }, text = { Text("② 詳細") })
        }
        @Suppress("UNUSED_VARIABLE") val refresh = tick
        if (tab == 0) Summary(log) else Detail(log, filter) { filter = it }
    }
}

@Composable
private fun Summary(log: RunLog) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        log.summary().forEach { s ->
            Column(
                Modifier.fillMaxWidth()
                    .background(if (s.warn) Color(0x33FF9800) else MaterialTheme.colorScheme.surfaceVariant)
                    .padding(6.dp),
            ) {
                Text((if (s.warn) "⚠ " else "■ ") + s.title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                s.lines.forEach { Text(it, fontFamily = mono, fontSize = 10.sp, lineHeight = 12.sp) }
            }
        }
        Text("この画面と「② 詳細」（不明のみ）をスクショして送ってください。", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Detail(log: RunLog, filter: Int, onFilter: (Int) -> Unit) {
    val all = log.detail()
    val lines = when (filter) {
        1 -> all.filter { it.kind == RunLog.Kind.FAIL || it.kind == RunLog.Kind.PAGE || it.kind == RunLog.Kind.EVENT }
        2 -> all.filter { it.kind == RunLog.Kind.PAGE || it.kind == RunLog.Kind.EVENT }
        else -> all
    }
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("すべて ${all.size}", "不明＋ページ", "ページと出来事").forEachIndexed { i, label ->
                FilterChip(filter == i, { onFilter(i) }, label = { Text(label) })
            }
        }
        Text(
            "P=一覧ページ / #=商品（HTTP・KB・時間・試行回数 → 判定[根拠]・理由・「本文の抜粋」）",
            Modifier.padding(horizontal = 8.dp), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            items(lines) { l ->
                val color = when (l.kind) {
                    RunLog.Kind.FAIL -> MaterialTheme.colorScheme.error
                    RunLog.Kind.PAGE -> MaterialTheme.colorScheme.secondary
                    RunLog.Kind.EVENT -> MaterialTheme.colorScheme.primary
                    RunLog.Kind.OK -> MaterialTheme.colorScheme.onSurface
                }
                Text(l.text, color = color, fontFamily = mono, fontSize = 10.sp, lineHeight = 12.sp)
            }
        }
    }
}

private fun copy(ctx: Context, text: String) {
    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("動作ログ", text))
    Toast.makeText(ctx, "コピーしました", Toast.LENGTH_SHORT).show()
}
