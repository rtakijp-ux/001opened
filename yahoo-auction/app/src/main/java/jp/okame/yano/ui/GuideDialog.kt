package jp.okame.yano.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import jp.okame.yano.AppViewModel

private val steps = listOf(
    "① ヤフオクにログイン" to "画面上のヤフオクで、いつものようにログインします。ウォッチ追加に使います（探すだけならログインなしでも動きます）。",
    "② 探したい物を検索" to "キーワードやカテゴリで検索して、検索結果の一覧を出します。",
    "③ 「自動延長なしを探す」を押す" to "一覧の商品を1件ずつ確認して、自動延長が「なし」の商品だけを並べます。商品をタップすると開き、「☆ ウォッチ追加」で登録できます。",
)

/** 初回だけの 3 ステップ案内（スキップ可・以後は出さない）。 */
@Composable
fun GuideDialog(vm: AppViewModel) {
    var i by remember { mutableIntStateOf(0) }
    fun close() {
        vm.prefs.guideDone = true
        vm.showGuide = false
    }
    AlertDialog(
        onDismissRequest = { close() },
        title = { Text("使い方（${i + 1}/3）") },
        text = {
            Column {
                Text(steps[i].first, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(steps[i].second)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (i < 2) i++ else close() }) { Text(if (i < 2) "次へ" else "はじめる") }
        },
        dismissButton = { TextButton(onClick = { close() }) { Text("スキップ") } },
    )
}
