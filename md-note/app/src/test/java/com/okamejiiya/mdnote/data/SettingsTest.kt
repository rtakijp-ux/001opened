package com.okamejiiya.mdnote.data

import com.okamejiiya.mdnote.md.Preset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {
    @Test
    fun settingsRoundTrip() {
        val s = AppSettings(
            theme = 2, startMode = 1, autosave = false, firstRunDone = true, preset = "COLORFUL",
            textScale = 1.25f, style = Preset.COLORFUL.style(), toolUsage = mapOf("bold" to 3),
            detectEncoding = false, tableEditor = false, homeFolders = false, deleteCopyAfterSave = true,
            richRender = false, showImages = false, netImages = true,
        )
        assertEquals(s, AppSettings.fromJson(s.toJson()))
    }

    @Test
    fun brokenJsonFallsBackToDefaults() {
        assertEquals(AppSettings(), AppSettings.fromJson("{oops"))
        assertEquals(AppSettings(), AppSettings.fromJson(null))
    }

    @Test
    fun recentKeepsPinsAndLimit() {
        var l = emptyList<RecentFile>()
        for (i in 1..40) l = RecentCodec.touch(l, RecentFile("u$i", "f$i", i.toLong()))
        assertEquals(30, l.size)
        assertEquals("u40", l.first().uri)
        l = l.map { if (it.uri == "u11") it.copy(pinned = true) else it }
        for (i in 41..80) l = RecentCodec.touch(l, RecentFile("u$i", "f$i", i.toLong()))
        assertTrue(l.any { it.uri == "u11" && it.pinned })
        assertEquals(31, l.size)
        assertEquals(l, RecentCodec.fromJson(RecentCodec.toJson(l)))
    }
}
