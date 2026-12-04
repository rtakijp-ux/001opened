package com.okamejiiya.mdnote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.mdnote.MainViewModel
import com.okamejiiya.mdnote.TreeReason
import com.okamejiiya.mdnote.md.Block
import com.okamejiiya.mdnote.md.BlockType
import com.okamejiiya.mdnote.md.Decor
import com.okamejiiya.mdnote.md.Display
import com.okamejiiya.mdnote.md.DocStyle
import com.okamejiiya.mdnote.md.Export
import com.okamejiiya.mdnote.md.InlineStyle
import com.okamejiiya.mdnote.md.ListKind
import com.okamejiiya.mdnote.md.Table

/** Invisible first character of every field, so Backspace at the start can be noticed. */
const val GUARD = '\u200B'

/** Everything a block needs to draw itself. */
class PreviewCtx(
    val st: DocStyle,
    val colors: MdColors,
    val body: TextStyle,
    val bodyFont: FontFamily,
    val codeFont: FontFamily,
    val headingStyle: (Int) -> TextStyle,
    val codeStyle: TextStyle,
    val dark: Boolean,
    val rich: Boolean,
    val mermaid: Boolean,
    val textColorCss: String,
)

/** 閲覧モード: the document as formatted blocks; the tapped block becomes editable in place. */
@Composable
fun PreviewEditor(vm: MainViewModel, listState: LazyListState, colors: MdColors, onAskFolder: (TreeReason) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val s = vm.settings
    val st = s.effectiveStyle
    val dark = isDark(s.theme)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val bodyFont = Fonts.family(ctx, st.bodyFont)
    val codeFont = Fonts.family(ctx, st.codeFont)
    val body = TextStyle(fontFamily = bodyFont, fontSize = st.bodySize.sp, lineHeight = (st.bodySize * st.lineHeight).sp, color = onSurface)
    val pc = PreviewCtx(
        st = st,
        colors = colors,
        body = body,
        bodyFont = bodyFont,
        codeFont = codeFont,
        headingStyle = { lv ->
            val h = st.heading(lv)
            val c = if (h.color == 0L) onSurface else Color(h.color.toInt()).let { if (dark) lerp(it, Color.White, 0.4f) else it }
            TextStyle(
                fontFamily = Fonts.family(ctx, if (h.font == "default") st.bodyFont else h.font),
                fontSize = h.size.sp,
                lineHeight = (h.size * 1.3f).sp,
                fontWeight = if (h.bold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (h.italic) FontStyle.Italic else FontStyle.Normal,
                textDecoration = if (h.underline) TextDecoration.Underline else TextDecoration.None,
                color = c,
            )
        },
        codeStyle = TextStyle(fontFamily = codeFont, fontSize = st.codeSize.sp, lineHeight = (st.codeSize * 1.45f).sp, color = onSurface),
        dark = dark,
        rich = s.richRender && Vendor.available(ctx),
        mermaid = s.richRender && Vendor.mermaidAvailable(ctx),
        textColorCss = if (dark) "#E6E6E6" else "#222222",
    )
    val blocks = vm.blocks
    val depths = remember(blocks) { Export.listDepths(blocks) }
    val matches = if (vm.searchOpen) vm.matches else emptyList()
    val current = matches.getOrNull(vm.current)

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(start = st.sideMargin.dp, end = st.sideMargin.dp, top = 12.dp, bottom = 8.dp),
    ) {
        items(blocks.size + 1, key = { it }) { i ->
            val b = blocks.getOrNull(i)
            val hl = if (b == null || matches.isEmpty()) emptyList() else matches.filter { it.last >= b.contentStart && it.first < maxOf(b.contentEnd, b.contentStart + 1) }
                .map { (it.first - b.contentStart) until (it.last + 1 - b.contentStart) }
            val cur = current?.let { c -> if (b != null && c.first >= b.contentStart && c.first < b.contentEnd) (c.first - b.contentStart) until (c.last + 1 - b.contentStart) else null }
            val next = blocks.getOrNull(i + 1)
            val tight = b != null && next != null && b.type == next.type && (b.type == BlockType.LIST_ITEM || b.type == BlockType.QUOTE)
            Box(Modifier.fillMaxWidth().padding(bottom = if (tight) 2.dp else st.paragraphSpacing.dp)) {
                BlockItem(vm, i, b, depths.getOrElse(i) { 0 }, pc, hl, cur, onAskFolder)
            }
        }
        item(key = "end") {
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (vm.doc.isEmpty()) 400.dp else 220.dp)
                    .clickable(interactionSource = interaction, indication = null) { vm.focusEnd() },
            ) {
                if (vm.doc.isEmpty() && vm.focusedBlock < 0) {
                    Text(
                        if (vm.readOnly) "（空の文書です）" else "ここをタップして書き始めましょう",
                        style = body.copy(color = colors.dim),
                    )
                }
            }
        }
    }
}

