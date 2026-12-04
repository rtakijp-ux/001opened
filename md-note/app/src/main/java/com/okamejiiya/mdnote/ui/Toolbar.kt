package com.okamejiiya.mdnote.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.mdnote.MainViewModel
import com.okamejiiya.mdnote.md.BlockType
import com.okamejiiya.mdnote.md.Blocks
import com.okamejiiya.mdnote.md.TextOps

/** One toolbar button. [desc] is read by TalkBack and shown in the long list. */
data class Tool(val id: String, val label: String, val desc: String)

val ALL_TOOLS = listOf(
    Tool("heading", "見出し", "見出しにする／大きくする"),
    Tool("bold", "B", "太字"),
    Tool("bullet", "•", "箇条書き"),
    Tool("task", "☑", "チェックリスト"),
    Tool("undo", "↶", "元に戻す"),
    Tool("heading_down", "H▾", "見出しを小さくする"),
    Tool("italic", "I", "斜体"),
    Tool("strike", "S", "取り消し線"),
    Tool("code", "</>", "コード"),
    Tool("link", "リンク", "リンク"),
    Tool("ordered", "1.", "番号付きリスト"),
    Tool("quote", "❝", "引用"),
    Tool("table", "表", "表を入れる"),
    Tool("rule", "―", "区切り線"),
    Tool("codeblock", "{ }", "コードブロック"),
    Tool("image", "画像", "画像を入れる"),
    Tool("outdent", "⇤", "字下げを戻す"),
    Tool("indent", "⇥", "字下げ"),
    Tool("redo", "↷", "やり直し"),
)

/** 8章: the 5 buttons shown first. With auto order on, the most used ones come forward. */
fun primaryTools(usage: Map<String, Int>, auto: Boolean): List<Tool> {
    if (!auto || usage.isEmpty()) return ALL_TOOLS.take(5)
    return ALL_TOOLS.withIndex()
        .sortedWith(compareByDescending<IndexedValue<Tool>> { (usage[it.value.id] ?: 0) + if (it.index < 5) 3 else 0 }.thenBy { it.index })
        .take(5).map { it.value }
}

@Composable
fun FormatToolbar(vm: MainViewModel, onImage: () -> Unit, onDone: () -> Unit) {
    var more by rememberSaveable { mutableStateOf(false) }
    val primary = primaryTools(vm.settings.toolUsage, vm.settings.toolbarAutoOrder)
    val rest = ALL_TOOLS.filter { it !in primary }
    Surface(tonalElevation = 3.dp, shadowElevation = 2.dp) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider()
            if (more) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
                    rest.forEach { ToolButton(it, vm, onImage) }
                }
            }
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
                    primary.forEach { ToolButton(it, vm, onImage) }
                    TextButton(onClick = { more = !more }) { Text(if (more) "閉じる" else "…", fontSize = 18.sp) }
                }
                TextButton(onClick = onDone) { Text("完了") }
            }
        }
    }
}

@Composable
private fun ToolButton(t: Tool, vm: MainViewModel, onImage: () -> Unit) {
    TextButton(
        onClick = { runTool(t.id, vm, onImage) },
        enabled = when (t.id) {
            "undo" -> vm.canUndo
            "redo" -> vm.canRedo
            else -> true
        },
        modifier = Modifier.widthIn(min = 44.dp),
    ) {
        Text(
            t.label,
            fontSize = 17.sp,
            fontWeight = if (t.id == "bold") FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (t.id == "italic") FontStyle.Italic else FontStyle.Normal,
            textDecoration = if (t.id == "strike") TextDecoration.LineThrough else TextDecoration.None,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

fun runTool(id: String, vm: MainViewModel, onImage: () -> Unit) {
    when (id) {
        "undo" -> { vm.undo(); vm.countTool(id) }
        "redo" -> { vm.redo(); vm.countTool(id) }
        "image" -> { vm.countTool(id); onImage() }
        "heading" -> vm.tool(id) { t, s, e -> TextOps.headingUp(t, s, e) }
        "heading_down" -> vm.tool(id) { t, s, e -> TextOps.headingDown(t, s, e) }
        "bold" -> vm.tool(id) { t, s, e -> TextOps.wrap(t, s, e, "**") }
        "italic" -> vm.tool(id) { t, s, e -> TextOps.wrap(t, s, e, "*") }
        "strike" -> vm.tool(id) { t, s, e -> TextOps.wrap(t, s, e, "~~") }
        "code" -> vm.tool(id) { t, s, e -> TextOps.wrap(t, s, e, "`") }
        "link" -> vm.tool(id) { t, s, e -> TextOps.link(t, s, e) }
        "bullet" -> vm.tool(id) { t, s, e -> TextOps.toggleLines(t, s, e, TextOps.LineKind.BULLET) }
        "ordered" -> vm.tool(id) { t, s, e -> TextOps.toggleLines(t, s, e, TextOps.LineKind.ORDERED) }
        "task" -> vm.tool(id) { t, s, e -> TextOps.toggleLines(t, s, e, TextOps.LineKind.TASK) }
        "quote" -> vm.tool(id) { t, s, e -> TextOps.toggleLines(t, s, e, TextOps.LineKind.QUOTE) }
        "indent" -> vm.tool(id) { t, s, e -> TextOps.indent(t, s, e) }
        "outdent" -> vm.tool(id) { t, s, e -> TextOps.outdent(t, s, e) }
        "rule" -> vm.tool(id) { t, s, _ -> TextOps.insertBlock(t, s, "---") }
        "codeblock" -> vm.tool(id) { t, s, e -> TextOps.codeBlock(t, s, e) }
        "table" -> {
            vm.tool(id) { t, s, _ -> TextOps.insertBlock(t, s, TextOps.TABLE_TEMPLATE, 2) }
            if (vm.settings.tableEditor) {
                val i = Blocks.indexAt(vm.blocks, vm.selStart)
                if (vm.blocks.getOrNull(i)?.type == BlockType.TABLE) {
                    vm.clearFocus()
                    vm.tableEditIndex = i
                }
            }
        }
    }
}
