package com.okamejiiya.mdnote.md

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Undo history of whole-document snapshots. Quick typing (within [mergeMs]) is one step. */
class History(private val max: Int = 300, private val mergeMs: Long = 1000) {
    data class Snap(val text: String, val sel: Int)

    private val undo = ArrayDeque<Snap>()
    private val redo = ArrayDeque<Snap>()
    private var lastPush = 0L

    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()

    /** Call before changing the document, with the state before the change. */
    fun record(before: Snap, now: Long, forceNewStep: Boolean = false) {
        if (!forceNewStep && undo.isNotEmpty() && now - lastPush < mergeMs) {
            lastPush = now
            redo.clear()
            return
        }
        undo.addLast(before)
        while (undo.size > max) undo.removeFirst()
        redo.clear()
        lastPush = now
    }

    fun undo(current: Snap): Snap? {
        val s = undo.removeLastOrNull() ?: return null
        redo.addLast(current)
        lastPush = 0
        return s
    }

    fun redo(current: Snap): Snap? {
        val s = redo.removeLastOrNull() ?: return null
        undo.addLast(current)
        lastPush = 0
        return s
    }

    fun clear() {
        undo.clear()
        redo.clear()
        lastPush = 0
    }
}

/** P1: find and replace, used by both modes. */
object Search {
    data class Options(val caseSensitive: Boolean = false, val regex: Boolean = false)

