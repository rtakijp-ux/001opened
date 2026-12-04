package com.okamejiiya.blackcam

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings as SystemSettings
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.okamejiiya.blackcam.data.SaveTarget
import com.okamejiiya.blackcam.data.Settings
import com.okamejiiya.blackcam.domain.Codec
import com.okamejiiya.blackcam.domain.LensKind
import com.okamejiiya.blackcam.domain.LoopPolicy
import com.okamejiiya.blackcam.domain.QualityPreset
import com.okamejiiya.blackcam.domain.SplitPolicy
import com.okamejiiya.blackcam.domain.StopReason
import com.okamejiiya.blackcam.domain.VideoMath
import com.okamejiiya.blackcam.domain.VideoSize
import com.okamejiiya.blackcam.recording.EncoderCaps
import com.okamejiiya.blackcam.recording.RecordingService
import com.okamejiiya.blackcam.system.CameraCatalog
import com.okamejiiya.blackcam.system.CameraOption
import com.okamejiiya.blackcam.system.VideoStore
import com.okamejiiya.blackcam.ui.CameraSettingsActivity
import com.okamejiiya.blackcam.ui.CameraText
import com.okamejiiya.blackcam.ui.RecordingsActivity
import java.util.concurrent.Executors

/**
 * Black screen. Starts recording right after launch and stops when the app goes to the background.
 * Tapping the screen opens the settings panel (simple first, "advanced" folded — P0).
 */
class MainActivity : Activity(), RecordingService.StatusListener {

    private lateinit var settings: Settings
    private lateinit var store: VideoStore
    private lateinit var catalog: CameraCatalog
    private val main = Handler(Looper.getMainLooper())
    private val bg = Executors.newSingleThreadExecutor()

    private var service: RecordingService? = null
    private var status = RecordingService.Status.IDLE
    private var deviceDegrees = -1
    private lateinit var orientationListener: OrientationEventListener

    /** Start automatically once the service is connected (launch, not when returning from our own screens). */
    private var autoStartPending = true
    private var internalNavigation = false
    /** "Darken screen" button: dim to minimum even when auto-dim is off, until the panel is opened again. */
    private var forceDim = false
    /** Touches that start shortly after the panel opens are ignored, so a stray tap cannot change a setting. */
    private var panelOpenedAt = 0L
    /** Restart after the current recording has been saved (P8 "apply now"). */
    private var restartAfterStop = false
    private var updatingUi = false
    private var cameraOptions: List<CameraOption> = emptyList()
    /** Last selection set by code per spinner, so the delayed selection callbacks can be ignored. */
    private val knownPositions = HashMap<AdapterView<*>, Int>()

    // Staged (not yet saved) panel values.
    private var stagedCameraId: String? = null
    private var stagedZoom = 1f
    private var stagedFolder: String? = null
    private var sizes: List<VideoSize> = emptyList()
    private var fpsList: List<Int> = emptyList()

