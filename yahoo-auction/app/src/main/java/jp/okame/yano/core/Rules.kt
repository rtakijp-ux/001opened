package jp.okame.yano.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * 抽出・判定のルール（shared/yano-rules.json と同じ形）。P7 で利用者が JSON を書き換えられる。
 */
data class Rules(
    val version: String,
    val cardSelectors: List<String>,
    val linkSelector: String,
    val nextSelectors: List<String>,
    val nextTexts: List<String>,
    val auctionIdPattern: Regex,
    val totalPatterns: List<Regex>,
    val perPage: Int,
    val offsetParam: String,
    val perPageParam: String,
    val keyword: String,
    val textPatterns: List<Regex>,
    val jsonPatterns: List<Regex>,
    val blockedPatterns: List<String>,
    val endedPatterns: List<String>,
    val loginHosts: List<String>,
    val endTimePatterns: List<Regex>,
    val raw: String,
) {
    companion object {
        /** JSON からルールを作る。形が壊れていれば IllegalArgumentException（メッセージは日本語）。 */
        fun parse(json: String): Rules {
            val o = try {
                JSONObject(json)
            } catch (e: Exception) {
                throw IllegalArgumentException("JSON として読めません: ${e.message}")
            }
            fun JSONObject.obj(k: String) = optJSONObject(k) ?: throw IllegalArgumentException("「$k」がありません")
            fun JSONObject.strs(k: String): List<String> {
                val a: JSONArray = optJSONArray(k) ?: throw IllegalArgumentException("「$k」（配列）がありません")
                return (0 until a.length()).map { a.getString(it) }
            }
            fun JSONObject.str(k: String) = optString(k).ifEmpty { throw IllegalArgumentException("「$k」がありません") }
            fun re(p: String) = try {
                Regex(p)
            } catch (e: Exception) {
                throw IllegalArgumentException("正規表現が不正です: $p")
            }
            val s = o.obj("search")
            val j = o.obj("judge")
            return Rules(
                version = o.optString("version", "?"),
                cardSelectors = s.strs("cardSelectors"),
                linkSelector = s.str("linkSelector"),
                nextSelectors = s.strs("nextSelectors"),
                nextTexts = if (s.has("nextTexts")) s.strs("nextTexts") else listOf("次へ", "次のページ"),
                auctionIdPattern = re(s.str("auctionIdPattern")),
                totalPatterns = s.strs("totalPatterns").map(::re),
                perPage = s.optInt("perPage", 100).coerceIn(10, 100),
                offsetParam = s.optString("offsetParam", "b"),
                perPageParam = s.optString("perPageParam", "n"),
                keyword = j.str("keyword"),
                textPatterns = j.strs("textPatterns").map(::re),
                jsonPatterns = j.strs("jsonPatterns").map(::re),
                blockedPatterns = if (j.has("blockedPatterns")) j.strs("blockedPatterns") else emptyList(),
                endedPatterns = j.strs("endedPatterns"),
                loginHosts = j.strs("loginHosts"),
                endTimePatterns = j.strs("endTimePatterns").map(::re),
                raw = json,
            )
        }
    }
}
