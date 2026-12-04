package com.okamejiiya.blackcam.data

import android.content.Context
import android.content.SharedPreferences
import com.okamejiiya.blackcam.domain.Codec
import com.okamejiiya.blackcam.domain.QualityPreset

/** Where videos are saved. */
enum class SaveTarget(val key: String) {
    DCIM("dcim"),
    MOVIES("movies"),
    FOLDER("folder");

    val relativePath: String
        get() = if (this == MOVIES) "Movies/BlackCam/" else "DCIM/BlackCam/"

    companion object {
        fun fromKey(key: String?): SaveTarget = entries.firstOrNull { it.key == key } ?: DCIM
    }
}

/** Snapshot of the recording settings (SharedPreferences "recording_settings"). */
data class RecordingConfig(
    val cameraId: String?,
    val zoomRatio: Float,
    val width: Int,
    val height: Int,
    val fps: Int,
    val codec: Codec,
    val bitrateMbps: Int,
    val audio: Boolean,
    val stabilization: Boolean,
    val saveTarget: SaveTarget,
    val folderUri: String?,
    val splitMinutes: Int,
    val loopCapacityGb: Int,
    val overlay: Boolean,
    val overlayLocation: Boolean,
) {
    companion object {
        /** Settings used when the chosen ones cannot start. */
        fun safe(base: RecordingConfig) = base.copy(
            width = 1920, height = 1080, fps = 30, codec = Codec.H264, bitrateMbps = 0,
            zoomRatio = 1f, stabilization = false, overlay = false,
        )
    }
}

