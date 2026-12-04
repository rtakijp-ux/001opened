package com.okamejiiya.blackcam.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoMathTest {
    @Test
    fun autoBitrateUsesBitsPerPixelAndClamps() {
        // 1920×1080×30×0.15 = 9,331,200
        assertEquals(9_331_200, VideoMath.autoBitrate(1920, 1080, 30, Codec.H264))
        // HEVC uses 0.09 → 5,598,720
        assertEquals(5_598_720, VideoMath.autoBitrate(1920, 1080, 30, Codec.HEVC))
        // tiny → clamped to 2 Mbps
        assertEquals(2_000_000, VideoMath.autoBitrate(320, 240, 15, Codec.HEVC))
        // 8K 60 → clamped to 200 Mbps
        assertEquals(200_000_000, VideoMath.autoBitrate(7680, 4320, 60, Codec.H264))
    }

    @Test
    fun resolveBitrateRespectsSettingAndEncoderLimits() {
        assertEquals(16_000_000, VideoMath.resolveBitrate(1920, 1080, 30, Codec.H264, 16))
        assertEquals(10_000_000, VideoMath.resolveBitrate(1920, 1080, 30, Codec.H264, 16, encoderMax = 10_000_000))
        assertEquals(3_000_000, VideoMath.resolveBitrate(320, 240, 15, Codec.H264, 0, encoderMin = 3_000_000))
    }

    @Test
    fun sizesAndRemainingTime() {
        // 8 Mbps video + 192 kbps audio = 1,024,000 bytes/s
        assertEquals(1_024_000.0, VideoMath.bytesPerSecond(8_000_000, true), 0.001)
        assertEquals(614_400_000L, VideoMath.bytesForDuration(8_000_000, true, 600))
        assertEquals(1000L, VideoMath.remainingSeconds(1_000_000_000L, 8_000_000, false))
        assertEquals(500L, VideoMath.remainingSeconds(1_000_000_000L, 8_000_000, false, reserveBytes = 500_000_000L))
        assertEquals(0L, VideoMath.remainingSeconds(100L, 8_000_000, false, reserveBytes = 500L))
    }

    @Test
    fun formatting() {
        assertEquals("1:02:03", VideoMath.formatElapsed(3723))
        assertEquals("0:00:00", VideoMath.formatElapsed(-5))
        assertEquals("1.5 GB", VideoMath.formatBytes(1_500_000_000L))
        assertEquals("512 MB", VideoMath.formatBytes(512_000_000L))
    }

    @Test
    fun orientationHint() {
        assertEquals(90, VideoMath.orientationHint(90, 0, false))
        assertEquals(180, VideoMath.orientationHint(90, 90, false))
        assertEquals(0, VideoMath.orientationHint(90, 270, false))
        assertEquals(270, VideoMath.orientationHint(270, 0, true))
        assertEquals(180, VideoMath.orientationHint(270, 90, true))
        assertEquals(90, VideoMath.orientationHint(90, -1, false))
        assertEquals(90, VideoMath.orientationHint(90, 359, false))
        assertEquals(0, VideoMath.roundToQuarter(44))
        assertEquals(90, VideoMath.roundToQuarter(46))
        assertEquals(0, VideoMath.roundToQuarter(350))
    }

    @Test
    fun equivalentFocalLength() {
        // Typical 1/1.3" main camera: 9.8 × 7.4 mm sensor, 6.9 mm lens → about 24 mm.
        val eq = VideoMath.equivalentFocalLength(6.9f, 9.8f, 7.4f)
        assertTrue("was $eq", eq in 23..25)
        assertEquals(0.0, VideoMath.cropFactor(0f, 0f), 0.0)
    }

    @Test
    fun zoomConversions() {
        assertArrayEquals(intArrayOf(1000, 750, 3000, 2250), VideoMath.cropRegion(4000, 3000, 2f, 8f))
        assertArrayEquals(intArrayOf(0, 0, 4000, 3000), VideoMath.cropRegion(4000, 3000, 0.5f, 8f))
        assertEquals(2.5f, VideoMath.clampZoom(2.54f, 0.5f, 10f), 0.0001f)
        assertEquals(10f, VideoMath.clampZoom(30f, 0.5f, 10f), 0.0001f)
        assertEquals(1.0f, VideoMath.sliderToZoom(5, 0.5f), 0.0001f)
        assertEquals(5, VideoMath.zoomToSlider(1.0f, 0.5f))
    }

    @Test
    fun resolutionLabels() {
        assertEquals("8K", VideoMath.resolutionLabel(7680, 4320))
        assertEquals("4K", VideoMath.resolutionLabel(3840, 2160))
        assertEquals("QHD", VideoMath.resolutionLabel(2560, 1440))
        assertEquals("Full HD", VideoMath.resolutionLabel(1920, 1080))
        assertEquals("HD", VideoMath.resolutionLabel(1280, 720))
        assertEquals("640×480", VideoMath.resolutionLabel(640, 480))
    }
}
