package jp.okame.yano.data

import android.content.Context
import jp.okame.yano.core.Cached
import jp.okame.yano.core.ResultStore
import org.json.JSONObject
import java.io.File

/**
 * 判定結果のキャッシュ（既定 8 日 = 出品期間の最長 7 日＋余裕）。
 * 判定できなかった商品は覚えないので、もう一度「探す」と不明分だけ調べ直す。
 */
class CacheStore(context: Context, private val days: () -> Int) : ResultStore {
    private val file = File(context.filesDir, "judge_cache.json")
    private val map = HashMap<String, Triple<Boolean, Long?, Long>>()
    private var dirty = 0

    init {
        runCatching {
            val o = JSONObject(file.readText())
            val limit = System.currentTimeMillis() - days() * 86_400_000L
            for (k in o.keys()) {
                val e = o.getJSONObject(k)
                val at = e.getLong("at")
                if (at >= limit) map[k] = Triple(e.getBoolean("ae"), if (e.has("end")) e.getLong("end") else null, at)
            }
        }
    }

    @Synchronized override fun get(id: String): Cached? {
        val e = map[id] ?: return null
        if (e.third < System.currentTimeMillis() - days() * 86_400_000L) return null
        return Cached(e.first, e.second)
    }

    @Synchronized override fun put(id: String, autoExtend: Boolean, endTime: Long?) {
        map[id] = Triple(autoExtend, endTime, System.currentTimeMillis())
        if (++dirty >= 25) save()
    }

    @Synchronized fun save() {
        dirty = 0
        val limit = System.currentTimeMillis() - days() * 86_400_000L
        val o = JSONObject()
        for ((k, v) in map) if (v.third >= limit) o.put(k, JSONObject().put("ae", v.first).put("at", v.third).apply { v.second?.let { put("end", it) } })
        runCatching { file.writeText(o.toString()) }
    }

    @Synchronized fun clear() {
        map.clear()
        file.delete()
    }

    @Synchronized fun size() = map.size
}
