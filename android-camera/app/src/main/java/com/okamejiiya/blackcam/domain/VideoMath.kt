package com.okamejiiya.blackcam.domain

import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** Video codec choices. Kept free of Android types so it can be unit-tested on the JVM. */
enum class Codec(val key: String, val bitsPerPixel: Double) {
    H264("h264", 0.15),
    HEVC("hevc", 0.09);

    companion object {
        fun fromKey(key: String?): Codec = entries.firstOrNull { it.key == key } ?: H264
    }
}

/** Pure calculations used by the recorder and the settings screens. */
object VideoMath {
    const val MIN_AUTO_BPS = 2_000_000
    const val MAX_AUTO_BPS = 200_000_000
    const val AUDIO_BPS = 192_000
    const val AUDIO_SAMPLE_RATE = 48_000

    /** Split size for one file (about 3.9 GB, below the 4 GB limit of many file systems/players). */
    const val SPLIT_BYTES = 3_900_000_000L

    /** Bitrate options in the settings (0 = automatic). */
    val BITRATE_OPTIONS_MBPS = listOf(0, 4, 8, 12, 16, 24, 40, 60, 100)

    /** Automatic bitrate = width × height × fps × bits-per-pixel, clamped to 2–200 Mbps. */
    fun autoBitrate(width: Int, height: Int, fps: Int, codec: Codec): Int {
        val raw = width.toDouble() * height * fps * codec.bitsPerPixel
        return raw.roundToLong().coerceIn(MIN_AUTO_BPS.toLong(), MAX_AUTO_BPS.toLong()).toInt()
    }

    /** Resolves the bitrate from a Mbps setting (0 = auto) and clamps it to what the encoder supports. */
    fun resolveBitrate(
        width: Int,
        height: Int,
        fps: Int,
        codec: Codec,
        settingMbps: Int,
        encoderMin: Int? = null,
        encoderMax: Int? = null,
    ): Int {
        val wanted = if (settingMbps <= 0) autoBitrate(width, height, fps, codec) else settingMbps * 1_000_000
        var result = wanted
        if (encoderMax != null && encoderMax > 0) result = minOf(result, encoderMax)
        if (encoderMin != null && encoderMin > 0) result = maxOf(result, encoderMin)
        return result
    }

    /** Bytes written per second for a given video bitrate (audio included when [audio] is true). */
    fun bytesPerSecond(videoBps: Int, audio: Boolean): Double =
        (videoBps.toDouble() + if (audio) AUDIO_BPS else 0) / 8.0

    fun bytesForDuration(videoBps: Int, audio: Boolean, seconds: Long): Long =
        (bytesPerSecond(videoBps, audio) * seconds).roundToLong()

    /** Remaining recording time in seconds for the free space, keeping [reserveBytes] untouched. */
    fun remainingSeconds(freeBytes: Long, videoBps: Int, audio: Boolean, reserveBytes: Long = 0): Long {
        val usable = freeBytes - reserveBytes
        if (usable <= 0) return 0
        val bps = bytesPerSecond(videoBps, audio)
        if (bps <= 0) return 0
        return (usable / bps).toLong()
    }

    /** "1:02:03" style elapsed time. */
    fun formatElapsed(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0)
        return "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    }

    /** Human readable size: 512 MB, 1.2 GB … */
    fun formatBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0).toDouble()
        return when {
            b >= 1e12 -> "%.1f TB".format(b / 1e12)
            b >= 1e9 -> "%.1f GB".format(b / 1e9)
            b >= 1e6 -> "%.0f MB".format(b / 1e6)
            b >= 1e3 -> "%.0f KB".format(b / 1e3)
            else -> "%.0f B".format(b)
        }
    }

    /**
     * Orientation hint for MediaRecorder.
     * @param sensorOrientation SENSOR_ORIENTATION of the camera (0/90/180/270)
     * @param deviceDegrees device rotation from OrientationEventListener (0..359) or -1 if unknown
     * @param frontFacing true for front cameras
     */
    fun orientationHint(sensorOrientation: Int, deviceDegrees: Int, frontFacing: Boolean): Int {
        if (deviceDegrees < 0) return ((sensorOrientation % 360) + 360) % 360
        val rounded = roundToQuarter(deviceDegrees)
        val hint = if (frontFacing) sensorOrientation - rounded else sensorOrientation + rounded
        return ((hint % 360) + 360) % 360
    }

    /** Rounds an angle to the nearest 0/90/180/270. */
    fun roundToQuarter(degrees: Int): Int = ((((degrees + 45) / 90) * 90) % 360 + 360) % 360

    /** Crop factor of a sensor relative to full frame (43.27 mm diagonal). */
    fun cropFactor(sensorWidthMm: Float, sensorHeightMm: Float): Double {
        val diag = sqrt(sensorWidthMm.toDouble() * sensorWidthMm + sensorHeightMm.toDouble() * sensorHeightMm)
        if (diag <= 0.0) return 0.0
        return 43.27 / diag
    }

    /** 35 mm equivalent focal length. */
    fun equivalentFocalLength(focalMm: Float, sensorWidthMm: Float, sensorHeightMm: Float): Int =
        (focalMm * cropFactor(sensorWidthMm, sensorHeightMm)).roundToInt()

    /**
     * Crop rectangle (left, top, right, bottom) of the active array for a digital zoom ratio,
     * used when CONTROL_ZOOM_RATIO is unsupported.
     */
    fun cropRegion(activeWidth: Int, activeHeight: Int, zoom: Float, maxZoom: Float): IntArray {
        val z = zoom.coerceIn(1f, maxOf(1f, maxZoom))
        val w = (activeWidth / z).roundToInt()
        val h = (activeHeight / z).roundToInt()
        val left = (activeWidth - w) / 2
        val top = (activeHeight - h) / 2
        return intArrayOf(left, top, left + w, top + h)
    }

    /** Clamps a requested zoom into the supported range, rounding to 0.1 steps. */
    fun clampZoom(zoom: Float, min: Float, max: Float): Float {
        val c = zoom.coerceIn(min, max)
        return (c * 10f).roundToInt() / 10f
    }

    /** Zoom slider position (0.1 steps from [min]) → zoom ratio. */
    fun sliderToZoom(progress: Int, min: Float): Float = ((min * 10f).roundToInt() + progress) / 10f

    fun zoomToSlider(zoom: Float, min: Float): Int = ((zoom * 10f).roundToInt() - (min * 10f).roundToInt()).coerceAtLeast(0)

    /** Short label for a resolution. */
    fun resolutionLabel(width: Int, height: Int): String {
        val longSide = maxOf(width, height)
        val shortSide = minOf(width, height)
        return when {
            longSide >= 7680 -> "8K"
            longSide >= 3840 -> "4K"
            shortSide >= 1440 -> "QHD"
            shortSide >= 1080 -> "Full HD"
            shortSide >= 720 -> "HD"
            else -> "${width}×${height}"
        }
    }
}