    private lateinit var root: View
    private lateinit var recDot: TextView
    private lateinit var stoppedText: TextView
    private lateinit var hintText: TextView
    private lateinit var onboarding: View
    private lateinit var protectionNotice: TextView
    private lateinit var panel: View
    private lateinit var statusText: TextView
    private lateinit var startStop: Button
    private lateinit var storageText: TextView
    private lateinit var permissionButton: Button
    private lateinit var qualityGroup: RadioGroup
    private lateinit var qualityCustomNote: TextView
    private lateinit var audioSwitch: Switch
    private lateinit var saveGroup: RadioGroup
    private lateinit var folderText: TextView
    private lateinit var lensGroup: RadioGroup
    private lateinit var cameraText: TextView
    private lateinit var advancedToggle: Button
    private lateinit var advancedSection: View
    private lateinit var resolutionSpinner: Spinner
    private lateinit var fpsSpinner: Spinner
    private lateinit var codecSpinner: Spinner
    private lateinit var bitrateSpinner: Spinner
    private lateinit var saveDetailSpinner: Spinner
    private lateinit var stabilizationSwitch: Switch
    private lateinit var indicatorSwitch: Switch
    private lateinit var volumeKeysSwitch: Switch
    private lateinit var splitSpinner: Spinner
    private lateinit var loopSpinner: Spinner
    private lateinit var overlaySwitch: Switch
    private lateinit var overlayLocationSwitch: Switch
    private lateinit var lastResultText: TextView
    private lateinit var autoDimSwitch: Switch

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val s = (binder as RecordingService.LocalBinder).service
            service = s
            s.addListener(this@MainActivity)
            maybeAutoStart()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        store = VideoStore(this)
        catalog = CameraCatalog(this)
        setContentView(R.layout.activity_main)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        bindViews()
        setUpSystemBars()
        orientationListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation != ORIENTATION_UNKNOWN) deviceDegrees = orientation
            }
        }
        checkDeviceChange()
        bg.execute {
            val n = store.rescuePending()
            if (n > 0) main.post { toast(getString(R.string.toast_rescued, n)) }
        }
        if (!settings.onboardingDone) {
            onboarding.visibility = View.VISIBLE
            autoStartPending = false
        } else if (settings.tapHintCount < TAP_HINT_TIMES) {
            settings.tapHintCount = settings.tapHintCount + 1
            hintText.visibility = View.VISIBLE
            main.postDelayed({ hintText.visibility = View.GONE }, 6000)
        }
        showProtectionNotice(StopReason.fromKey(settings.protectionStop))
        settings.protectionStop = null
        updateBrightness()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Launched again from the tile/widget while the activity exists: record if idle.
        if (status == RecordingService.Status.IDLE && settings.onboardingDone) autoStartPending = true
        maybeAutoStart()
    }

    override fun onStart() {
        super.onStart()
        if (orientationListener.canDetectOrientation()) orientationListener.enable()
        bindService(Intent(this, RecordingService::class.java), connection, Context.BIND_AUTO_CREATE)
        if (internalNavigation) {
            internalNavigation = false
            refreshPanel()
        }
    }

    override fun onStop() {
        super.onStop()
        orientationListener.disable()
        // Leaving the app (home, back, screen off) stops and saves; the service finishes saving in the background.
        service?.let {
            if (it.status == RecordingService.Status.RECORDING || it.status == RecordingService.Status.STARTING) it.stopRecording()
            it.removeListener(this)
        }
        restartAfterStop = false
        try {
            unbindService(connection)
        } catch (_: Exception) {
        }
        service = null
        if (!internalNavigation) {
            // A later launch starts recording again.
            autoStartPending = settings.onboardingDone
        }
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        bg.shutdown()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- views

    private fun bindViews() {
        root = findViewById(R.id.root)
        recDot = findViewById(R.id.recDot)
        stoppedText = findViewById(R.id.stoppedText)
        hintText = findViewById(R.id.hintText)
        onboarding = findViewById(R.id.onboarding)
        protectionNotice = findViewById(R.id.protectionNotice)
        panel = findViewById(R.id.panel)
        statusText = findViewById(R.id.statusText)
        startStop = findViewById(R.id.startStop)
        storageText = findViewById(R.id.storageText)
        permissionButton = findViewById(R.id.permissionButton)
        qualityGroup = findViewById(R.id.qualityGroup)
        qualityCustomNote = findViewById(R.id.qualityCustomNote)
        audioSwitch = findViewById(R.id.audioSwitch)
        saveGroup = findViewById(R.id.saveGroup)
        folderText = findViewById(R.id.folderText)
        lensGroup = findViewById(R.id.lensGroup)
        cameraText = findViewById(R.id.cameraText)
        advancedToggle = findViewById(R.id.advancedToggle)
        advancedSection = findViewById(R.id.advancedSection)
        resolutionSpinner = findViewById(R.id.resolutionSpinner)
        fpsSpinner = findViewById(R.id.fpsSpinner)
        codecSpinner = findViewById(R.id.codecSpinner)
        bitrateSpinner = findViewById(R.id.bitrateSpinner)
        saveDetailSpinner = findViewById(R.id.saveDetailSpinner)
        stabilizationSwitch = findViewById(R.id.stabilizationSwitch)
        indicatorSwitch = findViewById(R.id.indicatorSwitch)
        volumeKeysSwitch = findViewById(R.id.volumeKeysSwitch)
        splitSpinner = findViewById(R.id.splitSpinner)
        loopSpinner = findViewById(R.id.loopSpinner)
        overlaySwitch = findViewById(R.id.overlaySwitch)
        overlayLocationSwitch = findViewById(R.id.overlayLocationSwitch)
        lastResultText = findViewById(R.id.lastResultText)
        autoDimSwitch = findViewById(R.id.autoDimSwitch)
        findViewById<Button>(R.id.dimButton).setOnClickListener {
            forceDim = true
            closePanel()
        }

        root.setOnClickListener {
            if (onboarding.visibility != View.VISIBLE) openPanel()
        }
        findViewById<Button>(R.id.onboardingOk).setOnClickListener {
            settings.onboardingDone = true
            onboarding.visibility = View.GONE
            updateBrightness()
            autoStartPending = true
            maybeAutoStart()
        }
        startStop.setOnClickListener { toggleRecording() }
        permissionButton.setOnClickListener { openAppSettings() }
        findViewById<Button>(R.id.closeButton).setOnClickListener { closePanel() }
        findViewById<Button>(R.id.saveButton).setOnClickListener {
            saveFromUi()
            toast(getString(R.string.saved_next_time))
            refreshPanel()
        }
        findViewById<Button>(R.id.applyNowButton).setOnClickListener { applyNow() }
        findViewById<Button>(R.id.recordingsButton).setOnClickListener {
            internalNavigation = true
            startActivity(Intent(this, RecordingsActivity::class.java))
        }
        findViewById<Button>(R.id.cameraDetailButton).setOnClickListener {
            saveFromUi()
            internalNavigation = true
            startActivity(Intent(this, CameraSettingsActivity::class.java))
        }
        findViewById<Button>(R.id.chooseFolderButton).setOnClickListener { chooseFolder() }
        advancedToggle.setOnClickListener {
            settings.advancedOpen = !settings.advancedOpen
            updateAdvancedVisibility()
        }

        qualityGroup.setOnCheckedChangeListener { _, id ->
            if (updatingUi) return@setOnCheckedChangeListener
            val preset = when (id) {
                R.id.qualityLong -> QualityPreset.LONG
                R.id.qualityStandard -> QualityPreset.STANDARD
                R.id.qualityHigh -> QualityPreset.HIGH
                else -> null
            } ?: return@setOnCheckedChangeListener
            applyPresetToSpinners(preset)
        }
        saveGroup.setOnCheckedChangeListener { _, id ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (id == R.id.saveFolder) {
                if (stagedFolder.isNullOrBlank()) chooseFolder()
                setSpinner(saveDetailSpinner, 2)
            } else {
                if (saveDetailSpinner.selectedItemPosition == 2) setSpinner(saveDetailSpinner, 0)
            }
            updateFolderText()
        }
        lensGroup.setOnCheckedChangeListener { _, id ->
            if (updatingUi) return@setOnCheckedChangeListener
            val kind = when (id) {
                R.id.lensMain -> LensKind.MAIN
                R.id.lensWide -> LensKind.ULTRA_WIDE
                R.id.lensTele -> LensKind.TELE
                else -> null
            } ?: return@setOnCheckedChangeListener
            catalog.simpleOption(cameraOptions, kind)?.let {
                stagedCameraId = it.cameraId
                stagedZoom = it.zoom
                updateCameraText()
                reloadSizes()
            }
        }
        overlayLocationSwitch.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (checked && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOCATION)
            }
        }

        val onPick = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (parent == null || knownPositions[parent] == position) return
                knownPositions[parent] = position
                if (updatingUi) return
                if (parent === resolutionSpinner) reloadFps()
                if (parent === saveDetailSpinner) {
                    updatingUi = true
                    saveGroup.check(if (position == 2) R.id.saveFolder else R.id.saveAlbum)
                    updatingUi = false
                    if (position == 2 && stagedFolder.isNullOrBlank()) chooseFolder()
                    updateFolderText()
                }
                syncQualityRadio()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        listOf(resolutionSpinner, fpsSpinner, codecSpinner, bitrateSpinner, saveDetailSpinner).forEach { it.onItemSelectedListener = onPick }
    }

    // ---------------------------------------------------------------- panel

    private fun openPanel() {
        refreshPanel()
        forceDim = false
        panelOpenedAt = android.os.SystemClock.uptimeMillis()
        panel.visibility = View.VISIBLE
        hintText.visibility = View.GONE
        updateBrightness()
        resetAutoClose()
        main.post(tick)
    }

    private fun closePanel() {
        panel.visibility = View.GONE
        main.removeCallbacks(autoClose)
        main.removeCallbacks(tick)
        updateBrightness()
        updateBlackScreen()
    }

    private val autoClose = Runnable { if (panel.visibility == View.VISIBLE) closePanel() }

    private fun resetAutoClose() {
        main.removeCallbacks(autoClose)
        main.postDelayed(autoClose, AUTO_CLOSE_MS)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (panel.visibility == View.VISIBLE) {
            // Ignore every gesture that began right after the panel appeared (e.g. a second tap on the black screen).
            if (ev.downTime - panelOpenedAt < PANEL_TOUCH_GUARD_MS) return true
            if (ev.action == MotionEvent.ACTION_DOWN) resetAutoClose()
        }
        return super.dispatchTouchEvent(ev)
    }

    private val tick = object : Runnable {
        override fun run() {
            if (panel.visibility != View.VISIBLE) return
            updateHeader()
            main.postDelayed(this, 1000)
        }
    }

    private fun refreshPanel() {
        updatingUi = true
        cameraOptions = catalog.options()
        stagedCameraId = settings.cameraId ?: catalog.defaultOption(cameraOptions)?.cameraId
        stagedZoom = settings.zoomRatio
        stagedFolder = settings.folderUri

        audioSwitch.isChecked = settings.audio
        stabilizationSwitch.isChecked = settings.stabilization
        indicatorSwitch.isChecked = settings.showIndicator
        volumeKeysSwitch.isChecked = settings.volumeKeys
        autoDimSwitch.isChecked = settings.autoDim
        overlaySwitch.isChecked = settings.overlay
        overlayLocationSwitch.isChecked = settings.overlayLocation

        val hevc = EncoderCaps.hevcSupported()
        val codecs = if (hevc) listOf(Codec.H264, Codec.HEVC) else listOf(Codec.H264)
        codecSpinner.adapter = adapter(codecs.map { getString(if (it == Codec.HEVC) R.string.codec_hevc else R.string.codec_h264) })
        codecSpinner.tag = codecs
        setSpinner(codecSpinner, codecs.indexOf(settings.codec).coerceAtLeast(0))

        bitrateSpinner.adapter = adapter(VideoMath.BITRATE_OPTIONS_MBPS.map { if (it == 0) getString(R.string.bitrate_auto) else "$it Mbps" })
        setSpinner(bitrateSpinner, VideoMath.BITRATE_OPTIONS_MBPS.indexOf(settings.bitrateMbps).coerceAtLeast(0))

        saveDetailSpinner.adapter = adapter(listOf(getString(R.string.save_dcim), getString(R.string.save_movies), getString(R.string.save_folder_custom)))
        setSpinner(saveDetailSpinner, settings.saveTarget.ordinal)
        saveGroup.check(if (settings.saveTarget == SaveTarget.FOLDER) R.id.saveFolder else R.id.saveAlbum)

        splitSpinner.adapter = adapter(SplitPolicy.MINUTE_OPTIONS.map { if (it == 0) getString(R.string.split_off) else getString(R.string.split_minutes, it) })
        setSpinner(splitSpinner, SplitPolicy.MINUTE_OPTIONS.indexOf(settings.splitMinutes).coerceAtLeast(0))
        loopSpinner.adapter = adapter(LoopPolicy.CAPACITY_OPTIONS_GB.map { if (it == 0) getString(R.string.loop_off) else getString(R.string.loop_gb, it) })
        setSpinner(loopSpinner, LoopPolicy.CAPACITY_OPTIONS_GB.indexOf(settings.loopCapacityGb).coerceAtLeast(0))

        reloadSizes(settings.width, settings.height, settings.fps)
        updateLensRadios()
        updateCameraText()
        updateFolderText()
        updateAdvancedVisibility()
        updatingUi = false
        syncQualityRadio()

        permissionButton.visibility = if (missingPermissions().isEmpty()) View.GONE else View.VISIBLE
        lastResultText.text = settings.lastResult ?: getString(R.string.result_none)
        updateHeader()
    }

    private fun updateAdvancedVisibility() {
        val open = settings.advancedOpen
        advancedSection.visibility = if (open) View.VISIBLE else View.GONE
        advancedToggle.setText(if (open) R.string.advanced_hide else R.string.advanced_show)
    }

    private fun reloadSizes(wantW: Int? = null, wantH: Int? = null, wantFps: Int? = null) {
        val id = stagedCameraId
        val facts = id?.let { catalog.facts(it) }
        val prev = sizes.getOrNull(resolutionSpinner.selectedItemPosition)
        sizes = facts?.videoSizes?.ifEmpty { null } ?: listOf(VideoSize(1920, 1080))
        val was = updatingUi
        updatingUi = true
        resolutionSpinner.adapter = adapter(sizes.map { "${VideoMath.resolutionLabel(it.width, it.height)} (${it.width}×${it.height})" })
        val w = wantW ?: prev?.width ?: 1920
        val h = wantH ?: prev?.height ?: 1080
        val idx = sizes.indexOfFirst { it.width == w && it.height == h }.takeIf { it >= 0 }
            ?: sizes.indexOfFirst { it.width == 1920 && it.height == 1080 }.takeIf { it >= 0 } ?: 0
        setSpinner(resolutionSpinner, idx)
        reloadFps(wantFps)
        updatingUi = was
        val has4k = sizes.any { maxOf(it.width, it.height) >= 3840 }
        findViewById<RadioButton>(R.id.qualityHigh).isEnabled = has4k
    }

    private fun reloadFps(want: Int? = null) {
        val size = sizes.getOrNull(resolutionSpinner.selectedItemPosition) ?: VideoSize(1920, 1080)
        val prev = fpsList.getOrNull(fpsSpinner.selectedItemPosition)
        fpsList = stagedCameraId?.let { catalog.fpsFor(it, size) } ?: listOf(30)
        val was = updatingUi
        updatingUi = true
        fpsSpinner.adapter = adapter(fpsList.map { "$it fps" })
        val target = want ?: prev ?: 30
        val idx = fpsList.indexOf(target).takeIf { it >= 0 } ?: fpsList.indexOf(30).takeIf { it >= 0 } ?: 0
        setSpinner(fpsSpinner, idx)
        updatingUi = was
    }

    private fun applyPresetToSpinners(p: QualityPreset) {
        updatingUi = true
        val idx = sizes.indexOfFirst { it.width == p.width && it.height == p.height }
        if (idx >= 0) setSpinner(resolutionSpinner, idx)
        reloadFps(p.fps)
        @Suppress("UNCHECKED_CAST")
        val codecs = codecSpinner.tag as? List<Codec> ?: listOf(Codec.H264)
        val ci = codecs.indexOf(p.codec)
        setSpinner(codecSpinner, if (ci >= 0) ci else 0)
        setSpinner(bitrateSpinner, VideoMath.BITRATE_OPTIONS_MBPS.indexOf(p.bitrateMbps).coerceAtLeast(0))
        updatingUi = false
        syncQualityRadio()
    }

    private fun stagedSize() = sizes.getOrNull(resolutionSpinner.selectedItemPosition) ?: VideoSize(1920, 1080)
    private fun stagedFps() = fpsList.getOrNull(fpsSpinner.selectedItemPosition) ?: 30

    @Suppress("UNCHECKED_CAST")
    private fun stagedCodec(): Codec = (codecSpinner.tag as? List<Codec>)?.getOrNull(codecSpinner.selectedItemPosition) ?: Codec.H264
    private fun stagedBitrate() = VideoMath.BITRATE_OPTIONS_MBPS.getOrNull(bitrateSpinner.selectedItemPosition) ?: 0

    private fun syncQualityRadio() {
        if (updatingUi) return
        val s = stagedSize()
        val preset = QualityPreset.detect(s.width, s.height, stagedFps(), stagedCodec(), stagedBitrate())
        updatingUi = true
        when (preset) {
            QualityPreset.LONG -> qualityGroup.check(R.id.qualityLong)
            QualityPreset.STANDARD -> qualityGroup.check(R.id.qualityStandard)
            QualityPreset.HIGH -> qualityGroup.check(R.id.qualityHigh)
            null -> qualityGroup.clearCheck()
        }
        updatingUi = false
        qualityCustomNote.visibility = if (preset == null) View.VISIBLE else View.GONE
        updateHeader()
    }

    private fun updateLensRadios() {
        val main = catalog.simpleOption(cameraOptions, LensKind.MAIN)
        val wide = catalog.simpleOption(cameraOptions, LensKind.ULTRA_WIDE)
        val tele = catalog.simpleOption(cameraOptions, LensKind.TELE)
        findViewById<RadioButton>(R.id.lensMain).visibility = if (main != null) View.VISIBLE else View.GONE
        findViewById<RadioButton>(R.id.lensWide).visibility = if (wide != null) View.VISIBLE else View.GONE
        findViewById<RadioButton>(R.id.lensTele).visibility = if (tele != null) View.VISIBLE else View.GONE
        val checked = when {
            matches(main) -> R.id.lensMain
            matches(wide) -> R.id.lensWide
            matches(tele) -> R.id.lensTele
            else -> -1
        }
        if (checked == -1) lensGroup.clearCheck() else lensGroup.check(checked)
    }

    private fun matches(o: CameraOption?) =
        o != null && o.cameraId == stagedCameraId && kotlin.math.abs(o.zoom - stagedZoom) < 0.05f

    private fun updateCameraText() {
        val opt = cameraOptions.firstOrNull { it.cameraId == stagedCameraId && kotlin.math.abs(it.zoom - stagedZoom) < 0.05f }
        val name = if (opt != null) CameraText.optionName(this, opt) else CameraText.cameraName(this, stagedCameraId, catalog)
        val rec = service?.started?.cameraId
        val inUse = if (rec != null && rec == stagedCameraId && status == RecordingService.Status.RECORDING) getString(R.string.in_use) else ""
        cameraText.text = getString(R.string.camera_summary, name, "%.1f".format(stagedZoom)) + inUse
    }

    private fun updateFolderText() {
        val target = SaveTarget.entries[saveDetailSpinner.selectedItemPosition.coerceIn(0, 2)]
        folderText.text = when (target) {
            SaveTarget.FOLDER -> if (stagedFolder.isNullOrBlank()) getString(R.string.folder_not_chosen) else getString(R.string.folder_chosen, store.folderLabel(stagedFolder))
            else -> getString(R.string.album_path, target.relativePath.trimEnd('/'))
        }
    }

    private fun updateHeader() {
        val s = service
        val st = s?.status ?: status
        statusText.text = when (st) {
            RecordingService.Status.RECORDING -> getString(R.string.status_recording, VideoMath.formatElapsed(s?.elapsedSeconds() ?: 0))
            RecordingService.Status.STARTING -> getString(R.string.status_starting)
            RecordingService.Status.STOPPING -> getString(R.string.status_saving)
            RecordingService.Status.IDLE -> getString(R.string.status_stopped)
        }
        startStop.text = when (st) {
            RecordingService.Status.RECORDING -> getString(R.string.stop_button)
            RecordingService.Status.STARTING -> getString(R.string.starting_button)
            RecordingService.Status.STOPPING -> getString(R.string.saving_button)
            RecordingService.Status.IDLE -> getString(R.string.start_button)
        }
        startStop.isEnabled = st == RecordingService.Status.RECORDING || st == RecordingService.Status.IDLE
        val free = store.freeBytes()
        val bps = s?.started?.takeIf { st == RecordingService.Status.RECORDING }?.let { it.bitrate to it.audio }
            ?: run {
                val size = stagedSize()
                VideoMath.resolveBitrate(size.width, size.height, stagedFps(), stagedCodec(), stagedBitrate()) to audioSwitch.isChecked
            }
        val remain = VideoMath.remainingSeconds(free, bps.first, bps.second, com.okamejiiya.blackcam.domain.ProtectionPolicy.STORAGE_MIN_BYTES)
        storageText.text = if (free >= 0) {
            getString(R.string.storage_summary, VideoMath.formatBytes(free), remain / 3600, (remain % 3600) / 60)
        } else ""
    }

    private fun saveFromUi() {
        val size = stagedSize()
        settings.width = size.width
        settings.height = size.height
        settings.fps = stagedFps()
        settings.codec = stagedCodec()
        settings.bitrateMbps = stagedBitrate()
        settings.audio = audioSwitch.isChecked
        settings.stabilization = stabilizationSwitch.isChecked
        settings.showIndicator = indicatorSwitch.isChecked
        settings.volumeKeys = volumeKeysSwitch.isChecked
        settings.autoDim = autoDimSwitch.isChecked
        var target = SaveTarget.entries[saveDetailSpinner.selectedItemPosition.coerceIn(0, 2)]
        if (target == SaveTarget.FOLDER && stagedFolder.isNullOrBlank()) target = SaveTarget.DCIM
        settings.saveTarget = target
        settings.folderUri = stagedFolder
        settings.splitMinutes = SplitPolicy.MINUTE_OPTIONS.getOrNull(splitSpinner.selectedItemPosition) ?: 0
        settings.loopCapacityGb = LoopPolicy.CAPACITY_OPTIONS_GB.getOrNull(loopSpinner.selectedItemPosition) ?: 0
        settings.overlay = overlaySwitch.isChecked
        settings.overlayLocation = overlayLocationSwitch.isChecked &&
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (stagedCameraId != null) {
            settings.cameraId = stagedCameraId
            settings.zoomRatio = stagedZoom
        }
        updateBlackScreen()
    }

    /** P8: save and restart the recording so the new settings take effect now. */
    private fun applyNow() {
        saveFromUi()
        val s = service ?: return
        when (s.status) {
            RecordingService.Status.RECORDING -> {
                restartAfterStop = true
                s.stopRecording()
                toast(getString(R.string.applying_now))
            }
            RecordingService.Status.IDLE -> startRecording()
            else -> {}
        }
        refreshPanel()
    }

    // ---------------------------------------------------------------- recording

    private fun maybeAutoStart() {
        if (!autoStartPending || service == null || !settings.onboardingDone) return
        autoStartPending = false
        if (service?.status == RecordingService.Status.IDLE) startRecording()
    }

    private fun toggleRecording() {
        when (service?.status) {
            RecordingService.Status.RECORDING -> service?.stopRecording()
            RecordingService.Status.IDLE -> startRecording()
            else -> {}
        }
    }

    private fun startRecording() {
        val missing = missingPermissions()
        if (missing.isNotEmpty()) {
            val request = missing.toMutableList()
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                request += Manifest.permission.POST_NOTIFICATIONS
            }
            requestPermissions(request.toTypedArray(), REQ_PERMISSIONS)
            return
        }
        protectionNotice.visibility = View.GONE
        RecordingService.start(this, deviceDegrees, settings.audio)
        vibrate(true)
    }

    private fun missingPermissions(): List<String> {
        val list = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) list += Manifest.permission.CAMERA
        if (settings.audio && packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE) &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) list += Manifest.permission.RECORD_AUDIO
        return list
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERMISSIONS) {
            if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                if (settings.audio && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    // Record video only rather than not at all.
                    toast(getString(R.string.mic_denied))
                }
                protectionNotice.visibility = View.GONE
                RecordingService.start(this, deviceDegrees, settings.audio)
            } else {
                openPanel()
            }
        } else if (requestCode == REQ_LOCATION) {
            val granted = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!granted) overlayLocationSwitch.isChecked = false
        }
    }

    override fun onStatus(status: RecordingService.Status) {
        this.status = status
        updateBlackScreen()
        if (panel.visibility == View.VISIBLE) {
            updateHeader()
            updateCameraText()
        }
    }

    override fun onSaved(count: Int) {
        if (count == 0) return
        vibrate(false)
    }

    override fun onResult(text: String, protection: StopReason?) {
        lastResultText.text = text
        if (protection != null) {
            settings.protectionStop = null
            restartAfterStop = false
            showProtectionNotice(protection)
        } else if (restartAfterStop) {
            restartAfterStop = false
            startRecording()
        }
    }

    private fun showProtectionNotice(reason: StopReason?) {
        if (reason == null) {
            protectionNotice.visibility = View.GONE
            return
        }
        protectionNotice.text = getString(RecordingService.protectionText(reason))
        protectionNotice.visibility = View.VISIBLE
    }

    private fun updateBlackScreen() {
        val recording = status == RecordingService.Status.RECORDING
        recDot.visibility = if (recording && settings.showIndicator) View.VISIBLE else View.GONE
        stoppedText.visibility = if (status == RecordingService.Status.IDLE && onboarding.visibility != View.VISIBLE && !autoStartPending) View.VISIBLE else View.GONE
    }

    /** Hides the status and navigation bars and keeps texts below the camera cutout / status bar area. */
    private fun setUpSystemBars() {
        window.insetsController?.let {
            it.hide(WindowInsets.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val extra = (8 * resources.displayMetrics.density).toInt()
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            panel.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            (recDot.layoutParams as FrameLayout.LayoutParams).let {
                it.topMargin = bars.top + extra * 3
                it.leftMargin = bars.left + extra * 3
                recDot.layoutParams = it
            }
            (protectionNotice.layoutParams as FrameLayout.LayoutParams).let {
                it.topMargin = bars.top + extra * 6
                protectionNotice.layoutParams = it
            }
            insets
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.insetsController?.hide(WindowInsets.Type.systemBars())
    }

    private fun updateBrightness() {
        val lp = window.attributes
        val black = panel.visibility != View.VISIBLE && onboarding.visibility != View.VISIBLE
        val dim = black && (settings.autoDim || forceDim)
        lp.screenBrightness = if (dim) 0.01f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }

    // ---------------------------------------------------------------- P9 volume keys

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            settings.volumeKeys && panel.visibility != View.VISIBLE && onboarding.visibility != View.VISIBLE
        ) {
            if (event.repeatCount == 0) toggleRecording()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            settings.volumeKeys && panel.visibility != View.VISIBLE && onboarding.visibility != View.VISIBLE
        ) return true
        return super.onKeyUp(keyCode, event)
    }

    private fun vibrate(start: Boolean) {
        try {
            val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java) ?: return
            }
            val effect = if (start) VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE)
            else VibrationEffect.createWaveform(longArrayOf(0, 50, 80, 50), -1)
            vibrator.vibrate(effect)
        } catch (_: Exception) {
        }
    }

    // ---------------------------------------------------------------- misc

    private fun chooseFolder() {
        internalNavigation = true
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_FOLDER)
        } catch (e: Exception) {
            internalNavigation = false
            toast(getString(R.string.err_save_target))
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_FOLDER) return
        val uri = data?.data
        if (resultCode == RESULT_OK && uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            } catch (_: Exception) {
            }
            stagedFolder = uri.toString()
            settings.folderUri = stagedFolder
            setSpinner(saveDetailSpinner, 2)
            updatingUi = true
            saveGroup.check(R.id.saveFolder)
            updatingUi = false
        } else if (stagedFolder.isNullOrBlank()) {
            setSpinner(saveDetailSpinner, 0)
            updatingUi = true
            saveGroup.check(R.id.saveAlbum)
            updatingUi = false
        }
        updateFolderText()
    }

    private fun openAppSettings() {
        internalNavigation = true
        startActivity(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    private fun checkDeviceChange() {
        val sig = catalog.signature()
        val stored = settings.deviceSignature
        if (stored != null && stored != sig) {
            settings.resetCameraSettings()
            toast(getString(R.string.toast_device_changed))
        }
        settings.deviceSignature = sig
    }

    private fun adapter(items: List<String>) =
        ArrayAdapter(this, android.R.layout.simple_spinner_item, items).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

    private fun setSpinner(s: Spinner, index: Int) {
        val was = updatingUi
        updatingUi = true
        if (index in 0 until (s.adapter?.count ?: 0)) {
            knownPositions[s] = index
            s.setSelection(index, false)
        }
        updatingUi = was
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    companion object {
        private const val REQ_PERMISSIONS = 1
        private const val REQ_FOLDER = 2
        private const val REQ_LOCATION = 3
        private const val TAP_HINT_TIMES = 3
        private const val AUTO_CLOSE_MS = 90_000L
        private const val PANEL_TOUCH_GUARD_MS = 600L
    }
}
