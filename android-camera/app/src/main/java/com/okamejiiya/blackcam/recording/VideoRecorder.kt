package com.okamejiiya.blackcam.recording

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Range
import android.view.Surface
import com.okamejiiya.blackcam.data.RecordingConfig
import com.okamejiiya.blackcam.domain.Codec
import com.okamejiiya.blackcam.domain.SizeChooser
import com.okamejiiya.blackcam.domain.SplitPolicy
import com.okamejiiya.blackcam.domain.VideoMath
import com.okamejiiya.blackcam.domain.VideoSize
import com.okamejiiya.blackcam.system.CameraCatalog
import com.okamejiiya.blackcam.system.CameraFacts
import com.okamejiiya.blackcam.system.VideoOutput
import java.util.concurrent.Executor

/** Opens and closes the files the recorder writes. */
interface OutputProvider {
    /** Opens the file for part [part] (1-based). */
    fun open(part: Int): VideoOutput

    /** Closes a finished part. Returns true when a non-empty video was kept. */
    fun close(output: VideoOutput): Boolean
}

/** Exposure the camera chose (for the test shot report). */
data class ExposureInfo(val iso: Int, val exposureNs: Long, val aperture: Float, val focalMm: Float)

/** What actually started. */
data class StartedInfo(
    val cameraId: String,
    val size: VideoSize,
    val fps: Int,
    val codec: Codec,
    val bitrate: Int,
    val audio: Boolean,
    val fallback: Boolean,
)

/** Result of a whole recording. */
data class RecordingResult(
    val savedFiles: Int,
    val savedNames: List<String>,
    val error: RecorderError?,
    val fallback: Boolean,
)

enum class RecorderError { CAMERA, RECORDER, UNSUPPORTED, STORAGE_FULL, SAVE_TARGET, PERMISSION, NO_CAMERA }

/**
 * Camera2 (TEMPLATE_RECORD) + MediaRecorder with a persistent input surface.
 * Splits files at about 3.9 GB with setNextOutputFile, and optionally every N minutes (P4) by restarting
 * the MediaRecorder on the same surface. All camera work runs on a dedicated thread; callbacks arrive on the
 * main thread.
 */
