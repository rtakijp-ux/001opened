package jp.okame.yano.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.okame.yano.AppViewModel
import jp.okame.yano.data.SavedSearches
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** P4: 保存した検索。「新着を確認」で前回以降の「自動延長なし」だけを出す。 */
@Composable
fun SavedScreen(vm: AppViewModel) {
    var tick by remember { mutableIntStateOf(0) }
    val list = remember(tick, vm.settingsTick) { vm.saved.all() }
    val canSave = vm.pageUrl.contains("/search") || vm.pageUrl.contains("/category/")
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Bar("保存した検索", { vm.back() })
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("よく見る検索を保存しておくと、開いたときに新しく出た「自動延長なし」の商品だけを確認できます。自動で定期的に調べることはしません。", fontSize = 13.sp)
            OutlinedButton(
                enabled = canSave,
                onClick = {
                    vm.saved.add(SavedSearches.nameFor(vm.pageUrl, vm.pageTitle), vm.pageUrl)
                    tick++
                },
            ) { Text(if (canSave) "いま開いている検索を保存" else "検索結果の画面で保存できます") }
            if (vm.running) vm.progress?.let { p ->
                Text(p.phase + " ${p.done}/${p.total}", fontSize = 13.sp)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            vm.message?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        }
        LazyColumn(Modifier.weight(1f)) {
            items(list, key = { it.id }) { s ->
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, fontWeight = FontWeight.Bold)
                            Text(
                                if (s.lastChecked == 0L) "まだ確認していません"
                                else "前回 " + SimpleDateFormat("M/d HH:mm", Locale.JAPAN).format(Date(s.lastChecked)) + "・確認済み ${s.seen.size}件",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(enabled = !vm.running, onClick = { vm.checkSaved(s) }) { Text("新着を確認") }
                        IconButton(onClick = { vm.saved.remove(s.id); tick++ }) { Icon(Icons.Filled.Delete, "削除") }
                    }
                }
            }
        }
    }
}
