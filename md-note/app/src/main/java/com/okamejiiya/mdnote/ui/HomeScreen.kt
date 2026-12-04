package com.okamejiiya.mdnote.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.okamejiiya.mdnote.Ask
import com.okamejiiya.mdnote.MainViewModel
import com.okamejiiya.mdnote.Screen
import com.okamejiiya.mdnote.data.AllowedFolder
import com.okamejiiya.mdnote.data.RecentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MainViewModel) {
    val snack = remember { SnackbarHostState() }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) vm.open(u) }
    val addFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { t -> if (t != null) vm.addFolder(t) }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            if (vm.screen == Screen.HOME) {
                snack.showSnackbar(it)
                vm.message = null
            }
        }
    }
    LaunchedEffect(Unit) { vm.refreshFolders() }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = { Text("Markdownノート") },
                actions = { IconButton(onClick = { vm.screen = Screen.SETTINGS }) { Icon(Icons.Default.Settings, "設定") } },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Button(onClick = { vm.newDocument() }, modifier = Modifier.weight(1f)) { Text("新規作成") }
                    FilledTonalButton(
                        onClick = { open.launch(arrayOf("text/markdown", "text/x-markdown", "text/plain", "application/octet-stream")) },
                        modifier = Modifier.weight(1f),
                    ) { Text("ファイルを開く") }
                }
            }
            if (vm.hasDraft) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Column(Modifier.padding(16.dp)) {
                            Text("書きかけの下書きがあります", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { vm.continueDraft() }) { Text("下書きの続きを書く") }
                        }
                    }
                }
            }
            val pinned = vm.recent.filter { it.pinned }
            val others = vm.recent.filter { !it.pinned }
            if (vm.settings.homeFolders && pinned.isNotEmpty()) {
                item { SectionTitle("ピン留め") }
                items(pinned, key = { "p" + it.uri }) { RecentRow(vm, it) }
            }
            item { SectionTitle("最近使ったファイル") }
            if (others.isEmpty()) {
                item {
                    Text(
                        "まだありません。「新規作成」で書き始めるか、「ファイルを開く」でスマホの中の .md ファイルを選んでください。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(others, key = { "r" + it.uri }) { RecentRow(vm, it) }
            if (vm.settings.homeFolders) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("フォルダ")
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { addFolder.launch(null) }) { Text("＋ フォルダを追加") }
                    }
                }
                if (vm.folders.isEmpty()) {
                    item {
                        Text(
                            "よく使うフォルダを追加すると、その中の .md ファイルがここに並びます。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(vm.folders, key = { "f" + it.tree }) { FolderCard(vm, it) }
            }
            item {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { vm.openSample() }, modifier = Modifier.fillMaxWidth()) { Text("📖 使い方サンプルを開く") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (!vm.settings.firstRunDone) FirstRunDialog(vm)
    if (vm.ask == Ask.NewOverDraft) {
        AlertDialog(
            onDismissRequest = { vm.ask = null },
            title = { Text("下書きがあります") },
            text = { Text("新しく書き始めると、今の下書きは消えます。") },
            confirmButton = { TextButton(onClick = { vm.ask = null; vm.newDocument(force = true) }) { Text("消して新規作成") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { vm.ask = null }) { Text("キャンセル") }
                    TextButton(onClick = { vm.ask = null; vm.continueDraft() }) { Text("下書きを開く") }
                }
            },
        )
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(t, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp))
}

private val dateFmt = SimpleDateFormat("M/d HH:mm", Locale.JAPAN)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentRow(vm: MainViewModel, f: RecentFile) {
    var menu by remember { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth().combinedClickable(onClick = { vm.open(Uri.parse(f.uri)) }, onLongClick = { menu = true }),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (f.pinned) Icon(Icons.Default.Star, "ピン留め中", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(end = 8.dp))
            Column(Modifier.weight(1f)) {
                Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                Text(dateFmt.format(Date(f.time)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column {
                TextButton(onClick = { menu = true }) { Text("…") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (vm.settings.homeFolders) {
                        DropdownMenuItem(text = { Text(if (f.pinned) "ピン留めを外す" else "ピン留めする") }, onClick = { menu = false; vm.togglePin(f.uri) })
                    }
                    DropdownMenuItem(text = { Text("一覧から外す") }, onClick = { menu = false; vm.forgetRecent(f.uri) })
                }
            }
        }
    }
}

/** P7: the .md files of an allowed folder. */
@Composable
private fun FolderCard(vm: MainViewModel, f: AllowedFolder) {
    var expanded by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val files by produceState(emptyList<Pair<String, Uri>>(), f.tree, expanded) {
        value = if (!expanded) emptyList() else withContext(Dispatchers.IO) {
            vm.store.mdFiles(f.tree).map { (it.name ?: "?") to it.uri }
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.weight(1f)) {
                    Text((if (expanded) "▼ " else "▶ ") + "📁 " + f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                }
                Column {
                    TextButton(onClick = { menu = true }) { Text("…") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("このフォルダを一覧から外す") }, onClick = { menu = false; vm.forgetFolder(f.tree) })
                    }
                }
            }
            if (expanded) {
                if (files.isEmpty()) {
                    Text("（.md ファイルはありません）", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                }
                files.forEach { (name, uri) ->
                    TextButton(onClick = { vm.open(uri, persist = false) }, modifier = Modifier.fillMaxWidth()) {
                        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

/** 8章: one question decides the start mode; the sample is offered right away. */
@Composable
private fun FirstRunDialog(vm: MainViewModel) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("ようこそ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("どちらの使い方に近いですか？（あとで設定から変えられます）")
                Button(onClick = { vm.updateSettings(vm.settings.copy(firstRunDone = true, startMode = 0)) }, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("メモとして使う")
                        Text("整った見た目のまま書きます（閲覧モード）", style = MaterialTheme.typography.labelSmall)
                    }
                }
                OutlinedButton(onClick = { vm.updateSettings(vm.settings.copy(firstRunDone = true, startMode = 1)) }, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("マークダウンを書き慣れている")
                        Text("記号をそのまま見て書きます（構文モード）", style = MaterialTheme.typography.labelSmall)
                    }
                }
                TextButton(onClick = {
                    vm.updateSettings(vm.settings.copy(firstRunDone = true))
                    vm.openSample()
                }, modifier = Modifier.fillMaxWidth()) { Text("📖 まず使い方サンプルを見る") }
            }
        },
        confirmButton = {},
    )
}
