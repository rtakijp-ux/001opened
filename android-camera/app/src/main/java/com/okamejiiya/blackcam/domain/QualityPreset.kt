package com.okamejiiya.blackcam.domain

/** The three simple quality choices shown in the beginner panel (P0). */
enum class QualityPreset(
    val key: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val codec: Codec,
    val bitrateMbps: Int,
) {
    LONG("long", 1920, 1080, 30, Codec.HEVC, 0),
    STANDARD("standard", 1920, 1080, 30, Codec.H264, 0),
    HIGH("high", 3840, 2160, 30, Codec.HEVC, 0);

    fun matches(width: Int, height: Int, fps: Int, codec: Codec, bitrateMbps: Int): Boolean =
        this.width == width && this.height == height && this.fps == fps && this.codec == codec &&
            this.bitrateMbps == bitrateMbps

    companion object {
        /** Preset that matches the detailed settings, or null for a custom combination. */
        fun detect(width: Int, height: Int, fps: Int, codec: Codec, bitrateMbps: Int): QualityPreset? =
            entries.firstOrNull { it.matches(width, height, fps, codec, bitrateMbps) }

        fun fromKey(key: String?): QualityPreset? = entries.firstOrNull { it.key == key }
    }
}

/** A recordable size. */
data class VideoSize(val width: Int, val height: Int) {
    val pixels: Long get() = width.toLong() * height
}

object SizeChooser {
    /**
     * Picks the supported size closest to the wanted one: exact match, else the largest size that does not
     * exceed it, else the smallest supported size.
     */
    fun closest(supported: List<VideoSize>, wantedW: Int, wantedH: Int): VideoSize? {
        if (supported.isEmpty()) return null
        supported.firstOrNull { it.width == wantedW && it.height == wantedH }?.let { return it }
        val wanted = wantedW.toLong() * wantedH
        return supported.filter { it.pixels <= wanted }.maxByOrNull { it.pixels }
            ?: supported.minByOrNull { it.pixels }
    }

    /** Picks the fps closest to [wanted] among [supported]. */
    fun closestFps(supported: List<Int>, wanted: Int): Int =
        supported.minByOrNull { kotlin.math.abs(it - wanted) } ?: 30
}
