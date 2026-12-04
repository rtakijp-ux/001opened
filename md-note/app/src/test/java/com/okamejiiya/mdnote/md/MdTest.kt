package com.okamejiiya.mdnote.md

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MdTest {
    private fun types(t: String) = Blocks.parse(t).map { it.type }

    @Test
    fun parsesBasicBlocks() {
        val t = "# 見出し\n\n本文1行目\n2行目\n\n- a\n- [x] b\n1. c\n2. d\n\n> 引用\n\n---\n\n```kt\nval x = 1\n```\n\n| a | b |\n| --- | :-: |\n| 1 | 2 |\n\n$$\nx^2\n$$"
        assertEquals(
            listOf(
                BlockType.HEADING, BlockType.PARAGRAPH, BlockType.LIST_ITEM, BlockType.LIST_ITEM,
                BlockType.LIST_ITEM, BlockType.LIST_ITEM, BlockType.QUOTE, BlockType.RULE, BlockType.CODE,
                BlockType.TABLE, BlockType.MATH,
            ),
            types(t),
        )
        val b = Blocks.parse(t)
        assertEquals("見出し", t.substring(b[0].contentStart, b[0].contentEnd))
        assertEquals("本文1行目\n2行目", t.substring(b[1].contentStart, b[1].contentEnd))
        assertEquals(ListKind.TASK, b[3].listKind)
        assertTrue(b[3].checked)
        assertEquals("b", t.substring(b[3].contentStart, b[3].contentEnd))
        assertEquals(2, b[5].displayNumber)
        assertEquals("val x = 1", t.substring(b[8].contentStart, b[8].contentEnd))
        assertEquals("kt", b[8].fenceLang)
        assertEquals("x^2", t.substring(b[10].contentStart, b[10].contentEnd))
    }

    @Test
    fun orderedListsAreRenumbered() {
        val t = "1. a\n1. b\n1. c"
        assertEquals(listOf(1, 2, 3), Blocks.parse(t).map { it.displayNumber })
    }

    @Test
    fun unclosedFenceRunsToEnd() {
        val t = "```\ncode\nmore"
        val b = Blocks.parse(t).single()
        assertFalse(b.closed)
        assertEquals("code\nmore", t.substring(b.contentStart, b.contentEnd))
    }

    @Test
    fun emptyHeadingAndFence() {
        val t = "#\n\n```\n```"
        val b = Blocks.parse(t)
        assertEquals(BlockType.HEADING, b[0].type)
        assertEquals(b[0].contentStart, b[0].contentEnd)
        assertEquals(BlockType.CODE, b[1].type)
        assertEquals(b[1].contentStart, b[1].contentEnd)
    }

    @Test
    fun inlineDecorations() {
        val d = Decor.display("a **b** *c* ~~d~~ `e` [f](http://x) ![g](i.png) \$h\$")
        assertEquals("a b c d e f g h", d.text)
        val styles = d.spans.map { it.style }
        assertTrue(styles.containsAll(listOf(InlineStyle.BOLD, InlineStyle.ITALIC, InlineStyle.STRIKE, InlineStyle.CODE, InlineStyle.LINK, InlineStyle.IMAGE, InlineStyle.MATH)))
        assertEquals("http://x", d.spans.first { it.style == InlineStyle.LINK }.url)
        assertEquals("i.png", d.spans.first { it.style == InlineStyle.IMAGE }.url)
    }

    @Test
    fun snakeCaseAndPricesAreNotDecorated() {
        assertEquals("snake_case_name", Decor.plain("snake_case_name"))
        assertEquals("100\$ and 200\$", Decor.plain("100\$ and 200\$"))
        assertEquals("2 * 3 * 4", Decor.plain("2 * 3 * 4"))
    }

    @Test
    fun nestedEmphasis() {
        val d = Decor.display("***強調***と**太字の中の*斜体***")
        assertEquals("強調と太字の中の斜体", d.text)
    }

    @Test
    fun displayMapsBackToSource() {
        val s = "x **y** z"
        val d = Decor.display(s)
        assertEquals(4, d.toSource[2]) // 'y'
        assertEquals(2, d.toDisplay(4))
    }

    @Test
    fun enterInListContinuesList() {
        val doc = "- abc"
        val b = Blocks.parse(doc)[0]
        val e = BlockEditor.editContent(doc, b, "abc", "ab\nc", 3)
        assertEquals("- ab\n- c", e.text)
        assertEquals(7, e.selStart)
    }

    @Test
    fun enterInOrderedAndTask() {
        val doc = "1. a\n2. b"
        val b = Blocks.parse(doc)[1]
        assertEquals("1. a\n2. b\n3. ", BlockEditor.editContent(doc, b, "b", "b\n", 2).text)
        val d2 = "- [x] a"
        val b2 = Blocks.parse(d2)[0]
        assertEquals("- [x] a\n- [ ] ", BlockEditor.editContent(d2, b2, "a", "a\n", 2).text)
    }

    @Test
    fun enterOnEmptyItemEndsList() {
        val doc = "- a\n- "
        val b = Blocks.parse(doc)[1]
        val e = BlockEditor.editContent(doc, b, "", "\n", 1)
        assertEquals("- a\n", e.text)
    }

    @Test
    fun enterInParagraphSplits() {
        val doc = "abcd"
        val b = Blocks.parse(doc)[0]
        val e = BlockEditor.editContent(doc, b, "abcd", "ab\ncd", 3)
        assertEquals("ab\n\ncd", e.text)
        assertEquals(4, e.selStart)
        assertEquals(1, Blocks.parse(e.text).indexOfFirst { e.selStart in it.contentStart..it.contentEnd })
    }

    @Test
    fun backspaceAtStart() {
        val doc = "para\n\n## head"
        val bl = Blocks.parse(doc)
        assertEquals("para\n\nhead", BlockEditor.backspaceAtStart(doc, bl, 1)!!.text)
        val d2 = "one\n\ntwo"
        val e = BlockEditor.backspaceAtStart(d2, Blocks.parse(d2), 1)!!
        assertEquals("onetwo", e.text)
        assertEquals(3, e.selStart)
        assertNull(BlockEditor.backspaceAtStart(d2, Blocks.parse(d2), 0))
    }

    @Test
    fun appendAddsParagraph() {
        assertEquals("a\n\nb", BlockEditor.append("a", "b").text)
        assertEquals("b", BlockEditor.append("", "b").text)
        assertEquals("a\n\nb", BlockEditor.append("a\n", "b").text)
    }

    @Test
    fun toolbarOps() {
        assertEquals("## a", TextOps.headingUp("a", 0, 0).text)
        assertEquals("# a", TextOps.headingUp("## a", 0, 0).text)
        assertEquals("a", TextOps.headingDown("###### a", 0, 0).text)
        val w = TextOps.wrap("abc", 1, 2, "**")
        assertEquals("a**b**c", w.text)
        assertEquals(3, w.selStart)
        assertEquals("abc", TextOps.wrap(w.text, w.selStart, w.selEnd, "**").text)
        assertEquals("- a\n- b", TextOps.toggleLines("a\nb", 0, 3, TextOps.LineKind.BULLET).text)
        assertEquals("a\nb", TextOps.toggleLines("- a\n- b", 0, 7, TextOps.LineKind.BULLET).text)
        assertEquals("1. a\n2. b", TextOps.toggleLines("- a\n- b", 0, 7, TextOps.LineKind.ORDERED).text)
        assertEquals("- [ ] a", TextOps.toggleLines("a", 0, 0, TextOps.LineKind.TASK).text)
        assertEquals("> a", TextOps.toggleLines("a", 0, 0, TextOps.LineKind.QUOTE).text)
        assertEquals("    - a", TextOps.indent("- a", 0, 0).text)
        assertEquals("- a", TextOps.outdent("    - a", 0, 0).text)
        val l = TextOps.link("go", 0, 2)
        assertEquals("[go](https://)", l.text)
        assertEquals("https://", l.text.substring(l.selStart, l.selEnd))
        assertEquals("a\n\n---\n", TextOps.insertBlock("a", 1, "---").text)
        val doc = "- [ ] x"
        assertEquals("- [x] x", TextOps.toggleTask(doc, Blocks.parse(doc)[0]))
    }

    @Test
    fun historyMergesQuickTyping() {
        val h = History(mergeMs = 1000)
        h.record(History.Snap("", 0), 0)
        h.record(History.Snap("a", 1), 500)
        h.record(History.Snap("ab", 2), 3000)
        assertEquals("ab", h.undo(History.Snap("abc", 3))!!.text)
        assertEquals("", h.undo(History.Snap("ab", 2))!!.text)
        assertFalse(h.canUndo)
        assertEquals("ab", h.redo(History.Snap("", 0))!!.text)
    }

    @Test
    fun searchAndReplace() {
        val t = "Apple apple APPLE"
        assertEquals(3, Search.findAll(t, "apple", Search.Options()).size)
        assertEquals(1, Search.findAll(t, "apple", Search.Options(caseSensitive = true)).size)
        val (r, n) = Search.replaceAll("a1 b22", "([a-z])(\\d+)", "$2$1", Search.Options(regex = true))
        assertEquals("1a 22b", r)
        assertEquals(2, n)
        assertTrue(Search.findAll(t, "(", Search.Options(regex = true)).isEmpty())
        val m = Search.findAll(t, "apple", Search.Options())
        assertEquals(1, Search.next(m, 1))
        assertEquals(0, Search.next(m, 100))
        assertEquals(2, Search.prev(m, 0))
        val e = Search.replaceOne(t, m[1], "apple", "pear", Search.Options())
        assertEquals("Apple pear APPLE", e.text)
    }

    @Test
    fun tableRoundTrip() {
        val md = "| a | b |\n| :-- | --: |\n| 1 | x\\|y |"
        val t = Table.parse(md)
        assertEquals(2, t.columns)
        assertEquals(Table.Align.LEFT, t.aligns[0])
        assertEquals(Table.Align.RIGHT, t.aligns[1])
        assertEquals("x|y", t.rows[1][1])
        val t2 = t.addColumn().addRow().withCell(2, 2, "z").withAlign(2, Table.Align.CENTER)
        assertEquals("| a | b |  |\n| :--- | ---: | :---: |\n| 1 | x\\|y |  |\n|  |  | z |", t2.toMarkdown())
        assertEquals(2, t2.removeColumn(2).columns)
        assertEquals(2, t2.removeRow(2).rows.size)
    }

    @Test
    fun codecDetectsJapaneseEncodings() {
        val text = "日本語のテキストです。\nかな・カナ・漢字"
        for (cs in listOf("Shift_JIS", "EUC-JP")) {
            val info = TextCodec.Info(cs, crlf = true)
            val bytes = TextCodec.encode(text, info)
            val d = TextCodec.decode(bytes)
            assertEquals(cs, d.info.charset)
            assertTrue(d.info.crlf)
            assertEquals(text, d.text)
        }
        val bom = TextCodec.encode("abc", TextCodec.Info(bom = true))
        val d = TextCodec.decode(bom)
        assertTrue(d.info.bom)
        assertEquals("abc", d.text)
        assertEquals("UTF-8", TextCodec.decode("あ".toByteArray()).info.charset)
        assertTrue(TextCodec.unmappable("한글", TextCodec.Info("Shift_JIS")).isNotEmpty())
    }
}
