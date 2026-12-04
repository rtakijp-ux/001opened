package jp.okame.yano.core

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/** 検索結果ページ 1 枚の読み取り結果。 */
data class SearchPage(
    val items: List<Item>,
    val next: String?,
    val total: Int?,
    /** 最後に試したカード候補セレクタに一致した要素数（0 件のときの手がかり）。 */
    val cardsFound: Int,
    val selector: String?,
    val pageTitle: String,
)

/** yano-core.js の parseSearchDocument と同じ手順（jsoup で同じ CSS セレクタを使う）。 */
object SearchParser {
    private val price = Regex("([0-9,]+\\s*円)")
    private val bidsA = Regex("入札\\s*([0-9]+)")
    private val bidsB = Regex("([0-9]+)\\s*件?入札")
    private val left = Regex("(?:残り)?\\s*([0-9]+\\s*(?:日|時間|分|秒))")
    private val spaces = Regex("[\\s　]+")

    fun parse(html: String, baseUrl: String, rules: Rules): SearchPage {
        val doc = Jsoup.parse(html, baseUrl)
        var items = emptyList<Item>()
        var cardsFound = 0
        var used: String? = null
        for (sel in rules.cardSelectors) {
            val cards = try {
                doc.select(sel)
            } catch (e: Exception) {
                continue
            }
            val seen = HashSet<String>()
            val got = ArrayList<Item>()
            for (card in cards) {
                val link = try {
                    card.selectFirst(rules.linkSelector)
                } catch (e: Exception) {
                    null
                } ?: continue
                val href = link.absUrl("href").ifEmpty { link.attr("href") }
                val id = link.attr("data-auction-id").ifEmpty { null }
                    ?: rules.auctionIdPattern.find(href)?.groupValues?.get(1) ?: continue
                if (!seen.add(id)) continue
                got += toItem(card, link, id)
            }
            cardsFound = cards.size
            if (got.isNotEmpty()) {
                items = got
                used = sel
                break
            }
        }
        var next: String? = null
        for (sel in rules.nextSelectors) {
            val a = try {
                doc.selectFirst(sel)
            } catch (e: Exception) {
                null
            } ?: continue
            val h = a.absUrl("href")
            if (h.isNotEmpty()) {
                next = h
                break
            }
        }
        val text = doc.body()?.text().orEmpty()
        var total: Int? = null
        for (re in rules.totalPatterns) {
            val v = re.find(html)?.groupValues?.get(1) ?: re.find(text)?.groupValues?.get(1) ?: continue
            total = v.replace(",", "").toIntOrNull()
            if (total != null) break
        }
        return SearchPage(items, next, total, cardsFound, used, doc.title())
    }

    private fun toItem(card: Element, link: Element, id: String): Item {
        val text = spaces.replace(card.text(), " ")
        val img = card.selectFirst("img")
        val title = link.attr("data-auction-title").ifEmpty { null }
            ?: link.attr("title").ifEmpty { null }
            ?: link.text().trim().ifEmpty { null }
            ?: img?.attr("alt")?.ifEmpty { null } ?: id
        val image = link.attr("data-auction-img").ifEmpty { null }
            ?: img?.attr("data-src")?.ifEmpty { null } ?: img?.attr("src").orEmpty()
        return Item(
            id = id,
            url = "https://page.auctions.yahoo.co.jp/jp/auction/$id",
            title = title,
            image = image,
            priceText = price.find(text)?.groupValues?.get(1).orEmpty(),
            buyNow = text.contains("即決"),
            bids = (bidsA.find(text) ?: bidsB.find(text))?.groupValues?.get(1)?.toIntOrNull() ?: 0,
            timeLeft = left.find(text)?.groupValues?.get(1).orEmpty(),
        )
    }

    /** 次ページのリンクが見つからないとき用: 表示位置パラメータ（b=）と件数（n=）を付け替えた URL。 */
    fun withOffset(url: String, rules: Rules, offset: Int): String =
        setParam(setParam(url, rules.offsetParam, offset.toString()), rules.perPageParam, rules.perPage.toString())

    fun offsetOf(url: String, rules: Rules): Int =
        Regex("[?&]${Regex.escape(rules.offsetParam)}=([0-9]+)").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 1

    fun setParam(url: String, key: String, value: String): String {
        val hashAt = url.indexOf('#')
        val base = if (hashAt >= 0) url.substring(0, hashAt) else url
        val re = Regex("([?&])${Regex.escape(key)}=[^&]*")
        return if (re.containsMatchIn(base)) re.replace(base) { "${it.groupValues[1]}$key=$value" }
        else base + (if (base.contains('?')) "&" else "?") + "$key=$value"
    }
}
