package com.okamejiiya.mdnote.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.okamejiiya.mdnote.data.Format

/** CreateDocument with the MIME type chosen at launch time: input = (file name, mime). */
class CreateDocumentFor : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = input.second
            putExtra(Intent.EXTRA_TITLE, input.first)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = if (resultCode == Activity.RESULT_OK) intent?.data else null
}

/**
 * 書き出し・共有 (8章): "共有する" suggests PDF or Word; "形式を選んで保存" lists all formats.
 */
@Composable
fun ExportDialog(
    onShare: (Format) -> Unit,
    onSave: (Format) -> Unit,
    onPrint: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showAll by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("書き出し・共有") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("相手に送る", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Button(onClick = { onShare(Format.PDF) }, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("PDFで送る")
                        Text("見てもらうだけのとき（おすすめ）", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { onShare(Format.WORD) }, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Wordで送る")
                        Text("相手が直したり書き足したりするとき", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                TextButton(onClick = { showAll = !showAll }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (showAll) "▲ 形式を選ぶ欄を閉じる" else "▼ 形式を選んで保存・共有する")
                }
                if (showAll) {
                    for (f in Format.entries) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(f.label, fontWeight = FontWeight.Bold)
                            Text(f.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (f == Format.GDOCS) {
                                    TextButton(onClick = { onShare(f) }) { Text("Googleドキュメントで開く") }
                                } else {
                                    TextButton(onClick = { onSave(f) }) { Text("保存") }
                                    TextButton(onClick = { onShare(f) }) { Text("共有") }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    TextButton(onClick = onPrint, modifier = Modifier.fillMaxWidth()) {
                        Text("印刷画面からPDFにする（数式・図もそのまま）")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
}
