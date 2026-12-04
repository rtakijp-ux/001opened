package com.okamejiiya.blackcam.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.View
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import com.okamejiiya.blackcam.R
import com.okamejiiya.blackcam.data.Settings
import com.okamejiiya.blackcam.domain.Brightness
import com.okamejiiya.blackcam.domain.ProtectionPolicy
import com.okamejiiya.blackcam.domain.VideoMath
import com.okamejiiya.blackcam.recording.OutputProvider
import com.okamejiiya.blackcam.recording.RecordingResult
import com.okamejiiya.blackcam.recording.RecordingService
import com.okamejiiya.blackcam.recording.StartedInfo
import com.okamejiiya.blackcam.recording.VideoRecorder
import com.okamejiiya.blackcam.system.CameraCatalog
import com.okamejiiya.blackcam.system.CameraOption
import com.okamejiiya.blackcam.system.VideoOutput
import com.okamejiiya.blackcam.system.VideoStore
import java.io.File
import java.util.concurrent.Executors

/** Camera and zoom choice, spec sheet and a 3 second test shot. */
class CameraSettingsActivity : Activity(), VideoRecorder.Listener {

    private lateinit var settings: Settings
    private lateinit var catalog: CameraCatalog
    private lateinit var recorder: VideoRecorder
    private val main = Handler(Looper.getMainLooper())
    private val bg = Executors.newSingleThreadExecutor()
    private var options: List<CameraOption> = emptyList()
    private var selected: CameraOption? = null
    private var zoom = 1f
    private var testing = false
    private var testStarted: StartedInfo? = null

    private lateinit var recommendText: TextView
    private lateinit var cameraGroup: RadioGroup
    private lateinit var zoomLabel: TextView
    private lateinit var zoomSeek: SeekBar
    private lateinit var detailsToggle: Button
    private lateinit var detailsText: TextView
    private lateinit var testButton: Button
    private lateinit var testResult: TextView
    private lateinit var testDetailsToggle: Button
    private lateinit var testDetails: TextView
    private lateinit var testVideo: VideoView
    private lateinit var fullscreen: View
    private lateinit var fullscreenVideo: VideoView

    private val testFile by lazy { File(cacheDir, "blackcam_test.mp4") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_camera)
        settings = Settings(this)
        catalog = CameraCatalog(this)
        recorder = VideoRecorder(this, this)
        recommendText = findViewById(R.id.recommendText)
        cameraGroup = findViewById(R.id.cameraGroup)
        zoomLabel = findViewById(R.id.zoomLabel)
        zoomSeek = findViewById(R.id.zoomSeek)
        detailsToggle = findViewById(R.id.detailsToggle)
        detailsText = findViewById(R.id.detailsText)
        testButton = findViewById(R.id.testButton)
        testResult = findViewById(R.id.testResult)
        testDetailsToggle = findViewById(R.id.testDetailsToggle)
        testDetails = findViewById(R.id.testDetails)
        testVideo = findViewById(R.id.testVideo)
        fullscreen = findViewById(R.id.fullscreen)
        fullscreenVideo = findViewById(R.id.fullscreenVideo)

        options = catalog.options()
        buildChoices()
        buildRecommendation()

