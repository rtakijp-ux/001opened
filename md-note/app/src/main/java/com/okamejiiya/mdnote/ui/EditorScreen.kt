package com.okamejiiya.mdnote.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.mdnote.Ask
import com.okamejiiya.mdnote.MainViewModel
import com.okamejiiya.mdnote.Mode
import com.okamejiiya.mdnote.TreeReason
import com.okamejiiya.mdnote.data.Exporter
import com.okamejiiya.mdnote.data.Format
import com.okamejiiya.mdnote.md.Decor
import com.okamejiiya.mdnote.md.Export
import com.okamejiiya.mdnote.md.Table
import com.okamejiiya.mdnote.md.TextCodec
import com.okamejiiya.mdnote.md.TextOps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun mdColors(dark: Boolean): MdColors {
    val cs = MaterialTheme.colorScheme
    return remember(dark, cs) {
        MdColors(
            text = cs.onSurface,
            dim = if (dark) Color(0xFF8A9099) else Color(0xFF9AA0A6),
            link = if (dark) Color(0xFF8AB4F8) else Color(0xFF1565C0),
            codeBg = if (dark) Color(0xFF26292D) else Color(0xFFF1F2F4),
            heading = if (dark) Color(0xFF9CC3EC) else Color(0xFF2F5D8A),
            marker = if (dark) Color(0xFFE0C08E) else Color(0xFF9A6B1F),
            quote = if (dark) Color(0xFFB0B6BD) else Color(0xFF5F6368),
            match = if (dark) Color(0x665C4B00) else Color(0x66FFE082),
            currentMatch = if (dark) Color(0xCCB38600) else Color(0xCCFFB300),
            math = if (dark) Color(0xFFCE93D8) else Color(0xFF6A1B9A),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = isDark(vm.settings.theme)
    val colors = mdColors(dark)
    val listState = rememberLazyListState()
    val syntaxScroll = rememberScrollState()
    var syntaxLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val snack = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var menu by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    var pendingTreeReason by remember { mutableStateOf(TreeReason.AUTOSAVE) }
    var pendingExport by remember { mutableStateOf<Format?>(null) }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen) {
        when {
            vm.searchOpen -> vm.closeSearch()
            vm.focusedBlock >= 0 -> { vm.clearFocus(); focusManager.clearFocus() }
            else -> vm.requestClose()
        }
    }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snack.showSnackbar(it)
            vm.message = null
        }
    }

    // ---------- launchers ----------
    val saveAs = rememberLauncherForActivityResult(CreateDocumentFor()) { u -> if (u != null) vm.savedAs(u) }
    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { t ->
        if (t != null) vm.folderGranted(t, pendingTreeReason) else if (pendingTreeReason == TreeReason.AUTOSAVE) vm.skipAutosaveForFile()
    }
    fun askTree(reason: TreeReason) {
        pendingTreeReason = reason
        vm.ask = Ask.Tree(reason)
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { src ->
        val tree = vm.folderTree
        if (src != null && tree != null) {
            scope.launch {
                try {
                    val path = withContext(Dispatchers.IO) { vm.store.importImage(tree, src) }
                    vm.tool("image_insert") { t, s, _ -> TextOps.insertBlock(t, s, "![]($path)", 2) }
                    vm.toast("画像を images フォルダにコピーして入れました")
                } catch (e: Exception) {
                    vm.toast("画像を入れられませんでした: ${e.message ?: ""}")
                }
            }
        }
    }
    fun insertImage() {
        when {
            vm.uri == null -> vm.toast("画像を入れるには、先に「名前を付けて保存」でファイルにしてください")
            !vm.hasFolderAccess -> askTree(TreeReason.INSERT_IMAGE)
            else -> pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    fun imageBytes(src: String): ByteArray? = Images.bytes(ctx, vm.store, vm.folderTree, src, vm.settings.netImages)
    fun imageData(src: String): String? = Images.dataUri(ctx, vm.store, vm.folderTree, src, vm.settings.netImages)

    fun buildExport(f: Format, then: (ByteArray) -> Unit) {
        val md = vm.doc
        val title = Exporter.baseName(vm.fileName)
        val st = vm.settings.effectiveStyle
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { Exporter.bytes(ctx, md, title, st, f, ::imageData, ::imageBytes) }
                then(bytes)
            } catch (e: Exception) {
                vm.toast("書き出せませんでした: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }
    val exportSave = rememberLauncherForActivityResult(CreateDocumentFor()) { u ->
        val f = pendingExport
        if (u != null && f != null) {
            buildExport(f) { bytes ->
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { vm.store.write(u, bytes) }
                        vm.toast("${f.label}で保存しました")
                    } catch (_: Exception) {
                        vm.toast("保存できませんでした")
                    }
                }
            }
        }
    }
    fun share(f: Format) {
        exportOpen = false
        buildExport(f) { bytes ->
            val file = Exporter.cacheFile(ctx, Exporter.fileName(vm.fileName, f), bytes)
            if (f == Format.GDOCS) {
                if (!Exporter.openInGoogleDocs(ctx, file)) vm.toast("Googleドキュメントまたはドライブのアプリが見つかりません。Wordで共有してドライブに保存すると開けます。")
            } else {
                Exporter.share(ctx, file, f.mime)
            }
        }
    }
    fun printPdf() {
        exportOpen = false
        val md = vm.doc
        val title = Exporter.baseName(vm.fileName)
        val st = vm.settings.effectiveStyle
        scope.launch {
            val html = withContext(Dispatchers.IO) {
                Export.html(md, title, st, Vendor.head(ctx, false, true), imageSrc = { imageData(it) ?: it }, forPrint = true)
            }
            (ctx as? Activity)?.let { Exporter.print(it, html, title) }
        }
    }

    // ---------- scroll requests (preview) ----------
    LaunchedEffect(vm.scrollRequest, vm.mode) {
        val r = vm.scrollRequest ?: return@LaunchedEffect
        if (vm.mode == Mode.PREVIEW) {
            listState.animateScrollToItem(r.coerceIn(0, vm.blocks.size))
            vm.scrollRequest = null
        }
    }

    val imeVisible = WindowInsets.isImeVisible
    val editing = !vm.readOnly && (if (vm.mode == Mode.PREVIEW) vm.focusedBlock >= 0 else imeVisible)

    // ---------- current heading for the outline (P5) ----------
    val headings = remember(vm.blocks) { vm.headings() }
    val currentHeading by remember(headings) {
        derivedStateOf {
            if (vm.mode == Mode.PREVIEW) {
                val first = listState.firstVisibleItemIndex
                headings.lastOrNull { it.first <= first }?.first
            } else {
                val l = syntaxLayout
                val off = if (l == null) 0 else l.getOffsetForPosition(androidx.compose.ui.geometry.Offset(0f, syntaxScroll.value.toFloat() + 10f))
                headings.lastOrNull { it.second.start <= off }?.first
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                Text("見出し一覧", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
                HorizontalDivider()
                if (headings.isEmpty()) {
                    Text("見出しがありません。行の先頭に「# 」を付けると見出しになります。", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
                }
                LazyColumn {
                    itemsIndexed(headings) { _, (idx, b) ->
                        val isCur = idx == currentHeading
                        Text(
                            Decor.plain(vm.doc.substring(b.contentStart, b.contentEnd)).ifEmpty { "（空の見出し）" },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isCur) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent)
                                .clickable {
                                    vm.jumpToBlock(idx)
                                    scope.launch { drawer.close() }
                                }
                                .padding(start = (16 + (b.level - 1) * 14).dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                        )
                    }
                }
            }
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            topBar = {
                TopAppBar(
                    navigationIcon = { IconButton(onClick = { vm.requestClose() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "閉じる") } },
                    title = {
                        Column {
                            Text(
                                (if (vm.dirty) "● " else "") + vm.fileName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (vm.codec.charset != "UTF-8") {
                                Text(vm.codec.charset, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { vm.searchOpen = true }) { Icon(Icons.Default.Search, "検索・置換") }
                        IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.AutoMirrored.Filled.List, "見出し一覧") }
                        if (vm.uri != null) {
                            TextButton(onClick = { vm.save() }, enabled = vm.dirty) { Text("保存") }
                        } else {
                            TextButton(onClick = { saveAs.launch(Exporter.baseName(vm.fileName) + ".md" to "text/markdown") }) { Text("保存") }
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "メニュー") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("名前を付けて保存…") }, onClick = {
                                    menu = false
                                    saveAs.launch(Exporter.baseName(vm.fileName) + ".md" to "text/markdown")
                                })
                                DropdownMenuItem(text = { Text("書き出し・共有（PDF・Wordなど）") }, onClick = { menu = false; exportOpen = true })
                                DropdownMenuItem(text = { Text("本文をテキストで送る") }, onClick = {
                                    menu = false
                                    Exporter.shareText(ctx, vm.doc, Exporter.baseName(vm.fileName))
                                })
                                DropdownMenuItem(text = { Text(if (vm.readOnly) "✏️ 編集できるようにする" else "🔒 読むだけにする") }, onClick = {
                                    menu = false
                                    vm.readOnly = !vm.readOnly
                                    vm.clearFocus()
                                    focusManager.clearFocus()
                                })
                                DropdownMenuItem(text = { Text("表示の設定") }, onClick = { menu = false; vm.screen = com.okamejiiya.mdnote.Screen.SETTINGS })
                                if (vm.uri != null) {
                                    DropdownMenuItem(text = { Text("ファイル情報") }, onClick = {
                                        menu = false
                                        vm.toast("文字コード: ${TextCodec.label(vm.codec)}" + if (vm.hasFolderAccess) " ・ 自動保存コピーあり" else "")
                                    })
                                }
                            }
                        }
                    },
                )
            },
            bottomBar = {
                Column(Modifier.navigationBarsPadding().imePadding()) {
                    if (editing) {
                        FormatToolbar(vm, onImage = { insertImage() }, onDone = {
                            vm.clearFocus()
                            focusManager.clearFocus()
                            keyboard?.hide()
                        })
                    } else {
                        StatusBar(vm)
                    }
                }
            },
        ) { pad ->
            Column(Modifier.fillMaxSize().padding(pad)) {
                ModeBar(vm, onSwitch = {
                    focusManager.clearFocus()
                    vm.switchMode(it)
                })
                if (vm.searchOpen) SearchBar(vm)
                Box(Modifier.weight(1f)) {
                    when (vm.mode) {
                        Mode.PREVIEW -> PreviewEditor(vm, listState, colors, onAskFolder = { askTree(it) }, modifier = Modifier.fillMaxSize())
                        Mode.SYNTAX -> SyntaxEditor(vm, syntaxScroll, colors, onLayout = { syntaxLayout = it })
                    }
                }
            }
        }
    }

    // ---------- dialogs ----------
    if (exportOpen) {
        ExportDialog(
            onShare = { share(it) },
            onSave = { f ->
                exportOpen = false
                pendingExport = f
                exportSave.launch(Exporter.fileName(vm.fileName, f) to f.mime)
            },
            onPrint = { printPdf() },
            onDismiss = { exportOpen = false },
        )
    }

    vm.tableEditIndex?.let { idx ->
        val b = vm.blocks.getOrNull(idx)
        if (b == null) {
            vm.tableEditIndex = null
        } else {
            TableEditorDialog(
                initial = Table.parse(vm.doc.substring(b.start, b.end)),
                onSave = { t -> vm.replaceTable(idx, t); vm.tableEditIndex = null },
                onDelete = { vm.deleteBlock(idx); vm.tableEditIndex = null },
                onDismiss = { vm.tableEditIndex = null },
            )
        }
    }

    when (val a = vm.ask) {
        is Ask.Restore -> AlertDialog(
            onDismissRequest = { vm.ask = null },
            title = { Text("自動保存のコピーがあります") },
            text = { Text("前回保存しないまま閉じた内容が「${vm.store.copyName(vm.fileName)}」に残っています。どちらで開きますか？") },
            confirmButton = { TextButton(onClick = { vm.ask = null; vm.restoreCopy(a.copy) }) { Text("コピーの内容で開く") } },
            dismissButton = { TextButton(onClick = { vm.ask = null }) { Text("元のファイルのまま") } },
        )
        is Ask.Tree -> TreeDialog(a.reason, onAllow = {
            vm.ask = null
            pendingTreeReason = a.reason
            treeLauncher.launch(vm.initialFolder())
        }, onDeny = {
            vm.ask = null
            if (a.reason == TreeReason.AUTOSAVE) vm.skipAutosaveForFile()
        })
        is Ask.Encoding -> AlertDialog(
            onDismissRequest = { vm.ask = null },
            title = { Text("${vm.codec.charset} では保存できない文字があります") },
            text = { Text("「${a.chars}」は元の文字コード（${vm.codec.charset}）で表せません。UTF-8 に変えて保存しますか？") },
            confirmButton = { TextButton(onClick = { vm.ask = null; vm.save(forceUtf8 = true) }) { Text("UTF-8で保存") } },
            dismissButton = { TextButton(onClick = { vm.ask = null }) { Text("やめる") } },
        )
        Ask.CloseUnsaved -> AlertDialog(
            onDismissRequest = { vm.ask = null },
            title = { Text("変更を保存しますか？") },
            text = {
                Text(
                    if (vm.hasFolderAccess && vm.settings.autosave) "保存しなくても、変更は自動保存のコピー（${vm.store.copyName(vm.fileName)}）に残ります。"
                    else "保存しないと、今回の変更は失われます。",
                )
            },
            confirmButton = { TextButton(onClick = { vm.ask = null; vm.save { vm.closeEditor() } }) { Text("保存して閉じる") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { vm.ask = null }) { Text("キャンセル") }
                    TextButton(onClick = { vm.ask = null; vm.closeEditor() }) { Text("保存しない") }
                }
            },
        )
        Ask.CloseNew -> AlertDialog(
            onDismissRequest = { vm.ask = null },
            title = { Text("この文書はまだファイルになっていません") },
            text = { Text("下書きに残しておくと、ホームの「下書きの続きを書く」から再開できます。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.ask = null
                    saveAs.launch(Exporter.baseName(vm.fileName) + ".md" to "text/markdown")
                }) { Text("名前を付けて保存") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { vm.ask = null; vm.closeEditor(discardDraft = true) }) { Text("破棄") }
                    TextButton(onClick = { vm.ask = null; vm.closeEditor() }) { Text("下書きに残す") }
                }
            },
        )
        else -> {}
    }
}