private fun isTextual(b: Block?, tableEditor: Boolean): Boolean = when (b?.type) {
    null, BlockType.PARAGRAPH, BlockType.HEADING, BlockType.LIST_ITEM, BlockType.QUOTE, BlockType.CODE, BlockType.MATH -> true
    BlockType.TABLE -> !tableEditor
    BlockType.RULE -> false
}

@Composable
private fun BlockItem(
    vm: MainViewModel, index: Int, b: Block?, depth: Int, pc: PreviewCtx,
    hl: List<IntRange>, current: IntRange?, onAskFolder: (TreeReason) -> Unit,
) {
    val focused = vm.focusedBlock == index && !vm.readOnly && isTextual(b, vm.settings.tableEditor)
    if (b == null && !focused) return
    if (focused) {
        FocusedBlock(vm, index, b, depth, pc, hl, current)
    } else if (b != null) {
        RenderedBlock(vm, index, b, depth, pc, hl, current, onAskFolder)
    }
}

// ---------------------------------------------------------------- focused (editable)

@Composable
private fun FocusedBlock(vm: MainViewModel, index: Int, b: Block?, depth: Int, pc: PreviewCtx, hl: List<IntRange>, current: IntRange?) {
    when (b?.type) {
        null, BlockType.PARAGRAPH -> EditField(vm, index, b, pc.body, pc, hl, current, plain = false)
        BlockType.HEADING -> Box(Modifier.padding(top = pc.st.heading(b.level).spaceAbove.dp, bottom = pc.st.heading(b.level).spaceBelow.dp)) {
            EditField(vm, index, b, pc.headingStyle(b.level), pc, hl, current, plain = false)
        }
        BlockType.LIST_ITEM -> Row(verticalAlignment = Alignment.Top) {
            ListMarker(vm, index, b, depth, pc)
            Box(Modifier.weight(1f)) { EditField(vm, index, b, pc.body, pc, hl, current, plain = false) }
        }
        BlockType.QUOTE -> QuoteFrame(b.level, pc) { EditField(vm, index, b, pc.body.copy(color = pc.colors.quote), pc, hl, current, plain = false) }
        BlockType.CODE, BlockType.MATH, BlockType.TABLE -> Column(
            Modifier.fillMaxWidth().background(pc.colors.codeBg, RoundedCornerShape(6.dp)).padding(10.dp),
        ) {
            val label = when (b.type) {
                BlockType.MATH -> "数式（TeX）"
                BlockType.TABLE -> "表（そのまま編集）"
                else -> if (b.fenceLang.isEmpty()) "コード" else "コード（${b.fenceLang}）"
            }
            Text(label, style = MaterialTheme.typography.labelSmall, color = pc.colors.dim)
            EditField(vm, index, b, pc.codeStyle, pc, hl, current, plain = true)
        }
        BlockType.RULE -> {}
    }
}

@Composable
private fun EditField(
    vm: MainViewModel, index: Int, b: Block?, style: TextStyle, pc: PreviewCtx,
    hl: List<IntRange>, current: IntRange?, plain: Boolean,
) {
    val doc = vm.doc
    val cs = b?.contentStart ?: doc.length
    val content = if (b == null) "" else doc.substring(b.contentStart, b.contentEnd)
    fun fromVm(): TextFieldValue {
        val s0 = (vm.selStart - cs).coerceIn(0, content.length) + 1
        val e0 = (vm.selEnd - cs).coerceIn(0, content.length) + 1
        return TextFieldValue(GUARD + content, TextRange(s0, e0))
    }
    var tfv by remember { mutableStateOf(fromVm()) }
    var seen by remember { mutableIntStateOf(vm.version) }
    val stale = seen != vm.version || tfv.text.length != content.length + 1 || !tfv.text.regionMatches(1, content, 0, content.length)
    val shown = if (stale) fromVm() else tfv
    if (stale) {
        val v = vm.version
        SideEffect {
            tfv = shown
            seen = v
        }
    }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            fr.requestFocus()
        } catch (_: Exception) {
        }
    }
    BasicTextField(
        value = shown,
        onValueChange = { nv ->
            if (nv.text.isEmpty() || nv.text[0] != GUARD) {
                vm.backspaceAtStart(index)
                return@BasicTextField
            }
            val sel = TextRange(nv.selection.start.coerceAtLeast(1), nv.selection.end.coerceAtLeast(1))
            val v = nv.copy(selection = sel)
            val newContent = v.text.substring(1)
            if (newContent == content) {
                tfv = v
                vm.setSelection(cs + sel.min - 1, cs + sel.max - 1)
            } else {
                val keep = vm.editBlock(index, content, newContent, sel.start - 1, sel.end - 1)
                if (keep) {
                    tfv = v
                    seen = vm.version
                }
            }
        },
        textStyle = style,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        visualTransformation = InlineTransformation(pc.colors, pc.codeFont, 1, hl, current, plain),
        modifier = Modifier.fillMaxWidth().focusRequester(fr),
    )
}

