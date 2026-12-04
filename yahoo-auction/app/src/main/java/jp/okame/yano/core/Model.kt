package jp.okame.yano.core

/** 検索結果の 1 商品。 */
data class Item(
    val id: String,
    val url: String,
    val title: String,
    val image: String,
    val priceText: String,
    val buyNow: Boolean,
    val bids: Int,
    val timeLeft: String,
) {
    val price: Long? get() = Regex("[0-9,]+").find(priceText)?.value?.replace(",", "")?.toLongOrNull()
}

enum class Verdict { NASHI, ARI, UNKNOWN }

/** 判定後の商品。endTime は分かったときだけ（ミリ秒）。 */
data class Judged(
    val item: Item,
    val verdict: Verdict,
    val endTime: Long? = null,
    val fromCache: Boolean = false,
    /** 判定できなかった理由（専門的な内訳。詳しい設定・ログ向け）。 */
    val reason: String? = null,
) {
    /** 終了までの残り分（endTime があればそれ、なければ一覧の「残り」表示から推定）。 */
    fun minutesLeft(now: Long): Long? =
        endTime?.let { (it - now) / 60_000 } ?: TimeText.minutes(item.timeLeft)
}

object TimeText {
    /** 「2日」「5時間」「30分」「45秒」→ 分。読めなければ null。 */
    fun minutes(s: String): Long? {
        val m = Regex("([0-9]+)\\s*(日|時間|分|秒)").find(s) ?: return null
        val n = m.groupValues[1].toLong()
        return when (m.groupValues[2]) {
            "日" -> n * 1440
            "時間" -> n * 60
            "分" -> n
            else -> 0
        }
    }
}
