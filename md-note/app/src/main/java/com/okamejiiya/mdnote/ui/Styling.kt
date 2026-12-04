package com.okamejiiya.mdnote.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.okamejiiya.mdnote.md.Block
import com.okamejiiya.mdnote.md.BlockType
import com.okamejiiya.mdnote.md.Decor
import com.okamejiiya.mdnote.md.Display
import com.okamejiiya.mdnote.md.DocStyle
import com.okamejiiya.mdnote.md.InlineStyle
import com.okamejiiya.mdnote.md.Span

/** Colors used for Markdown decorations; built from the Material scheme. */
data class MdColors(
    val text: Color,
    val dim: Color,
    val link: Color,
    val codeBg: Color,
    val heading: Color,
    val marker: Color,
    val quote: Color,
    val match: Color,
    val currentMatch: Color,
    val math: Color,
)

fun spanStyleFor(sp: Span, c: MdColors, codeFont: FontFamily, codeSize: TextUnit = TextUnit.Unspecified): SpanStyle = when (sp.style) {
    InlineStyle.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
    InlineStyle.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
    InlineStyle.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
    InlineStyle.CODE -> SpanStyle(fontFamily = codeFont, background = c.codeBg, fontSize = codeSize)
    InlineStyle.LINK -> SpanStyle(color = c.link, textDecoration = TextDecoration.Underline)
    InlineStyle.IMAGE -> SpanStyle(color = c.dim, fontStyle = FontStyle.Italic)
    InlineStyle.MATH -> SpanStyle(color = c.math, fontStyle = FontStyle.Italic, fontFamily = FontFamily.Serif)
}

private fun AnnotatedString.Builder.highlights(len: Int, hl: List<IntRange>, current: IntRange?, c: MdColors, shift: (Int) -> Int) {
    for (r in hl) {
        val a = shift(r.first).coerceIn(0, len)
        val b = shift(r.last + 1).coerceIn(0, len)
        if (b > a) addStyle(SpanStyle(background = if (r == current) c.currentMatch else c.match), a, b)
    }
}

/** Rendered (unfocused) text: markers hidden. [hl] are search matches in content coordinates. */
fun renderInline(
    content: String, c: MdColors, codeFont: FontFamily, hl: List<IntRange> = emptyList(), current: IntRange? = null,
): Pair<AnnotatedString, Display> {
    val d = Decor.display(content)
    val s = buildAnnotatedString {
        append(d.text)
        for (sp in d.spans) if (sp.end > sp.start) addStyle(spanStyleFor(sp, c, codeFont), sp.start, sp.end)
        highlights(d.text.length, hl, current, c) { d.toDisplay(it) }
    }
    return s to d
}

/**
 * Styles the focused field: markers stay visible but dimmed. The field text starts with one
 * invisible guard character, so every style is shifted by [offset].
 */
class InlineTransformation(
    private val c: MdColors,
    private val codeFont: FontFamily,
    private val offset: Int,
    private val hl: List<IntRange>,
    private val current: IntRange?,
    private val plain: Boolean,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val content = raw.substring(minOf(offset, raw.length))
        val out = buildAnnotatedString {
            append(raw)
            if (!plain) {
                val inl = Decor.parse(content)
                for (sp in inl.spans) if (sp.end > sp.start) addStyle(spanStyleFor(sp, c, codeFont), sp.start + offset, sp.end + offset)
                for (r in inl.syntax) addStyle(SpanStyle(color = c.dim), r.first + offset, minOf(r.last + 1 + offset, raw.length))
            }
            highlights(raw.length, hl, current, c) { it + offset }
        }
        return TransformedText(out, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean =
        other is InlineTransformation && other.c == c && other.offset == offset && other.hl == hl && other.current == current && other.plain == plain

    override fun hashCode(): Int = hl.hashCode() * 31 + offset
}

/** 構文モード: the whole document with colored Markdown. */
class SyntaxTransformation(
    private val blocks: List<Block>,
    private val c: MdColors,
    private val st: DocStyle,
    private val codeFont: FontFamily,
    private val hl: List<IntRange>,
    private val current: IntRange?,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val t = text.text
        val out = buildAnnotatedString {
            append(t)
            for (b in blocks) {
                if (b.end > t.length) continue
                when (b.type) {
                    BlockType.HEADING -> {
                        val h = st.heading(b.level)
                        val size = if (st.syntaxScaleHeadings) (st.syntaxSize * (h.size / st.bodySize).coerceIn(1f, 1.8f)).sp else TextUnit.Unspecified
                        addStyle(SpanStyle(color = c.heading, fontWeight = FontWeight.Bold, fontSize = size), b.start, b.end)
                        addStyle(SpanStyle(color = c.marker), b.start, b.contentStart)
                        inline(this, t, b.contentStart, b.contentEnd)
                    }
                    BlockType.CODE, BlockType.MATH -> addStyle(SpanStyle(background = c.codeBg, fontFamily = codeFont, color = if (b.type == BlockType.MATH) c.math else Color.Unspecified), b.start, b.end)
                    BlockType.QUOTE -> {
                        addStyle(SpanStyle(color = c.quote), b.start, b.end)
                        addStyle(SpanStyle(color = c.marker, fontWeight = FontWeight.Bold), b.start, b.contentStart)
                        inline(this, t, b.contentStart, b.contentEnd)
                    }
                    BlockType.LIST_ITEM -> {
                        addStyle(SpanStyle(color = c.marker, fontWeight = FontWeight.Bold), b.start, b.contentStart)
                        inline(this, t, b.contentStart, b.contentEnd)
                    }
                    BlockType.RULE -> addStyle(SpanStyle(color = c.marker), b.start, b.end)
                    BlockType.TABLE -> {
                        for ((k, ch) in t.substring(b.start, b.end).withIndex()) {
                            if (ch == '|' || ch == '-' || ch == ':') addStyle(SpanStyle(color = c.marker), b.start + k, b.start + k + 1)
                        }
                    }
                    BlockType.PARAGRAPH -> inline(this, t, b.contentStart, b.contentEnd)
                }
            }
            highlights(t.length, hl, current, c) { it }
        }
        return TransformedText(out, OffsetMapping.Identity)
    }

    private fun inline(bld: AnnotatedString.Builder, t: String, s: Int, e: Int) {
        if (e <= s) return
        val inl = Decor.parse(t.substring(s, e))
        for (sp in inl.spans) if (sp.end > sp.start) bld.addStyle(spanStyleFor(sp, c, codeFont), sp.start + s, sp.end + s)
        for (r in inl.syntax) bld.addStyle(SpanStyle(color = c.dim), r.first + s, minOf(r.last + 1 + s, e))
    }

    override fun equals(other: Any?): Boolean =
        other is SyntaxTransformation && other.blocks === blocks && other.hl == hl && other.current == current && other.st == st && other.c == c

    override fun hashCode(): Int = blocks.hashCode()
}
