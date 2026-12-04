package com.okamejiiya.mdnote.md

/** Inline Markdown decorations inside one block's content. */
enum class InlineStyle { BOLD, ITALIC, STRIKE, CODE, LINK, IMAGE, MATH }

/** A styled range of the content (markers excluded). [url] is set for links and images. */
data class Span(val style: InlineStyle, val start: Int, val end: Int, val url: String = "")

data class Inline(val spans: List<Span>, val syntax: List<IntRange>)

/**
 * The text as shown when markers are hidden, with the styles moved to display positions and a map
 * from each display position back to the source position (size = text.length + 1).
 */
class Display(val text: String, val spans: List<Span>, val toSource: IntArray) {
    /** Display offset for a source offset (the first display char at or after it). */
    fun toDisplay(source: Int): Int {
        for (i in toSource.indices) if (toSource[i] >= source) return i
        return text.length
    }
}

object Decor {
    fun parse(s: String): Inline {
        val spans = ArrayList<Span>()
        val syntax = ArrayList<IntRange>()
        parseRange(s, 0, s.length, spans, syntax)
        spans.sortBy { it.start }
        syntax.sortBy { it.first }
        return Inline(spans, syntax)
    }

    private fun parseRange(s: String, from: Int, to: Int, spans: MutableList<Span>, syntax: MutableList<IntRange>) {
        var i = from
        while (i < to) {
            val c = s[i]
            when {
                c == '\\' && i + 1 < to && s[i + 1] in "\\`*_{}[]()#+-.!~|$<>" -> {
                    syntax.add(i..i)
                    i += 2
                }
                c == '`' -> {
                    var n = 0
                    while (i + n < to && s[i + n] == '`') n++
                    val fence = "`".repeat(n)
                    val close = findRun(s, fence, i + n, to)
                    if (close < 0) {
                        i += n
                    } else {
                        syntax.add(i until i + n)
                        syntax.add(close until close + n)
                        spans.add(Span(InlineStyle.CODE, i + n, close))
                        i = close + n
                    }
                }
                c == '$' && (i + 1 < to && s[i + 1] != '$' && !s[i + 1].isWhitespace()) && (i == 0 || s[i - 1] != '$') -> {
                    var j = i + 1
                    var close = -1
                    while (j < to) {
                        if (s[j] == '\\') { j += 2; continue }
                        if (s[j] == '$') {
                            if (!s[j - 1].isWhitespace() && (j + 1 >= to || !s[j + 1].isDigit())) close = j
                            break
                        }
                        j++
                    }
                    if (close < 0) {
                        i++
                    } else {
                        syntax.add(i..i)
                        syntax.add(close..close)
                        spans.add(Span(InlineStyle.MATH, i + 1, close))
                        i = close + 1
                    }
                }
                c == '!' && i + 1 < to && s[i + 1] == '[' -> {
                    val r = link(s, i + 1, to)
                    if (r == null) {
                        i++
                    } else {
                        syntax.add(i..i + 1)
                        syntax.add(r.textEnd until r.end)
                        spans.add(Span(InlineStyle.IMAGE, i + 2, r.textEnd, r.url))
                        i = r.end
                    }
                }
                c == '[' -> {
                    val r = link(s, i, to)
                    if (r == null) {
                        i++
                    } else {
                        syntax.add(i..i)
                        syntax.add(r.textEnd until r.end)
                        spans.add(Span(InlineStyle.LINK, i + 1, r.textEnd, r.url))
                        parseRange(s, i + 1, r.textEnd, spans, syntax)
                        i = r.end
                    }
                }
                c == '<' && s.startsWith("http", i + 1) -> {
                    val close = s.indexOf('>', i)
                    if (close in (i + 1) until to && !s.substring(i, close).contains(' ')) {
                        syntax.add(i..i)
                        syntax.add(close..close)
                        spans.add(Span(InlineStyle.LINK, i + 1, close, s.substring(i + 1, close)))
                        i = close + 1
                    } else {
                        i++
                    }
                }
                c == '~' && i + 1 < to && s[i + 1] == '~' -> i = emphasis(s, i, to, "~~", InlineStyle.STRIKE, spans, syntax)
                c == '*' || c == '_' -> {
                    val two = i + 1 < to && s[i + 1] == c
                    i = if (two) {
                        val r = emphasis(s, i, to, "$c$c", InlineStyle.BOLD, spans, syntax)
                        if (r == i + 2) emphasis(s, i, to, "$c", InlineStyle.ITALIC, spans, syntax) else r
                    } else {
                        emphasis(s, i, to, "$c", InlineStyle.ITALIC, spans, syntax)
                    }
                }
                else -> i++
            }
        }
    }

