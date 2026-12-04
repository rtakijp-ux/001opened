package com.okamejiiya.mdnote.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.okamejiiya.mdnote.MainViewModel

/** 構文モード: the whole document in one field with colored Markdown. */
@Composable
fun SyntaxEditor(vm: MainViewModel, scroll: ScrollState, colors: MdColors, onLayout: (TextLayoutResult) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val st = vm.settings.effectiveStyle
    val doc = vm.doc
    fun fromVm() = TextFieldValue(doc, TextRange(vm.selStart.coerceIn(0, doc.length), vm.selEnd.coerceIn(0, doc.length)))
    var tfv by remember { mutableStateOf(fromVm()) }
    var seen by remember { mutableIntStateOf(vm.version) }
    val stale = seen != vm.version || tfv.text != doc
    val shown = if (stale) fromVm() else tfv
    if (stale) {
        val v = vm.version
        SideEffect {
            tfv = shown
            seen = v
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val font = Fonts.family(ctx, st.syntaxFont)
    val codeFont = Fonts.family(ctx, st.codeFont)
    val matches = if (vm.searchOpen) vm.matches else emptyList()
    val current = matches.getOrNull(vm.current)
    val transformation = remember(vm.blocks, matches, current, st, colors) {
        SyntaxTransformation(vm.blocks, colors, st, codeFont, matches, current)
    }

    // Scroll requests (search, outline, mode switch) are document offsets here.
    val req = vm.scrollRequest
    LaunchedEffect(req, layout) {
        val l = layout
        if (req != null && l != null) {
            val off = req.coerceIn(0, l.layoutInput.text.length)
            val top = l.getBoundingBox(maxOf(0, minOf(off, l.layoutInput.text.length - 1))).top
            scroll.animateScrollTo((top.toInt() - 200).coerceAtLeast(0))
            vm.scrollRequest = null
        }
    }

    Box(modifier.fillMaxSize().verticalScroll(scroll)) {
        BasicTextField(
            value = shown,
            onValueChange = { nv ->
                if (vm.readOnly) return@BasicTextField
                if (nv.text == doc) {
                    tfv = nv
                    vm.setSelection(nv.selection.min, nv.selection.max)
                } else {
                    tfv = nv
                    vm.setDoc(nv.text, nv.selection.min, nv.selection.max, bump = false)
                    seen = vm.version
                }
            },
            readOnly = vm.readOnly,
            textStyle = TextStyle(
                fontFamily = font,
                fontSize = st.syntaxSize.sp,
                lineHeight = (st.syntaxSize * st.syntaxLineHeight).sp,
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            visualTransformation = transformation,
            onTextLayout = {
                layout = it
                onLayout(it)
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = st.sideMargin.dp, vertical = 12.dp),
            decorationBox = { inner ->
                Box {
                    if (doc.isEmpty()) Text("# 見出し\n\n本文をここに書きます…", style = TextStyle(fontFamily = font, fontSize = st.syntaxSize.sp, color = colors.dim))
                    inner()
                }
            },
        )
    }
}
