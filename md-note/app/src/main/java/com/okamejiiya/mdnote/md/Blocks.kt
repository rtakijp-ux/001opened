package com.okamejiiya.mdnote.md

/**
 * A small, line based Markdown block parser.
 *
 * The document text is the single source of truth. A [Block] only remembers where it lives in
 * that text, so editing a block is always "replace [contentStart, contentEnd) with new text".
 * Blank lines are separators and belong to no block.
 */
enum class BlockType { PARAGRAPH, HEADING, LIST_ITEM, QUOTE, CODE, MATH, TABLE, RULE }

enum class ListKind { BULLET, ORDERED, TASK }

data class Block(
    val type: BlockType,
    /** First character of the block (start of its first line). */
    val start: Int,
    /** End of the block, exclusive, without the trailing line break. */
    val end: Int,
    /** The editable part. For a heading it is the text after "## ", for code the inner lines. */
    val contentStart: Int,
    val contentEnd: Int,
    val level: Int = 0,
    /** Leading spaces of a list item (a tab counts as 4). */
    val indent: Int = 0,
    val listKind: ListKind? = null,
    /** The list marker as written: "-", "*", "+", "1." or "1)". */
    val marker: String = "",
    val checked: Boolean = false,
    /** The number shown for an ordered item (renumbered so lists always read 1, 2, 3...). */
    val displayNumber: Int = 0,
    val fenceLang: String = "",
    /** False when a code fence was never closed. */
    val closed: Boolean = true,
) {
    val prefixLen: Int get() = contentStart - start
}

object Blocks {
    private val FENCE = Regex("^( {0,3})(`{3,}|~{3,})(.*)$")
    private val HEADING = Regex("^ {0,3}(#{1,6})(?:[ \\t]+|$)")
    private val RULE = Regex("^ {0,3}((\\*[ \\t]*){3,}|(-[ \\t]*){3,}|(_[ \\t]*){3,})$")
    private val LIST = Regex("^([ \\t]*)([-*+]|\\d{1,9}[.)])([ \\t]+|$)(\\[[ xX]\\](?:[ \\t]+|$))?")
    private val QUOTE = Regex("^ {0,3}> ?")
    private val TABLE_SEP = Regex("^\\s*\\|?\\s*:?-{1,}:?\\s*(\\|\\s*:?-{1,}:?\\s*)*\\|?\\s*$")
    private val MATH_FENCE = Regex("^ {0,3}\\$\\$\\s*$")
    private val MATH_ONE_LINE = Regex("^ {0,3}\\$\\$(.+)\\$\\$\\s*$")

    private class Line(val start: Int, val end: Int, val text: String)

    private fun lines(text: String): List<Line> {
        val out = ArrayList<Line>()
        var s = 0
        while (true) {
            val nl = text.indexOf('\n', s)
            if (nl < 0) {
                out.add(Line(s, text.length, text.substring(s)))
                break
            }
            out.add(Line(s, nl, text.substring(s, nl)))
            s = nl + 1
        }
        return out
    }

    fun indentWidth(ws: String): Int = ws.sumOf { if (it == '\t') 4 else 1 }

    fun isTableRow(line: String): Boolean = line.trim().let { it.contains('|') && it.isNotEmpty() }

