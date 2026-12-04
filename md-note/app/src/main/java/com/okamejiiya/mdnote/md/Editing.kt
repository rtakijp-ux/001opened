package com.okamejiiya.mdnote.md

/** Result of an editing operation: the new document and the new selection (document offsets). */
data class Edit(val text: String, val selStart: Int, val selEnd: Int = selStart)

/** Toolbar operations on the whole document (used by both modes). */
object TextOps {
    private val HEADING_PREFIX = Regex("^ {0,3}(#{1,6})(?:[ \\t]+|$)")
    private val LIST_PREFIX = Regex("^([ \\t]*)([-*+]|\\d{1,9}[.)])[ \\t]+(\\[[ xX]\\][ \\t]+)?")
    private val QUOTE_PREFIX = Regex("^ {0,3}> ?")

    fun lineStart(t: String, pos: Int): Int = if (pos <= 0) 0 else t.lastIndexOf('\n', pos - 1) + 1
    fun lineEnd(t: String, pos: Int): Int = t.indexOf('\n', pos).let { if (it < 0) t.length else it }

    /** Applies [f] to every line touched by the selection, keeping the selection on the same text. */
    private fun mapLines(t: String, s: Int, e: Int, f: (index: Int, line: String) -> String): Edit {
        val ls = lineStart(t, s)
        val le = lineEnd(t, maxOf(s, e))
        val lines = t.substring(ls, le).split('\n')
        val mapped = lines.mapIndexed { i, l -> f(i, l) }
        val out = mapped.joinToString("\n")
        val nt = t.substring(0, ls) + out + t.substring(le)
        // Keep the caret relative to the end of the first line's change.
        val firstDelta = mapped[0].length - lines[0].length
        val totalDelta = out.length - (le - ls)
        val ns = (s + firstDelta).coerceIn(ls, ls + out.length)
        val ne = if (e == s) ns else (e + totalDelta).coerceIn(ns, ls + out.length)
        return Edit(nt, ns, ne)
    }

    private fun stripHeading(l: String): String = HEADING_PREFIX.find(l)?.let { l.substring(it.range.last + 1) } ?: l
    private fun headingLevel(l: String): Int = HEADING_PREFIX.find(l)?.groupValues?.get(1)?.length ?: 0

    /** H▴: plain → H2, Hn → Hn-1 (minimum H1). */
    fun headingUp(t: String, s: Int, e: Int): Edit = mapLines(t, s, e) { _, l ->
        val lv = headingLevel(l)
        val body = stripHeading(stripList(l))
        val nl = if (lv == 0) 2 else maxOf(1, lv - 1)
        "#".repeat(nl) + " " + body
    }

    /** H▾: Hn → Hn+1, H6 → plain. */
    fun headingDown(t: String, s: Int, e: Int): Edit = mapLines(t, s, e) { _, l ->
        val lv = headingLevel(l)
        when {
            lv == 0 -> l
            lv >= 6 -> stripHeading(l)
            else -> "#".repeat(lv + 1) + " " + stripHeading(l)
        }
    }

    fun setHeading(t: String, s: Int, e: Int, level: Int): Edit = mapLines(t, s, e) { _, l ->
        val body = stripHeading(stripList(l))
        if (level <= 0) body else "#".repeat(level) + " " + body
    }

    /** Toggles inline markers like ** or ~~ around the selection. */
    fun wrap(t: String, s: Int, e: Int, open: String, close: String = open): Edit {
        val a = minOf(s, e)
        val b = maxOf(s, e)
        // Already wrapped just outside the selection → unwrap.
        if (a >= open.length && t.startsWith(open, a - open.length) && t.startsWith(close, b)) {
            val nt = t.substring(0, a - open.length) + t.substring(a, b) + t.substring(b + close.length)
            return Edit(nt, a - open.length, b - open.length)
        }
        // Selection itself includes the markers → unwrap.
        val sel = t.substring(a, b)
        if (sel.length >= open.length + close.length && sel.startsWith(open) && sel.endsWith(close)) {
            val inner = sel.substring(open.length, sel.length - close.length)
            return Edit(t.substring(0, a) + inner + t.substring(b), a, a + inner.length)
        }
        val nt = t.substring(0, a) + open + sel + close + t.substring(b)
        return Edit(nt, a + open.length, b + open.length)
    }

    /** Inserts a link. The URL part is selected so the user can type it. */
    fun link(t: String, s: Int, e: Int, url: String = "https://"): Edit {
        val a = minOf(s, e)
        val b = maxOf(s, e)
        val label = t.substring(a, b).ifEmpty { "リンク" }
        val ins = "[$label]($url)"
        val nt = t.substring(0, a) + ins + t.substring(b)
        val us = a + label.length + 3
        return Edit(nt, us, us + url.length)
    }

