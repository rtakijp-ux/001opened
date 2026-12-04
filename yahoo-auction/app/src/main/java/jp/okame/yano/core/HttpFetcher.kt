package jp.okame.yano.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class FetchResult(
    /** HTTP ステータス。通信そのものが失敗したら 0。 */
    val code: Int,
    val body: String,
    val bytes: Int,
    val ms: Long,
    val finalUrl: String,
    val error: String? = null,
)

fun interface Fetcher {
    /** stopWhen が true を返した時点で読み込みを打ち切ってよい（画像・広告まで読まない）。 */
    suspend fun fetch(url: String, stopWhen: ((String) -> Boolean)?): FetchResult
}

/** アプリ側（WebView の外）で取得する。CORS の制約を受けず、WebView のログイン Cookie を付ける。 */
class HttpFetcher(
    private val userAgent: String,
    private val cookies: (String) -> String?,
    private val maxBytes: Int = 2_000_000,
) : Fetcher {
    override suspend fun fetch(url: String, stopWhen: ((String) -> Boolean)?): FetchResult = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
                setRequestProperty("Accept-Language", "ja,en;q=0.5")
                cookies(url)?.let { setRequestProperty("Cookie", it) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val out = ByteArrayOutputStream()
            var text = ""
            if (stream != null) stream.use { ins ->
                val buf = ByteArray(16 * 1024)
                while (out.size() < maxBytes) {
                    val n = ins.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (stopWhen != null && code == 200) {
                        text = out.toString("UTF-8")
                        if (stopWhen(text)) break
                    }
                }
            }
            if (text.length < out.size() / 4 || stopWhen == null) text = out.toString("UTF-8")
            FetchResult(code, text, out.size(), System.currentTimeMillis() - t0, conn.url.toString())
        } catch (e: Exception) {
            FetchResult(0, "", 0, System.currentTimeMillis() - t0, url, e.javaClass.simpleName + (e.message?.let { ": ${it.take(60)}" } ?: ""))
        } finally {
            conn?.disconnect()
        }
    }
}