class VideoRecorder(
    private val context: Context,
    private val listener: Listener,
) {
    interface Listener {
        fun onStarted(info: StartedInfo)
        fun onPartSaved(name: String) {}
        fun onFinished(result: RecordingResult)
    }

    private enum class State { IDLE, STARTING, RECORDING, STOPPING }

    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("BlackCamCamera").apply { start() }
    private val handler = Handler(thread.looper)
    private val executor = Executor { handler.post(it) }
    private val catalog = CameraCatalog(context)

    @Volatile private var state = State.IDLE
    private var camera: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var recorder: MediaRecorder? = null
    private var persistentSurface: Surface? = null
    private var overlay: GlOverlay? = null
    private var provider: OutputProvider? = null
    private var current: VideoOutput? = null
    private var next: VideoOutput? = null
    private var part = 0
    private val saved = mutableListOf<String>()
    private var error: RecorderError? = null
    private var fallbackUsed = false
    private var config: RecordingConfig? = null
    private var facts: CameraFacts? = null
    private var params: Params? = null
    private var hint = 0
    private var lastDegrees = -1
    private var segmentStart = 0L
    private var overlayText: () -> String = { "" }

    @Volatile var lastExposure: ExposureInfo? = null
        private set

    @Volatile var startedAtElapsed: Long = 0L
        private set

    val isActive: Boolean get() = state != State.IDLE

    private data class Params(
        val size: VideoSize,
        val fps: Int,
        val codec: Codec,
        val bitrate: Int,
        val audio: Boolean,
    )

    /**
     * Starts recording. [deviceDegrees] is the current device orientation (-1 if unknown).
     * [overlayTextProvider] is used when [RecordingConfig.overlay] is on.
     */
    fun start(cfg: RecordingConfig, deviceDegrees: Int, out: OutputProvider, overlayTextProvider: () -> String = { "" }) {
        if (state != State.IDLE) return
        state = State.STARTING
        handler.post {
            provider = out
            overlayText = overlayTextProvider
            saved.clear()
            error = null
            fallbackUsed = false
            part = 0
            lastExposure = null
            val ok = tryStart(cfg, deviceDegrees, fallback = false)
            if (!ok && state == State.STARTING) {
                val safe = RecordingConfig.safe(cfg)
                if (safe != cfg && error != RecorderError.SAVE_TARGET && error != RecorderError.PERMISSION &&
                    error != RecorderError.NO_CAMERA && error != RecorderError.STORAGE_FULL
                ) {
                    error = null
                    if (tryStart(safe, deviceDegrees, fallback = true)) return@post
                }
                finishAll()
            }
        }
    }

    /** Stops and saves. Safe to call in any state. */
    fun stop() {
        handler.post {
            if (state == State.RECORDING || state == State.STARTING) {
                state = State.STOPPING
                finishAll()
            }
        }
    }

    fun shutdown() {
        handler.post {
            if (state != State.IDLE) {
                state = State.STOPPING
                finishAll()
            }
            thread.quitSafely()
        }
    }

    // ---------------------------------------------------------------- start

    @SuppressLint("MissingPermission")
    private fun tryStart(cfg: RecordingConfig, deviceDegrees: Int, fallback: Boolean): Boolean {
        lastDegrees = deviceDegrees
        val options = catalog.options()
        val cameraId = cfg.cameraId?.takeIf { id -> catalog.cameraIds().contains(id) }
            ?: catalog.defaultOption(options)?.cameraId
            ?: catalog.cameraIds().firstOrNull()
        if (cameraId == null) {
            error = RecorderError.NO_CAMERA
            return false
        }
        if (context.checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            error = RecorderError.PERMISSION
            return false
        }
        val f = catalog.facts(cameraId) ?: run {
            error = RecorderError.CAMERA
            return false
        }
        val size = SizeChooser.closest(f.videoSizes, cfg.width, cfg.height) ?: VideoSize(1920, 1080)
        val fps = SizeChooser.closestFps(catalog.fpsFor(cameraId, size), cfg.fps)
        val mime = if (cfg.codec == Codec.HEVC) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC
        val encoder = EncoderCaps.find(mime, size, fps)
        if (encoder == null) {
            error = RecorderError.UNSUPPORTED
            return false
        }
        val bitrate = VideoMath.resolveBitrate(size.width, size.height, fps, cfg.codec, cfg.bitrateMbps, encoder.first, encoder.second)
        val micOk = cfg.audio &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE) &&
            context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val p = Params(size, fps, cfg.codec, bitrate, micOk)
        config = cfg
        facts = f
        params = p
        hint = VideoMath.orientationHint(f.sensorOrientation, deviceDegrees, f.frontFacing)
        fallbackUsed = fallback

        try {
            persistentSurface = MediaCodec.createPersistentInputSurface()
            part = 1
            current = provider!!.open(part)
            recorder = buildRecorder(p, current!!)
        } catch (e: com.okamejiiya.blackcam.system.VideoStore.StoreException) {
            error = RecorderError.SAVE_TARGET
            cleanupPartial()
            return false
        } catch (e: Exception) {
            error = RecorderError.UNSUPPORTED
            cleanupPartial()
            return false
        }

        var cameraTarget: Surface = persistentSurface!!
        if (cfg.overlay) {
            val o = GlOverlay(persistentSurface!!, size.width, size.height, hint, overlayText)
            if (o.start() && o.inputSurface != null) {
                overlay = o
                cameraTarget = o.inputSurface!!
            }
        }

        val manager = context.getSystemService(CameraManager::class.java)
        try {
            manager.openCamera(cameraId, executor, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) {
                    if (state != State.STARTING) {
                        d.close()
                        return
                    }
                    camera = d
                    createSession(d, cameraTarget, p, f, cfg)
                }

                override fun onDisconnected(d: CameraDevice) {
                    d.close()
                    if (camera === d) {
                        camera = null
                        fail(RecorderError.CAMERA)
                    }
                }

                override fun onError(d: CameraDevice, errorCode: Int) {
                    d.close()
                    if (camera === d || state == State.STARTING) {
                        camera = null
                        retryOrFail(RecorderError.CAMERA)
                    }
                }
            })
        } catch (e: Exception) {
            error = RecorderError.CAMERA
            cleanupPartial()
            return false
        }
        // The rest continues asynchronously on this thread (callbacks are posted to the same handler).
        return true
    }

    private fun createSession(d: CameraDevice, target: Surface, p: Params, f: CameraFacts, cfg: RecordingConfig) {
        val outputs = listOf(OutputConfiguration(target))
        val sessionConfig = SessionConfiguration(
            SessionConfiguration.SESSION_REGULAR, outputs, executor,
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    if (state != State.STARTING) {
                        s.close()
                        return
                    }
                    session = s
                    try {
                        val req = d.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                            addTarget(target)
                            set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(p.fps, p.fps))
                            set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                            if (cfg.stabilization && f.videoStabilization) {
                                set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON)
                            }
                            applyZoom(this, f, cfg.zoomRatio)
                        }.build()
                        s.setRepeatingRequest(req, captureCallback, handler)
                        recorder!!.start()
                        segmentStart = SystemClock.elapsedRealtime()
                        startedAtElapsed = segmentStart
                        state = State.RECORDING
                        scheduleSplitCheck()
                        val info = StartedInfo(d.id, p.size, p.fps, p.codec, p.bitrate, p.audio, fallbackUsed)
                        main.post { listener.onStarted(info) }
                    } catch (e: Exception) {
                        retryOrFail(RecorderError.RECORDER)
                    }
                }

                override fun onConfigureFailed(s: CameraCaptureSession) {
                    retryOrFail(RecorderError.UNSUPPORTED)
                }
            }
        )
        try {
            d.createCaptureSession(sessionConfig)
        } catch (e: Exception) {
            retryOrFail(RecorderError.UNSUPPORTED)
        }
    }

    /** During start: fall back to safe settings once; otherwise report. */
    private fun retryOrFail(err: RecorderError) {
        val cfg = config
        if (state == State.STARTING && !fallbackUsed && cfg != null) {
            val safe = RecordingConfig.safe(cfg)
            cleanupPartial()
            if (safe != cfg) {
                if (tryStart(safe, lastDegrees, fallback = true)) return
            }
        }
        fail(err)
    }

    private fun fail(err: RecorderError) {
        if (state == State.IDLE) return
        if (error == null) error = err
        state = State.STOPPING
        finishAll()
    }

    private fun applyZoom(b: CaptureRequest.Builder, f: CameraFacts, zoom: Float) {
        if (f.zoomRatioSupported) {
            b.set(CaptureRequest.CONTROL_ZOOM_RATIO, zoom.coerceIn(f.zoomMin, f.zoomMax))
        } else if (zoom > 1f && f.activeWidth > 0) {
            val r = VideoMath.cropRegion(f.activeWidth, f.activeHeight, zoom, f.maxDigitalZoom)
            b.set(CaptureRequest.SCALER_CROP_REGION, Rect(r[0], r[1], r[2], r[3]))
        }
    }

    private val captureCallback = object : CameraCaptureSession.CaptureCallback() {
        private var count = 0
        override fun onCaptureCompleted(s: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            if (count++ % 15 != 0) return
            lastExposure = ExposureInfo(
                iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 0,
                exposureNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0L,
                aperture = result.get(CaptureResult.LENS_APERTURE) ?: 0f,
                focalMm = result.get(CaptureResult.LENS_FOCAL_LENGTH) ?: 0f,
            )
        }
    }

    // ---------------------------------------------------------------- MediaRecorder

    private fun newMediaRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()

    private fun buildRecorder(p: Params, out: VideoOutput): MediaRecorder {
        val r = newMediaRecorder()
        try {
            if (p.audio) r.setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
            r.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setOutputFile(out.pfd.fileDescriptor)
            r.setVideoEncoder(if (p.codec == Codec.HEVC) MediaRecorder.VideoEncoder.HEVC else MediaRecorder.VideoEncoder.H264)
            r.setVideoEncodingBitRate(p.bitrate)
            r.setVideoFrameRate(p.fps)
            r.setVideoSize(p.size.width, p.size.height)
            if (p.audio) {
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setAudioEncodingBitRate(VideoMath.AUDIO_BPS)
                r.setAudioSamplingRate(VideoMath.AUDIO_SAMPLE_RATE)
                r.setAudioChannels(2)
            }
            r.setOrientationHint(hint)
            r.setMaxFileSize(VideoMath.SPLIT_BYTES)
            r.setInputSurface(persistentSurface!!)
            r.setOnInfoListener { _, what, _ -> handler.post { onInfo(what) } }
            r.setOnErrorListener { _, _, _ -> handler.post { fail(RecorderError.RECORDER) } }
            r.prepare()
        } catch (e: Exception) {
            r.release()
            throw e
        }
        return r
    }

    private fun onInfo(what: Int) {
        when (what) {
            MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_APPROACHING -> {
                if (next != null) return
                try {
                    next = provider!!.open(part + 1)
                    recorder?.setNextOutputFile(next!!.pfd.fileDescriptor)
                } catch (e: Exception) {
                    next?.let { provider?.close(it) }
                    next = null
                }
            }
            MediaRecorder.MEDIA_RECORDER_INFO_NEXT_OUTPUT_FILE_STARTED -> {
                val finished = current
                current = next
                next = null
                part++
                segmentStart = SystemClock.elapsedRealtime()
                if (finished != null) closePart(finished)
            }
            MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED -> {
                // No next file could be prepared (e.g. storage full).
                if (error == null) error = RecorderError.STORAGE_FULL
                state = State.STOPPING
                finishAll()
            }
        }
    }

    private fun closePart(out: VideoOutput) {
        val kept = provider?.close(out) ?: false
        if (kept) {
            saved += out.name
            main.post { listener.onPartSaved(out.name) }
        }
    }

    // ---------------------------------------------------------------- time based split (P4)

    private fun scheduleSplitCheck() {
        val minutes = config?.splitMinutes ?: 0
        if (minutes <= 0) return
        handler.postDelayed(splitCheck, 1000)
    }

    private val splitCheck = object : Runnable {
        override fun run() {
            if (state != State.RECORDING) return
            val minutes = config?.splitMinutes ?: 0
            if (SplitPolicy.shouldRotate(segmentStart, SystemClock.elapsedRealtime(), minutes)) rotate()
            if (state == State.RECORDING) handler.postDelayed(this, 1000)
        }
    }

    /** Ends the current file and continues in a new one, reusing the persistent surface. */
    private fun rotate() {
        val p = params ?: return
        val old = recorder ?: return
        val finished = current ?: return
        try {
            old.stop()
        } catch (_: Exception) {
        }
        old.release()
        recorder = null
        next?.let { provider?.close(it) }
        next = null
        closePart(finished)
        current = null
        try {
            part++
            current = provider!!.open(part)
            recorder = buildRecorder(p, current!!)
            recorder!!.start()
            segmentStart = SystemClock.elapsedRealtime()
        } catch (e: Exception) {
            fail(if (e is com.okamejiiya.blackcam.system.VideoStore.StoreException) RecorderError.SAVE_TARGET else RecorderError.RECORDER)
        }
    }

    // ---------------------------------------------------------------- stop

    private fun cleanupPartial() {
        try {
            session?.close()
        } catch (_: Exception) {
        }
        session = null
        try {
            camera?.close()
        } catch (_: Exception) {
        }
        camera = null
        recorder?.release()
        recorder = null
        overlay?.release()
        overlay = null
        current?.let { provider?.close(it) }
        current = null
        next?.let { provider?.close(it) }
        next = null
        persistentSurface?.release()
        persistentSurface = null
    }

    private fun finishAll() {
        handler.removeCallbacks(splitCheck)
        try {
            session?.stopRepeating()
        } catch (_: Exception) {
        }
        try {
            session?.close()
        } catch (_: Exception) {
        }
        session = null
        recorder?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        recorder = null
        try {
            camera?.close()
        } catch (_: Exception) {
        }
        camera = null
        overlay?.release()
        overlay = null
        current?.let { closePart(it) }
        current = null
        next?.let { provider?.close(it) }
        next = null
        persistentSurface?.release()
        persistentSurface = null
        val result = RecordingResult(saved.size, saved.toList(), error, fallbackUsed)
        state = State.IDLE
        main.post { listener.onFinished(result) }
    }

    /** Elapsed recording time in seconds, or 0 when not recording. */
    fun elapsedSeconds(): Long =
        if (state == State.RECORDING) (SystemClock.elapsedRealtime() - startedAtElapsed) / 1000 else 0
}

/** Encoder capability lookups. */
object EncoderCaps {
    /** Returns (minBitrate, maxBitrate) of an encoder that supports the size and rate, or null. */
    fun find(mime: String, size: VideoSize, fps: Int): Pair<Int, Int>? {
        val list = try {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        } catch (e: Exception) {
            return Pair(0, 0)
        }
        for (info in list) {
            if (!info.isEncoder) continue
            if (info.supportedTypes.none { it.equals(mime, ignoreCase = true) }) continue
            val caps = try {
                info.getCapabilitiesForType(mime).videoCapabilities
            } catch (e: Exception) {
                null
            } ?: continue
            val ok = caps.areSizeAndRateSupported(size.width, size.height, fps.toDouble()) ||
                caps.areSizeAndRateSupported(size.height, size.width, fps.toDouble())
            if (ok) return Pair(caps.bitrateRange.lower, caps.bitrateRange.upper)
        }
        return null
    }

    fun hevcSupported(): Boolean = find(MediaFormat.MIMETYPE_VIDEO_HEVC, VideoSize(1920, 1080), 30) != null
}
