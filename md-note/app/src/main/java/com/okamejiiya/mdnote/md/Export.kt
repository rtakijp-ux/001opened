package com.okamejiiya.mdnote.md

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Conversions for 書き出し・共有: HTML, plain text and Word (.docx). */
object Export {

    // ---------- shared helpers ----------

    fun esc(s: String): String = buildString(s.length) {
        for (c in s) when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            else -> append(c)
        }
    }

    /** Nesting depth of each list item, from its indent compared to the items above it. */
    fun listDepths(blocks: List<Block>): IntArray {
        val d = IntArray(blocks.size)
        val stack = ArrayList<Int>()
        for ((i, b) in blocks.withIndex()) {
            if (b.type != BlockType.LIST_ITEM) {
                stack.clear()
                continue
            }
            while (stack.isNotEmpty() && stack.last() > b.indent) stack.removeAt(stack.size - 1)
            if (stack.isEmpty() || stack.last() < b.indent) stack.add(b.indent)
            d[i] = (stack.size - 1).coerceAtMost(8)
        }
        return d
    }

    /** One run of text with the inline styles active over it. */
    data class Run(val text: String, val styles: Set<InlineStyle>, val url: String = "")

    fun runs(s: String): List<Run> {
        val inl = Decor.parse(s)
        val hidden = BooleanArray(s.length)
        inl.syntax.forEach { r -> r.forEach { if (it in s.indices) hidden[it] = true } }
        val out = ArrayList<Run>()
        val sb = StringBuilder()
        var cur: Set<InlineStyle>? = null
        var curUrl = ""
        for (k in s.indices) {
            if (hidden[k]) continue
            val active = inl.spans.filter { k >= it.start && k < it.end }
            val st = active.map { it.style }.toSet()
            val url = active.lastOrNull { it.style == InlineStyle.LINK || it.style == InlineStyle.IMAGE }?.url ?: ""
            if (cur != null && (st != cur || url != curUrl)) {
                out.add(Run(sb.toString(), cur, curUrl))
                sb.clear()
            }
            cur = st
            curUrl = url
            sb.append(s[k])
        }
        if (cur != null && sb.isNotEmpty()) out.add(Run(sb.toString(), cur, curUrl))
        return out
    }

    fun cssFont(f: String): String = when {
        f == "serif" -> "\"Noto Serif CJK JP\", \"Yu Mincho\", serif"
        f == "mono" -> "\"Noto Sans Mono CJK JP\", Consolas, monospace"
        f == "cursive" -> "cursive"
        f.startsWith("custom:") -> "\"${f.removePrefix("custom:").substringBeforeLast('.')}\", sans-serif"
        else -> "\"Noto Sans CJK JP\", \"Yu Gothic\", \"Hiragino Sans\", sans-serif"
    }

    fun cssColor(argb: Long): String = "#%06X".format(argb and 0xFFFFFF)

    // ---------- HTML ----------

    fun inlineHtml(s: String, imageSrc: (String) -> String? = { it }): String {
        val inl = Decor.parse(s)
        val hidden = BooleanArray(s.length)
        inl.syntax.forEach { r -> r.forEach { if (it in s.indices) hidden[it] = true } }
        val opens = HashMap<Int, MutableList<Span>>()
        val closes = HashMap<Int, MutableList<Span>>()
        val skip = BooleanArray(s.length)
        for (sp in inl.spans) {
            opens.getOrPut(sp.start) { ArrayList() }.add(sp)
            closes.getOrPut(sp.end) { ArrayList() }.add(sp)
            if (sp.style == InlineStyle.IMAGE || sp.style == InlineStyle.MATH || sp.style == InlineStyle.CODE) {
                for (k in sp.start until sp.end) skip[k] = true
            }
        }
        val sb = StringBuilder()
        fun open(sp: Span) {
            when (sp.style) {
                InlineStyle.BOLD -> sb.append("<strong>")
                InlineStyle.ITALIC -> sb.append("<em>")
                InlineStyle.STRIKE -> sb.append("<del>")
                InlineStyle.CODE -> sb.append("<code>").append(esc(s.substring(sp.start, sp.end))).append("</code>")
                InlineStyle.LINK -> sb.append("<a href=\"").append(esc(sp.url)).append("\">")
                InlineStyle.IMAGE -> {
                    val src = imageSrc(sp.url)
                    val alt = esc(s.substring(sp.start, sp.end))
                    if (src != null) sb.append("<img src=\"").append(esc(src)).append("\" alt=\"").append(alt).append("\">")
                    else sb.append("[画像: ").append(alt).append("]")
                }
                InlineStyle.MATH -> sb.append("<span class=\"math\">\\(").append(esc(s.substring(sp.start, sp.end))).append("\\)</span>")
            }
        }
        fun close(sp: Span) {
            when (sp.style) {
                InlineStyle.BOLD -> sb.append("</strong>")
                InlineStyle.ITALIC -> sb.append("</em>")
                InlineStyle.STRIKE -> sb.append("</del>")
                InlineStyle.LINK -> sb.append("</a>")
                else -> {}
            }
        }
        for (k in 0..s.length) {
            closes[k]?.sortedByDescending { it.start }?.forEach { close(it) }
            opens[k]?.sortedByDescending { it.end }?.forEach { open(it) }
            if (k < s.length && !hidden[k] && !skip[k]) {
                if (s[k] == '\n') sb.append("<br>\n") else sb.append(esc(s[k].toString()))
            }
        }
        return sb.toString()
    }

    fun css(st: DocStyle, forPrint: Boolean = false): String = buildString {
        append("body{font-family:").append(cssFont(st.bodyFont)).append(";font-size:").append(st.bodySize).append("px;")
        append("line-height:").append(st.lineHeight).append(";margin:")
        append(if (forPrint) "0" else "${st.sideMargin}px auto").append(";max-width:")
        append(if (forPrint) "none" else "46em").append(";padding:0 ").append(if (forPrint) 0f else st.sideMargin).append("px;color:#222;word-wrap:break-word}\n")
        append("p,ul,ol,blockquote,pre,table,.math-block{margin:0 0 ").append(st.paragraphSpacing).append("px 0}\n")
        for (lv in 1..6) {
            val h = st.heading(lv)
            append("h").append(lv).append("{font-family:").append(cssFont(if (h.font == "default") st.bodyFont else h.font))
            append(";font-size:").append(h.size).append("px;font-weight:").append(if (h.bold) "bold" else "normal")
            append(";font-style:").append(if (h.italic) "italic" else "normal")
            append(";text-decoration:").append(if (h.underline) "underline" else "none")
            if (h.color != 0L) append(";color:").append(cssColor(h.color))
            append(";margin:").append(h.spaceAbove).append("px 0 ").append(h.spaceBelow).append("px 0;line-height:1.3}\n")
        }
        append("code,pre{font-family:").append(cssFont(st.codeFont)).append(";font-size:").append(st.codeSize).append("px}\n")
        append("code{background:#f0f0f0;border-radius:3px;padding:0 3px}\n")
        append("pre{background:#f5f5f5;padding:10px;border-radius:6px;white-space:pre-wrap}\npre code{background:none;padding:0}\n")
        append("blockquote{border-left:4px solid #bbb;color:#555;padding:0 0 0 12px;margin-left:0}\nblockquote p{margin:0}\n")
        append("table{border-collapse:collapse}\nth,td{border:1px solid #bbb;padding:4px 8px}\nth{background:#f0f0f0}\n")
        append("hr{border:none;border-top:1px solid #bbb;margin:16px 0}\nimg{max-width:100%}\n")
        append("li.task{list-style:none}\nli.task input{margin-right:6px}\n")
        append("a{color:#1565C0}\n")
    }

    /**
     * Converts the document to an HTML body fragment.
     * [richBlocks] adds KaTeX / mermaid markers that the in-app viewer renders.
     */
    fun bodyHtml(md: String, imageSrc: (String) -> String? = { it }): String {
        val blocks = Blocks.parse(md)
        val depths = listDepths(blocks)
        val sb = StringBuilder()
        val listStack = ArrayList<String>()
        fun closeLists(toDepth: Int) {
            while (listStack.size > toDepth) sb.append("</li></").append(listStack.removeAt(listStack.size - 1)).append(">\n")
        }
        var inQuote = false
        for ((i, b) in blocks.withIndex()) {
            val content = md.substring(b.contentStart, b.contentEnd)
            if (b.type != BlockType.LIST_ITEM) closeLists(0)
            if (b.type != BlockType.QUOTE && inQuote) { sb.append("</blockquote>\n"); inQuote = false }
            when (b.type) {
                BlockType.HEADING -> sb.append("<h${b.level}>").append(inlineHtml(content.trimEnd('#', ' '), imageSrc)).append("</h${b.level}>\n")
                BlockType.PARAGRAPH -> sb.append("<p>").append(inlineHtml(content, imageSrc)).append("</p>\n")
                BlockType.QUOTE -> {
                    if (!inQuote) { sb.append("<blockquote>"); inQuote = true }
                    sb.append("<p>").append(inlineHtml(content, imageSrc)).append("</p>")
                }
                BlockType.CODE -> {
                    if (b.fenceLang.equals("mermaid", true)) sb.append("<pre class=\"mermaid\">").append(esc(content)).append("</pre>\n")
                    else sb.append("<pre><code").append(if (b.fenceLang.isNotEmpty()) " class=\"language-${esc(b.fenceLang)}\"" else "")
                        .append(">").append(esc(content)).append("</code></pre>\n")
                }
                BlockType.MATH -> sb.append("<div class=\"math-block\">\\[").append(esc(content)).append("\\]</div>\n")
                BlockType.RULE -> sb.append("<hr>\n")
                BlockType.TABLE -> {
                    val t = Table.parse(content)
                    sb.append("<table>\n")
                    t.rows.forEachIndexed { r, row ->
                        sb.append("<tr>")
                        row.forEachIndexed { c, cell ->
                            val tag = if (r == 0) "th" else "td"
                            val al = when (t.aligns.getOrNull(c)) {
                                Table.Align.CENTER -> " style=\"text-align:center\""
                                Table.Align.RIGHT -> " style=\"text-align:right\""
                                Table.Align.LEFT -> " style=\"text-align:left\""
                                else -> ""
                            }
                            sb.append("<$tag$al>").append(inlineHtml(cell, imageSrc)).append("</$tag>")
                        }
                        sb.append("</tr>\n")
                    }
                    sb.append("</table>\n")
                }
                BlockType.LIST_ITEM -> {
                    val depth = depths[i]
                    val tag = if (b.listKind == ListKind.ORDERED) "ol" else "ul"
                    when {
                        listStack.size > depth + 1 -> { closeLists(depth + 1); sb.append("</li>\n") }
                        listStack.size == depth + 1 -> {
                            if (listStack.last() != tag) { closeLists(depth) } else sb.append("</li>\n")
                        }
                    }
                    while (listStack.size < depth + 1) {
                        val start = if (tag == "ol" && b.displayNumber != 1) " start=\"${b.displayNumber}\"" else ""
                        sb.append("<$tag$start>\n")
                        listStack.add(tag)
                    }
                    if (b.listKind == ListKind.TASK) {
                        sb.append("<li class=\"task\"><input type=\"checkbox\" disabled").append(if (b.checked) " checked" else "").append(">")
                    } else {
                        sb.append("<li>")
                    }
                    sb.append(inlineHtml(content, imageSrc))
                }
            }
        }
        closeLists(0)
        if (inQuote) sb.append("</blockquote>\n")
        return sb.toString()
    }

    fun html(md: String, title: String, st: DocStyle, extraHead: String = "", imageSrc: (String) -> String? = { it }, forPrint: Boolean = false): String =
        "<!DOCTYPE html>\n<html lang=\"ja\"><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<title>" + esc(title) + "</title>\n<style>\n" + css(st, forPrint) + "</style>\n" + extraHead +
            "</head><body>\n" + bodyHtml(md, imageSrc) + "</body></html>\n"

    // ---------- plain text ----------

    fun plainText(md: String): String {
        val blocks = Blocks.parse(md)
        val depths = listDepths(blocks)
        val out = ArrayList<String>()
        var prevType: BlockType? = null
        for ((i, b) in blocks.withIndex()) {
            val c = md.substring(b.contentStart, b.contentEnd)
            val tight = prevType == b.type && (b.type == BlockType.LIST_ITEM || b.type == BlockType.QUOTE)
            if (out.isNotEmpty() && !tight) out.add("")
            when (b.type) {
                BlockType.HEADING -> out.add(Decor.plain(c.trimEnd('#', ' ')))
                BlockType.PARAGRAPH, BlockType.QUOTE -> out.add(Decor.plain(c))
                BlockType.CODE, BlockType.MATH -> out.add(c)
                BlockType.RULE -> out.add("――――――――")
                BlockType.TABLE -> Table.parse(c).rows.forEach { r -> out.add(r.joinToString("\t") { Decor.plain(it) }) }
                BlockType.LIST_ITEM -> {
                    val pre = "　".repeat(depths[i]) + when (b.listKind) {
                        ListKind.ORDERED -> "${b.displayNumber}. "
                        ListKind.TASK -> if (b.checked) "☑ " else "☐ "
                        else -> "・"
                    }
                    out.add(pre + Decor.plain(c))
                }
            }
            prevType = b.type
        }
        return out.joinToString("\n") + "\n"
    }

    // ---------- Word (.docx) ----------

    private fun xesc(s: String) = esc(s).replace("'", "&apos;")

    private fun wordFont(f: String): Pair<String, String> = when {
        f == "serif" -> "Times New Roman" to "游明朝"
        f == "mono" -> "Consolas" to "ＭＳ ゴシック"
        f == "cursive" -> "Segoe Script" to "UD デジタル 教科書体 N-R"
        f.startsWith("custom:") -> f.removePrefix("custom:").substringBeforeLast('.').let { it to it }
        else -> "Arial" to "游ゴシック"
    }

    private fun fontsXml(f: String): String {
        val (a, e) = wordFont(f)
        return "<w:rFonts w:ascii=\"${xesc(a)}\" w:hAnsi=\"${xesc(a)}\" w:eastAsia=\"${xesc(e)}\" w:cs=\"${xesc(a)}\"/>"
    }

    /** Screen sp to Word half-points (16sp ≈ 11pt). */
    private fun halfPoints(sp: Float): Int = Math.round(sp * 0.7f * 2).coerceAtLeast(12)

    /** Screen px spacing to twentieths of a point. */
    private fun twips(px: Float): Int = Math.round(px * 0.75f * 20)

    fun docx(md: String, st: DocStyle): ByteArray {
        val blocks = Blocks.parse(md)
        val depths = listDepths(blocks)
        val links = ArrayList<String>()
        val body = StringBuilder()
        // Every ordered list gets its own numbering instance so it starts at 1 again.
        val orderedNums = ArrayList<Int>()
        var currentOrdered = -1
        var prevWasList = false

        fun runsXml(s: String, base: String = ""): String {
            val sb = StringBuilder()
            for (r in runs(s)) {
                val rp = StringBuilder(base)
                if (InlineStyle.BOLD in r.styles) rp.append("<w:b/>")
                if (InlineStyle.ITALIC in r.styles || InlineStyle.MATH in r.styles) rp.append("<w:i/>")
                if (InlineStyle.STRIKE in r.styles) rp.append("<w:strike/>")
                if (InlineStyle.CODE in r.styles) rp.append(fontsXml(st.codeFont)).append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"EEEEEE\"/>")
                val text = if (InlineStyle.IMAGE in r.styles) "[画像: ${r.text}]" else r.text
                val parts = text.split('\n')
                val runXml = StringBuilder()
                parts.forEachIndexed { pi, p ->
                    if (pi > 0) runXml.append("<w:br/>")
                    runXml.append("<w:t xml:space=\"preserve\">").append(xesc(p)).append("</w:t>")
                }
                if (InlineStyle.LINK in r.styles && (r.url.startsWith("http") || r.url.startsWith("mailto:"))) {
                    links.add(r.url)
                    val id = "rIdL${links.size}"
                    sb.append("<w:hyperlink r:id=\"$id\"><w:r><w:rPr><w:rStyle w:val=\"Hyperlink\"/>").append(rp)
                        .append("</w:rPr>").append(runXml).append("</w:r></w:hyperlink>")
                } else {
                    sb.append("<w:r>")
                    if (rp.isNotEmpty()) sb.append("<w:rPr>").append(rp).append("</w:rPr>")
                    sb.append(runXml).append("</w:r>")
                }
            }
            return sb.toString()
        }

        fun para(pPr: String, content: String) {
            body.append("<w:p>")
            if (pPr.isNotEmpty()) body.append("<w:pPr>").append(pPr).append("</w:pPr>")
            body.append(content).append("</w:p>")
        }

        for ((i, b) in blocks.withIndex()) {
            val c = md.substring(b.contentStart, b.contentEnd)
            if (b.type != BlockType.LIST_ITEM) { currentOrdered = -1; prevWasList = false }
            when (b.type) {
                BlockType.HEADING -> para("<w:pStyle w:val=\"Heading${b.level}\"/>", runsXml(c.trimEnd('#', ' ')))
                BlockType.PARAGRAPH -> para("", runsXml(c))
                BlockType.QUOTE -> para("<w:pStyle w:val=\"Quote\"/>", runsXml(c))
                BlockType.CODE, BlockType.MATH -> {
                    val lines = c.split('\n')
                    val sb = StringBuilder("<w:r>")
                    if (b.type == BlockType.MATH) sb.append("<w:rPr><w:i/></w:rPr>")
                    lines.forEachIndexed { k, l ->
                        if (k > 0) sb.append("<w:br/>")
                        sb.append("<w:t xml:space=\"preserve\">").append(xesc(l)).append("</w:t>")
                    }
                    sb.append("</w:r>")
                    para("<w:pStyle w:val=\"CodeBlock\"/>", sb.toString())
                }
                BlockType.RULE -> para("<w:pBdr><w:bottom w:val=\"single\" w:sz=\"6\" w:space=\"1\" w:color=\"999999\"/></w:pBdr>", "")
                BlockType.TABLE -> {
                    val t = Table.parse(c)
                    body.append("<w:tbl><w:tblPr><w:tblStyle w:val=\"TableGrid\"/><w:tblW w:w=\"0\" w:type=\"auto\"/>")
                    body.append("<w:tblBorders>")
                    for (side in listOf("top", "left", "bottom", "right", "insideH", "insideV")) {
                        body.append("<w:$side w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"999999\"/>")
                    }
                    body.append("</w:tblBorders><w:tblLook w:val=\"04A0\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"0\" w:lastColumn=\"0\" w:noHBand=\"0\" w:noVBand=\"1\"/></w:tblPr><w:tblGrid>")
                    repeat(t.columns) { body.append("<w:gridCol/>") }
                    body.append("</w:tblGrid>")
                    t.rows.forEachIndexed { r, row ->
                        body.append("<w:tr>")
                        row.forEachIndexed { ci, cell ->
                            body.append("<w:tc><w:tcPr><w:tcW w:w=\"0\" w:type=\"auto\"/>")
                            if (r == 0) body.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"EEEEEE\"/>")
                            body.append("</w:tcPr><w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/>")
                            when (t.aligns.getOrNull(ci)) {
                                Table.Align.CENTER -> body.append("<w:jc w:val=\"center\"/>")
                                Table.Align.RIGHT -> body.append("<w:jc w:val=\"right\"/>")
                                else -> {}
                            }
                            body.append("</w:pPr>").append(runsXml(cell, if (r == 0) "<w:b/>" else "")).append("</w:p></w:tc>")
                        }
                        body.append("</w:tr>")
                    }
                    body.append("</w:tbl>")
                    para("", "")
                }
                BlockType.LIST_ITEM -> {
                    val lvl = depths[i]
                    val numId = when (b.listKind) {
                        ListKind.ORDERED -> {
                            if (currentOrdered < 0 || !prevWasList) {
                                orderedNums.add(b.displayNumber.coerceAtLeast(1))
                                currentOrdered = 2 + orderedNums.size
                            }
                            currentOrdered
                        }
                        ListKind.TASK -> 2
                        else -> 1
                    }
                    val prefix = when (b.listKind) {
                        ListKind.TASK -> if (b.checked) "☑ " else "☐ "
                        else -> ""
                    }
                    para(
                        "<w:pStyle w:val=\"ListParagraph\"/><w:numPr><w:ilvl w:val=\"$lvl\"/><w:numId w:val=\"$numId\"/></w:numPr><w:spacing w:after=\"40\"/>",
                        (if (prefix.isNotEmpty()) "<w:r><w:t xml:space=\"preserve\">$prefix</w:t></w:r>" else "") + runsXml(c),
                    )
                    prevWasList = true
                }
            }
        }

        val ns = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" " +
            "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
        val document = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
            "<w:document $ns><w:body>" + body +
            "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"720\" w:footer=\"720\" w:gutter=\"0\"/></w:sectPr>" +
            "</w:body></w:document>"

        val rels = StringBuilder(
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rIdStyles\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
                "<Relationship Id=\"rIdNumbering\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering\" Target=\"numbering.xml\"/>"
        )
        links.forEachIndexed { k, u ->
            rels.append("<Relationship Id=\"rIdL${k + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink\" Target=\"")
                .append(xesc(u)).append("\" TargetMode=\"External\"/>")
        }
        rels.append("</Relationships>")

        val files = linkedMapOf(
            "[Content_Types].xml" to CONTENT_TYPES,
            "_rels/.rels" to ROOT_RELS,
            "word/document.xml" to document,
            "word/_rels/document.xml.rels" to rels.toString(),
            "word/styles.xml" to stylesXml(st),
            "word/numbering.xml" to numberingXml(orderedNums),
        )
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            for ((name, xml) in files) {
                z.putNextEntry(ZipEntry(name))
                z.write(xml.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    private const val CONTENT_TYPES = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
        "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>" +
        "<Override PartName=\"/word/numbering.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml\"/>" +
        "</Types>"

    private const val ROOT_RELS = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
        "</Relationships>"

    private fun stylesXml(st: DocStyle): String {
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        sb.append("<w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">")
        sb.append("<w:docDefaults><w:rPrDefault><w:rPr>").append(fontsXml(st.bodyFont))
        sb.append("<w:sz w:val=\"${halfPoints(st.bodySize)}\"/><w:szCs w:val=\"${halfPoints(st.bodySize)}\"/><w:lang w:val=\"en-US\" w:eastAsia=\"ja-JP\"/></w:rPr></w:rPrDefault>")
        sb.append("<w:pPrDefault><w:pPr><w:spacing w:after=\"${twips(st.paragraphSpacing)}\" w:line=\"${Math.round(240 * st.lineHeight / 1.25f)}\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>")
        sb.append("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/><w:qFormat/></w:style>")
        for (lv in 1..6) {
            val h = st.heading(lv)
            sb.append("<w:style w:type=\"paragraph\" w:styleId=\"Heading$lv\"><w:name w:val=\"heading $lv\"/><w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/><w:qFormat/>")
            sb.append("<w:pPr><w:keepNext/><w:spacing w:before=\"${twips(h.spaceAbove)}\" w:after=\"${twips(h.spaceBelow)}\"/><w:outlineLvl w:val=\"${lv - 1}\"/></w:pPr><w:rPr>")
            sb.append(fontsXml(if (h.font == "default") st.bodyFont else h.font))
            if (h.bold) sb.append("<w:b/><w:bCs/>")
            if (h.italic) sb.append("<w:i/><w:iCs/>")
            if (h.color != 0L) sb.append("<w:color w:val=\"${cssColor(h.color).substring(1)}\"/>")
            sb.append("<w:sz w:val=\"${halfPoints(h.size)}\"/><w:szCs w:val=\"${halfPoints(h.size)}\"/>")
            if (h.underline) sb.append("<w:u w:val=\"single\"/>")
            sb.append("</w:rPr></w:style>")
        }
        sb.append("<w:style w:type=\"paragraph\" w:styleId=\"Quote\"><w:name w:val=\"Quote\"/><w:basedOn w:val=\"Normal\"/><w:qFormat/>")
        sb.append("<w:pPr><w:pBdr><w:left w:val=\"single\" w:sz=\"18\" w:space=\"8\" w:color=\"BBBBBB\"/></w:pBdr><w:ind w:left=\"360\"/></w:pPr><w:rPr><w:color w:val=\"555555\"/></w:rPr></w:style>")
        sb.append("<w:style w:type=\"paragraph\" w:styleId=\"CodeBlock\"><w:name w:val=\"Code Block\"/><w:basedOn w:val=\"Normal\"/>")
        sb.append("<w:pPr><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F5F5F5\"/><w:spacing w:line=\"240\" w:lineRule=\"auto\"/></w:pPr><w:rPr>").append(fontsXml(st.codeFont))
        sb.append("<w:sz w:val=\"${halfPoints(st.codeSize)}\"/></w:rPr></w:style>")
        sb.append("<w:style w:type=\"paragraph\" w:styleId=\"ListParagraph\"><w:name w:val=\"List Paragraph\"/><w:basedOn w:val=\"Normal\"/><w:qFormat/><w:pPr><w:ind w:left=\"720\"/><w:contextualSpacing/></w:pPr></w:style>")
        sb.append("<w:style w:type=\"character\" w:styleId=\"Hyperlink\"><w:name w:val=\"Hyperlink\"/><w:rPr><w:color w:val=\"1565C0\"/><w:u w:val=\"single\"/></w:rPr></w:style>")
        sb.append("<w:style w:type=\"table\" w:styleId=\"TableGrid\"><w:name w:val=\"Table Grid\"/><w:tblPr><w:tblCellMar><w:left w:w=\"108\" w:type=\"dxa\"/><w:right w:w=\"108\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr></w:style>")
        sb.append("</w:styles>")
        return sb.toString()
    }

    private fun numberingXml(ordered: List<Int>): String {
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        sb.append("<w:numbering xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">")
        fun abstract(id: Int, kind: String) {
            sb.append("<w:abstractNum w:abstractNumId=\"$id\"><w:multiLevelType w:val=\"hybridMultilevel\"/>")
            for (l in 0..8) {
                val left = 420 * (l + 1)
                sb.append("<w:lvl w:ilvl=\"$l\"><w:start w:val=\"1\"/>")
                when (kind) {
                    "bullet" -> sb.append("<w:numFmt w:val=\"bullet\"/><w:lvlText w:val=\"${listOf("●", "○", "■")[l % 3]}\"/>")
                    "none" -> sb.append("<w:numFmt w:val=\"none\"/><w:lvlText w:val=\"\"/>")
                    else -> sb.append("<w:numFmt w:val=\"${listOf("decimal", "lowerLetter", "lowerRoman")[l % 3]}\"/><w:lvlText w:val=\"%${l + 1}.\"/>")
                }
                sb.append("<w:lvlJc w:val=\"left\"/><w:pPr><w:ind w:left=\"$left\" w:hanging=\"420\"/></w:pPr></w:lvl>")
            }
            sb.append("</w:abstractNum>")
        }
        abstract(0, "bullet")
        abstract(1, "none")
        abstract(2, "decimal")
        sb.append("<w:num w:numId=\"1\"><w:abstractNumId w:val=\"0\"/></w:num>")
        sb.append("<w:num w:numId=\"2\"><w:abstractNumId w:val=\"1\"/></w:num>")
        ordered.forEachIndexed { k, start ->
            sb.append("<w:num w:numId=\"${3 + k}\"><w:abstractNumId w:val=\"2\"/>")
            sb.append("<w:lvlOverride w:ilvl=\"0\"><w:startOverride w:val=\"$start\"/></w:lvlOverride></w:num>")
        }
        sb.append("</w:numbering>")
        return sb.toString()
    }
}
