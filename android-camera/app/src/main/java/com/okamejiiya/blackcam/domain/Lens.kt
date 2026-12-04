package com.okamejiiya.blackcam.domain

/** Lens kind derived from the zoom factor relative to the main camera. */
enum class LensKind(val key: String) {
    ULTRA_WIDE("ultrawide"),
    MAIN("main"),
    ZOOM("zoom"),
    TELE("tele");

    companion object {
        /** <0.85x ultra wide, <1.5x main, <4x zoom, otherwise telephoto. */
        fun classify(relativeZoom: Double): LensKind = when {
            relativeZoom < 0.85 -> ULTRA_WIDE
            relativeZoom < 1.5 -> MAIN
            relativeZoom < 4.0 -> ZOOM
            else -> TELE
        }

        fun fromKey(key: String?): LensKind? = entries.firstOrNull { it.key == key }
    }
}

/** Minimal camera description used for recommendations (testable without Camera2). */
data class LensInfo(
    val id: String,
    val kind: LensKind,
    val backFacing: Boolean,
    val apertureF: Float,
    val sensorDiagonalMm: Double,
    val maxIso: Int,
)

object LensAdvisor {
    /** Light gathering score: bigger sensors and brighter apertures win. */
    fun lowLightScore(l: LensInfo): Double {
        val f = if (l.apertureF > 0f) l.apertureF.toDouble() else 2.8
        return (l.sensorDiagonalMm * l.sensorDiagonalMm) / (f * f) + l.maxIso / 100_000.0
    }

    /** Best back camera for dark scenes (falls back to any camera). */
    fun bestForLowLight(lenses: List<LensInfo>): LensInfo? {
        val back = lenses.filter { it.backFacing }.ifEmpty { lenses }
        return back.maxByOrNull { lowLightScore(it) }
    }

    /** Camera for one of the three simple choices; null when the device has no such lens. */
    fun pick(lenses: List<LensInfo>, kind: LensKind): LensInfo? {
        val back = lenses.filter { it.backFacing }.ifEmpty { lenses }
        return back.firstOrNull { it.kind == kind }
            ?: if (kind == LensKind.TELE) back.firstOrNull { it.kind == LensKind.ZOOM } else null
    }
}
