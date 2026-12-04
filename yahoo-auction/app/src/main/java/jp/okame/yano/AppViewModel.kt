package jp.okame.yano

import android.app.Application
import android.webkit.CookieManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import jp.okame.yano.core.Extractor
import jp.okame.yano.core.HttpFetcher
import jp.okame.yano.core.Item
import jp.okame.yano.core.Judged
import jp.okame.yano.core.Progress
import jp.okame.yano.core.RunLog
import jp.okame.yano.core.Verdict
import jp.okame.yano.data.CacheStore
import jp.okame.yano.data.Prefs
import jp.okame.yano.data.SavedSearch
import jp.okame.yano.data.SavedSearches
import jp.okame.yano.data.Sort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Screen { BROWSER, RESULTS, SETTINGS, RULES, LOG, SAVED, ITEM }

/** 結果画面の見出し用。 */
data class RunInfo(
    val checked: Int,
    val total: Int?,
    val stopReason: String?,
    /** 保存した検索の新着確認なら、その検索。 */
    val saved: SavedSearch? = null,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    val saved = SavedSearches(app)
    private val cache = CacheStore(app) { prefs.cacheDays }

    var screen by mutableStateOf(Screen.BROWSER)
    private val backStack = ArrayList<Screen>()
    var openItem by mutableStateOf<Judged?>(null)

    var pageLoaded by mutableStateOf(false)
    var pageTitle by mutableStateOf("")
    var pageUrl by mutableStateOf("")

    var running by mutableStateOf(false)
    var progress by mutableStateOf<Progress?>(null)
    var liveLog by mutableStateOf<List<String>>(emptyList())

    var results by mutableStateOf<List<Judged>>(emptyList())
    var runInfo by mutableStateOf<RunInfo?>(null)
    var lastLog by mutableStateOf<RunLog?>(null)
    var message by mutableStateOf<String?>(null)
    var showGuide by mutableStateOf(!prefs.guideDone)
    /** 設定を変えたら増やして画面を作り直す。 */
    var settingsTick by mutableIntStateOf(0)

    private var job: Job? = null

    fun go(to: Screen) {
        if (to == screen) return
        backStack += screen
        screen = to
    }

    /** 戻れたら true。 */
    fun back(): Boolean {
        if (backStack.isEmpty()) return false
        screen = backStack.removeAt(backStack.lastIndex)
        return true
    }

    fun openItem(j: Judged) {
        openItem = j
        go(Screen.ITEM)
    }

    fun openUrl(url: String) {
        val id = Regex("/jp/auction/([A-Za-z]?[0-9]+)").find(url)?.groupValues?.get(1) ?: return
        val known = results.firstOrNull { it.item.id == id }
        openItem(known ?: Judged(Item(id, url, id, "", "", false, 0, ""), Verdict.NASHI))
    }

    fun touchSettings() {
        settingsTick++
    }

    // ---------------------------------------------------------------- 抽出

    private fun cookieSummary(): String {
        val c = CookieManager.getInstance().getCookie("https://auctions.yahoo.co.jp/").orEmpty()
        val names = c.split(';').map { it.substringBefore('=').trim() }.filter { it.isNotEmpty() }
        val login = names.any { it in setOf("T", "Y", "SSL") }
        return "${names.size}個" + (if (login) "（ログイン系あり）" else "（ログイン系なし＝未ログインの可能性）") +
            " 名前:" + names.take(8).joinToString(",")
    }

    /**
     * 抽出を始める。url は検索結果ページ、domHtml は画面に出ているページの HTML（予備）。
     * recheck を渡すと一覧は集めず、その商品だけ調べ直す（「もう一度確認」）。
     */
    fun start(url: String, domHtml: String?, savedSearch: SavedSearch? = null, recheck: List<Item>? = null) {
        if (running) return
        running = true
        message = null
        progress = Progress("準備しています", 0, 0)
        val rules = prefs.rules()
        val settings = prefs.runSettings()
        val log = RunLog(System.currentTimeMillis(), BuildConfig.VERSION_NAME, rules.version + if (prefs.customRules != null) "（書き換えあり）" else "")
        log.settings = settings.describe() + " / キャッシュ${prefs.cacheDays}日" + (if (recheck != null) " / もう一度確認 ${recheck.size}件" else "")
        log.cookie = cookieSummary()
        lastLog = log
        val fetcher = HttpFetcher(UA, cookies = { CookieManager.getInstance().getCookie(it) })
        val ex = Extractor(fetcher, rules, settings, cache, log)
        job = viewModelScope.launch {
            val ticker = launch {
                while (true) {
                    if (prefs.debugLog) liveLog = log.tail(5)
                    delay(500)
                }
            }
            try {
                val items: List<Item>
                var info: RunInfo
                if (recheck != null) {
                    log.source = runInfo?.saved?.url ?: url
                    items = recheck
                    info = runInfo ?: RunInfo(0, null, null)
                } else {
                    val c = withContext(Dispatchers.IO) { ex.collect(url, domHtml) { progress = it } }
                    items = c.items
                    info = RunInfo(c.items.size, c.total, c.stopReason, savedSearch)
                }
                if (ex.blocked) {
                    message = BLOCKED_MESSAGE
                    if (items.isEmpty()) return@launch
                }
                if (items.isEmpty()) {
                    message = "商品が見つかりませんでした。ヤフオクで検索して、検索結果の画面で押してください。" +
                        if (prefs.debugLog) "（理由は動作ログで確認できます）" else ""
                    return@launch
                }
                val judged = withContext(Dispatchers.IO) { ex.judgeAll(items) { progress = it } }
                withContext(Dispatchers.IO) { cache.save() }
                results = if (recheck != null) {
                    val byId = judged.associateBy { it.item.id }
                    results.map { byId[it.item.id] ?: it }
                } else judged
                if (savedSearch != null && recheck == null) {
                    saved.markSeen(savedSearch.id, items.map { it.id })
                }
                runInfo = info
                if (ex.blocked) message = BLOCKED_MESSAGE
                if (screen != Screen.RESULTS) go(Screen.RESULTS)
            } catch (e: CancellationException) {
                log.event(System.currentTimeMillis(), "利用者が中止")
                message = "中止しました"
                throw e
            } catch (e: Exception) {
                log.event(System.currentTimeMillis(), "エラー: ${e.javaClass.simpleName} ${e.message}")
                message = "うまく動きませんでした（${e.javaClass.simpleName}）"
            } finally {
                ticker.cancel()
                if (log.finishedAt == null) log.finishedAt = System.currentTimeMillis()
                liveLog = log.tail(5)
                running = false
                progress = null
                if (prefs.debugLog) saveLogText(log)
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    fun recheckUnknown() {
        val unknown = results.filter { it.verdict == Verdict.UNKNOWN }.map { it.item }
        if (unknown.isNotEmpty()) start(runInfo?.saved?.url ?: pageUrl, null, recheck = unknown)
    }

    /** 保存した検索の新着確認。画面の移動はせず、アプリ側の取得だけで一覧を集める。 */
    fun checkSaved(s: SavedSearch) = start(s.url, null, savedSearch = s)

    /** 結果画面に出す「自動延長なし」の並び（P3 の並べ替え・絞り込み、保存した検索なら新着のみ）。 */
    fun visibleResults(): List<Judged> {
        val now = System.currentTimeMillis()
        val seen = runInfo?.saved?.seen.orEmpty()
        val within = prefs.withinHours
        var list = results.filter { it.verdict == Verdict.NASHI && it.item.id !in seen }
        if (prefs.buyNowOnly) list = list.filter { it.item.buyNow }
        if (within > 0) list = list.filter { (it.minutesLeft(now) ?: Long.MAX_VALUE) <= within * 60L }
        return when (prefs.sort) {
            Sort.ENDING -> list.sortedBy { it.minutesLeft(now) ?: Long.MAX_VALUE }
            Sort.CHEAP -> list.sortedBy { it.item.price ?: Long.MAX_VALUE }
            Sort.EXPENSIVE -> list.sortedByDescending { it.item.price ?: -1 }
            Sort.BIDS -> list.sortedByDescending { it.item.bids }
        }
    }

    fun clearCache() {
        cache.clear()
        message = "覚えていた判定結果を消しました"
    }

    fun cacheSize() = cache.size()

    private val logFile = File(app.filesDir, "last_log.txt")

    private suspend fun saveLogText(log: RunLog) = withContext(Dispatchers.IO) {
        runCatching { logFile.writeText(log.asText()) }
    }

    /** アプリを開き直したあとでも前回のログを読めるように。 */
    fun savedLogText(): String? = runCatching { logFile.readText() }.getOrNull()

    companion object {
        const val BLOCKED_MESSAGE = "Yahoo!から一時的にアクセスを制限されたため、すぐに止めました。数時間あけてから、調べる範囲を「このページのみ」など小さくして試してください。"
        /** PC 版のページ構造で読むため、WebView も取得も PC の Chrome を名乗る。 */
        const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
