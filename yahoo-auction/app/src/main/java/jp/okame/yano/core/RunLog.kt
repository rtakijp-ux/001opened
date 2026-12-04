package jp.okame.yano.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * デバッグ用の動作ログ（一時機能）。抽出 1 回分の、一覧の収集・各商品の取得と判定・再試行・打ち切りを記録する。
 * 画面ではスクショ 1〜2 枚で要点が伝わるよう「要約」と「詳細」に分けて見せる。
 */
class RunLog(val startedAt: Long, val appVersion: String, val rulesVersion: String) {
    data class PageLog(
        val no: Int, val url: String, val http: Int, val kb: Int, val ms: Long, val cards: Int, val selector: String?,
        val parsed: Int, val added: Int, val cumulative: Int, val total: Int?, val next: String, val note: String?,
    )

    data class ItemLog(
        val no: Int, val id: String, val http: Int, val kb: Int, val ms: Long, val attempts: Int,
        val verdict: Verdict, val source: String?, val snippet: String?, val reason: String?, val host: String?,
        val endTimeFound: Boolean,
    )

    enum class Kind { PAGE, OK, FAIL, EVENT }
    data class Line(val kind: Kind, val text: String)
    data class Section(val title: String, val lines: List<String>, val warn: Boolean = false)

    var settings: String = ""
    var source: String = ""
    var cookie: String = ""
    var collectStop: String? = null
    var judgeStop: String? = null
    var finishedAt: Long? = null
    var retries = 0
    var pauses = 0
    var pauseMs = 0L

    private val pages = ArrayList<PageLog>()
    private val items = ArrayList<ItemLog>()
    private val events = ArrayList<String>()

    @Synchronized fun page(p: PageLog) { pages += p }
    @Synchronized fun item(i: ItemLog) { items += i }
    @Synchronized fun event(now: Long, text: String) { events += "${secs(now - startedAt)} $text" }
    @Synchronized fun itemsSnapshot(): List<ItemLog> = items.toList()
    @Synchronized fun pagesSnapshot(): List<PageLog> = pages.toList()
    @Synchronized fun eventsSnapshot(): List<String> = events.toList()

    /** 進行中に画面下へ出す直近の数行。 */
    @Synchronized fun tail(n: Int): List<String> =
        (pages.takeLast(2).map(::pageLine) + items.takeLast(n).map(::itemLine) + events.takeLast(2)).takeLast(n)

    // ---------- 要約（スクショ 1 枚目） ----------

    @Synchronized fun summary(): List<Section> {
        val out = ArrayList<Section>()
        val fmt = SimpleDateFormat("M/d HH:mm:ss", Locale.JAPAN)
        val end = finishedAt
        out += Section(
            "実行",
            listOf(
                "${fmt.format(Date(startedAt))} 開始" + (end?.let { " / 所要 ${secs(it - startedAt)}" } ?: " / 実行中"),
                "アプリ $appVersion / ルール $rulesVersion",
                "対象: ${short(source)}",
                "設定: $settings",
                "ログインCookie: $cookie",
            ),
        )
        val got = pages.lastOrNull()?.cumulative ?: 0
        val total = pages.mapNotNull { it.total }.firstOrNull()
        val pageErr = pages.count { it.http != 200 }
        out += Section(
            "一覧の収集",
            listOf(
                "${pages.size}ページ取得 → ${got}件" + (if (pageErr > 0) "（HTTPエラー ${pageErr}ページ）" else ""),
                "Yahoo表示の総件数: " + (total?.let { "%,d件".format(it) } ?: "読めず"),
                "止まった理由: " + (collectStop ?: "-"),
            ) + pages.take(3).map(::pageLine) + (if (pages.size > 3) listOf("…ほか${pages.size - 3}ページ（詳細タブ）") else emptyList()),
            warn = total != null && got < total && collectStop?.startsWith("上限") != true,
        )
        val nashi = items.count { it.verdict == Verdict.NASHI }
        val ari = items.count { it.verdict == Verdict.ARI }
        val unknown = items.filter { it.verdict == Verdict.UNKNOWN }
        val cache = items.count { it.http == HTTP_CACHE }
        out += Section(
            "判定",
            listOf(
                "${items.size}件: なし $nashi / あり $ari / 不明 ${unknown.size}（キャッシュ $cache）",
                "根拠: " + items.filter { it.source != null }.groupingBy { it.source!! }.eachCount().entries.joinToString(" / ") { "${it.key} ${it.value}" }.ifEmpty { "-" },
                "再試行 ${retries}回 / 一時停止 ${pauses}回（計${pauseMs / 1000}秒）",
                "打ち切り: " + (judgeStop ?: "なし"),
                "平均 ${avgMs()}ms・${avgKb()}KB/件（通信した分）",
            ),
            warn = judgeStop != null,
        )
        if (unknown.isNotEmpty()) {
            val byReason = unknown.groupingBy { it.reason ?: "?" }.eachCount().entries.sortedByDescending { it.value }
            out += Section(
                "不明の内訳",
                byReason.map { "${it.key} ×${it.value}" } +
                    byReason.take(4).flatMap { r -> unknown.filter { (it.reason ?: "?") == r.key }.take(2).map(::itemLine) },
                warn = true,
            )
        }
        val samples = items.filter { it.verdict != Verdict.UNKNOWN && it.http != HTTP_CACHE }.distinctBy { it.verdict to it.source }.take(3)
        if (samples.isNotEmpty()) out += Section("判定根拠の例", samples.map(::itemLine))
        val ev = events.takeLast(4)
        if (ev.isNotEmpty()) out += Section("最近の出来事", ev)
        return out
    }

