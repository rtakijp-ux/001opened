package com.okamejiiya.mdnote.data

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import com.okamejiiya.mdnote.md.BlockType
import com.okamejiiya.mdnote.md.Blocks
import com.okamejiiya.mdnote.md.Decor
import com.okamejiiya.mdnote.md.DocStyle
import com.okamejiiya.mdnote.md.Export
import com.okamejiiya.mdnote.md.InlineStyle
import com.okamejiiya.mdnote.md.ListKind
import com.okamejiiya.mdnote.md.Table
import java.io.ByteArrayOutputStream
import java.io.File

/** The formats of 書き出し・共有. */
enum class Format(val label: String, val ext: String, val mime: String, val note: String) {
    PDF("PDF", "pdf", "application/pdf", "見てもらうだけならこれ。どの端末でも同じ見た目"),
    WORD("Word", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "相手が直したり書き足したりするとき"),
    GDOCS("Googleドキュメント", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "Googleドキュメントアプリで開きます"),
    HTML("HTML（ウェブページ）", "html", "text/html", "ブラウザで開ける1つのファイル"),
    TEXT("テキスト", "txt", "text/plain", "記号を取り除いた文章だけ"),
    MARKDOWN("マークダウン", "md", "text/markdown", "このままの形式"),
}

object Exporter {
    fun baseName(fileName: String) = fileName.substringBeforeLast('.', fileName).ifEmpty { "文書" }

    fun fileName(fileName: String, f: Format) = baseName(fileName) + "." + f.ext

    /** Builds the file content. Call off the main thread. */
    fun bytes(ctx: Context, md: String, title: String, st: DocStyle, f: Format, imageData: (String) -> String?, imageBytes: (String) -> ByteArray?): ByteArray = when (f) {
        Format.WORD, Format.GDOCS -> Export.docx(md, st)
        Format.HTML -> Export.html(md, title, st, imageSrc = { imageData(it) ?: it }).toByteArray()
        Format.TEXT -> Export.plainText(md).toByteArray()
        Format.MARKDOWN -> md.toByteArray()
        Format.PDF -> PdfExport.render(ctx, md, st, imageBytes)
    }

    private fun exportDir(ctx: Context) = File(ctx.cacheDir, "exports").apply {
        mkdirs()
        // Old exports are only needed while the share sheet is open.
        listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 24 * 3600 * 1000L }?.forEach { it.delete() }
    }

    fun cacheFile(ctx: Context, name: String, bytes: ByteArray): File = File(exportDir(ctx), name).apply { writeBytes(bytes) }

    fun uriFor(ctx: Context, file: File) = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)

    fun share(ctx: Context, file: File, mime: String) {
        val u = uriFor(ctx, file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, u)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "共有先を選ぶ").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    fun shareText(ctx: Context, text: String, subject: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, subject)
        }
        ctx.startActivity(Intent.createChooser(send, "本文を送る"))
    }

    /** Opens a .docx in Google Docs, or Google Drive when Docs is missing. */
    fun openInGoogleDocs(ctx: Context, file: File): Boolean {
        val u = uriFor(ctx, file)
        for (pkg in listOf("com.google.android.apps.docs.editors.docs", "com.google.android.apps.docs")) {
            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(u, Format.WORD.mime)
                setPackage(pkg)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                ctx.startActivity(i)
                return true
            } catch (_: ActivityNotFoundException) {
            }
        }
        return false
    }

    private var printingView: WebView? = null

    /** The system print screen (keeps math and diagrams). */
    @SuppressLint("SetJavaScriptEnabled")
    fun print(activity: Activity, html: String, jobName: String) {
        val w = WebView(activity)
        w.settings.javaScriptEnabled = true
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                // Give KaTeX / mermaid a moment to draw.
                view.postDelayed({
                    val pm = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
                    pm.print(jobName, view.createPrintDocumentAdapter(jobName), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
                    printingView = null
                }, 1200)
            }
        }
        printingView = w
        w.loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null)
    }
}

/** P6: writes a PDF file directly (A4), without the print screen. */
object PdfExport {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 50f
    private const val K = 0.75f // screen px → pt

    private fun typeface(ctx: Context, key: String): Typeface = when {
        key == "sans" -> Typeface.SANS_SERIF
        key == "serif" -> Typeface.SERIF
        key == "mono" -> Typeface.MONOSPACE
        key == "cursive" -> Typeface.create("cursive", Typeface.NORMAL)
        key.startsWith("custom:") -> try {
            Typeface.createFromFile(File(File(ctx.filesDir, "fonts"), key.removePrefix("custom:")))
        } catch (_: Exception) {
            Typeface.DEFAULT
        }
        else -> Typeface.DEFAULT
    }

    private class Pager(val pdf: PdfDocument) {
        var pageNo = 0
        lateinit var page: PdfDocument.Page
        lateinit var canvas: Canvas
        var y = MARGIN
        val bottom = PAGE_H - MARGIN
        val width = PAGE_W - 2 * MARGIN

