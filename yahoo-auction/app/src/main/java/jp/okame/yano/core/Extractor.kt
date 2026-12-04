package jp.okame.yano.core

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class RunSettings(
    val maxItems: Int = 200,
    val maxPages: Int = 50,
    val concurrency: Int = 2,
    val intervalMs: Long = 1000,
    val retryHttp: Int = 2,
    val retryMissing: Int = 1,
    val pauseBaseMs: Long = 3_000,
    /** 連続でこの件数失敗したら、アクセス制限とみなして残りを打ち切る。 */
    val abortAfter: Int = 5,
) {
    fun describe() = "最大${maxItems}件・${maxPages}ページ / 同時$concurrency / 間隔${intervalMs}ms / 再試行 HTTP${retryHttp}回・記載なし${retryMissing}回 / 連続失敗${abortAfter}で打ち切り"
}

data class Cached(val autoExtend: Boolean, val endTime: Long?)

interface ResultStore {
    fun get(id: String): Cached?
    fun put(id: String, autoExtend: Boolean, endTime: Long?)
}

data class Progress(val phase: String, val done: Int, val total: Int, val nashi: Int = 0, val unknown: Int = 0)

data class Collected(val items: List<Item>, val total: Int?, val stopReason: String)

/** 一覧の収集と、各商品の自動延長判定。通信は Fetcher 経由（テストでは偽物を渡す）。 */
class Extractor(
    private val fetcher: Fetcher,
    private val rules: Rules,
    private val settings: RunSettings,
    private val store: ResultStore,
    val log: RunLog,
    private val now: () -> Long = System::currentTimeMillis,
) {
    @Volatile private var pauseUntil = 0L

    /** Yahoo のブロックページが出たら true。以後は 1 件も取りに行かない。 */
    @Volatile var blocked = false
        private set

    private fun markBlocked(where: String) {
        if (blocked) return
        blocked = true
        log.event(now(), "Yahooのアクセス制限ページを検出（$where）→ 直ちに全体を停止")
    }

    private suspend fun waitPause() {
        val w = pauseUntil - now()
        if (w > 0) delay(w)
    }

    private fun pause(ms: Long, why: String) {
        val until = now() + ms
        if (until > pauseUntil) {
            pauseUntil = until
            log.pauses++
            log.pauseMs += ms
            log.event(now(), "一時停止 ${ms / 1000}秒（$why）")
        }
    }

    // ------------------------------------------------------------ 一覧の収集

    /**
     * @param domHtml いま画面に出ているページの HTML。アプリ側の取得で 1 ページ目が 0 件だったときの予備。
     */
    suspend fun collect(startUrl: String, domHtml: String? = null, onProgress: (Progress) -> Unit = {}): Collected {
        log.source = startUrl
        val seen = LinkedHashMap<String, Item>()
        var url = if (settings.maxPages > 1) SearchParser.setParam(startUrl, rules.perPageParam, rules.perPage.toString()) else startUrl
        var total: Int? = null
        var pageNo = 0
        var stop: String
        while (true) {
            pageNo++
            onProgress(Progress("一覧を集めています（${pageNo}ページ目）", seen.size, settings.maxItems))
            var r = fetcher.fetch(url, null)
            if (Judge.isBlocked(r.body, rules)) {
                markBlocked("一覧${pageNo}ページ目")
                log.page(RunLog.PageLog(pageNo, url, r.code, r.bytes / 1024, r.ms, 0, null, 0, 0, seen.size, null, "-", Judge.BLOCKED))
                stop = "${Judge.BLOCKED}（ブロックページ）"
                break
            }
            if (r.code != 200) {
                log.retries++
                pause(settings.pauseBaseMs, "一覧ページが ${RunLog.http(r.code)}")
                waitPause()
                r = fetcher.fetch(url, null)
            }
            if (Judge.isBlocked(r.body, rules)) {
                markBlocked("一覧${pageNo}ページ目・再試行")
                stop = "${Judge.BLOCKED}（ブロックページ）"
                break
            }
            if (r.code != 200) {
                log.page(RunLog.PageLog(pageNo, url, r.code, r.bytes / 1024, r.ms, 0, null, 0, 0, seen.size, null, "-", r.error))
                stop = "一覧ページが ${RunLog.http(r.code)}" + (r.error?.let { "（$it）" } ?: "")
                break
            }
            var p = SearchParser.parse(r.body, r.finalUrl, rules)
            var fallbackNote: String? = null
            if (p.items.isEmpty() && pageNo == 1 && domHtml != null) {
                val d = SearchParser.parse(domHtml, r.finalUrl, rules)
                fallbackNote = "アプリ取得は0件（カード候補${p.cardsFound}個）→画面のHTMLで${d.items.size}件"
                if (d.items.isNotEmpty()) p = d
            }
            if (total == null) total = p.total
            var added = 0
            for (it in p.items) {
                if (seen.size >= settings.maxItems) break
                if (seen.putIfAbsent(it.id, it) == null) added++
            }
            val tot = total
            val computed = p.items.size >= rules.perPage * 8 / 10 || (tot != null && seen.size < tot)
            val next: String?
            val nextDesc: String
            if (p.next != null) {
                next = p.next
                nextDesc = "リンク"
            } else if (computed && p.items.isNotEmpty()) {
                val off = SearchParser.offsetOf(url, rules) + p.items.size
                next = SearchParser.withOffset(url, rules, off)
                nextDesc = "計算(${rules.offsetParam}=$off)"
            } else {
                next = null
                nextDesc = "なし"
            }
            val host = hostOf(r.finalUrl)
            val note = fallbackNote ?: if (host != null && host != hostOf(url)) "転送先 $host" else if (p.items.isEmpty()) "ページ名「${p.pageTitle.take(20)}」 ${p.diagnosis.orEmpty()}" else null
            log.page(RunLog.PageLog(pageNo, url, 200, r.bytes / 1024, r.ms, p.cardsFound, p.selector, p.items.size, added, seen.size, p.total, nextDesc, note))
            stop = when {
                p.items.isEmpty() -> "商品が0件のページ（カード候補${p.cardsFound}個。検索結果の画面か、ページ構造の変化を確認）"
                seen.size >= settings.maxItems -> "上限${settings.maxItems}件に到達"
                added == 0 -> "新しい商品なし（同じ商品の繰り返し）"
                pageNo >= settings.maxPages -> "ページ数の上限（${settings.maxPages}ページ）"
                next == null -> "次ページなし（最後のページ）"
                next == url -> "次ページが同じURL"
                else -> ""
            }
            if (stop.isNotEmpty()) break
            url = next!!
            delay(settings.intervalMs + 300)
        }
        log.collectStop = stop
        log.event(now(), "一覧の収集を終了: ${seen.size}件（$stop）")
        return Collected(seen.values.toList(), total, stop)
    }

    // ------------------------------------------------------------ 判定

    suspend fun judgeAll(items: List<Item>, onProgress: (Progress) -> Unit = {}): List<Judged> = coroutineScope {
        val sem = Semaphore(settings.concurrency.coerceIn(1, 8))
        val done = AtomicInteger()
        val nashi = AtomicInteger()
        val unknown = AtomicInteger()
        val failStreak = AtomicInteger()
        val aborted = AtomicBoolean(false)
        val results = items.mapIndexed { idx, item ->
            async {
                sem.withPermit {
                    val j = if (aborted.get() || blocked) {
                        val why = if (blocked) "${Judge.BLOCKED}のため未確認" else "打ち切りで未確認"
                        log.item(RunLog.ItemLog(idx + 1, item.id, RunLog.HTTP_IO, 0, 0, 0, Verdict.UNKNOWN, null, null, why, null, false))
                        Judged(item, Verdict.UNKNOWN, reason = why)
                    } else {
                        judgeOne(idx + 1, item, failStreak)
                    }
                    if (blocked && log.judgeStop == null) log.judgeStop = "${Judge.BLOCKED}（ブロックページ）。残りは未確認"
                    if (failStreak.get() >= settings.abortAfter && aborted.compareAndSet(false, true)) {
                        log.judgeStop = "連続${settings.abortAfter}件失敗（アクセス制限の可能性）。残りは未確認"
                        log.event(now(), "打ち切り: ${log.judgeStop}")
                    }
                    if (j.verdict == Verdict.NASHI) nashi.incrementAndGet()
                    if (j.verdict == Verdict.UNKNOWN) unknown.incrementAndGet()
                    onProgress(Progress("自動延長を確認しています", done.incrementAndGet(), items.size, nashi.get(), unknown.get()))
                    j
                }
            }
        }.awaitAll()
        log.finishedAt = now()
        results
    }

    private suspend fun judgeOne(no: Int, item: Item, failStreak: AtomicInteger): Judged {
        store.get(item.id)?.let { c ->
            val v = if (c.autoExtend) Verdict.ARI else Verdict.NASHI
            log.item(RunLog.ItemLog(no, item.id, RunLog.HTTP_CACHE, 0, 0, 0, v, null, null, null, null, c.endTime != null))
            return Judged(item, v, c.endTime, fromCache = true)
        }
        var attempts = 0
        var missingTries = 0
        var httpTries = 0
        var totalMs = 0L
        while (true) {
            attempts++
            waitPause()
            if (blocked) {
                log.item(RunLog.ItemLog(no, item.id, RunLog.HTTP_IO, 0, totalMs, attempts - 1, Verdict.UNKNOWN, null, null, "${Judge.BLOCKED}のため未確認", null, false))
                return Judged(item, Verdict.UNKNOWN, reason = "${Judge.BLOCKED}のため未確認")
            }
            val r = fetcher.fetch(item.url) { Judge.decided(it, rules) }
            totalMs += r.ms
            delay(settings.intervalMs)
            val host = hostOf(r.finalUrl)
            val kb = r.bytes / 1024
            if (Judge.isBlocked(r.body, rules)) {
                markBlocked(item.id)
                log.item(RunLog.ItemLog(no, item.id, r.code, kb, totalMs, attempts, Verdict.UNKNOWN, null, null, Judge.BLOCKED, host, false))
                return Judged(item, Verdict.UNKNOWN, reason = Judge.BLOCKED)
            }
            fun fail(reason: String, snippet: String?): Judged {
                log.item(RunLog.ItemLog(no, item.id, r.code, kb, totalMs, attempts, Verdict.UNKNOWN, null, snippet, reason, host, false))
                return Judged(item, Verdict.UNKNOWN, reason = reason)
            }
            if (r.code == 200 && host != null && rules.loginHosts.any { host.endsWith(it) }) {
                failStreak.incrementAndGet()
                return fail("ログイン画面に転送された", null)
            }
            if (r.code == 200) {
                val o = Judge.judge(r.body, rules)
                if (o.autoExtend != null) {
                    failStreak.set(0)
                    val end = Judge.findEndTime(Judge.stripTags(r.body), rules, now())
                    store.put(item.id, o.autoExtend, end)
                    val v = if (o.autoExtend) Verdict.ARI else Verdict.NASHI
                    log.item(RunLog.ItemLog(no, item.id, 200, kb, totalMs, attempts, v, o.source, o.snippet, null, host, end != null))
                    return Judged(item, v, end)
                }
                failStreak.set(0)
                if (o.reason == "終了済み" || missingTries >= settings.retryMissing) return fail(o.reason ?: "記載なし", o.snippet)
                missingTries++
                log.retries++
                log.event(now(), "${item.id} 再試行（${o.reason}）")
                continue
            }
            val streak = failStreak.incrementAndGet()
            val why = RunLog.http(r.code) + (r.error?.let { " $it" } ?: "")
            if (httpTries >= settings.retryHttp) return fail(why, null)
            httpTries++
            log.retries++
            pause(settings.pauseBaseMs * httpTries, "${item.id} が $why・連続失敗$streak")
        }
    }

    private fun hostOf(url: String): String? = try {
        URI(url).host
    } catch (e: Exception) {
        null
    }
}
