package jp.okame.yano.data

import android.content.Context
import jp.okame.yano.core.Rules
import jp.okame.yano.core.RunSettings

/** 調べる範囲。かんたん表示の既定は PAGES_200。 */
enum class Range(val label: String, val maxItems: Int, val maxPages: Int) {
    PAGE("このページのみ", 100, 1),
    PAGES_200("このページと次の数ページ（最大200件）", 200, 50),
    PAGES_500("最大500件", 500, 50),
    ALL("全ページ（最大1000件）", 1000, 50),
}

enum class Sort(val label: String) { ENDING("終了が近い順"), CHEAP("安い順"), EXPENSIVE("高い順"), BIDS("入札が多い順") }

/** 設定（端末内）。かんたん表示では範囲以外を見せない。 */
class Prefs(context: Context) {
    private val p = context.getSharedPreferences("yano_settings", Context.MODE_PRIVATE)
    private val app = context.applicationContext

    var range: Range
        get() = Range.entries.getOrElse(p.getInt("range", Range.PAGES_200.ordinal)) { Range.PAGES_200 }
        set(v) = p.edit().putInt("range", v.ordinal).apply()
    var concurrency: Int
        get() = p.getInt("concurrency2", 2)
        set(v) = p.edit().putInt("concurrency2", v).apply()
    var intervalMs: Int
        get() = p.getInt("interval2", 1000)
        set(v) = p.edit().putInt("interval2", v).apply()
    var cacheDays: Int
        get() = p.getInt("cacheDays", 8)
        set(v) = p.edit().putInt("cacheDays", v).apply()
    /** 残り時間での絞り込み（時間）。0 = 絞り込まない。 */
    var withinHours: Int
        get() = p.getInt("withinHours", 0)
        set(v) = p.edit().putInt("withinHours", v).apply()
    var showReasons: Boolean
        get() = p.getBoolean("showReasons", false)
        set(v) = p.edit().putBoolean("showReasons", v).apply()
    var notifyBeforeEnd: Boolean
        get() = p.getBoolean("notifyBeforeEnd", true)
        set(v) = p.edit().putBoolean("notifyBeforeEnd", v).apply()
    /** デバッグ用の動作ログ表示（一時機能）。 */
    var debugLog: Boolean
        get() = p.getBoolean("debugLog", false)
        set(v) = p.edit().putBoolean("debugLog", v).apply()
    var guideDone: Boolean
        get() = p.getBoolean("guideDone", false)
        set(v) = p.edit().putBoolean("guideDone", v).apply()
    var sort: Sort
        get() = Sort.entries.getOrElse(p.getInt("sort", 0)) { Sort.ENDING }
        set(v) = p.edit().putInt("sort", v.ordinal).apply()
    var buyNowOnly: Boolean
        get() = p.getBoolean("buyNowOnly", false)
        set(v) = p.edit().putBoolean("buyNowOnly", v).apply()

    /** P7: 利用者が書き換えたルール（null なら同梱の既定）。 */
    var customRules: String?
        get() = p.getString("customRules", null)
        set(v) = p.edit().putString("customRules", v).apply()

    fun defaultRulesJson(): String = app.assets.open("yano-rules.json").bufferedReader().use { it.readText() }

    /** 使うルール。書き換えたものが壊れていたら既定に戻す。 */
    fun rules(): Rules = customRules?.let { runCatching { Rules.parse(it) }.getOrNull() } ?: Rules.parse(defaultRulesJson())

    fun runSettings(range: Range = this.range) = RunSettings(
        maxItems = range.maxItems,
        maxPages = range.maxPages,
        concurrency = concurrency,
        intervalMs = intervalMs.toLong(),
    )

    /** ボタンの下に出す所要時間の目安。 */
    fun estimate(range: Range = this.range): String {
        val perItem = 0.8 + intervalMs / 1000.0
        val sec = range.maxPages.coerceAtMost((range.maxItems + 99) / 100) * 1.5 + range.maxItems * perItem / concurrency
        return if (sec < 60) "1分以内" else "約${Math.round(sec / 60)}分"
    }
}