    fun insert(t: String, s: Int, e: Int, text: String, caretOffset: Int = text.length): Edit {
        val a = minOf(s, e)
        val b = maxOf(s, e)
        return Edit(t.substring(0, a) + text + t.substring(b), a + caretOffset)
    }

    /** Inserts a block (table, rule, image line…) on its own lines, separated by blank lines. */
    fun insertBlock(t: String, s: Int, block: String, caretInBlock: Int = block.length): Edit {
        val le = lineEnd(t, s)
        val before = t.substring(0, le)
        val after = t.substring(le)
        val pre = when {
            before.isEmpty() -> ""
            before.endsWith("\n\n") -> ""
            before.endsWith("\n") -> "\n"
            else -> "\n\n"
        }
        val post = when {
            after.isEmpty() -> "\n"
            after.startsWith("\n\n") -> ""
            after.startsWith("\n") -> "\n"
            else -> "\n\n"
        }
        val nt = before + pre + block + post + after
        return Edit(nt, before.length + pre.length + caretInBlock)
    }

    fun stripList(l: String): String = LIST_PREFIX.find(l)?.let { l.substring(it.range.last + 1) } ?: l
    private fun stripQuote(l: String): String {
        var r = l
        while (true) {
            val m = QUOTE_PREFIX.find(r) ?: return r
            r = r.substring(m.range.last + 1)
        }
    }

    enum class LineKind { BULLET, ORDERED, TASK, QUOTE }

    private fun hasKind(l: String, k: LineKind): Boolean {
        val m = LIST_PREFIX.find(l)
        return when (k) {
            LineKind.QUOTE -> QUOTE_PREFIX.containsMatchIn(l)
            LineKind.TASK -> m != null && m.groupValues[3].isNotEmpty()
            LineKind.ORDERED -> m != null && m.groupValues[2][0].isDigit() && m.groupValues[3].isEmpty()
            LineKind.BULLET -> m != null && !m.groupValues[2][0].isDigit() && m.groupValues[3].isEmpty()
        }
    }

    /** Toggles bullet / numbered / task / quote on the selected lines. */
    fun toggleLines(t: String, s: Int, e: Int, k: LineKind): Edit {
        val ls = lineStart(t, s)
        val le = lineEnd(t, maxOf(s, e))
        val lines = t.substring(ls, le).split('\n')
        val all = lines.filter { it.isNotBlank() }.let { nb -> nb.isNotEmpty() && nb.all { hasKind(it, k) } }
        var n = 0
        return mapLines(t, s, e) { _, l ->
            if (l.isBlank() && lines.size > 1) return@mapLines l
            if (all) {
                if (k == LineKind.QUOTE) stripQuote(l) else {
                    val m = LIST_PREFIX.find(l)
                    if (m != null) m.groupValues[1] + l.substring(m.range.last + 1) else l
                }
            } else {
                val indent = LIST_PREFIX.find(l)?.groupValues?.get(1) ?: l.takeWhile { it == ' ' || it == '\t' }
                val body = stripHeading(stripList(stripQuote(l.trimStart(' ', '\t'))))
                when (k) {
                    LineKind.BULLET -> "$indent- $body"
                    LineKind.ORDERED -> { n++; "$indent$n. $body" }
                    LineKind.TASK -> "$indent- [ ] $body"
                    LineKind.QUOTE -> "> " + stripQuote(l)
                }
            }
        }
    }

    fun indent(t: String, s: Int, e: Int): Edit = mapLines(t, s, e) { _, l -> if (l.isEmpty()) l else "    $l" }

    fun outdent(t: String, s: Int, e: Int): Edit = mapLines(t, s, e) { _, l ->
        when {
            l.startsWith("\t") -> l.substring(1)
            else -> l.substring(minOf(4, l.takeWhile { it == ' ' }.length))
        }
    }

    /** Wraps the selected lines in a code fence (or inserts an empty one). */
    fun codeBlock(t: String, s: Int, e: Int): Edit {
        if (s == e) return insertBlock(t, s, "```\n\n```", 4)
        val ls = lineStart(t, minOf(s, e))
        val le = lineEnd(t, maxOf(s, e))
        val body = t.substring(ls, le)
        val nt = t.substring(0, ls) + "```\n" + body + "\n```" + t.substring(le)
        return Edit(nt, ls + 4, ls + 4 + body.length)
    }

    const val TABLE_TEMPLATE = "| 見出し1 | 見出し2 |\n| --- | --- |\n|  |  |"