    // ---------- 詳細（スクショ 2 枚目以降） ----------

    @Synchronized fun detail(): List<Line> =
        pages.map { Line(Kind.PAGE, pageLine(it)) } +
            events.map { Line(Kind.EVENT, it) } +
            items.map { Line(if (it.verdict == Verdict.UNKNOWN) Kind.FAIL else Kind.OK, itemLine(it)) }

    fun asText(): String = buildString {
        appendLine("【ヤフオク 自動延長なし抽出 動作ログ】")
        summary().forEach { s ->
            appendLine("■ ${s.title}")
            s.lines.forEach { appendLine("  $it") }
        }
        appendLine("■ 詳細")
        detail().forEach { appendLine("  ${it.text}") }
    }

    private fun avgMs() = items.filter { it.http != HTTP_CACHE }.map { it.ms }.average().let { if (it.isNaN()) 0 else it.toLong() }
    private fun avgKb() = items.filter { it.http != HTTP_CACHE }.map { it.kb }.average().let { if (it.isNaN()) 0 else it.toInt() }

    companion object {
        const val HTTP_CACHE = -1
        const val HTTP_IO = 0

        fun secs(ms: Long): String = if (ms >= 60_000) "${ms / 60_000}分${(ms % 60_000) / 1000}秒" else "%.1f秒".format(ms / 1000.0)

        fun short(url: String): String = url.removePrefix("https://").removePrefix("auctions.yahoo.co.jp").let { if (it.length > 70) it.take(70) + "…" else it }

        fun http(code: Int) = when (code) {
            HTTP_CACHE -> "キャッシュ"
            HTTP_IO -> "通信失敗"
            else -> "HTTP$code"
        }

        fun pageLine(p: PageLog) = "P${p.no} ${http(p.http)} ${p.kb}KB ${p.ms}ms カード${p.cards}" +
            (p.selector?.let { "($it)" } ?: "") + " 新規${p.added}/${p.parsed} 累計${p.cumulative}" +
            (p.total?.let { " 総数%,d".format(it) } ?: "") + " 次:${p.next}" + (p.note?.let { " ※$it" } ?: "")

        fun itemLine(i: ItemLog): String {
            val v = when (i.verdict) {
                Verdict.NASHI -> "なし"
                Verdict.ARI -> "あり"
                Verdict.UNKNOWN -> "不明"
            }
            val head = "#%03d %s %s".format(i.no, i.id, http(i.http))
            if (i.http == HTTP_CACHE) return "$head → $v"
            val body = " ${i.kb}KB ${i.ms}ms 試${i.attempts} → $v" + (i.source?.let { "[$it]" } ?: "")
            val why = i.reason?.let { " 理由:$it" } ?: ""
            val host = i.host?.takeIf { !it.startsWith("page.auctions") }?.let { " 転送先:$it" } ?: ""
            val snip = i.snippet?.takeIf { it.isNotBlank() }?.let { " 「${it.take(40)}」" } ?: ""
            return head + body + why + host + snip + (if (i.endTimeFound) " 終了日時○" else "")
        }
    }
}