    /** Tries an emphasis run at [i]. Returns the next index to scan. */
    private fun emphasis(
        s: String, i: Int, to: Int, d: String, style: InlineStyle,
        spans: MutableList<Span>, syntax: MutableList<IntRange>,
    ): Int {
        val open = i + d.length
        if (open >= to || s[open].isWhitespace()) return i + d.length
        // Intraword underscores (snake_case) are not emphasis.
        if (d[0] == '_' && i > 0 && s[i - 1].isLetterOrDigit()) return i + d.length
        var j = open + 1
        while (j <= to - d.length) {
            if (s[j] == '\\') { j += 2; continue }
            if (s[j] == '`') {
                val e = findRun(s, "`", j + 1, to)
                if (e > 0) { j = e + 1; continue }
            }
            // "***": let the inner single marker close first (**x *y*** / ***x***).
            if (d.length == 2 && s.startsWith(d, j) && j + 2 < to && s[j + 2] == d[0] && j > open) j++
            if (s.startsWith(d, j) && !s[j - 1].isWhitespace()) {
                // For single markers, don't close on the first half of a double marker.
                val doubled = d.length == 1 && j + 1 < to && s[j + 1] == d[0]
                val prevDoubled = d.length == 1 && s[j - 1] == d[0]
                val wordAfter = d[0] == '_' && j + d.length < to && s[j + d.length].isLetterOrDigit()
                if (!doubled && !prevDoubled && !wordAfter) {
                    syntax.add(i until open)
                    syntax.add(j until j + d.length)
                    spans.add(Span(style, open, j))
                    parseRange(s, open, j, spans, syntax)
                    return j + d.length
                }
                if (doubled) { j += 2; continue }
            }
            j++
        }
        return i + d.length
    }

    private fun findRun(s: String, run: String, from: Int, to: Int): Int {
        var j = s.indexOf(run, from)
        while (j in 0 until to) {
            val before = j > 0 && s[j - 1] == run[0]
            val after = j + run.length < s.length && s[j + run.length] == run[0]
            if (!before && !after && j + run.length <= to) return j
            j = s.indexOf(run, j + 1)
        }
        return -1
    }

    private class LinkResult(val textEnd: Int, val end: Int, val url: String)

    /** Parses "[text](url)" starting at the "[" at [i]. */
    private fun link(s: String, i: Int, to: Int): LinkResult? {
        var depth = 0
        var j = i
        while (j < to) {
            when (s[j]) {
                '\\' -> j++
                '[' -> depth++
                ']' -> { depth--; if (depth == 0) break }
            }
            j++
        }
        if (j >= to || s[j] != ']' || j + 1 >= to || s[j + 1] != '(') return null
        val close = s.indexOf(')', j + 2)
        if (close < 0 || close >= to) return null
        var url = s.substring(j + 2, close).trim()
        // Drop an optional title: (url "title")
        val sp = url.indexOf(' ')
        if (sp > 0) url = url.substring(0, sp)
        url = url.removePrefix("<").removeSuffix(">")
        return LinkResult(j, close + 1, url)
    }

    /** Builds the text shown with markers removed. */
    fun display(s: String, inline: Inline = parse(s)): Display {
        val hidden = BooleanArray(s.length)
        for (r in inline.syntax) for (k in r) if (k in s.indices) hidden[k] = true
        val sb = StringBuilder()
        val map = ArrayList<Int>()
        val srcToDisp = IntArray(s.length + 1)
        for (k in s.indices) {
            srcToDisp[k] = sb.length
            if (!hidden[k]) {
                map.add(k)
                sb.append(s[k])
            }
        }
        srcToDisp[s.length] = sb.length
        map.add(s.length)
        val spans = inline.spans.map { Span(it.style, srcToDisp[it.start], srcToDisp[it.end], it.url) }
        return Display(sb.toString(), spans, map.toIntArray())
    }

    /** Removes inline markers, used for plain text export and outlines. */
    fun plain(s: String): String = display(s).text

    /** All image references in [s]. */
    fun images(s: String): List<Span> = parse(s).spans.filter { it.style == InlineStyle.IMAGE }
}
