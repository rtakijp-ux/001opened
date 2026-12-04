package jp.okame.yano.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.okame.yano.AppViewModel
import jp.okame.yano.Screen
import jp.okame.yano.core.Rules
import jp.okame.yano.data.Range

@Composable
private fun Heading(text: String) {
    Text(text, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun SwitchRow(title: String, sub: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (sub != null) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(value, onChange)
    }
}

/** 詳しい設定（慣れた人向け）。かんたん表示はメイン画面のボタン 1 つだけ。 */
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val p = vm.prefs
    var tick by remember { mutableIntStateOf(0) }
    fun changed() {
        tick++
        vm.touchSettings()
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Bar("詳しい設定", { vm.back() })
        @Suppress("UNUSED_VARIABLE") val refresh = tick
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Heading("調べる範囲")
            Range.entries.forEach { r ->
                Row(Modifier.fillMaxWidth().clickable { p.range = r; changed() }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(p.range == r, { p.range = r; changed() })
                    Text(r.label + "（${p.estimate(r)}）")
                }
            }

            Heading("調べ方")
            var conc by remember { mutableFloatStateOf(p.concurrency.toFloat()) }
            Text("同時に調べる数: ${conc.toInt()}件（多いほど速いが、混み合いやすい）", fontSize = 14.sp)
            Slider(conc, { conc = it }, valueRange = 1f..6f, steps = 4, onValueChangeFinished = { p.concurrency = conc.toInt(); changed() })
            var interval by remember { mutableFloatStateOf(p.intervalMs.toFloat()) }
            Text("1件ごとの間隔: ${interval.toInt()}ミリ秒（長いほどアクセス制限にかかりにくい）", fontSize = 14.sp)
            Slider(interval, { interval = (it / 50).toInt() * 50f }, valueRange = 100f..2000f, onValueChangeFinished = { p.intervalMs = interval.toInt(); changed() })
            var days by remember { mutableFloatStateOf(p.cacheDays.toFloat()) }
            Text("判定結果を覚えておく日数: ${days.toInt()}日（覚えている商品は調べ直さない・いま${vm.cacheSize()}件）", fontSize = 14.sp)
            Slider(days, { days = it }, valueRange = 1f..14f, steps = 12, onValueChangeFinished = { p.cacheDays = days.toInt(); changed() })
            OutlinedButton(onClick = { vm.clearCache(); changed() }) { Text("覚えた結果を消す") }

            Heading("結果の表示")
            Text("残り時間で絞り込み", fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(0 to "しない", 1 to "1時間", 6 to "6時間", 24 to "24時間", 72 to "3日").forEach { (h, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(p.withinHours == h, { p.withinHours = h; changed() })
                        Text(label, fontSize = 13.sp)
                    }
                }
            }
            SwitchRow("確認できなかった理由の内訳を出す", "HTTP 403 などの専門的な内訳を結果画面に表示", p.showReasons) { p.showReasons = it; changed() }
            SwitchRow("終了15分前にお知らせ", "ウォッチ追加した商品の終了前に通知（端末内の予定だけ）", p.notifyBeforeEnd) { p.notifyBeforeEnd = it; changed() }

            Heading("原因調べ（一時機能）")
            SwitchRow(
                "動作ログを表示する",
                "収集したページ数・件数、各商品の取得結果（HTTP）・判定根拠、再試行、打ち切り理由を画面に出します。スクショしてClaudeに送ってください。",
                p.debugLog,
            ) { p.debugLog = it; changed() }
            if (p.debugLog) TextButton(onClick = { vm.go(Screen.LOG) }) { Text("前回の動作ログを見る") }

            Heading("上級者向け")
            TextButton(onClick = { vm.go(Screen.RULES) }) {
                Text("ページ構造の設定（セレクタ・判定パターン）" + if (p.customRules != null) "　※書き換え中" else "")
            }
            TextButton(onClick = { p.guideDone = false; vm.showGuide = true }) { Text("使い方をもう一度見る") }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(
                "大量の取得は Yahoo! の利用規約やアクセス制限に触れるおそれがあります。個人利用の範囲で、常識的な件数・頻度でお使いください。",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** P7: ページ構造が変わったとき、コードを書き換えずにセレクタ・判定パターンを直す画面。 */
@Composable
fun RulesScreen(vm: AppViewModel) {
    val p = vm.prefs
    var text by remember { mutableStateOf(p.customRules ?: p.defaultRulesJson()) }
    var note by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Bar("ページ構造の設定", { vm.back() })
        Column(Modifier.padding(12.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "ヤフオクのページの作りが変わって探せなくなったときに直す場所です。分からなければ触らないでください。動作ログを送ってもらえれば、直す内容をお伝えできます。",
                fontSize = 12.sp,
            )
            OutlinedTextField(
                text, { text = it },
                modifier = Modifier.fillMaxWidth().weight(1f),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
            )
            note?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    note = try {
                        val r = Rules.parse(text)
                        p.customRules = text
                        vm.touchSettings()
                        "保存しました（ルール ${r.version}）"
                    } catch (e: IllegalArgumentException) {
                        "保存できません: ${e.message}"
                    }
                }) { Text("保存") }
                OutlinedButton(onClick = {
                    p.customRules = null
                    text = p.defaultRulesJson()
                    vm.touchSettings()
                    note = "既定に戻しました"
                }) { Text("既定に戻す") }
            }
        }
    }
}
