package com.okamejiiya.mdnote.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.okamejiiya.mdnote.md.Table

/** P4: edit a table as a grid — cells, rows, columns and column alignment. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TableEditorDialog(initial: Table, onSave: (Table) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var t by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("表の編集") },
                    navigationIcon = { TextButton(onClick = onDismiss) { Text("やめる") } },
                    actions = { TextButton(onClick = { onSave(t) }) { Text("決定", fontWeight = FontWeight.Bold) } },
                )
            },
        ) { pad ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .padding(horizontal = 12.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    "マスをタップして文字を入れます。1行目は見出しの行です。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Column(Modifier.horizontalScroll(rememberScrollState())) {
                    // Column controls: alignment and delete.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(40.dp))
                        for (c in 0 until t.columns) {
                            Row(Modifier.width(150.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton(onClick = {
                                    val next = Table.Align.entries[(t.aligns[c].ordinal + 1) % Table.Align.entries.size]
                                    t = t.withAlign(c, next)
                                }) {
                                    Text(
                                        when (t.aligns[c]) {
                                            Table.Align.NONE -> "揃え:なし"
                                            Table.Align.LEFT -> "揃え:左"
                                            Table.Align.CENTER -> "揃え:中央"
                                            Table.Align.RIGHT -> "揃え:右"
                                        },
                                    )
                                }
                                TextButton(onClick = { t = t.removeColumn(c) }, enabled = t.columns > 1) { Text("列×") }
                            }
                        }
                    }
                    t.rows.forEachIndexed { r, row ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { t = t.removeRow(r) }, enabled = r > 0 && t.rows.size > 2, modifier = Modifier.width(40.dp)) {
                                Text(if (r == 0) "" else "×")
                            }
                            for (c in 0 until t.columns) {
                                OutlinedTextField(
                                    value = row.getOrElse(c) { "" },
                                    onValueChange = { v -> t = t.withCell(r, c, v.replace("\n", " ")) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (r == 0) FontWeight.Bold else FontWeight.Normal),
                                    modifier = Modifier.width(150.dp).padding(2.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { t = t.addRow() }) { Text("＋ 行を足す") }
                    OutlinedButton(onClick = { t = t.addColumn() }) { Text("＋ 列を足す") }
                }
                Spacer(Modifier.height(24.dp))
                TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                    Text("この表を削除する", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
