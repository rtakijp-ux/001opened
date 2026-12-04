package com.okamejiiya.blackcam.ui

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import com.okamejiiya.blackcam.R
import com.okamejiiya.blackcam.domain.LensKind
import com.okamejiiya.blackcam.domain.VideoMath
import com.okamejiiya.blackcam.system.CameraCatalog
import com.okamejiiya.blackcam.system.CameraFacts
import com.okamejiiya.blackcam.system.CameraOption

/** Plain-language labels for cameras. */
object CameraText {
    fun facing(context: Context, facing: Int): String = context.getString(
        when (facing) {
            CameraMetadata.LENS_FACING_BACK -> R.string.facing_back
            CameraMetadata.LENS_FACING_FRONT -> R.string.facing_front
            else -> R.string.facing_external
        }
    )

    fun kind(context: Context, kind: LensKind): String = context.getString(
        when (kind) {
            LensKind.ULTRA_WIDE -> R.string.lens_ultrawide
            LensKind.MAIN -> R.string.lens_main
            LensKind.ZOOM -> R.string.lens_zoom
            LensKind.TELE -> R.string.lens_tele
        }
    )

    fun optionName(context: Context, o: CameraOption): String =
        context.getString(R.string.option_name, facing(context, o.facing), kind(context, o.kind), "%.1f".format(o.zoom))

    fun cameraName(context: Context, id: String?, catalog: CameraCatalog): String {
        val f = id?.let { catalog.facts(it) } ?: return context.getString(R.string.camera_default)
        return facing(context, f.facing) + " (ID " + f.id + ")"
    }

    private fun hardwareLevel(level: Int): String = when (level) {
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
        else -> "?"
    }

    /** Detailed spec sheet (shown only after "more info"). */
    fun details(context: Context, o: CameraOption): String {
        val f: CameraFacts = o.lensFacts ?: o.facts
        val base = o.facts
        val sb = StringBuilder()
        fun line(label: Int, value: String) {
            sb.append(context.getString(label)).append(": ").append(value).append('\n')
        }
        line(R.string.spec_id, if (o.lensFacts != null) "${base.id} (${context.getString(R.string.spec_physical)} ${o.lensFacts.id})" else base.id)
        line(R.string.spec_focal, "%.2f mm · %s %d mm · F%.1f".format(f.focalMm, context.getString(R.string.spec_equiv), f.equivalentMm, f.apertureF))
        val sensor = f.sensorSize
        val mp = f.pixelWidth.toLong() * f.pixelHeight / 1_000_000.0
        line(R.string.spec_sensor, if (sensor != null) "%.2f × %.2f mm · %.1f MP".format(sensor.width, sensor.height, mp) else "?")
        line(R.string.spec_zoom, "%.1fx – %.1fx".format(base.zoomMin, base.zoomMax))
        val stab = when {
            f.ois && base.videoStabilization -> context.getString(R.string.stab_both)
            f.ois -> context.getString(R.string.stab_ois)
            base.videoStabilization -> context.getString(R.string.stab_eis)
            else -> context.getString(R.string.stab_none)
        }
        line(R.string.spec_stabilization, stab)
        val maxExp = if (f.maxExposureNs > 0) "%.1f s".format(f.maxExposureNs / 1e9) else "?"
        line(R.string.spec_low_light, "ISO %d · %s".format(f.maxIso, maxExp))
        val maxV = base.maxVideoSize
        line(R.string.spec_max_video, if (maxV != null) "${VideoMath.resolutionLabel(maxV.width, maxV.height)} (${maxV.width}×${maxV.height})" else "?")
        line(R.string.spec_multi, context.getString(if (base.multiCamera) R.string.yes else R.string.no))
        line(R.string.spec_level, hardwareLevel(base.hardwareLevel))
        return sb.toString().trimEnd()
    }
}