    /** Flips "- [ ]" ⇔ "- [x]" on the line of [b]. */
    fun toggleTask(t: String, b: Block): String {
        val line = t.substring(b.start, b.end)
        val m = LIST_PREFIX.find(line) ?: return t
        val g = m.groups[3] ?: return t
        val pos = b.start + g.range.first + 1
        val nc = if (b.checked) ' ' else 'x'
        return t.substring(0, pos) + nc + t.substring(pos + 1)
    }

    /** Words-ish count used in the status bar: characters without whitespace. */
    fun countChars(t: String): Int = t.count { !it.isWhitespace() }
}

/**
 * Editing inside the preview (閲覧モード), where every block is its own text field that only
 * shows the block's content.
 */
object BlockEditor {
    /**
     * The user changed the content of block [b] from [old] to [new] with the caret at [caret]
     * (content coordinates). Handles Enter specially per block type.
     */
    fun editContent(doc: String, b: Block, old: String, new: String, caret: Int): Edit {
        val inserted = new.length == old.length + 1 && caret in 1..new.length && new[caret - 1] == '\n' &&
            new.removeRange(caret - 1, caret) == old
        if (!inserted) {
            return Edit(doc.substring(0, b.contentStart) + new + doc.substring(b.contentEnd), b.contentStart + caret)
        }
        val p = caret - 1
        val before = old.substring(0, p)
        val after = old.substring(p)
        fun replaceContent(s: String, cursorInS: Int) =
            Edit(doc.substring(0, b.contentStart) + s + doc.substring(b.contentEnd), b.contentStart + cursorInS)
        return when (b.type) {
            BlockType.CODE, BlockType.MATH, BlockType.TABLE, BlockType.RULE ->
                replaceContent(new, caret)
            BlockType.PARAGRAPH, BlockType.HEADING -> {
                val s = "$before\n\n$after"
                replaceContent(s, before.length + 2)
            }
            BlockType.QUOTE -> {
                if (old.isEmpty()) {
                    Edit(doc.substring(0, b.start) + doc.substring(b.end), b.start)
                } else {
                    val pre = "> ".repeat(b.level)
                    replaceContent("$before\n$pre$after", before.length + 1 + pre.length)
                }
            }
            BlockType.LIST_ITEM -> {
                if (old.isEmpty()) {
                    // Enter on an empty item ends the list.
                    Edit(doc.substring(0, b.start) + doc.substring(b.end), b.start)
                } else {
                    val pre = " ".repeat(b.indent) + nextMarker(b)
                    replaceContent("$before\n$pre$after", before.length + 1 + pre.length)
                }
            }
        }
    }

    fun nextMarker(b: Block): String = when (b.listKind) {
        ListKind.ORDERED -> "${b.displayNumber + 1}${b.marker.last()} "
        ListKind.TASK -> "${b.marker} [ ] "
        else -> "${b.marker} "
    }

    /** Backspace at the very start of block [index]. */
    fun backspaceAtStart(doc: String, blocks: List<Block>, index: Int): Edit? {
        val b = blocks.getOrNull(index) ?: return null
        if (b.type == BlockType.HEADING || b.type == BlockType.LIST_ITEM || b.type == BlockType.QUOTE) {
            // First remove the line marker, turning the block into a paragraph.
            return Edit(doc.substring(0, b.start) + doc.substring(b.contentStart), b.start)
        }
        val prev = blocks.getOrNull(index - 1) ?: return null
        return when (prev.type) {
            BlockType.RULE -> Edit(doc.substring(0, prev.start) + doc.substring(b.start), prev.start)
            BlockType.TABLE, BlockType.CODE, BlockType.MATH -> null
            else -> {
                if (b.contentStart == b.contentEnd) {
                    // Empty paragraph: just remove it.
                    Edit(doc.substring(0, prev.end) + doc.substring(b.end), prev.contentEnd)
                } else {
                    Edit(doc.substring(0, prev.end) + doc.substring(b.contentStart), prev.end)
                }
            }
        }
    }

    /** Appends a new paragraph at the end (the empty "write here" field). */
    fun append(doc: String, text: String): Edit {
        val sep = when {
            doc.isEmpty() -> ""
            doc.endsWith("\n\n") -> ""
            doc.endsWith("\n") -> "\n"
            else -> "\n\n"
        }
        val nt = doc + sep + text
        return Edit(nt, nt.length)
    }

    /** Finds the block whose editable content contains [offset]. */
    fun blockForCaret(blocks: List<Block>, offset: Int): Int {
        var best = -1
        for ((k, b) in blocks.withIndex()) {
            if (b.start <= offset) best = k else break
        }
        return best
    }
}
