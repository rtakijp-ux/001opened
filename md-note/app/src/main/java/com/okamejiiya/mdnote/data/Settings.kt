package com.okamejiiya.mdnote.data

import com.okamejiiya.mdnote.md.DocStyle
import com.okamejiiya.mdnote.md.HeadingStyle
import org.json.JSONArray
import org.json.JSONObject

/** Everything in 表示の設定, saved as one JSON string. */
data class AppSettings(
    /** 0 = システムに合わせる, 1 = ライト, 2 = ダーク */
    val theme: Int = 0,
    /** 0 = 閲覧モード, 1 = 構文モード */
    val startMode: Int = 0,
    val autosave: Boolean = true,
    /** The one-question start screen was answered. */
    val firstRunDone: Boolean = false,
    /** Name of the chosen おまかせ設定, or "CUSTOM" after fine tuning. */
    val preset: String = "STANDARD",
    /** The simple "文字の大きさ" slider. */
    val textScale: Float = 1f,
    val style: DocStyle = DocStyle(),
    /** 8章: frequently used toolbar buttons move to the front. */
    val toolbarAutoOrder: Boolean = true,
    val toolUsage: Map<String, Int> = emptyMap(),
    /** P3: try Shift_JIS / EUC-JP when a file is not UTF-8. */
    val detectEncoding: Boolean = true,
    /** P4: tap a table to edit it in a grid. */
    val tableEditor: Boolean = true,
    /** P7: pinned files and allowed folders on the home screen. */
    val homeFolders: Boolean = true,
    /** P8: delete the 自動保存 copy after a manual save. */
    val deleteCopyAfterSave: Boolean = false,
    /** P9: render $math$ and mermaid diagrams. */
    val richRender: Boolean = true,
    /** P2: show images in 閲覧モード. */
    val showImages: Boolean = true,
    /** P2: also load images from the internet (off by default; the app is offline otherwise). */
    val netImages: Boolean = false,
) {
    val effectiveStyle: DocStyle get() = if (textScale == 1f) style else style.scaled(textScale)

    fun toJson(): String = JSONObject().apply {
        put("theme", theme)
        put("startMode", startMode)
        put("autosave", autosave)
        put("firstRunDone", firstRunDone)
        put("preset", preset)
        put("textScale", textScale.toDouble())
        put("style", styleToJson(style))
        put("toolbarAutoOrder", toolbarAutoOrder)
        put("toolUsage", JSONObject().apply { toolUsage.forEach { (k, v) -> put(k, v) } })
        put("detectEncoding", detectEncoding)
        put("tableEditor", tableEditor)
        put("homeFolders", homeFolders)
        put("deleteCopyAfterSave", deleteCopyAfterSave)
        put("richRender", richRender)
        put("showImages", showImages)
        put("netImages", netImages)
    }.toString()

    companion object {
        fun fromJson(s: String?): AppSettings {
            if (s.isNullOrBlank()) return AppSettings()
            return try {
                val o = JSONObject(s)
                val d = AppSettings()
                val usage = HashMap<String, Int>()
                o.optJSONObject("toolUsage")?.let { u -> u.keys().forEach { k -> usage[k] = u.optInt(k) } }
                AppSettings(
                    theme = o.optInt("theme", d.theme),
                    startMode = o.optInt("startMode", d.startMode),
                    autosave = o.optBoolean("autosave", d.autosave),
                    firstRunDone = o.optBoolean("firstRunDone", d.firstRunDone),
                    preset = o.optString("preset", d.preset),
                    textScale = o.optDouble("textScale", 1.0).toFloat(),
                    style = o.optJSONObject("style")?.let { styleFromJson(it) } ?: d.style,
                    toolbarAutoOrder = o.optBoolean("toolbarAutoOrder", d.toolbarAutoOrder),
                    toolUsage = usage,
                    detectEncoding = o.optBoolean("detectEncoding", d.detectEncoding),
                    tableEditor = o.optBoolean("tableEditor", d.tableEditor),
                    homeFolders = o.optBoolean("homeFolders", d.homeFolders),
                    deleteCopyAfterSave = o.optBoolean("deleteCopyAfterSave", d.deleteCopyAfterSave),
                    richRender = o.optBoolean("richRender", d.richRender),
                    showImages = o.optBoolean("showImages", d.showImages),
                    netImages = o.optBoolean("netImages", d.netImages),
                )
            } catch (_: Exception) {
                AppSettings()
            }
        }

        fun styleToJson(st: DocStyle): JSONObject = JSONObject().apply {
            put("bodyFont", st.bodyFont)
            put("bodySize", st.bodySize.toDouble())
            put("lineHeight", st.lineHeight.toDouble())
            put("paragraphSpacing", st.paragraphSpacing.toDouble())
            put("sideMargin", st.sideMargin.toDouble())
            put("codeFont", st.codeFont)
            put("codeSize", st.codeSize.toDouble())
            put("syntaxFont", st.syntaxFont)
            put("syntaxSize", st.syntaxSize.toDouble())
            put("syntaxLineHeight", st.syntaxLineHeight.toDouble())
            put("syntaxScaleHeadings", st.syntaxScaleHeadings)
            put("headings", JSONArray().apply {
                st.headings.forEach { h ->
                    put(JSONObject().apply {
                        put("size", h.size.toDouble())
                        put("font", h.font)
                        put("bold", h.bold)
                        put("italic", h.italic)
                        put("underline", h.underline)
                        put("color", h.color)
                        put("spaceAbove", h.spaceAbove.toDouble())
                        put("spaceBelow", h.spaceBelow.toDouble())
                    })
                }
            })
        }

        fun styleFromJson(o: JSONObject): DocStyle {
            val d = DocStyle()
            val hs = o.optJSONArray("headings")
            val headings = (0 until 6).map { i ->
                val dh = DocStyle.DEFAULT_HEADINGS[i]
                val h = hs?.optJSONObject(i) ?: return@map dh
                HeadingStyle(
                    size = h.optDouble("size", dh.size.toDouble()).toFloat(),
                    font = h.optString("font", dh.font),
                    bold = h.optBoolean("bold", dh.bold),
                    italic = h.optBoolean("italic", dh.italic),
                    underline = h.optBoolean("underline", dh.underline),
                    color = h.optLong("color", dh.color),
                    spaceAbove = h.optDouble("spaceAbove", dh.spaceAbove.toDouble()).toFloat(),
                    spaceBelow = h.optDouble("spaceBelow", dh.spaceBelow.toDouble()).toFloat(),
                )
            }
            return DocStyle(
                bodyFont = o.optString("bodyFont", d.bodyFont),
                bodySize = o.optDouble("bodySize", d.bodySize.toDouble()).toFloat(),
                lineHeight = o.optDouble("lineHeight", d.lineHeight.toDouble()).toFloat(),
                paragraphSpacing = o.optDouble("paragraphSpacing", d.paragraphSpacing.toDouble()).toFloat(),
                sideMargin = o.optDouble("sideMargin", d.sideMargin.toDouble()).toFloat(),
                codeFont = o.optString("codeFont", d.codeFont),
                codeSize = o.optDouble("codeSize", d.codeSize.toDouble()).toFloat(),
                syntaxFont = o.optString("syntaxFont", d.syntaxFont),
                syntaxSize = o.optDouble("syntaxSize", d.syntaxSize.toDouble()).toFloat(),
                syntaxLineHeight = o.optDouble("syntaxLineHeight", d.syntaxLineHeight.toDouble()).toFloat(),
                syntaxScaleHeadings = o.optBoolean("syntaxScaleHeadings", d.syntaxScaleHeadings),
                headings = headings,
            )
        }
    }
}

/** A file in 最近使ったファイル. */
data class RecentFile(val uri: String, val name: String, val time: Long, val pinned: Boolean = false)

object RecentCodec {
    fun toJson(list: List<RecentFile>): String = JSONArray().apply {
        list.forEach { put(JSONObject().put("uri", it.uri).put("name", it.name).put("time", it.time).put("pinned", it.pinned)) }
    }.toString()

    fun fromJson(s: String?): List<RecentFile> {
        if (s.isNullOrBlank()) return emptyList()
        return try {
            val a = JSONArray(s)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                RecentFile(o.optString("uri"), o.optString("name"), o.optLong("time"), o.optBoolean("pinned"))
            }.filter { it.uri.isNotEmpty() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Adds or moves [f] to the top, keeping pinned flags and at most [max] unpinned entries. */
    fun touch(list: List<RecentFile>, f: RecentFile, max: Int = 30): List<RecentFile> {
        val old = list.firstOrNull { it.uri == f.uri }
        val merged = f.copy(pinned = old?.pinned ?: f.pinned)
        val rest = list.filter { it.uri != f.uri }
        var unpinned = 0
        return (listOf(merged) + rest).filter { it.pinned || unpinned++ < max }
    }
}
