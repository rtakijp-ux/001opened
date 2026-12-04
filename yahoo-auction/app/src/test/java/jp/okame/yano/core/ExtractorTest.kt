package jp.okame.yano.core

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtractorTest {
    private val rules = TestFiles.rules()

    private class MemStore : ResultStore {
        val map = HashMap<String, Cached>()
        override fun get(id: String) = map[id]
        override fun put(id: String, autoExtend: Boolean, endTime: Long?) { map[id] = Cached(autoExtend, endTime) }
    }

    private fun item(id: String) = Item(id, "https://page.auctions.yahoo.co.jp/jp/auction/$id", id, "", "", false, 0, "1日")

    private fun ok(body: String, url: String = "https://page.auctions.yahoo.co.jp/x") = FetchResult(200, body, body.length, 10, url)

    @Test fun retriesHttpErrorsThenSucceedsAndCaches() = runTest {
        val calls = HashMap<String, Int>()
        val fetcher = Fetcher { url, _ ->
            val n = (calls[url] ?: 0) + 1
            calls[url] = n
            when {
                url.endsWith("a1") -> ok("<dt>自動延長</dt><dd>なし</dd>")
                url.endsWith("a2") && n < 3 -> FetchResult(403, "", 0, 5, url)
                url.endsWith("a2") -> ok("<th>自動延長</th><td>あり</td>")
                else -> ok("<p>説明のみ</p>")
            }
        }
        val store = MemStore()
        val log = RunLog(0, "test", rules.version)
        val ex = Extractor(fetcher, rules, RunSettings(concurrency = 2, intervalMs = 10, pauseBaseMs = 100), store, log) { testScheduler.currentTime }
        val r = ex.judgeAll(listOf(item("a1"), item("a2"), item("a3")))
        assertEquals(listOf(Verdict.NASHI, Verdict.ARI, Verdict.UNKNOWN), r.map { it.verdict })
        assertEquals(3, calls.keys.first { it.endsWith("a2") }.let { calls[it] })
        assertEquals(2, calls.keys.first { it.endsWith("a3") }.let { calls[it] }) // 記載なしは 1 回だけ再試行
        assertEquals(2, store.map.size)
        assertTrue(log.pauses >= 1)
        val s = log.summary().joinToString("\n") { it.title + ":" + it.lines.joinToString("|") }
        assertTrue(s, s.contains("なし 1 / あり 1 / 不明 1"))
        assertTrue(s, s.contains("「自動延長」の文字なし ×1"))
        // 2 回目はキャッシュから
        val log2 = RunLog(0, "test", rules.version)
        val r2 = Extractor(fetcher, rules, RunSettings(intervalMs = 10), store, log2) { testScheduler.currentTime }.judgeAll(listOf(item("a1")))
        assertTrue(r2[0].fromCache)
    }

    @Test fun abortsAfterConsecutiveFailures() = runTest {
        var fetches = 0
        val fetcher = Fetcher { url, _ -> fetches++; FetchResult(429, "", 0, 1, url) }
        val log = RunLog(0, "test", rules.version)
        val ex = Extractor(fetcher, rules, RunSettings(concurrency = 1, intervalMs = 1, retryHttp = 0, abortAfter = 3, pauseBaseMs = 10), MemStore(), log) { testScheduler.currentTime }
        val r = ex.judgeAll((1..10).map { item("z$it") })
        assertTrue(r.all { it.verdict == Verdict.UNKNOWN })
        assertEquals(3, fetches)
        assertNotNull(log.judgeStop)
        assertEquals(7, r.count { it.reason == "打ち切りで未確認" })
    }

    @Test fun loginRedirectIsReported() = runTest {
        val fetcher = Fetcher { _, _ -> ok("<form>ログイン</form>", "https://login.yahoo.co.jp/config/login?.done=x") }
        val log = RunLog(0, "test", rules.version)
        val r = Extractor(fetcher, rules, RunSettings(retryHttp = 0), MemStore(), log) { testScheduler.currentTime }.judgeAll(listOf(item("q1")))
        assertEquals("ログイン画面に転送された", r[0].reason)
        assertTrue(RunLog.itemLine(log.itemsSnapshot()[0]).contains("転送先:login.yahoo.co.jp"))
    }

    @Test fun collectFollowsPagesAndStopsAtLimit() = runTest {
        fun page(from: Int, count: Int, next: Boolean) = buildString {
            append("<div>該当 250 件</div><ul>")
            for (i in from until from + count) append("<li class='Product'><a href='/jp/auction/x$i'>商品$i</a> 100円</li>")
            append("</ul>")
            if (next) append("<a rel='next' href='/search/search?p=a&b=${from + count}&n=100'>次へ</a>")
        }
        val urls = ArrayList<String>()
        val fetcher = Fetcher { url, _ ->
            urls += url
            val b = SearchParser.offsetOf(url, rules)
            ok(page(b, if (b > 200) 50 else 100, b <= 200), url)
        }
        val log = RunLog(0, "test", rules.version)
        val all = Extractor(fetcher, rules, RunSettings(maxItems = 1000, intervalMs = 1), MemStore(), log) { testScheduler.currentTime }
            .collect("https://auctions.yahoo.co.jp/search/search?p=a")
        assertEquals(250, all.items.size)
        assertEquals(250, all.total)
        assertTrue(all.stopReason, all.stopReason.startsWith("次ページなし"))
        assertTrue(urls[0].contains("n=100"))

        val limited = Extractor(fetcher, rules, RunSettings(maxItems = 150, intervalMs = 1), MemStore(), RunLog(0, "t", "r")) { testScheduler.currentTime }
            .collect("https://auctions.yahoo.co.jp/search/search?p=a")
        assertEquals(150, limited.items.size)
        assertTrue(limited.stopReason.startsWith("上限"))
    }

    @Test fun collectComputesOffsetWhenNoNextLink() = runTest {
        val fetcher = Fetcher { url, _ ->
            val b = SearchParser.offsetOf(url, rules)
            val count = if (b == 1) 100 else 10
            ok((b until b + count).joinToString("") { "<li class='Product'><a href='/jp/auction/y$it'>t</a></li>" }, url)
        }
        val log = RunLog(0, "test", rules.version)
        val c = Extractor(fetcher, rules, RunSettings(maxItems = 1000, intervalMs = 1), MemStore(), log) { testScheduler.currentTime }
            .collect("https://auctions.yahoo.co.jp/search/search?p=a")
        assertEquals(110, c.items.size)
        assertTrue(log.pagesSnapshot()[0].next.startsWith("計算(b=101)"))
    }

    @Test fun blockPageStopsEverythingAtOnce() = runTest {
        var fetches = 0
        val blockedHtml = TestFiles.fixture("item_blocked.html")
        val fetcher = Fetcher { url, _ -> fetches++; FetchResult(200, blockedHtml, 100, 1, url) }
        val log = RunLog(0, "test", rules.version)
        val ex = Extractor(fetcher, rules, RunSettings(concurrency = 1, intervalMs = 1), MemStore(), log) { testScheduler.currentTime }
        val r = ex.judgeAll((1..10).map { item("k$it") })
        assertEquals(1, fetches)
        assertTrue(ex.blocked)
        assertTrue(r.all { it.reason!!.startsWith(Judge.BLOCKED) })
        assertTrue(log.judgeStop!!.startsWith(Judge.BLOCKED))
        // 一覧の段階でも同じ
        val log2 = RunLog(0, "test", rules.version)
        val c = Extractor(fetcher, rules, RunSettings(), MemStore(), log2) { testScheduler.currentTime }.collect("https://auctions.yahoo.co.jp/search/search?p=a")
        assertTrue(c.stopReason, c.stopReason.startsWith(Judge.BLOCKED))
        assertEquals(2, fetches)
    }
}