        fun newPage() {
            if (pageNo > 0) pdf.finishPage(page)
            pageNo++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
            canvas = page.canvas
            y = MARGIN
        }

        fun ensure(h: Float) {
            if (y + h > bottom && y > MARGIN) newPage()
        }

        /** Draws [l] at [x], splitting it between pages at line boundaries. */
        fun draw(l: StaticLayout, x: Float, bg: Int? = null, bar: Int? = null) {
            var line = 0
            while (line < l.lineCount) {
                val first = (l.getLineBottom(line) - l.getLineTop(line)).toFloat()
                ensure(first)
                val top = l.getLineTop(line)
                var last = line
                while (last + 1 < l.lineCount && y + (l.getLineBottom(last + 1) - top) <= bottom) last++
                val h = (l.getLineBottom(last) - top).toFloat()
                if (bg != null) canvas.drawRect(x - 6, y - 2, x + l.width + 6, y + h + 2, Paint().apply { color = bg })
                if (bar != null) canvas.drawRect(x - 12, y, x - 9, y + h, Paint().apply { color = bar })
                canvas.save()
                canvas.translate(x, y - top)
                l.draw(canvas)
                canvas.restore()
                y += h
                line = last + 1
            }
        }
    }

    private fun spanned(s: String, mono: Typeface): SpannableString {
        val d = Decor.display(s)
        val sp = SpannableString(d.text)
        for (x in d.spans) {
            if (x.end <= x.start) continue
            val f = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            when (x.style) {
                InlineStyle.BOLD -> sp.setSpan(StyleSpan(Typeface.BOLD), x.start, x.end, f)
                InlineStyle.ITALIC, InlineStyle.MATH, InlineStyle.IMAGE -> sp.setSpan(StyleSpan(Typeface.ITALIC), x.start, x.end, f)
                InlineStyle.STRIKE -> sp.setSpan(StrikethroughSpan(), x.start, x.end, f)
                InlineStyle.CODE -> {
                    sp.setSpan(if (android.os.Build.VERSION.SDK_INT >= 28) TypefaceSpan(mono) else TypefaceSpan("monospace"), x.start, x.end, f)
                    sp.setSpan(BackgroundColorSpan(0xFFEEEEEE.toInt()), x.start, x.end, f)
                }
                InlineStyle.LINK -> {
                    sp.setSpan(ForegroundColorSpan(0xFF1565C0.toInt()), x.start, x.end, f)
                    sp.setSpan(UnderlineSpan(), x.start, x.end, f)
                }
            }
        }
        return sp
    }

    private fun layout(text: CharSequence, paint: TextPaint, width: Int, lineMult: Float, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(10))
            .setAlignment(align)
            .setLineSpacing(0f, lineMult)
            .setIncludePad(false)
            .build()

    fun render(ctx: Context, md: String, st: DocStyle, imageBytes: (String) -> ByteArray?): ByteArray {
        val pdf = PdfDocument()
        val p = Pager(pdf)
        p.newPage()
        val bodyTf = typeface(ctx, st.bodyFont)
        val mono = typeface(ctx, st.codeFont)
        fun paint(size: Float, tf: Typeface, color: Int = 0xFF222222.toInt()) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size * K
            typeface = tf
            this.color = color
        }
        val body = paint(st.bodySize, bodyTf)
        val lineMult = st.lineHeight / 1.2f
        val gap = st.paragraphSpacing * K
        val blocks = Blocks.parse(md)
        val depths = Export.listDepths(blocks)
        val w = p.width.toInt()

