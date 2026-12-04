package jp.okame.yano.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** P4: 保存した検索。開いたときに「新着を確認」で、前回見ていない「自動延長なし」だけを出す（自動の定期取得はしない）。 */
data class SavedSearch(val id: Long, val name: String, val url: String, val seen: Set<String>, val lastChecked: Long)

class SavedSearches(context: Context) {
    private val p = context.getSharedPreferences("yano_saved", Context.MODE_PRIVATE)

    fun all(): List<SavedSearch> = runCatching {
        val a = JSONArray(p.getString("list", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val s = o.optJSONArray("seen") ?: JSONArray()
            SavedSearch(o.getLong("id"), o.getString("name"), o.getString("url"), (0 until s.length()).map { s.getString(it) }.toSet(), o.optLong("last"))
        }
    }.getOrDefault(emptyList())

    private fun write(list: List<SavedSearch>) {
        val a = JSONArray()
        list.forEach { s ->
            a.put(JSONObject().put("id", s.id).put("name", s.name).put("url", s.url).put("last", s.lastChecked).put("seen", JSONArray(s.seen.toList().takeLast(3000))))
        }
        p.edit().putString("list", a.toString()).apply()
    }

    fun add(name: String, url: String) = write(all() + SavedSearch(System.currentTimeMillis(), name, url, emptySet(), 0))

    fun remove(id: Long) = write(all().filterNot { it.id == id })

    fun markSeen(id: Long, ids: Collection<String>) =
        write(all().map { if (it.id == id) it.copy(seen = it.seen + ids, lastChecked = System.currentTimeMillis()) else it })

    companion object {
        /** 検索 URL から分かりやすい名前（キーワード）を作る。 */
        fun nameFor(url: String, title: String?): String {
            val q = Regex("[?&]p=([^&]+)").find(url)?.groupValues?.get(1)
            val kw = q?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
            return kw?.takeIf { it.isNotBlank() } ?: title?.substringBefore(" - ")?.take(30) ?: "保存した検索"
        }
    }
}