// ---------------------------------------------------------------- rendered

@Composable
private fun TapText(
    text: AnnotatedString, display: Display?, style: TextStyle, vm: MainViewModel, base: Int,
    modifier: Modifier = Modifier,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val uri = LocalUriHandler.current
    Text(
        text = text,
        style = style,
        onTextLayout = { layout = it },
        modifier = modifier.fillMaxWidth().pointerInput(text, base, vm.readOnly) {
            detectTapGestures { pos ->
                val l = layout ?: return@detectTapGestures
                val off = l.getOffsetForPosition(pos)
                if (vm.readOnly) {
                    val link = display?.spans?.firstOrNull { it.style == InlineStyle.LINK && off >= it.start && off < it.end }
                    if (link != null && link.url.isNotEmpty()) runCatching { uri.openUri(link.url) }
                    return@detectTapGestures
                }
                val src = display?.toSource?.getOrNull(off) ?: off
                vm.focusAt(base + src)
            }
        },
    )
}

@Composable
private fun RenderedBlock(
    vm: MainViewModel, index: Int, b: Block, depth: Int, pc: PreviewCtx,
    hl: List<IntRange>, current: IntRange?, onAskFolder: (TreeReason) -> Unit,
) {
    val content = vm.doc.substring(b.contentStart, b.contentEnd)
    when (b.type) {
        BlockType.HEADING -> {
            val h = pc.st.heading(b.level)
            val (t, d) = renderInline(content.trimEnd('#', ' ').ifEmpty { content }, pc.colors, pc.codeFont, hl, current)
            TapText(t, d, pc.headingStyle(b.level), vm, b.contentStart, Modifier.padding(top = h.spaceAbove.dp, bottom = h.spaceBelow.dp))
        }
        BlockType.PARAGRAPH -> Paragraph(vm, b, content, pc, hl, current, onAskFolder)
        BlockType.LIST_ITEM -> Row(verticalAlignment = Alignment.Top) {
            ListMarker(vm, index, b, depth, pc)
            Box(Modifier.weight(1f)) {
                val (t, d) = renderInline(content, pc.colors, pc.codeFont, hl, current)
                val style = if (b.listKind == ListKind.TASK && b.checked) pc.body.copy(color = pc.colors.dim, textDecoration = TextDecoration.LineThrough) else pc.body
                TapText(t, d, style, vm, b.contentStart)
            }
        }
        BlockType.QUOTE -> QuoteFrame(b.level, pc) {
            val (t, d) = renderInline(content, pc.colors, pc.codeFont, hl, current)
            TapText(t, d, pc.body.copy(color = pc.colors.quote), vm, b.contentStart)
        }
        BlockType.CODE -> {
            if (b.fenceLang.equals("mermaid", true) && pc.mermaid) {
                RichWeb(
                    "<pre class=\"mermaid\">" + Export.esc(content) + "</pre>", pc.dark, pc.textColorCss, pc.st.bodySize, true,
                    onTap = { vm.focusAt(b.contentStart) },
                )
            } else {
                Box(Modifier.fillMaxWidth().background(pc.colors.codeBg, RoundedCornerShape(6.dp)).padding(10.dp)) {
                    val t = AnnotatedString(content.ifEmpty { " " })
                    TapText(t, null, pc.codeStyle, vm, b.contentStart)
                }
            }
        }
        BlockType.MATH -> {
            if (pc.rich) {
                RichWeb(
                    "<div>\\[" + Export.esc(content) + "\\]</div>", pc.dark, pc.textColorCss, pc.st.bodySize, false,
                    onTap = { vm.focusAt(b.contentStart) },
                )
            } else {
                Box(Modifier.fillMaxWidth().background(pc.colors.codeBg, RoundedCornerShape(6.dp)).padding(10.dp)) {
                    TapText(AnnotatedString(content), null, pc.codeStyle.copy(color = pc.colors.math, textAlign = TextAlign.Center), vm, b.contentStart)
                }
            }
        }
        BlockType.RULE -> {
            var menu by remember { mutableStateOf(false) }
            Box(
                Modifier.fillMaxWidth().height(24.dp).clickable(enabled = !vm.readOnly) { menu = true },
                contentAlignment = Alignment.Center,
            ) {
                HorizontalDivider(thickness = 1.dp, color = pc.colors.dim)
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("区切り線を消す") }, onClick = { menu = false; vm.deleteBlock(index) })
                    DropdownMenuItem(text = { Text("この下に書き足す") }, onClick = {
                        menu = false
                        vm.applyEdit(com.okamejiiya.mdnote.md.TextOps.insertBlock(vm.doc, b.end, ""))
                        vm.focusAt(vm.selStart)
                    })
                }
            }
        }
        BlockType.TABLE -> TableView(vm, index, b, content, pc)
    }
}