    fun parse(text: String): List<Block> {
        val ls = lines(text)
        val out = ArrayList<Block>()
        var i = 0
        // Running numbers for ordered lists per indent level.
        val numbers = HashMap<Int, Int>()
        var lastWasList = false
        while (i < ls.size) {
            val line = ls[i]
            val t = line.text
            if (t.isBlank()) {
                i++
                continue
            }
            if (!LIST.containsMatchIn(t)) {
                numbers.clear()
                lastWasList = false
            }

            // Fenced code
            val fm = FENCE.find(t)
            if (fm != null) {
                val fence = fm.groupValues[2]
                val lang = fm.groupValues[3].trim()
                var j = i + 1
                while (j < ls.size) {
                    val c = ls[j].text.trim()
                    if (c.length >= fence.length && c.all { it == fence[0] }) break
                    j++
                }
                val closed = j < ls.size
                val last = if (closed) j else ls.size - 1
                val hasInner = if (closed) j > i + 1 else i + 1 < ls.size
                val cs = if (hasInner) ls[i + 1].start else line.end
                val ce = if (!hasInner) cs else if (closed) ls[j - 1].end else ls.last().end
                out.add(Block(BlockType.CODE, line.start, ls[last].end, cs, ce, fenceLang = lang, closed = closed))
                i = last + 1
                continue
            }

            // Display math: $$ ... $$ on one line, or fenced by $$ lines.
            val m1 = MATH_ONE_LINE.find(t)
            if (m1 != null) {
                val g = m1.groups[1]!!.range
                out.add(Block(BlockType.MATH, line.start, line.end, line.start + g.first, line.start + g.last + 1))
                i++
                continue
            }
            if (MATH_FENCE.matches(t)) {
                var j = i + 1
                while (j < ls.size && !MATH_FENCE.matches(ls[j].text)) j++
                val closed = j < ls.size
                val last = if (closed) j else ls.size - 1
                val hasInner = if (closed) j > i + 1 else i + 1 < ls.size
                val cs = if (hasInner) ls[i + 1].start else line.end
                val ce = if (!hasInner) cs else if (closed) ls[j - 1].end else ls.last().end
                out.add(Block(BlockType.MATH, line.start, ls[last].end, cs, ce, closed = closed))
                i = last + 1
                continue
            }

            val hm = HEADING.find(t)
            if (hm != null) {
                val level = hm.groupValues[1].length
                out.add(Block(BlockType.HEADING, line.start, line.end, line.start + hm.range.last + 1, line.end, level = level))
                i++
                continue
            }

            if (RULE.matches(t)) {
                out.add(Block(BlockType.RULE, line.start, line.end, line.end, line.end))
                i++
                continue
            }

            // Table: header row + separator row (+ body rows)
            if (isTableRow(t) && i + 1 < ls.size && TABLE_SEP.matches(ls[i + 1].text) && ls[i + 1].text.contains('-')) {
                var j = i + 2
                while (j < ls.size && ls[j].text.isNotBlank() && isTableRow(ls[j].text)) j++
                val last = j - 1
                out.add(Block(BlockType.TABLE, line.start, ls[last].end, line.start, ls[last].end))
                i = j
                continue
            }

            val lm = LIST.find(t)
            if (lm != null) {
                val ws = lm.groupValues[1]
                val marker = lm.groupValues[2]
                val task = lm.groupValues[4]
                val indent = indentWidth(ws)
                val ordered = marker.first().isDigit()
                val kind = when {
                    task.isNotEmpty() -> ListKind.TASK
                    ordered -> ListKind.ORDERED
                    else -> ListKind.BULLET
                }
                // Forget numbering of deeper levels when we come back up.
                numbers.keys.filter { it > indent }.forEach { numbers.remove(it) }
                var number = 0
                if (ordered) {
                    val first = marker.dropLast(1).toIntOrNull() ?: 1
                    number = if (lastWasList && numbers.containsKey(indent)) numbers.getValue(indent) + 1 else first
                    numbers[indent] = number
                } else {
                    numbers.remove(indent)
                }
                lastWasList = true
                out.add(
                    Block(
                        BlockType.LIST_ITEM, line.start, line.end, line.start + lm.range.last + 1, line.end,
                        indent = indent, listKind = kind, marker = marker,
                        checked = task.length >= 2 && (task[1] == 'x' || task[1] == 'X'),
                        displayNumber = number,
                    )
                )
                i++
                continue
            }

            if (QUOTE.containsMatchIn(t)) {
                var level = 0
                var consumed = 0
                while (true) {
                    val q = QUOTE.find(t.substring(consumed)) ?: break
                    level++
                    consumed += q.range.last + 1
                }
                out.add(Block(BlockType.QUOTE, line.start, line.end, line.start + consumed, line.end, level = level))
                i++
                continue
            }

            // Paragraph: until a blank line or the start of another block.
            var j = i + 1
            while (j < ls.size) {
                val n = ls[j].text
                if (n.isBlank() || startsBlock(n, ls.getOrNull(j + 1)?.text)) break
                j++
            }
            out.add(Block(BlockType.PARAGRAPH, line.start, ls[j - 1].end, line.start, ls[j - 1].end))
            i = j
        }
        return out
    }

    private fun startsBlock(line: String, next: String?): Boolean =
        FENCE.containsMatchIn(line) || HEADING.containsMatchIn(line) || RULE.matches(line) ||
            LIST.containsMatchIn(line) || QUOTE.containsMatchIn(line) || MATH_FENCE.matches(line) ||
            MATH_ONE_LINE.matches(line) ||
            (isTableRow(line) && next != null && TABLE_SEP.matches(next) && next.contains('-'))

    /** Index of the block that contains [offset], or the block right before it. -1 when none. */
    fun indexAt(blocks: List<Block>, offset: Int): Int {
        var best = -1
        for ((k, b) in blocks.withIndex()) {
            if (b.start <= offset) best = k else break
        }
        return best
    }

    /** Headings for the outline drawer. */
    fun headings(text: String, blocks: List<Block> = parse(text)): List<Pair<Int, Block>> =
        blocks.withIndex().filter { it.value.type == BlockType.HEADING }.map { it.index to it.value }
}