    /** Returns null when the pattern is an invalid regular expression. */
    fun compile(query: String, o: Options): Regex? {
        if (query.isEmpty()) return null
        val opts = if (o.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
        return try {
            if (o.regex) Regex(query, opts + RegexOption.MULTILINE) else Regex(Regex.escape(query), opts)
        } catch (_: Exception) {
            null
        }
    }

    fun findAll(text: String, query: String, o: Options): List<IntRange> {
        val r = compile(query, o) ?: return emptyList()
        return r.findAll(text).filter { it.range.last >= it.range.first }.map { it.range }.take(5000).toList()
    }

    /** Index of the first match at or after [from] (wrapping around), or -1. */
    fun next(matches: List<IntRange>, from: Int): Int {
        if (matches.isEmpty()) return -1
        val i = matches.indexOfFirst { it.first >= from }
        return if (i < 0) 0 else i
    }

    fun prev(matches: List<IntRange>, before: Int): Int {
        if (matches.isEmpty()) return -1
        val i = matches.indexOfLast { it.first < before }
        return if (i < 0) matches.size - 1 else i
    }

    /** Replaces one match. With regex on, $1 style groups work in [replacement]. */
    fun replaceOne(text: String, range: IntRange, query: String, replacement: String, o: Options): Edit {
        val r = compile(query, o) ?: return Edit(text, range.first)
        val m = r.find(text, range.first)
        if (m == null || m.range != range) return Edit(text, range.first)
        val rep = if (o.regex) expand(m, replacement) else replacement
        val nt = text.substring(0, range.first) + rep + text.substring(range.last + 1)
        return Edit(nt, range.first + rep.length)
    }

    fun replaceAll(text: String, query: String, replacement: String, o: Options): Pair<String, Int> {
        val r = compile(query, o) ?: return text to 0
        var n = 0
        val out = r.replace(text) { m ->
            n++
            if (o.regex) expand(m, replacement) else replacement
        }
        return out to n
    }

    private fun expand(m: MatchResult, rep: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < rep.length) {
            val c = rep[i]
            if (c == '\\' && i + 1 < rep.length) {
                when (rep[i + 1]) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    else -> sb.append(rep[i + 1])
                }
                i += 2
            } else if (c == '$' && i + 1 < rep.length && rep[i + 1].isDigit()) {
                val g = rep[i + 1].digitToInt()
                sb.append(m.groupValues.getOrElse(g) { "" })
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}

/** P4: a Markdown table as a grid, for the table editor. */
data class Table(val rows: List<List<String>>, val aligns: List<Align>) {
    enum class Align { NONE, LEFT, CENTER, RIGHT }

    val columns: Int get() = aligns.size

    fun toMarkdown(): String {
        val cols = columns
        fun row(r: List<String>) = "| " + (0 until cols).joinToString(" | ") { esc(r.getOrElse(it) { "" }) } + " |"
        val sep = "| " + aligns.joinToString(" | ") {
            when (it) {
                Align.NONE -> "---"
                Align.LEFT -> ":---"
                Align.CENTER -> ":---:"
                Align.RIGHT -> "---:"
            }
        } + " |"
        val out = ArrayList<String>()
        out.add(row(rows.firstOrNull() ?: emptyList()))
        out.add(sep)
        rows.drop(1).forEach { out.add(row(it)) }
        return out.joinToString("\n")
    }

    fun withCell(r: Int, c: Int, v: String) = copy(rows = rows.mapIndexed { i, row ->
        if (i != r) row else (0 until columns).map { if (it == c) v else row.getOrElse(it) { "" } }
    })

    fun addRow(at: Int = rows.size) = copy(rows = rows.toMutableList().apply { add(at.coerceIn(1, rows.size), List(columns) { "" }) })
    fun removeRow(r: Int) = if (rows.size <= 2 || r == 0) this else copy(rows = rows.filterIndexed { i, _ -> i != r })
    fun addColumn(at: Int = columns) = copy(
        rows = rows.map { it.toMutableList().apply { while (size < columns) add(""); add(at.coerceIn(0, columns), "") } },
        aligns = aligns.toMutableList().apply { add(at.coerceIn(0, columns), Align.NONE) },
    )
    fun removeColumn(c: Int) = if (columns <= 1) this else copy(
        rows = rows.map { r -> r.filterIndexed { i, _ -> i != c } },
        aligns = aligns.filterIndexed { i, _ -> i != c },
    )
    fun withAlign(c: Int, a: Align) = copy(aligns = aligns.mapIndexed { i, x -> if (i == c) a else x })

    companion object {
        fun splitRow(line: String): List<String> {
            var t = line.trim()
            if (t.startsWith("|")) t = t.substring(1)
            if (t.endsWith("|") && !t.endsWith("\\|")) t = t.dropLast(1)
            val cells = ArrayList<String>()
            val sb = StringBuilder()
            var i = 0
            var inCode = false
            while (i < t.length) {
                val c = t[i]
                when {
                    c == '\\' && i + 1 < t.length && t[i + 1] == '|' -> { sb.append('|'); i++ }
                    c == '`' -> { inCode = !inCode; sb.append(c) }
                    c == '|' && !inCode -> { cells.add(sb.toString().trim()); sb.clear() }
                    else -> sb.append(c)
                }
                i++
            }
            cells.add(sb.toString().trim())
            return cells
        }

        private fun esc(s: String) = s.replace("\n", " ").replace("|", "\\|")

        fun parse(md: String): Table {
            val lines = md.split('\n').filter { it.isNotBlank() }
            val header = splitRow(lines.getOrElse(0) { "" })
            val sepCells = splitRow(lines.getOrElse(1) { "" })
            val cols = maxOf(header.size, sepCells.size, 1)
            val aligns = (0 until cols).map { i ->
                val s = sepCells.getOrElse(i) { "" }
                when {
                    s.startsWith(":") && s.endsWith(":") && s.length > 1 -> Align.CENTER
                    s.startsWith(":") -> Align.LEFT
                    s.endsWith(":") -> Align.RIGHT
                    else -> Align.NONE
                }
            }
            val rows = ArrayList<List<String>>()
            rows.add((0 until cols).map { header.getOrElse(it) { "" } })
            lines.drop(2).forEach { l -> val c = splitRow(l); rows.add((0 until cols).map { c.getOrElse(it) { "" } }) }
            return Table(rows, aligns)
        }
    }
}

/** P3: reading text files in UTF-8, Shift_JIS or EUC-JP and writing them back the same way. */
object TextCodec {
    data class Info(val charset: String = "UTF-8", val bom: Boolean = false, val crlf: Boolean = false)
    data class Decoded(val text: String, val info: Info)

    private val BOM_CHAR = 0xFEFF.toChar()

    private fun strict(bytes: ByteArray, cs: Charset): String? = try {
        cs.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        null
    }

    /** Japanese-looking score: kana and common kanji count positive, odd symbols negative. */
    private fun score(s: String): Int {
        var n = 0
        for (c in s) {
            n += when (c) {
                in '぀'..'ヿ' -> 3
                in '一'..'鿿' -> 2
                in ' '..'~', '\n', '\r', '\t' -> 1
                in '　'..'〿', in '＀'..'￯' -> 1
                else -> -3
            }
        }
        return n
    }

    fun decode(bytes: ByteArray, autoDetect: Boolean = true): Decoded {
        var b = bytes
        var bom = false
        if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) {
            b = b.copyOfRange(3, b.size)
            bom = true
        }
        var charset = "UTF-8"
        var text = strict(b, Charsets.UTF_8)
        if (text == null && autoDetect && !bom) {
            val sjis = strict(b, Charset.forName("windows-31j"))
            val euc = strict(b, Charset.forName("EUC-JP"))
            val pick = listOfNotNull(sjis?.let { "Shift_JIS" to it }, euc?.let { "EUC-JP" to it })
                .maxByOrNull { score(it.second) }
            if (pick != null) {
                charset = pick.first
                text = pick.second
            }
        }
        if (text == null) text = String(b, Charsets.UTF_8)
        if (text.isNotEmpty() && text[0] == BOM_CHAR) {
            text = text.substring(1)
            bom = true
        }
        val crlf = text.contains("\r\n")
        if (crlf) text = text.replace("\r\n", "\n")
        return Decoded(text, Info(charset, bom, crlf))
    }

    fun javaCharset(name: String): Charset = when (name) {
        "Shift_JIS" -> Charset.forName("windows-31j")
        "EUC-JP" -> Charset.forName("EUC-JP")
        else -> Charsets.UTF_8
    }

    /** Characters that cannot be written in the file's charset (to warn before saving). */
    fun unmappable(text: String, info: Info): Set<Char> {
        if (info.charset == "UTF-8") return emptySet()
        val enc = javaCharset(info.charset).newEncoder()
        return text.filter { !enc.canEncode(it) && !it.isSurrogate() }.toSet()
    }

    fun encode(text: String, info: Info): ByteArray {
        val t = if (info.crlf) text.replace("\n", "\r\n") else text
        val body = t.toByteArray(javaCharset(info.charset))
        return if (info.bom && info.charset == "UTF-8") byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + body else body
    }

    fun label(info: Info): String = buildString {
        append(info.charset)
        if (info.bom) append("（BOM付き）")
        append(if (info.crlf) " ・ CRLF" else " ・ LF")
    }
}
