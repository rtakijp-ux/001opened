package com.okamejiiya.blackcam.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class PoliciesTest {
    @Test
    fun protectionStopsForHeatBatteryAndStorage() {
        assertEquals(StopReason.THERMAL, ProtectionPolicy.check(3, 80, false, 10_000_000_000L))
        assertNull(ProtectionPolicy.check(2, 80, false, 10_000_000_000L))
        assertEquals(StopReason.BATTERY, ProtectionPolicy.check(0, 4, false, 10_000_000_000L))
        assertNull(ProtectionPolicy.check(0, 4, true, 10_000_000_000L))
        assertNull(ProtectionPolicy.check(0, 5, false, 10_000_000_000L))
        assertNull(ProtectionPolicy.check(0, -1, false, 10_000_000_000L))
        assertEquals(StopReason.STORAGE, ProtectionPolicy.check(0, 50, false, 100L * 1024 * 1024))
        assertNull(ProtectionPolicy.check(0, 50, false, -1L))
    }

    @Test
    fun loopDeletesOldestUnlockedUntilUnderCapacity() {
        val v = listOf(
            SavedVideo("a", "BlackCam_1.mp4", 4, 100, locked = false),
            SavedVideo("b", "BlackCam_2.mp4", 4, 200, locked = true),
            SavedVideo("c", "BlackCam_3.mp4", 4, 300, locked = false),
            SavedVideo("d", "BlackCam_4.mp4", 4, 400, locked = false),
        )
        assertEquals(listOf("a", "c"), LoopPolicy.toDelete(v, 8).map { it.id })
        assertEquals(listOf("a"), LoopPolicy.toDelete(v, 12).map { it.id })
        assertTrue(LoopPolicy.toDelete(v, 16).isEmpty())
        assertTrue(LoopPolicy.toDelete(v, 0).isEmpty())
        // Files being written are kept.
        assertEquals(listOf("c", "d"), LoopPolicy.toDelete(v, 8, keepIds = setOf("a")).map { it.id })
    }

    @Test
    fun splitByMinutes() {
        assertFalse(SplitPolicy.shouldRotate(0, 10 * 60_000L, 0))
        assertFalse(SplitPolicy.shouldRotate(0, 299_999, 5))
        assertTrue(SplitPolicy.shouldRotate(0, 300_000, 5))
    }

    @Test
    fun fileNames() {
        assertEquals("BlackCam_20261204_093000.mp4", FileNaming.partName(FileNaming.baseName("20261204_093000"), 1))
        assertEquals("BlackCam_20261204_093000_2.mp4", FileNaming.partName("BlackCam_20261204_093000", 2))
        assertTrue(FileNaming.isBlackCamVideo("BlackCam_x.mp4"))
        assertFalse(FileNaming.isBlackCamVideo("Other.mp4"))
    }

    @Test
    fun presets() {
        assertEquals(QualityPreset.STANDARD, QualityPreset.detect(1920, 1080, 30, Codec.H264, 0))
        assertEquals(QualityPreset.LONG, QualityPreset.detect(1920, 1080, 30, Codec.HEVC, 0))
        assertEquals(QualityPreset.HIGH, QualityPreset.detect(3840, 2160, 30, Codec.HEVC, 0))
        assertNull(QualityPreset.detect(1920, 1080, 60, Codec.H264, 0))
    }

    @Test
    fun sizeChooser() {
        val sizes = listOf(VideoSize(3840, 2160), VideoSize(1920, 1080), VideoSize(1280, 720))
        assertEquals(VideoSize(1920, 1080), SizeChooser.closest(sizes, 1920, 1080))
        assertEquals(VideoSize(1920, 1080), SizeChooser.closest(sizes, 2560, 1440))
        assertEquals(VideoSize(1280, 720), SizeChooser.closest(sizes, 640, 480))
        assertNull(SizeChooser.closest(emptyList(), 1, 1))
        assertEquals(30, SizeChooser.closestFps(listOf(15, 24, 30), 60))
        assertEquals(60, SizeChooser.closestFps(listOf(30, 60), 59))
    }

    @Test
    fun lensClassificationAndAdvice() {
        assertEquals(LensKind.ULTRA_WIDE, LensKind.classify(0.5))
        assertEquals(LensKind.MAIN, LensKind.classify(1.0))
        assertEquals(LensKind.ZOOM, LensKind.classify(2.0))
        assertEquals(LensKind.TELE, LensKind.classify(5.0))
        val lenses = listOf(
            LensInfo("wide", LensKind.ULTRA_WIDE, true, 2.2f, 7.0, 3000),
            LensInfo("main", LensKind.MAIN, true, 1.7f, 12.0, 6400),
            LensInfo("tele", LensKind.TELE, true, 2.8f, 8.0, 3000),
            LensInfo("front", LensKind.MAIN, false, 2.0f, 6.0, 3000),
        )
        assertEquals("main", LensAdvisor.bestForLowLight(lenses)?.id)
        assertEquals("tele", LensAdvisor.pick(lenses, LensKind.TELE)?.id)
        assertEquals("main", LensAdvisor.pick(lenses, LensKind.MAIN)?.id)
        assertNull(LensAdvisor.pick(lenses.filter { it.id != "tele" }, LensKind.TELE))
    }

    @Test
    fun brightnessAndSignature() {
        assertEquals(Brightness.DARK, Brightness.classify(20.0))
        assertEquals(Brightness.DIM, Brightness.classify(60.0))
        assertEquals(Brightness.NORMAL, Brightness.classify(120.0))
        assertEquals(Brightness.BRIGHT, Brightness.classify(200.0))
        val a = DeviceSignature.of("Google", "Pixel", listOf("0:1", "1:0"))
        assertEquals(a, DeviceSignature.of("Google", "Pixel", listOf("1:0", "0:1")))
        assertNotEquals(a, DeviceSignature.of("Google", "Pixel", listOf("0:1")))
    }

    @Test
    fun overlayText() {
        val utc = TimeZone.getTimeZone("UTC")
        assertEquals("2026-12-04 00:00:00", OverlayText.format(1_796_342_400_000L, utc))
        assertEquals(
            "2026-12-04 00:00:00  36 km/h  35.6812N 139.7671E",
            OverlayText.format(1_796_342_400_000L, utc, 35.68123, 139.76712, 10f),
        )
        assertEquals("2026-12-04 00:00:00  33.8688S 151.2093E", OverlayText.format(1_796_342_400_000L, utc, -33.8688, 151.2093, null))
        assertEquals(Pair(false, false), OverlayText.frameCornerForDisplayBottomLeft(0))
        assertEquals(Pair(true, false), OverlayText.frameCornerForDisplayBottomLeft(90))
        assertEquals(Pair(true, true), OverlayText.frameCornerForDisplayBottomLeft(180))
        assertEquals(Pair(false, true), OverlayText.frameCornerForDisplayBottomLeft(270))
    }
}