        for ((i, b) in blocks.withIndex()) {
            val c = md.substring(b.contentStart, b.contentEnd)
            val next = blocks.getOrNull(i + 1)
            val tight = next != null && next.type == b.type && (b.type == BlockType.LIST_ITEM || b.type == BlockType.QUOTE)
            when (b.type) {
                BlockType.HEADING -> {
                    val h = st.heading(b.level)
                    val style = when {
                        h.bold && h.italic -> Typeface.BOLD_ITALIC
                        h.bold -> Typeface.BOLD
                        h.italic -> Typeface.ITALIC
                        else -> Typeface.NORMAL
                    }
                    val tf = Typeface.create(typeface(ctx, if (h.font == "default") st.bodyFont else h.font), style)
                    val hp = paint(h.size, tf, if (h.color != 0L) h.color.toInt() else 0xFF111111.toInt()).apply { isUnderlineText = h.underline }
                    p.y += h.spaceAbove * K
                    val l = layout(spanned(c.trimEnd('#', ' '), mono), hp, w, 1.1f)
                    p.ensure(l.height.toFloat() + 20) // keep a heading with the text below it
                    p.draw(l, MARGIN)
                    p.y += h.spaceBelow * K
                }
                BlockType.PARAGRAPH -> {
                    val imgs = Decor.images(c)
                    val text = spanned(c, mono)
                    val onlyImages = imgs.isNotEmpty() && Decor.display(c).let { d ->
                        val sb = StringBuilder(d.text)
                        d.spans.filter { it.style == InlineStyle.IMAGE }.sortedByDescending { it.start }.forEach { sb.delete(it.start, it.end) }
                        sb.isBlank()
                    }
                    if (!onlyImages) p.draw(layout(text, body, w, lineMult), MARGIN)
                    for (img in imgs) drawImage(p, imageBytes(img.url))
                    p.y += gap
                }
                BlockType.LIST_ITEM -> {
                    val indent = 18f * depths[i]
                    val marker = when (b.listKind) {
                        ListKind.ORDERED -> "${b.displayNumber}."
                        ListKind.TASK -> if (b.checked) "☑" else "☐"
                        else -> listOf("•", "◦", "▪")[depths[i] % 3]
                    }
                    val l = layout(spanned(c, mono), body, (w - indent - 20).toInt(), lineMult)
                    p.ensure((l.getLineBottom(0) - l.getLineTop(0)).toFloat())
                    p.canvas.drawText(marker, MARGIN + indent, p.y + l.getLineBaseline(0), body)
                    p.draw(l, MARGIN + indent + 20)
                    p.y += if (tight) 2f else gap
                }
                BlockType.QUOTE -> {
                    val l = layout(spanned(c, mono), paint(st.bodySize, bodyTf, 0xFF555555.toInt()), w - 16 * b.level, lineMult)
                    p.draw(l, MARGIN + 16 * b.level, bar = 0xFFBBBBBB.toInt())
                    p.y += if (tight) 2f else gap
                }
                BlockType.CODE, BlockType.MATH -> {
                    val cp = paint(st.codeSize, mono, if (b.type == BlockType.MATH) 0xFF6A1B9A.toInt() else 0xFF222222.toInt())
                    p.y += 4
                    p.draw(layout(c.ifEmpty { " " }, cp, w - 12, 1.15f), MARGIN + 6, bg = 0xFFF5F5F5.toInt())
                    p.y += gap + 4
                }
                BlockType.RULE -> {
                    p.ensure(12f)
                    p.y += 6
                    p.canvas.drawLine(MARGIN, p.y, MARGIN + p.width, p.y, Paint().apply { color = 0xFFBBBBBB.toInt(); strokeWidth = 0.8f })
                    p.y += 6 + gap
                }
                BlockType.TABLE -> {
                    drawTable(p, Table.parse(c), body, mono, lineMult)
                    p.y += gap
                }
            }
        }
        pdf.finishPage(p.page)
        val out = ByteArrayOutputStream()
        pdf.writeTo(out)
        pdf.close()
        return out.toByteArray()
    }

    private fun drawTable(p: Pager, t: Table, body: TextPaint, mono: Typeface, lineMult: Float) {
        val cols = t.columns.coerceAtLeast(1)
        val colW = p.width / cols
        val line = Paint().apply { color = 0xFF999999.toInt(); strokeWidth = 0.6f; style = Paint.Style.STROKE }
        val head = Paint().apply { color = 0xFFEEEEEE.toInt() }
        val bold = TextPaint(body).apply { typeface = Typeface.create(body.typeface, Typeface.BOLD) }
        t.rows.forEachIndexed { r, row ->
            val layouts = (0 until cols).map { c ->
                val align = when (t.aligns.getOrNull(c)) {
                    Table.Align.CENTER -> Layout.Alignment.ALIGN_CENTER
                    Table.Align.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                    else -> Layout.Alignment.ALIGN_NORMAL
                }
                layout(spanned(row.getOrElse(c) { "" }, mono), if (r == 0) bold else body, (colW - 8).toInt(), lineMult, align)
            }
            val h = (layouts.maxOf { it.height } + 8).toFloat()
            p.ensure(h)
            for (c in 0 until cols) {
                val x = MARGIN + c * colW
                val rect = RectF(x, p.y, x + colW, p.y + h)
                if (r == 0) p.canvas.drawRect(rect, head)
                p.canvas.drawRect(rect, line)
                p.canvas.save()
                p.canvas.translate(x + 4, p.y + 4)
                layouts[c].draw(p.canvas)
                p.canvas.restore()
            }
            p.y += h
        }
    }

    private fun drawImage(p: Pager, bytes: ByteArray?) {
        if (bytes == null) return
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0) return
        var sample = 1
        while (o.outWidth / sample > 1600) sample *= 2
        val bmp: Bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
        val maxH = (p.bottom - MARGIN) * 0.9f
        var w = p.width
        var h = bmp.height * (w / bmp.width)
        if (h > maxH) {
            w *= maxH / h
            h = maxH
        }
        p.ensure(h)
        p.canvas.drawBitmap(bmp, null, RectF(MARGIN, p.y, MARGIN + w, p.y + h), Paint(Paint.FILTER_BITMAP_FLAG))
        p.y += h + 4
        bmp.recycle()
    }
}
