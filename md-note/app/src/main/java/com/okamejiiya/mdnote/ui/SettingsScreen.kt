package com.okamejiiya.mdnote.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.mdnote.MainViewModel
import com.okamejiiya.mdnote.data.AppSettings
import com.okamejiiya.mdnote.md.DocStyle
import com.okamejiiya.mdnote.md.HeadingStyle
import com.okamejiiya.mdnote.md.Preset

/** 表示の設定 (P0): the simple part first, "細かく調整する" folded below. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler { onBack() }
    val s = vm.settings
    fun set(n: AppSettings) = vm.updateSettings(n)
    fun setStyle(st: DocStyle) = set(s.copy(style = st, preset = "CUSTOM"))
    var advanced by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("表示の設定") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "戻る") } },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Title("おまかせ設定")
            Text("見た目をまとめて切り替えます。テーマや自動保存はそのままです。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Preset.entries.forEach { p -> PresetCard(p, selected = s.preset == p.name) { set(s.copy(style = p.style(), preset = p.name)) } }
            }
            if (s.preset == "CUSTOM") {
                Text("いまは「細かく調整」した設定です", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }

            Title("文字の大きさ")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("小", fontSize = 13.sp)
                Slider(
                    value = s.textScale,
                    onValueChange = { set(s.copy(textScale = (Math.round(it * 20) / 20f))) },
                    valueRange = 0.8f..1.6f,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Text("大", fontSize = 20.sp)
            }
            Text(
                "このくらいの大きさで表示されます",
                fontSize = (s.effectiveStyle.bodySize).sp,
                fontFamily = Fonts.family(LocalContext.current, s.style.bodyFont),
            )

            Title("テーマ")
            Segments(listOf("端末に合わせる", "ライト", "ダーク"), s.theme) { set(s.copy(theme = it)) }

            Title("開いたときのモード")
            Segments(listOf("閲覧モード", "構文モード"), s.startMode) { set(s.copy(startMode = it)) }
            Text("閲覧＝整った見た目のまま書く ／ 構文＝記号をそのまま見て書く", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SwitchRow("自動保存", "書いている途中の内容を「〇〇_自動保存.md」に残します。元のファイルは「保存」を押したときだけ上書きします。", s.autosave) {
                set(s.copy(autosave = it))
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            TextButton(onClick = { advanced = !advanced }, modifier = Modifier.fillMaxWidth()) {
                Text(if (advanced) "▲ 細かい設定を閉じる" else "▼ 細かく調整する（フォント・見出し・機能）")
            }
            if (advanced) Advanced(vm, s, ::set, ::setStyle)
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun Title(t: String) {
    Text(t, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Segments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        labels.forEachIndexed { i, l ->
            SegmentedButton(selected = selected == i, onClick = { onSelect(i) }, shape = SegmentedButtonDefaults.itemShape(i, labels.size), label = { Text(l, fontSize = 13.sp) })
        }
    }
}

@Composable
private fun SwitchRow(title: String, note: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun PresetCard(p: Preset, selected: Boolean, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val st = p.style()
    Card(
        onClick = onClick,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(),
        modifier = Modifier.width(150.dp),
    ) {
        Column(Modifier.padding(10.dp)) {
            val h = st.heading(1)
            Text(
                "見出し",
                fontSize = (h.size * 0.6f).sp,
                fontWeight = if (h.bold) FontWeight.Bold else FontWeight.Normal,
                fontFamily = Fonts.family(ctx, if (h.font == "default") st.bodyFont else h.font),
                color = if (h.color != 0L) Color(h.color.toInt()) else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (h.underline) TextDecoration.Underline else null,
            )
            Text("本文の文字です。", fontSize = (st.bodySize * 0.75f).sp, fontFamily = Fonts.family(ctx, st.bodyFont))
            Spacer(Modifier.height(6.dp))
            Text(p.label, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(p.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float, unit: String = "", onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text("$label：" + (if (step < 1f) "%.2f".format(value) else value.toInt().toString()) + unit, style = MaterialTheme.typography.bodyMedium)
        Slider(value = value.coerceIn(range), onValueChange = { onChange(Math.round(it / step) * step) }, valueRange = range)
    }
}

@Composable
private fun FontPicker(label: String, value: String, customs: List<String>, allowDefault: Boolean = true, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("$label：", modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { open = true }) { Text(if (value == "default" && !allowDefault) "本文と同じ" else DocStyle.fontLabel(value)) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                val keys = DocStyle.FONTS + customs.map { "custom:$it" }
                keys.forEach { k ->
                    DropdownMenuItem(
                        text = { Text(if (k == "default" && !allowDefault) "本文と同じ" else DocStyle.fontLabel(k), fontFamily = Fonts.family(LocalContext.current, k)) },
                        onClick = { open = false; onChange(k) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Advanced(vm: MainViewModel, s: AppSettings, set: (AppSettings) -> Unit, setStyle: (DocStyle) -> Unit) {
    val st = s.style
    var customs by remember { mutableStateOf(vm.store.customFonts()) }
    val importFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            try {
                val name = vm.store.importFont(u)
                Fonts.forget("custom:$name")
                customs = vm.store.customFonts()
                vm.toast("フォント「$name」を取り込みました")
            } catch (_: Exception) {
                vm.toast("フォントを取り込めませんでした")
            }
        }
    }

    Title("本文（閲覧モード）")
    FontPicker("フォント", st.bodyFont, customs) { setStyle(st.copy(bodyFont = it)) }
    SliderRow("大きさ", st.bodySize, 12f..28f, 1f, "") { setStyle(st.copy(bodySize = it)) }
    SliderRow("行間", st.lineHeight, 1.1f..2.2f, 0.05f) { setStyle(st.copy(lineHeight = it)) }
    SliderRow("段落の間隔", st.paragraphSpacing, 0f..24f, 1f) { setStyle(st.copy(paragraphSpacing = it)) }
    SliderRow("左右の余白", st.sideMargin, 4f..40f, 1f) { setStyle(st.copy(sideMargin = it)) }

    Title("コード")
    FontPicker("フォント", st.codeFont, customs) { setStyle(st.copy(codeFont = it)) }
    SliderRow("大きさ", st.codeSize, 10f..24f, 1f) { setStyle(st.copy(codeSize = it)) }

    Title("構文モード")
    FontPicker("フォント", st.syntaxFont, customs) { setStyle(st.copy(syntaxFont = it)) }
    SliderRow("大きさ", st.syntaxSize, 11f..26f, 1f) { setStyle(st.copy(syntaxSize = it)) }
    SliderRow("行間", st.syntaxLineHeight, 1.1f..2.2f, 0.05f) { setStyle(st.copy(syntaxLineHeight = it)) }
    SwitchRow("見出しを大きく表示", null, st.syntaxScaleHeadings) { setStyle(st.copy(syntaxScaleHeadings = it)) }

    Title("見出し（H1〜H6）")
    var level by rememberSaveable { mutableIntStateOf(1) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (lv in 1..6) FilterChip(selected = level == lv, onClick = { level = lv }, label = { Text("H$lv") })
    }
    val h = st.heading(level)
    fun setH(nh: HeadingStyle) = setStyle(st.copy(headings = st.headings.mapIndexed { i, x -> if (i == level - 1) nh else x }))
    val ctx = LocalContext.current
    Text(
        "見出し $level の見本",
        fontSize = h.size.sp,
        fontWeight = if (h.bold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (h.italic) FontStyle.Italic else FontStyle.Normal,
        textDecoration = if (h.underline) TextDecoration.Underline else null,
        fontFamily = Fonts.family(ctx, if (h.font == "default") st.bodyFont else h.font),
        color = if (h.color != 0L) Color(h.color.toInt()) else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(vertical = 6.dp),
    )
    SliderRow("大きさ", h.size, 12f..40f, 1f) { setH(h.copy(size = it)) }
    FontPicker("フォント", h.font, customs, allowDefault = false) { setH(h.copy(font = it)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(h.bold, { setH(h.copy(bold = it)) }); Text("太字")
        Checkbox(h.italic, { setH(h.copy(italic = it)) }); Text("斜体")
        Checkbox(h.underline, { setH(h.copy(underline = it)) }); Text("下線")
    }
    Text("色", style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DocStyle.COLORS.forEach { c ->
            Box(
                Modifier
                    .size(32.dp)
                    .background(if (c == 0L) MaterialTheme.colorScheme.onSurface else Color(c.toInt()), CircleShape)
                    .border(if (h.color == c) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    .clickable { setH(h.copy(color = c)) },
                contentAlignment = Alignment.Center,
            ) { if (c == 0L) Text("標", color = MaterialTheme.colorScheme.surface, fontSize = 11.sp) }
        }
    }
    SliderRow("上の余白", h.spaceAbove, 0f..40f, 1f) { setH(h.copy(spaceAbove = it)) }
    SliderRow("下の余白", h.spaceBelow, 0f..30f, 1f) { setH(h.copy(spaceBelow = it)) }

    Title("フォントの取り込み")
    Text("スマホに保存した .ttf / .otf ファイルを取り込むと、上のフォント選びに出てきます。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedButton(onClick = { importFont.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream")) }) { Text("フォントを取り込む") }
    customs.forEach { f ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(f, modifier = Modifier.weight(1f), fontFamily = Fonts.family(ctx, "custom:$f"))
            TextButton(onClick = {
                vm.store.deleteFont(f)
                Fonts.forget("custom:$f")
                customs = vm.store.customFonts()
            }) { Text("削除") }
        }
    }

    Title("書式ボタン")
    SwitchRow("よく使うボタンを前に出す", "使った回数の多いボタンが、最初に見える5つに入ります。", s.toolbarAutoOrder) { set(s.copy(toolbarAutoOrder = it)) }
    TextButton(onClick = { set(s.copy(toolUsage = emptyMap())) }) { Text("ボタンの並びを最初に戻す") }

    Title("機能")
    SwitchRow("画像を表示する", "閲覧モードで ![](画像) を表示します。", s.showImages) { set(s.copy(showImages = it)) }
    if (s.showImages) SwitchRow("ネット上の画像も表示する", "https:// で始まる画像を読み込みます（通信します）。", s.netImages) { set(s.copy(netImages = it)) }
    SwitchRow("数式・図を表示する", "\$…\$ の数式と mermaid の図を表示します（オフラインで動きます）。", s.richRender) { set(s.copy(richRender = it)) }
    SwitchRow("文字コードを自動で判定する", "UTF-8 で読めないファイルを Shift_JIS / EUC-JP として開き、同じ文字コードで保存します。", s.detectEncoding) { set(s.copy(detectEncoding = it)) }
    SwitchRow("表をマス目で編集する", "表をタップすると、マスごとに編集できる画面を開きます。", s.tableEditor) { set(s.copy(tableEditor = it)) }
    SwitchRow("ホームにピン留め・フォルダを表示", "よく使うファイルのピン留めと、許可したフォルダの .md 一覧を出します。", s.homeFolders) { set(s.copy(homeFolders = it)) }
    SwitchRow("保存したら自動保存コピーを消す", "手動で保存したあと「〇〇_自動保存.md」を削除して、フォルダが散らからないようにします。", s.deleteCopyAfterSave) { set(s.copy(deleteCopyAfterSave = it)) }

    Spacer(Modifier.height(12.dp))
    OutlinedButton(onClick = { set(AppSettings(firstRunDone = true, theme = s.theme, startMode = s.startMode, autosave = s.autosave)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
        Text("表示の設定をすべて最初に戻す")
    }
}
