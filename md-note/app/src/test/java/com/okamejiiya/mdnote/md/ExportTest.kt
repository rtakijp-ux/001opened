package com.okamejiiya.mdnote.md

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class ExportTest {
    private val sample = """
        # タイトル

        本文 **太字** と *斜体* と ~~取り消し~~ と `code` と [リンク](https://example.com)。

        - 項目1
          - 入れ子
        - [x] 済み

        1. 一
        2. 二

        > 引用です

        | 名前 | 数 |
        | --- | --: |
        | りんご | 3 |

        ```mermaid
        graph TD; A-->B
        ```

        $$
        E = mc^2
        $$

        ---
    """.trimIndent()

    @Test
    fun htmlHasStructure() {
        val h = Export.html(sample, "t", DocStyle())
        for (frag in listOf("<h1>タイトル</h1>", "<strong>太字</strong>", "<em>斜体</em>", "<del>取り消し</del>", "<code>code</code>",
            "<a href=\"https://example.com\">リンク</a>", "<ul>", "<ol>", "checked", "<blockquote>", "<table>",
            "text-align:right", "class=\"mermaid\"", "\\[", "<hr>")) {
            assertTrue("missing $frag", h.contains(frag))
        }
        // Lists are balanced.
        assertEquals(Regex("<ul>").findAll(h).count(), Regex("</ul>").findAll(h).count())
        assertEquals(Regex("<li").findAll(h).count(), Regex("</li>").findAll(h).count())
    }

    @Test
    fun plainTextDropsMarkers() {
        val p = Export.plainText(sample)
        assertTrue(p.contains("本文 太字 と 斜体"))
        assertTrue(p.contains("・項目1"))
        assertTrue(p.contains("☑ 済み"))
        assertTrue(p.contains("2. 二"))
        assertTrue(!p.contains("**"))
    }

    @Test
    fun docxIsWellFormedZip() {
        val bytes = Export.docx(sample, Preset.COLORFUL.style())
        val names = ArrayList<String>()
        val f = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                names.add(e.name)
                val data = z.readBytes()
                if (e.name.endsWith(".xml") || e.name.endsWith(".rels")) {
                    f.newDocumentBuilder().parse(ByteArrayInputStream(data)) // throws if malformed
                }
            }
        }
        assertTrue(names.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml", "word/styles.xml", "word/numbering.xml", "word/_rels/document.xml.rels")))
    }

    @Test
    fun listDepthsFollowIndent() {
        val md = "- a\n  - b\n    - c\n  - d\n- e"
        assertEquals(listOf(0, 1, 2, 1, 0), Export.listDepths(Blocks.parse(md)).toList())
    }
}