@Composable
private fun TreeDialog(reason: TreeReason, onAllow: () -> Unit, onDeny: () -> Unit) {
    val (title, body, deny) = when (reason) {
        TreeReason.AUTOSAVE -> Triple(
            "元のファイルを守るため、同じ場所に控えを作ります（おすすめ）",
            "書いている途中の内容を、同じフォルダの「〇〇_自動保存.md」に自動で残します。元のファイルは「保存」を押したときだけ上書きされます。\n\n次の画面で、このファイルが入っているフォルダを選んで「このフォルダを使用」を押してください。\n\n許可しなくても、手動の「保存」はそのまま使えます。",
            "今回は自動保存しない",
        )
        TreeReason.IMAGES -> Triple(
            "画像を表示するためにフォルダを許可してください",
            "文書の中の画像は、ファイルと同じフォルダ（またはその中のフォルダ）にあります。次の画面で、このファイルが入っているフォルダを選んで「このフォルダを使用」を押してください。",
            "やめる",
        )
        TreeReason.INSERT_IMAGE -> Triple(
            "画像を入れるためにフォルダを許可してください",
            "選んだ写真は、このファイルと同じフォルダの「images」フォルダにコピーされ、文書にはその場所が書き込まれます。次の画面で、このファイルが入っているフォルダを選んでください。",
            "やめる",
        )
    }
    AlertDialog(
        onDismissRequest = onDeny,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onAllow) { Text("フォルダを選ぶ") } },
        dismissButton = { TextButton(onClick = onDeny) { Text(deny) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeBar(vm: MainViewModel, onSwitch: (Mode) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
            SegmentedButton(
                selected = vm.mode == Mode.PREVIEW,
                onClick = { onSwitch(Mode.PREVIEW) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                label = { Text("閲覧") },
            )
            SegmentedButton(
                selected = vm.mode == Mode.SYNTAX,
                onClick = { onSwitch(Mode.SYNTAX) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                label = { Text("構文") },
            )
        }
        Spacer(Modifier.width(8.dp))
        TextButton(onClick = {
            vm.readOnly = !vm.readOnly
            vm.clearFocus()
        }) {
            Text(if (vm.readOnly) "🔒 読むだけ" else "✏️ 編集できます", fontSize = 13.sp)
        }
    }
}

@Composable
private fun StatusBar(vm: MainViewModel) {
    Surface(tonalElevation = 1.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text(
                "文字数 ${TextOps.countChars(vm.doc)}（空白除く）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            if (vm.mode == Mode.PREVIEW && !vm.readOnly) {
                Text("文字をタップすると編集できます", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** P1: 検索・置換 bar (both modes). */
@Composable
private fun SearchBar(vm: MainViewModel) {
    var replaceOpen by remember { mutableStateOf(false) }
    Surface(tonalElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = vm.query,
                    onValueChange = { vm.updateQuery(it) },
                    placeholder = { Text("検索") },
                    singleLine = true,
                    isError = vm.searchError,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.findNext() }),
                    modifier = Modifier.weight(1f),
                    supportingText = {
                        Text(
                            when {
                                vm.searchError -> "正規表現の書き方が正しくありません"
                                vm.query.isEmpty() -> ""
                                vm.matches.isEmpty() -> "見つかりません"
                                else -> "${vm.current + 1} / ${vm.matches.size} 件"
                            },
                        )
                    },
                )
                IconButton(onClick = { vm.findPrev() }) { Icon(Icons.Default.KeyboardArrowUp, "前へ") }
                IconButton(onClick = { vm.findNext() }) { Icon(Icons.Default.KeyboardArrowDown, "次へ") }
                IconButton(onClick = { vm.closeSearch() }) { Icon(Icons.Default.Close, "検索を閉じる") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = vm.searchOptions.caseSensitive,
                    onClick = { vm.setOptions(vm.searchOptions.copy(caseSensitive = !vm.searchOptions.caseSensitive)) },
                    label = { Text("Aa 大文字小文字") },
                )
                Spacer(Modifier.width(6.dp))
                FilterChip(
                    selected = vm.searchOptions.regex,
                    onClick = { vm.setOptions(vm.searchOptions.copy(regex = !vm.searchOptions.regex)) },
                    label = { Text(".* 正規表現") },
                )
                Spacer(Modifier.weight(1f))
                if (!vm.readOnly) TextButton(onClick = { replaceOpen = !replaceOpen }) { Text(if (replaceOpen) "置換を閉じる" else "置換…") }
            }
            if (replaceOpen && !vm.readOnly) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = vm.replacement,
                        onValueChange = { vm.replacement = it },
                        placeholder = { Text("置き換える文字") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.replaceCurrent() }, enabled = vm.current >= 0) { Text("置換") }
                    TextButton(onClick = { vm.replaceAll() }, enabled = vm.matches.isNotEmpty()) { Text("すべて") }
                }
                if (vm.searchOptions.regex) {
                    Text("置き換える文字では $1 $2 … で( )の中身を使えます", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
