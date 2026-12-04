package com.okamejiiya.mdnote.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.okamejiiya.mdnote.data.Store
import com.okamejiiya.mdnote.md.Export
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** P9: KaTeX and mermaid are bundled as assets at build time (see app/build.gradle.kts). */
object Vendor {
    private var checked: Boolean? = null

    fun available(ctx: Context): Boolean = checked ?: try {
        (ctx.assets.list("vendor")?.contains("katex") == true)
    } catch (_: Exception) {
        false
    }.also { checked = it }

    fun mermaidAvailable(ctx: Context): Boolean = try {
        ctx.assets.list("vendor/mermaid")?.contains("mermaid.min.js") == true
    } catch (_: Exception) {
        false
    }

    /** Scripts that render \( \), \[ \] and <pre class="mermaid"> in a page loaded from file:///android_asset/. */
    fun head(ctx: Context, dark: Boolean, withMermaid: Boolean): String {
        if (!available(ctx)) return ""
        val sb = StringBuilder()
        sb.append("<link rel=\"stylesheet\" href=\"vendor/katex/katex.min.css\">")
        sb.append("<script src=\"vendor/katex/katex.min.js\"></script>")
        sb.append("<script src=\"vendor/katex/contrib/auto-render.min.js\"></script>")
        if (withMermaid && mermaidAvailable(ctx)) sb.append("<script src=\"vendor/mermaid/mermaid.min.js\"></script>")
        sb.append("<script>window.mdRender=async function(){try{renderMathInElement(document.body,{delimiters:[")
        sb.append("{left:'\\\\[',right:'\\\\]',display:true},{left:'\\\\(',right:'\\\\)',display:false}],throwOnError:false});}catch(e){}")
        if (withMermaid) {
            sb.append("try{if(window.mermaid){mermaid.initialize({startOnLoad:false,theme:'").append(if (dark) "dark" else "default")
            sb.append("'});await mermaid.run({querySelector:'.mermaid'});}}catch(e){}")
        }
        sb.append("};</script>")
        return sb.toString()
    }
}

private class HeightBridge(val onHeight: (Float) -> Unit) {
    @JavascriptInterface
    fun height(h: Float) = onHeight(h)
}

/** A small WebView that shows math / diagrams inside 閲覧モード. Taps go to [onTap]. */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun RichWeb(fragment: String, dark: Boolean, textColor: String, fontPx: Float, withMermaid: Boolean, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var heightPx by remember { mutableFloatStateOf(0f) }
    val page = remember(fragment, dark, withMermaid, fontPx) {
        "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<style>html,body{margin:0;padding:0;background:transparent;color:$textColor;font-size:${fontPx}px;font-family:sans-serif;overflow:hidden}" +
            "p{margin:0}pre{margin:0;white-space:pre-wrap}.mermaid{text-align:center;background:transparent}.katex-display{margin:4px 0}</style>" +
            Vendor.head(ctx, dark, withMermaid) +
            "</head><body><div id=\"c\">" + fragment + "</div><script>" +
            "function report(){MdBridge.height(document.getElementById('c').getBoundingClientRect().height);}" +
            "(async function(){if(window.mdRender){await window.mdRender();}report();" +
            "if(window.ResizeObserver){new ResizeObserver(report).observe(document.getElementById('c'));}})();</script></body></html>"
    }
    AndroidView(
        factory = { c ->
            WebView(c).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean = true
                }
                addJavascriptInterface(HeightBridge { h -> post { heightPx = h } }, "MdBridge")
            }
        },
        update = { w ->
            if (w.tag != page) {
                w.tag = page
                w.loadDataWithBaseURL("file:///android_asset/", page, "text/html", "utf-8", null)
            }
            w.setOnTouchListener { v, ev ->
                if (ev.action == MotionEvent.ACTION_UP && ev.eventTime - ev.downTime < 400) {
                    v.performClick()
                    onTap()
                }
                false
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .then(if (heightPx > 0f) Modifier.height((heightPx + 2f).dp) else Modifier.heightIn(min = 24.dp)),
    )
}

/** P2: loading images referenced from the document. */
object Images {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun isRemote(src: String) = src.startsWith("http://") || src.startsWith("https://")

    private fun decode(bytes: ByteArray, maxW: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (o.outWidth / sample > maxW * 2) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Reads the image bytes, or null when they cannot be reached. */
    fun bytes(ctx: Context, store: Store, tree: Uri?, src: String, allowNet: Boolean): ByteArray? = try {
        when {
            src.startsWith("data:") -> Base64.decode(src.substringAfter(","), Base64.DEFAULT)
            isRemote(src) -> if (!allowNet) null else {
                val c = URL(src).openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.inputStream.use { it.readBytes() }
            }
            src.startsWith("content://") -> ctx.contentResolver.openInputStream(Uri.parse(src))?.use { it.readBytes() }
            tree != null -> store.resolveRelative(tree, src)?.let { u -> ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } }
            else -> null
        }
    } catch (_: Exception) {
        null
    }

    suspend fun load(ctx: Context, store: Store, tree: Uri?, src: String, allowNet: Boolean): ImageBitmap? {
        val key = "${tree ?: ""}|$src"
        cache.get(key)?.let { return it.asImageBitmap() }
        return withContext(Dispatchers.IO) {
            val b = bytes(ctx, store, tree, src, allowNet) ?: return@withContext null
            val bmp = decode(b, ctx.resources.displayMetrics.widthPixels) ?: return@withContext null
            cache.put(key, bmp)
            bmp.asImageBitmap()
        }
    }

    /** data: URI for exports (HTML / print), so the image travels with the file. */
    fun dataUri(ctx: Context, store: Store, tree: Uri?, src: String, allowNet: Boolean): String? {
        if (src.startsWith("data:")) return src
        val b = bytes(ctx, store, tree, src, allowNet) ?: return null
        val mime = when {
            src.endsWith(".png", true) -> "image/png"
            src.endsWith(".gif", true) -> "image/gif"
            src.endsWith(".webp", true) -> "image/webp"
            src.endsWith(".svg", true) -> "image/svg+xml"
            else -> "image/jpeg"
        }
        return "data:$mime;base64," + Base64.encodeToString(b, Base64.NO_WRAP)
    }
}

/** Shows one image of the document, or a short note why it cannot be shown. */
@Composable
fun MdImage(src: String, alt: String, store: Store, tree: Uri?, allowNet: Boolean, needFolder: Boolean, onAskFolder: () -> Unit) {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, src, tree, allowNet) { value = Images.load(ctx, store, tree, src, allowNet) }
    val bmp = img
    when {
        bmp != null -> Image(
            bitmap = bmp,
            contentDescription = alt.ifEmpty { "画像" },
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        )
        Images.isRemote(src) && !allowNet -> Text(
            "🖼 $alt（ネット上の画像は、設定の「ネット上の画像も表示する」をオンにすると表示されます）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        needFolder -> TextButton(onClick = onAskFolder) { Text("🖼 画像を表示するには、このファイルのフォルダを許可してください") }
        else -> Text(
            "🖼 $alt（画像が見つかりません: $src）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** HTML of one block for [RichWeb]. */
fun blockFragment(md: String): String = Export.bodyHtml(md) { null }
