package jp.okame.yano.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.okame.yano.AppViewModel
import jp.okame.yano.Screen
import jp.okame.yano.core.Judged
import jp.okame.yano.core.Verdict
import jp.okame.yano.data.SavedSearches
import jp.okame.yano.data.Sort
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 判定できなかった理由を、専門用語でない言い方にまとめる。 */
fun friendlyReason(reason: String?): String = when {
    reason == null -> "確認できませんでした。"
    reason.startsWith("Yahooのアクセス制限") ->
        "Yahoo!から一時的にアクセスを制限されたため、途中で止めました。数時間あけてから、調べる範囲を小さくして試してください。"
    reason.startsWith("HTTP") || reason.startsWith("通信失敗") || reason.startsWith("打ち切り") ->
        "混み合っていて確認できませんでした。少し時間をおいて「もう一度確認」を押してください。"
    reason.contains("ログイン") -> "ヤフオクのログインが切れているようです。最初の画面でログインしてから「もう一度確認」を押してください。"
    reason == "終了済み" -> "すでに終了したオークションです。"
    else -> "ページの形が変わって読み取れませんでした。続くときは動作ログ（詳しい設定）をオンにして送ってください。"
}

@Composable
fun ResultScreen(vm: AppViewModel) {
    var tick by remember { mutableStateOf(0) }
    val info = vm.runInfo
    val list = remember(vm.results, tick, vm.settingsTick) { vm.visibleResults() }
    val unknown = vm.results.filter { it.verdict == Verdict.UNKNOWN }
    val nashiAll = vm.results.count { it.verdict == Verdict.NASHI }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Bar(if (info?.saved != null) "「${info.saved.name}」の新着" else "自動延長なし ${list.size}件", { vm.back() }) {
            if (vm.prefs.debugLog) IconButton(onClick = { vm.go(Screen.LOG) }) { Icon(Icons.AutoMirrored.Filled.List, "動作ログ") }
            if (info?.saved == null) IconButton(onClick = {
                vm.saved.add(SavedSearches.nameFor(vm.pageUrl, vm.pageTitle), vm.pageUrl)
                vm.message = "この検索を保存しました（★から新着を確認できます）"
                vm.touchSettings()
            }) { Icon(Icons.Filled.Star, "この検索を保存") }
        }
        if (vm.running) vm.progress?.let { p ->
            Column(Modifier.padding(horizontal = 12.dp)) {
                Text(p.phase + " ${p.done}/${p.total}", fontSize = 13.sp)
                if (p.total > 0) LinearProgressIndicator(progress = { p.done.toFloat() / p.total }, Modifier.fillMaxWidth())
                if (vm.prefs.debugLog) MonoLines(vm.liveLog)
            }
        }
        vm.message?.let { Text(it, Modifier.padding(horizontal = 12.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary) }
        Text(
            buildString {
                append("${vm.results.size}件を確認")
                info?.total?.let { append("（検索結果は全%,d件）".format(it)) }
                if (info?.saved != null) append("・自動延長なし ${nashiAll}件のうち新着 ${list.size}件")
                if (nashiAll != list.size && info?.saved == null) append("・絞り込みで${nashiAll - list.size}件を非表示")
            },
            Modifier.padding(horizontal = 12.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Sort.entries.forEach { s ->
                FilterChip(selected = vm.prefs.sort == s, onClick = { vm.prefs.sort = s; tick++ }, label = { Text(s.label) })
            }
            FilterChip(selected = vm.prefs.buyNowOnly, onClick = { vm.prefs.buyNowOnly = !vm.prefs.buyNowOnly; tick++ }, label = { Text("即決ありのみ") })
            if (vm.prefs.withinHours > 0) {
                FilterChip(selected = true, onClick = { vm.prefs.withinHours = 0; tick++ }, label = { Text("残り${vm.prefs.withinHours}時間以内 ✕") })
            }
        }
        LazyColumn(Modifier.weight(1f)) {
            if (list.isEmpty()) item {
                Text(
                    if (info?.saved != null) "新しい「自動延長なし」の商品はありませんでした。" else "自動延長なしの商品は見つかりませんでした。",
                    Modifier.padding(16.dp),
                )
            }
            items(list, key = { it.item.id }) { j -> ResultRow(j) { vm.openItem(j) } }
            if (unknown.isNotEmpty()) item { UnknownCard(vm, unknown) }
        }
    }
}

@Composable
private fun ResultRow(j: Judged, onClick: () -> Unit) {
    val it = j.item
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp)) {
        NetImage(it.image, Modifier.size(84.dp).clip(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(it.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
            Text(
                it.priceText.ifEmpty { "価格不明" } + if (it.buyNow) "　即決あり" else "",
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 15.sp,
            )
            val end = j.endTime?.let { e -> "終了 " + SimpleDateFormat("M/d HH:mm", Locale.JAPAN).format(Date(e)) }
            Text(
                listOfNotNull("入札 ${it.bids}", it.timeLeft.takeIf { s -> s.isNotEmpty() }?.let { s -> "残り $s" }, end).joinToString("　"),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider()
}

@Composable
private fun UnknownCard(vm: AppViewModel, unknown: List<Judged>) {
    var open by remember { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth().padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("？ 確認できなかった商品 ${unknown.size}件", fontWeight = FontWeight.Bold)
            unknown.groupBy { friendlyReason(it.reason) }.forEach { (msg, l) -> Text("・$msg（${l.size}件）", fontSize = 13.sp) }
            if (vm.prefs.showReasons) {
                Text(
                    "内訳: " + unknown.groupingBy { it.reason ?: "?" }.eachCount().entries.sortedByDescending { it.value }.joinToString("、") { "${it.key} ${it.value}件" },
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { vm.recheckUnknown() }, enabled = !vm.running) { Text("もう一度確認") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { open = !open }) { Text(if (open) "閉じる" else "商品を見る") }
            }
            if (open) unknown.forEach { j -> ResultRow(j) { vm.openItem(j) } }
        }
    }
}
