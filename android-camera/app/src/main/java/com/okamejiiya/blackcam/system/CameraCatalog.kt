package com.okamejiiya.blackcam.system

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.MediaRecorder
import android.os.Build
import android.util.Range
import android.util.SizeF
import com.okamejiiya.blackcam.domain.DeviceSignature
import com.okamejiiya.blackcam.domain.LensAdvisor
import com.okamejiiya.blackcam.domain.LensInfo
import com.okamejiiya.blackcam.domain.LensKind
import com.okamejiiya.blackcam.domain.VideoMath
import com.okamejiiya.blackcam.domain.VideoSize
import kotlin.math.sqrt

/** Facts about one openable camera (logical or standalone). */
data class CameraFacts(
    val id: String,
    val facing: Int,
    val focalMm: Float,
    val equivalentMm: Int,
    val apertureF: Float,
    val sensorSize: SizeF?,
    val pixelWidth: Int,
    val pixelHeight: Int,
    val zoomMin: Float,
    val zoomMax: Float,
    val zoomRatioSupported: Boolean,
    val maxDigitalZoom: Float,
    val ois: Boolean,
    val videoStabilization: Boolean,
    val maxIso: Int,
    val maxExposureNs: Long,
    val multiCamera: Boolean,
    val physicalIds: List<String>,
    val hardwareLevel: Int,
    val sensorOrientation: Int,
    val videoSizes: List<VideoSize>,
    val fixedFpsRanges: List<Int>,
    val activeWidth: Int,
    val activeHeight: Int,
) {
    val backFacing get() = facing == CameraMetadata.LENS_FACING_BACK
    val frontFacing get() = facing == CameraMetadata.LENS_FACING_FRONT
    val sensorDiagonalMm: Double
        get() = sensorSize?.let { sqrt((it.width * it.width + it.height * it.height).toDouble()) } ?: 0.0
    val maxVideoSize: VideoSize? get() = videoSizes.maxByOrNull { it.pixels }
}

/** One selectable "camera + zoom" choice shown to the user. */
data class CameraOption(
    val cameraId: String,
    val zoom: Float,
    val kind: LensKind,
    val facing: Int,
    val facts: CameraFacts,
    /** Facts of the physical lens this option maps to (for spec display), if known. */
    val lensFacts: CameraFacts?,
) {
    val key: String get() = cameraId + "@" + zoom
}