        detailsToggle.setOnClickListener { toggle(detailsText, detailsToggle) }
        testDetailsToggle.setOnClickListener { toggle(testDetails, testDetailsToggle) }
        zoomSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val o = selected ?: return
                zoom = VideoMath.sliderToZoom(progress, o.facts.zoomMin)
                updateZoomLabel()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        testButton.setOnClickListener { startTest() }
        findViewById<Button>(R.id.useButton).setOnClickListener {
            val o = selected ?: return@setOnClickListener
            settings.cameraId = o.cameraId
            settings.zoomRatio = zoom
            settings.lensBase = o.kind.key
            toast(getString(R.string.camera_saved))
            finish()
        }
        findViewById<Button>(R.id.resetButton).setOnClickListener {
            settings.resetCameraSettings()
            toast(getString(R.string.camera_reset_done))
            options = catalog.options()
            buildChoices()
        }
        testVideo.setOnClickListener { showFullscreen() }
        testVideo.setOnPreparedListener { it.isLooping = true }
        fullscreen.setOnClickListener { hideFullscreen() }
        fullscreenVideo.setOnClickListener { hideFullscreen() }
        fullscreenVideo.setOnPreparedListener { it.isLooping = true }
    }

    private fun buildChoices() {
        cameraGroup.removeAllViews()
        val savedId = settings.cameraId ?: catalog.defaultOption(options)?.cameraId
        val savedZoom = settings.zoomRatio
        var toCheck: CameraOption? = null
        options.forEachIndexed { index, o ->
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                tag = index
                setTextColor(getColor(android.R.color.white))
                textSize = 15f
                minHeight = (48 * resources.displayMetrics.density).toInt()
                val inUse = o.cameraId == savedId && kotlin.math.abs(o.zoom - savedZoom) < 0.05f
                text = CameraText.optionName(this@CameraSettingsActivity, o) + if (inUse) getString(R.string.in_use) else ""
                if (inUse) toCheck = o
            }
            cameraGroup.addView(rb)
        }
        cameraGroup.setOnCheckedChangeListener { group, id ->
            val idx = group.findViewById<RadioButton>(id)?.tag as? Int ?: return@setOnCheckedChangeListener
            select(options[idx], options[idx].zoom)
        }
        val initial = toCheck ?: options.firstOrNull { it.cameraId == savedId } ?: options.firstOrNull()
        if (initial != null) {
            val idx = options.indexOf(initial)
            (cameraGroup.getChildAt(idx) as? RadioButton)?.isChecked = true
            select(initial, if (initial.cameraId == savedId) savedZoom else initial.zoom)
        } else {
            recommendText.text = getString(R.string.no_camera)
        }
    }

    private fun select(o: CameraOption, z: Float) {
        selected = o
        zoom = VideoMath.clampZoom(z, o.facts.zoomMin, o.facts.zoomMax)
        val maxProgress = VideoMath.zoomToSlider(o.facts.zoomMax, o.facts.zoomMin)
        zoomSeek.max = maxProgress.coerceAtLeast(0)
        zoomSeek.progress = VideoMath.zoomToSlider(zoom, o.facts.zoomMin)
        zoomSeek.isEnabled = maxProgress > 0
        updateZoomLabel()
        detailsText.text = CameraText.details(this, o)
    }

    private fun updateZoomLabel() {
        zoomLabel.text = getString(R.string.zoom_label, "%.1f".format(zoom))
    }

    /** P0: one-line conclusion before any numbers. */
    private fun buildRecommendation() {
        val mainOpt = catalog.defaultOption(options)
        val dark = catalog.lowLightOption(options)
        recommendText.text = when {
            mainOpt == null -> getString(R.string.no_camera)
            dark == null || dark.key == mainOpt.key -> getString(R.string.recommend_main_only, CameraText.kind(this, mainOpt.kind))
            else -> getString(R.string.recommend, CameraText.kind(this, mainOpt.kind), CameraText.optionName(this, dark))
        }
        if (mainOpt != null) recommendText.append("\n" + getString(R.string.lens_note_short))
    }

    private fun toggle(target: View, button: Button) {
        val show = target.visibility != View.VISIBLE
        target.visibility = if (show) View.VISIBLE else View.GONE
        button.setText(if (show) R.string.details_hide else R.string.details_show)
    }

    // ---------------------------------------------------------------- test shot

    private fun startTest() {
        val o = selected ?: return
        if (testing) return
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            testResult.text = getString(R.string.err_permission)
            return
        }
        testing = true
        testStarted = null
        testButton.isEnabled = false
        testButton.setText(R.string.test_running)
        testResult.text = ""
        testDetails.visibility = View.GONE
        testDetailsToggle.visibility = View.GONE
        testVideo.visibility = View.GONE
        testVideo.stopPlayback()
        val cfg = settings.snapshot().copy(
            cameraId = o.cameraId, zoomRatio = zoom, audio = false, overlay = false, splitMinutes = 0, loopCapacityGb = 0,
        )
        val provider = object : OutputProvider {
            override fun open(part: Int): VideoOutput {
                val pfd = ParcelFileDescriptor.open(
                    testFile,
                    ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE,
                )
                return VideoOutput(Uri.fromFile(testFile), testFile.name, pfd, false)
            }

            override fun close(output: VideoOutput): Boolean {
                try {
                    output.pfd.close()
                } catch (_: Exception) {
                }
                return testFile.length() > 0
            }
        }
        recorder.start(cfg, -1, provider)
    }

    override fun onStarted(info: StartedInfo) {
        testStarted = info
        main.postDelayed({ recorder.stop() }, TEST_MS)
    }

    override fun onFinished(result: RecordingResult) {
        testing = false
        testButton.isEnabled = true
        testButton.setText(R.string.test_button)
        if (result.savedFiles == 0 || !testFile.exists()) {
            val err = result.error
            testResult.text = if (err != null) getString(RecordingService.errorText(err)) else getString(R.string.test_failed)
            return
        }
        val exposure = recorder.lastExposure
        val started = testStarted
        bg.execute {
            val analysis = analyze(testFile)
            main.post { showResult(analysis, exposure, started) }
        }
    }

    private data class Analysis(val durationMs: Long, val sizeBytes: Long, val luma: Double?)

    private fun analyze(file: File): Analysis {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.absolutePath)
            val duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val frame = r.getFrameAtTime(duration * 500L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            Analysis(duration, file.length(), frame?.let { averageLuma(it) })
        } catch (e: Exception) {
            Analysis(0L, file.length(), null)
        } finally {
            try {
                r.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun averageLuma(frame: Bitmap): Double {
        val small = Bitmap.createScaledBitmap(frame, 64, 36, true)
        var sum = 0.0
        val px = IntArray(small.width * small.height)
        small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
        for (c in px) {
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            sum += 0.299 * r + 0.587 * g + 0.114 * b
        }
        if (small !== frame) small.recycle()
        frame.recycle()
        return sum / px.size
    }

    private fun showResult(a: Analysis, exposure: com.okamejiiya.blackcam.recording.ExposureInfo?, started: StartedInfo?) {
        val seconds = a.durationMs / 1000.0
        val bps = if (seconds > 0.5) (a.sizeBytes * 8 / seconds).toInt() else started?.bitrate ?: 0
        val per10 = VideoMath.bytesForDuration(bps, settings.audio, 600)
        val perHour = VideoMath.bytesForDuration(bps, settings.audio, 3600)
        val free = VideoStore(this).freeBytes()
        val remain = VideoMath.remainingSeconds(free, bps, settings.audio, ProtectionPolicy.STORAGE_MIN_BYTES)
        val brightness = a.luma?.let {
            getString(
                when (Brightness.classify(it)) {
                    Brightness.DARK -> R.string.brightness_dark
                    Brightness.DIM -> R.string.brightness_dim
                    Brightness.NORMAL -> R.string.brightness_normal
                    Brightness.BRIGHT -> R.string.brightness_bright
                }
            )
        } ?: "?"
        testResult.text = getString(
            R.string.test_summary,
            VideoMath.formatBytes(per10), VideoMath.formatBytes(perHour), remain / 3600, (remain % 3600) / 60, brightness,
        )
        val sb = StringBuilder()
        sb.append(getString(R.string.test_bitrate, "%.1f".format(bps / 1e6))).append('\n')
        if (started != null) {
            sb.append(getString(R.string.test_format, "${started.size.width}×${started.size.height}", started.fps, started.codec.name)).append('\n')
            if (started.fallback) sb.append(getString(R.string.result_fallback)).append('\n')
        }
        if (exposure != null) {
            val shutter = if (exposure.exposureNs > 0) "1/%d s".format((1e9 / exposure.exposureNs).toInt().coerceAtLeast(1)) else "?"
            sb.append(getString(R.string.test_exposure, exposure.iso, shutter, "%.1f".format(exposure.aperture), "%.2f".format(exposure.focalMm)))
        }
        testDetails.text = sb.toString().trimEnd()
        testDetailsToggle.visibility = View.VISIBLE
        testVideo.visibility = View.VISIBLE
        testVideo.setVideoURI(Uri.fromFile(testFile))
        testVideo.start()
    }

    private fun showFullscreen() {
        fullscreen.visibility = View.VISIBLE
        fullscreenVideo.setVideoURI(Uri.fromFile(testFile))
        fullscreenVideo.start()
    }

    private fun hideFullscreen() {
        fullscreenVideo.stopPlayback()
        fullscreen.visibility = View.GONE
    }

    override fun onStop() {
        super.onStop()
        if (testing) recorder.stop()
        testVideo.stopPlayback()
    }

    override fun onDestroy() {
        recorder.shutdown()
        bg.shutdown()
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    companion object {
        private const val TEST_MS = 3000L
    }
}