@Composable
private fun Paragraph(
    vm: MainViewModel, b: Block, content: String, pc: PreviewCtx,
    hl: List<IntRange>, current: IntRange?, onAskFolder: (TreeReason) -> Unit,
) {
    val inline = remember(content) { Decor.parse(content) }
    val hasMath = inline.spans.any { it.style == InlineStyle.MATH }
    if (hasMath && pc.rich) {
        RichWeb(blockFragment(content), pc.dark, pc.textColorCss, pc.st.bodySize, false, onTap = { vm.focusAt(b.contentEnd) })
        return
    }
    val images = if (vm.settings.showImages) inline.spans.filter { it.style == InlineStyle.IMAGE } else emptyList()
    val (t, d) = renderInline(content, pc.colors, pc.codeFont, hl, current)
    val onlyImages = images.isNotEmpty() && run {
        val sb = StringBuilder(d.text)
        d.spans.filter { it.style == InlineStyle.IMAGE }.sortedByDescending { it.start }.forEach { sb.delete(it.start, it.end) }
        sb.isBlank()
    }
    Column {
        if (!onlyImages) TapText(t, d, pc.body, vm, b.contentStart)
        for (img in images) {
            val src = img.url
            val local = !Images.isRemote(src) && !src.startsWith("data:") && !src.startsWith("content:")
            Box(Modifier.clickable { vm.focusAt(b.contentStart) }) {
                MdImage(
                    src = src,
                    alt = content.substring(img.start, img.end),
                    store = vm.store,
                    tree = vm.folderTree,
                    allowNet = vm.settings.netImages,
                    needFolder = local && vm.uri != null && !vm.hasFolderAccess,
                    onAskFolder = { onAskFolder(TreeReason.IMAGES) },
                )
            }
        }
    }
}

@Composable
private fun ListMarker(vm: MainViewModel, index: Int, b: Block, depth: Int, pc: PreviewCtx) {
    Spacer(Modifier.width((depth * 22).dp))
    val lineH = (pc.st.bodySize * pc.st.lineHeight)
    when (b.listKind) {
        ListKind.TASK -> Box(Modifier.size(lineH.dp.coerceAtLeast(28.dp)), contentAlignment = Alignment.Center) {
            Checkbox(checked = b.checked, onCheckedChange = { vm.toggleTask(index) }, enabled = !vm.readOnly)
        }
        ListKind.ORDERED -> Text(
            "${b.displayNumber}.",
            style = pc.body.copy(color = pc.colors.marker),
            modifier = Modifier.widthIn(min = 26.dp).padding(end = 6.dp),
            textAlign = TextAlign.End,
        )
        else -> Text(
            listOf("•", "◦", "▪")[depth % 3],
            style = pc.body.copy(color = pc.colors.marker, fontWeight = FontWeight.Bold),
            modifier = Modifier.width(22.dp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun QuoteFrame(level: Int, pc: PreviewCtx, content: @Composable () -> Unit) {
    Row(Modifier.height(IntrinsicSize.Min)) {
        repeat(level.coerceAtLeast(1)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(pc.colors.dim.copy(alpha = 0.5f)))
            Spacer(Modifier.width(10.dp))
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun TableView(vm: MainViewModel, index: Int, b: Block, content: String, pc: PreviewCtx) {
    val t = remember(content) { Table.parse(content) }
    val border = pc.colors.dim.copy(alpha = 0.6f)
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, border)
            .clickable(enabled = !vm.readOnly) {
                if (vm.settings.tableEditor) vm.tableEditIndex = index else vm.focusAt(b.contentStart)
            },
    ) {
        t.rows.forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                row.forEachIndexed { c, cell ->
                    val (txt, _) = renderInline(cell, pc.colors, pc.codeFont)
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .border(0.5.dp, border)
                            .background(if (r == 0) pc.colors.codeBg else Color.Transparent)
                            .padding(6.dp),
                    ) {
                        Text(
                            txt,
                            style = pc.body.copy(
                                fontWeight = if (r == 0) FontWeight.Bold else FontWeight.Normal,
                                textAlign = when (t.aligns.getOrNull(c)) {
                                    Table.Align.CENTER -> TextAlign.Center
                                    Table.Align.RIGHT -> TextAlign.End
                                    else -> TextAlign.Start
                                },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