class CameraCatalog(context: Context) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private val factsCache = HashMap<String, CameraFacts?>()

    fun cameraIds(): List<String> = try {
        manager.cameraIdList.toList()
    } catch (e: Exception) {
        emptyList()
    }

    fun facts(id: String): CameraFacts? = factsCache.getOrPut(id) {
        try {
            read(id, manager.getCameraCharacteristics(id))
        } catch (e: Exception) {
            null
        }
    }

    private fun read(id: String, c: CameraCharacteristics): CameraFacts {
        val focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 0f
        val aperture = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull() ?: 0f
        val sensor = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val pixels = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val active = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        val zoomRange: Range<Float>? = if (Build.VERSION.SDK_INT >= 30) c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) else null
        val maxDigital = c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f
        val oisModes = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: IntArray(0)
        val vsModes = c.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0)
        val iso = c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val exposure = c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val multi = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)
        val physical = if (multi) c.physicalCameraIds.toList() else emptyList()
        val map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(MediaRecorder::class.java)
            ?.map { VideoSize(it.width, it.height) }
            ?.filter { it.width >= 640 }
            ?.distinct()
            ?.sortedByDescending { it.pixels }
            ?: emptyList()
        val fpsRanges = c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: emptyArray()
        val fixed = fpsRanges.filter { it.lower == it.upper && it.upper >= 15 }.map { it.upper }.distinct().sorted()
        val sensorW = sensor?.width ?: 0f
        val sensorH = sensor?.height ?: 0f
        return CameraFacts(
            id = id,
            facing = c.get(CameraCharacteristics.LENS_FACING) ?: CameraMetadata.LENS_FACING_EXTERNAL,
            focalMm = focal,
            equivalentMm = if (sensor != null && focal > 0f) VideoMath.equivalentFocalLength(focal, sensorW, sensorH) else 0,
            apertureF = aperture,
            sensorSize = sensor,
            pixelWidth = pixels?.width ?: 0,
            pixelHeight = pixels?.height ?: 0,
            zoomMin = zoomRange?.lower ?: 1f,
            zoomMax = zoomRange?.upper ?: maxDigital,
            zoomRatioSupported = zoomRange != null,
            maxDigitalZoom = maxDigital,
            ois = oisModes.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON),
            videoStabilization = vsModes.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON),
            maxIso = iso?.upper ?: 0,
            maxExposureNs = exposure?.upper ?: 0L,
            multiCamera = multi,
            physicalIds = physical,
            hardwareLevel = c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL) ?: -1,
            sensorOrientation = c.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90,
            videoSizes = sizes,
            fixedFpsRanges = fixed.ifEmpty { listOf(30) },
            activeWidth = active?.width() ?: pixels?.width ?: 0,
            activeHeight = active?.height() ?: pixels?.height ?: 0,
        )
    }

    /** Fps choices for a size: fixed AE ranges not faster than the stream allows. */
    fun fpsFor(id: String, size: VideoSize): List<Int> {
        val f = facts(id) ?: return listOf(30)
        val maxFps = try {
            val map = manager.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val minDuration = map?.getOutputMinFrameDuration(MediaRecorder::class.java, android.util.Size(size.width, size.height)) ?: 0L
            if (minDuration > 0) (1_000_000_000.0 / minDuration + 0.5).toInt() else 30
        } catch (e: Exception) {
            30
        }
        return f.fixedFpsRanges.filter { it <= maxFps }.ifEmpty { listOf(30) }
    }

    /** All camera + zoom choices on the device, back cameras first. */
    fun options(): List<CameraOption> {
        val all = cameraIds().mapNotNull { facts(it) }
        if (all.isEmpty()) return emptyList()
        val mainBack = all.firstOrNull { it.backFacing } ?: all.first()
        val mainEq = mainBack.equivalentMm.takeIf { it > 0 } ?: 26
        val result = mutableListOf<CameraOption>()
        val coveredPhysical = HashSet<String>()
        for (f in all) {
            val baseEq = f.equivalentMm.takeIf { it > 0 } ?: mainEq
            if (f.multiCamera && f.zoomRatioSupported) {
                // A logical multi-camera: offer one option per physical lens, reached via zoom ratio.
                val lenses = f.physicalIds.mapNotNull { pid -> facts(pid)?.let { pid to it } }
                val added = mutableListOf<Float>()
                for ((pid, lf) in lenses.sortedBy { it.second.equivalentMm }) {
                    if (lf.equivalentMm <= 0) continue
                    val ratio = VideoMath.clampZoom(lf.equivalentMm.toFloat() / baseEq, f.zoomMin, f.zoomMax)
                    if (added.any { kotlin.math.abs(it - ratio) < 0.15f }) continue
                    added += ratio
                    coveredPhysical += pid
                    val rel = lf.equivalentMm.toDouble() / mainEq
                    result += CameraOption(f.id, ratio, LensKind.classify(rel), f.facing, f, lf)
                }
                if (added.none { kotlin.math.abs(it - 1f) < 0.15f }) {
                    result += CameraOption(f.id, 1f, LensKind.classify(baseEq.toDouble() / mainEq), f.facing, f, null)
                }
            } else {
                if (f.id in coveredPhysical) continue
                val rel = baseEq.toDouble() / mainEq
                result += CameraOption(f.id, 1f, LensKind.classify(rel), f.facing, f, null)
            }
        }
        return result.sortedWith(
            compareBy<CameraOption> { facingOrder(it.facing) }.thenBy { it.zoom * (it.lensFacts?.equivalentMm ?: it.facts.equivalentMm).coerceAtLeast(1) }
        )
    }

    private fun facingOrder(facing: Int) = when (facing) {
        CameraMetadata.LENS_FACING_BACK -> 0
        CameraMetadata.LENS_FACING_FRONT -> 1
        else -> 2
    }

    fun lensInfos(options: List<CameraOption>): List<LensInfo> = options.map {
        val f = it.lensFacts ?: it.facts
        LensInfo(it.key, it.kind, it.facing == CameraMetadata.LENS_FACING_BACK, f.apertureF, f.sensorDiagonalMm, f.maxIso)
    }

    /** Recommended option for dark scenes. */
    fun lowLightOption(options: List<CameraOption>): CameraOption? {
        val best = LensAdvisor.bestForLowLight(lensInfos(options)) ?: return null
        return options.firstOrNull { it.key == best.id }
    }

    /** Option for one of the three simple choices (main / ultra wide / tele). */
    fun simpleOption(options: List<CameraOption>, kind: LensKind): CameraOption? {
        val info = LensAdvisor.pick(lensInfos(options), kind) ?: return null
        return options.firstOrNull { it.key == info.id }
    }

    /** Default camera: back main lens at 1x. */
    fun defaultOption(options: List<CameraOption>): CameraOption? =
        simpleOption(options, LensKind.MAIN) ?: options.firstOrNull()

    fun signature(): String {
        val descriptors = cameraIds().map { id ->
            val f = facts(id)
            if (f == null) id else "$id:${f.facing}:${f.focalMm}:${f.pixelWidth}x${f.pixelHeight}"
        }
        return DeviceSignature.of(Build.MANUFACTURER, Build.MODEL, descriptors)
    }
}
