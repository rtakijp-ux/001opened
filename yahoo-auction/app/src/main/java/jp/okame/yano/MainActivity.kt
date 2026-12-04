package jp.okame.yano

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import jp.okame.yano.ui.App
import jp.okame.yano.ui.YanoTheme
import org.json.JSONArray

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    lateinit var browser: WebView
        private set

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        browser = newWebView(this).apply {
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    vm.pageLoaded = false
                    vm.pageUrl = url
                }

                override fun onPageFinished(view: WebView, url: String) {
                    vm.pageLoaded = true
                    vm.pageUrl = url
                    vm.pageTitle = view.title.orEmpty()
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val u = request.url
                    // ヤフオク・Yahoo!（ログイン）以外はブラウザアプリへ
                    if (u.host?.endsWith("yahoo.co.jp") == true) return false
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, u)) }
                    return true
                }
            }
            if (savedInstanceState != null) restoreState(savedInstanceState)
            if (url == null) loadUrl("https://auctions.yahoo.co.jp/")
        }
        handleIntent(intent)
        setContent {
            YanoTheme {
                BackHandler {
                    if (!vm.back()) {
                        if (browser.canGoBack()) browser.goBack() else finish()
                    }
                }
                App(vm, this)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** 終了間近の通知から開かれたら、その商品の画面を出す。 */
    private fun handleIntent(intent: Intent?) {
        intent?.data?.toString()?.takeIf { it.contains("/jp/auction/") }?.let { vm.openUrl(it) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        browser.saveState(outState)
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        browser.destroy()
        super.onDestroy()
    }

    /** いま画面に出ているページの HTML（アプリ側取得で 0 件だったときの予備）を受け取る。 */
    fun readDom(callback: (String?) -> Unit) {
        browser.evaluateJavascript("document.documentElement.outerHTML") { v ->
            callback(runCatching { JSONArray("[$v]").getString(0) }.getOrNull())
        }
    }

    companion object {
        @SuppressLint("SetJavaScriptEnabled")
        fun newWebView(activity: ComponentActivity): WebView = WebView(activity).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = AppViewModel.UA
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        }
    }
}