class Settings(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var cameraId: String?
        get() = prefs.getString(K_CAMERA_ID, null)
        set(v) = prefs.edit().putString(K_CAMERA_ID, v).apply()
    var zoomRatio: Float
        get() = prefs.getFloat(K_ZOOM, 1f)
        set(v) = prefs.edit().putFloat(K_ZOOM, v).apply()
    var lensBase: String?
        get() = prefs.getString(K_LENS_BASE, null)
        set(v) = prefs.edit().putString(K_LENS_BASE, v).apply()
    var width: Int
        get() = prefs.getInt(K_WIDTH, 1920)
        set(v) = prefs.edit().putInt(K_WIDTH, v).apply()
    var height: Int
        get() = prefs.getInt(K_HEIGHT, 1080)
        set(v) = prefs.edit().putInt(K_HEIGHT, v).apply()
    var fps: Int
        get() = prefs.getInt(K_FPS, 30)
        set(v) = prefs.edit().putInt(K_FPS, v).apply()
    var codec: Codec
        get() = Codec.fromKey(prefs.getString(K_CODEC, Codec.H264.key))
        set(v) = prefs.edit().putString(K_CODEC, v.key).apply()
    var bitrateMbps: Int
        get() = prefs.getInt(K_BITRATE, 0)
        set(v) = prefs.edit().putInt(K_BITRATE, v).apply()
    var audio: Boolean
        get() = prefs.getBoolean(K_AUDIO, true)
        set(v) = prefs.edit().putBoolean(K_AUDIO, v).apply()
    var stabilization: Boolean
        get() = prefs.getBoolean(K_STAB, true)
        set(v) = prefs.edit().putBoolean(K_STAB, v).apply()
    var saveTarget: SaveTarget
        get() = SaveTarget.fromKey(prefs.getString(K_SAVE_TARGET, null))
        set(v) = prefs.edit().putString(K_SAVE_TARGET, v.key).apply()
    var folderUri: String?
        get() = prefs.getString(K_FOLDER_URI, null)
        set(v) = prefs.edit().putString(K_FOLDER_URI, v).apply()
    var showIndicator: Boolean
        get() = prefs.getBoolean(K_INDICATOR, true)
        set(v) = prefs.edit().putBoolean(K_INDICATOR, v).apply()
    var deviceSignature: String?
        get() = prefs.getString(K_SIGNATURE, null)
        set(v) = prefs.edit().putString(K_SIGNATURE, v).apply()
    var tapHintCount: Int
        get() = prefs.getInt(K_TAP_HINT, 0)
        set(v) = prefs.edit().putInt(K_TAP_HINT, v).apply()
    var lastResult: String?
        get() = prefs.getString(K_LAST_RESULT, null)
        set(v) = prefs.edit().putString(K_LAST_RESULT, v).apply()

    // P0: beginner first.
    var onboardingDone: Boolean
        get() = prefs.getBoolean(K_ONBOARDING, false)
        set(v) = prefs.edit().putBoolean(K_ONBOARDING, v).apply()
    var advancedOpen: Boolean
        get() = prefs.getBoolean(K_ADVANCED_OPEN, false)
        set(v) = prefs.edit().putBoolean(K_ADVANCED_OPEN, v).apply()

    // P2: reason of the last automatic stop, shown on the next launch.
    var protectionStop: String?
        get() = prefs.getString(K_PROTECTION_STOP, null)
        set(v) = prefs.edit().putString(K_PROTECTION_STOP, v).apply()

    // P3: loop recording.
    var loopCapacityGb: Int
        get() = prefs.getInt(K_LOOP_GB, 0)
        set(v) = prefs.edit().putInt(K_LOOP_GB, v).apply()
    var lockedVideos: Set<String>
        get() = prefs.getStringSet(K_LOCKED, emptySet())?.toSet() ?: emptySet()
        set(v) = prefs.edit().putStringSet(K_LOCKED, v).apply()

    // P4: split every N minutes (0 = off).
    var splitMinutes: Int
        get() = prefs.getInt(K_SPLIT_MIN, 0)
        set(v) = prefs.edit().putInt(K_SPLIT_MIN, v).apply()

    // P7: overlay.
    var overlay: Boolean
        get() = prefs.getBoolean(K_OVERLAY, false)
        set(v) = prefs.edit().putBoolean(K_OVERLAY, v).apply()
    var overlayLocation: Boolean
        get() = prefs.getBoolean(K_OVERLAY_LOCATION, false)
        set(v) = prefs.edit().putBoolean(K_OVERLAY_LOCATION, v).apply()

    // Dim the black screen to the minimum brightness automatically.
    var autoDim: Boolean
        get() = prefs.getBoolean(K_AUTO_DIM, true)
        set(v) = prefs.edit().putBoolean(K_AUTO_DIM, v).apply()

    // P9: volume keys.
    var volumeKeys: Boolean
        get() = prefs.getBoolean(K_VOLUME_KEYS, true)
        set(v) = prefs.edit().putBoolean(K_VOLUME_KEYS, v).apply()

    fun isLocked(name: String) = name in lockedVideos

    fun setLocked(name: String, locked: Boolean) {
        val s = lockedVideos.toMutableSet()
        if (locked) s += name else s -= name
        lockedVideos = s
    }

    fun applyPreset(p: QualityPreset) {
        prefs.edit()
            .putInt(K_WIDTH, p.width).putInt(K_HEIGHT, p.height).putInt(K_FPS, p.fps)
            .putString(K_CODEC, p.codec.key).putInt(K_BITRATE, p.bitrateMbps)
            .apply()
    }

    fun currentPreset(): QualityPreset? = QualityPreset.detect(width, height, fps, codec, bitrateMbps)

    /** Resets only the camera related values (camera, zoom, resolution, fps, bitrate). */
    fun resetCameraSettings() {
        prefs.edit()
            .remove(K_CAMERA_ID).remove(K_ZOOM).remove(K_LENS_BASE)
            .remove(K_WIDTH).remove(K_HEIGHT).remove(K_FPS).remove(K_BITRATE)
            .apply()
    }

    fun snapshot() = RecordingConfig(
        cameraId = cameraId,
        zoomRatio = zoomRatio,
        width = width,
        height = height,
        fps = fps,
        codec = codec,
        bitrateMbps = bitrateMbps,
        audio = audio,
        stabilization = stabilization,
        saveTarget = saveTarget,
        folderUri = folderUri,
        splitMinutes = splitMinutes,
        loopCapacityGb = loopCapacityGb,
        overlay = overlay,
        overlayLocation = overlayLocation,
    )

    companion object {
        const val PREFS = "recording_settings"
        private const val K_CAMERA_ID = "camera_id"
        private const val K_ZOOM = "zoom_ratio"
        private const val K_LENS_BASE = "lens_base"
        private const val K_WIDTH = "width"
        private const val K_HEIGHT = "height"
        private const val K_FPS = "fps"
        private const val K_CODEC = "codec"
        private const val K_BITRATE = "bitrate_mbps"
        private const val K_AUDIO = "audio"
        private const val K_STAB = "stabilization"
        private const val K_SAVE_TARGET = "save_target"
        private const val K_FOLDER_URI = "folder_uri"
        private const val K_INDICATOR = "show_indicator"
        private const val K_SIGNATURE = "device_signature"
        private const val K_TAP_HINT = "tap_hint_count"
        private const val K_LAST_RESULT = "last_result"
        private const val K_ONBOARDING = "onboarding_done"
        private const val K_ADVANCED_OPEN = "advanced_open"
        private const val K_PROTECTION_STOP = "protection_stop"
        private const val K_LOOP_GB = "loop_capacity_gb"
        private const val K_LOCKED = "locked_videos"
        private const val K_SPLIT_MIN = "split_minutes"
        private const val K_OVERLAY = "overlay"
        private const val K_OVERLAY_LOCATION = "overlay_location"
        private const val K_VOLUME_KEYS = "volume_keys"
        private const val K_AUTO_DIM = "auto_dim"
    }
}
