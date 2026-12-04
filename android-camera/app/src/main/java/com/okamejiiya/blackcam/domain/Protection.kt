package com.okamejiiya.blackcam.domain

/** Why recording stopped automatically to protect the device (P2). */
enum class StopReason(val key: String) {
    THERMAL("thermal"),
    BATTERY("battery"),
    STORAGE("storage");

    companion object {
        fun fromKey(key: String?): StopReason? = entries.firstOrNull { it.key == key }
    }
}

object ProtectionPolicy {
    /** PowerManager.THERMAL_STATUS_SEVERE. */
    const val THERMAL_SEVERE = 3
    const val BATTERY_MIN_PERCENT = 5
    const val STORAGE_MIN_BYTES = 500L * 1024 * 1024

    /**
     * Returns the reason to stop now, or null to keep recording.
     * @param thermalStatus PowerManager thermal status (0 = none … 6 = shutdown)
     * @param batteryPercent 0..100, or -1 when unknown
     * @param charging the battery rule is skipped while charging
     * @param freeBytes free space at the save target, or -1 when unknown
     */
    fun check(thermalStatus: Int, batteryPercent: Int, charging: Boolean, freeBytes: Long): StopReason? = when {
        thermalStatus >= THERMAL_SEVERE -> StopReason.THERMAL
        batteryPercent in 0 until BATTERY_MIN_PERCENT && !charging -> StopReason.BATTERY
        freeBytes in 0 until STORAGE_MIN_BYTES -> StopReason.STORAGE
        else -> null
    }

    /** True when it is not even worth starting (same thresholds). */
    fun canStart(thermalStatus: Int, batteryPercent: Int, charging: Boolean, freeBytes: Long): StopReason? =
        check(thermalStatus, batteryPercent, charging, freeBytes)
}

/** One saved BlackCam video, as seen by the loop-recording cleaner (P3). */
data class SavedVideo(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedMillis: Long,
    val locked: Boolean,
)

object LoopPolicy {
    /** Loop capacity choices in GB (0 = off). */
    val CAPACITY_OPTIONS_GB = listOf(0, 8, 16, 32, 64, 128, 256)

    /**
     * Returns the videos to delete (oldest first) so that the total size fits in [capacityBytes].
     * Locked videos are never deleted but still count toward the total. [keepIds] (e.g. the file being written)
     * are never deleted either.
     */
    fun toDelete(videos: List<SavedVideo>, capacityBytes: Long, keepIds: Set<String> = emptySet()): List<SavedVideo> {
        if (capacityBytes <= 0) return emptyList()
        var total = videos.sumOf { it.sizeBytes }
        if (total <= capacityBytes) return emptyList()
        val result = mutableListOf<SavedVideo>()
        for (v in videos.sortedWith(compareBy<SavedVideo> { it.modifiedMillis }.thenBy { it.name })) {
            if (total <= capacityBytes) break
            if (v.locked || v.id in keepIds) continue
            result += v
            total -= v.sizeBytes
        }
        return result
    }
}

object SplitPolicy {
    /** "Split every N minutes" choices (0 = off: split only by size). */
    val MINUTE_OPTIONS = listOf(0, 1, 3, 5, 10, 15, 30, 60)

    fun durationMillis(minutes: Int): Long = if (minutes <= 0) 0L else minutes * 60_000L

    /** True when the current segment should be rotated. */
    fun shouldRotate(segmentStartMillis: Long, nowMillis: Long, minutes: Int): Boolean {
        val d = durationMillis(minutes)
        return d > 0 && nowMillis - segmentStartMillis >= d
    }
}

/** File naming: BlackCam_yyyyMMdd_HHmmss.mp4, then _2, _3 … for following parts. */
object FileNaming {
    const val PREFIX = "BlackCam_"

    fun baseName(stamp: String): String = PREFIX + stamp

    fun partName(base: String, part: Int): String = if (part <= 1) "$base.mp4" else "${base}_$part.mp4"

    fun isBlackCamVideo(name: String): Boolean = name.startsWith(PREFIX) && name.endsWith(".mp4", ignoreCase = true)
}

/** Average brightness of a frame (0..255) → 4 level label key. */
enum class Brightness { DARK, DIM, NORMAL, BRIGHT;

    companion object {
        fun classify(avgLuma: Double): Brightness = when {
            avgLuma < 50 -> DARK
            avgLuma < 90 -> DIM
            avgLuma < 170 -> NORMAL
            else -> BRIGHT
        }
    }
}

/** Identifier of the device's camera set-up; when it changes, camera settings are reset. */
object DeviceSignature {
    fun of(manufacturer: String, model: String, cameraDescriptors: List<String>): String {
        val text = manufacturer + "|" + model + "|" + cameraDescriptors.sorted().joinToString(";")
        var h = 1125899906842597L
        for (c in text) h = 31 * h + c.code
        return java.lang.Long.toHexString(h)
    }
}
