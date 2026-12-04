package com.okamejiiya.blackcam.recording

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import com.okamejiiya.blackcam.MainActivity
import com.okamejiiya.blackcam.R
import com.okamejiiya.blackcam.data.RecordingConfig
import com.okamejiiya.blackcam.data.SaveTarget
import com.okamejiiya.blackcam.data.Settings
import com.okamejiiya.blackcam.domain.FileNaming
import com.okamejiiya.blackcam.domain.OverlayText
import com.okamejiiya.blackcam.domain.ProtectionPolicy
import com.okamejiiya.blackcam.domain.StopReason
import com.okamejiiya.blackcam.system.VideoOutput
import com.okamejiiya.blackcam.system.VideoStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Foreground service that owns the recorder, so that saving completes even after the user leaves the app.
 * It also protects the device (P2), enforces loop recording (P3) and feeds the overlay (P7).
 */
class RecordingService : Service(), VideoRecorder.Listener {

    enum class Status { IDLE, STARTING, RECORDING, STOPPING }

    interface StatusListener {
        fun onStatus(status: Status)
        fun onSaved(count: Int) {}
        fun onResult(text: String, protection: StopReason?) {}
    }

    inner class LocalBinder : Binder() {
        val service: RecordingService get() = this@RecordingService
    }

    private val binder = LocalBinder()
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var settings: Settings
    private lateinit var store: VideoStore
    private lateinit var recorder: VideoRecorder
    private val listeners = mutableSetOf<StatusListener>()
    private var activeConfig: RecordingConfig? = null
    private var protectionReason: StopReason? = null
    private var startedInfo: StartedInfo? = null
    @Volatile private var lastLocation: Location? = null
    private var foreground = false

    var status: Status = Status.IDLE
        private set

    val started: StartedInfo? get() = startedInfo

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        store = VideoStore(this)
        recorder = VideoRecorder(this, this)
        createChannel()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopRecording()
            ACTION_START -> {
                goForeground(intent.getBooleanExtra(EXTRA_AUDIO, false))
                startRecording(intent.getIntExtra(EXTRA_DEGREES, -1))
            }
            else -> if (status == Status.IDLE) stopSelf()
        }
        return START_NOT_STICKY
    }

    fun addListener(l: StatusListener) {
        listeners += l
        l.onStatus(status)
    }

    fun removeListener(l: StatusListener) {
        listeners -= l
    }

    private fun setStatus(s: Status) {
        status = s
        listeners.toList().forEach { it.onStatus(s) }
        updateNotification()
    }

    /** Elapsed seconds of the current recording. */
    fun elapsedSeconds(): Long = recorder.elapsedSeconds()

    // ---------------------------------------------------------------- start / stop

    private fun startRecording(deviceDegrees: Int) {
        if (status != Status.IDLE) return
        val cfg = settings.snapshot()
        // P2: do not start when the device is already too hot, the battery is almost empty or storage is low.
        val reason = protectionCheck(cfg)
        if (reason != null) {
            protectionReason = reason
            reportProtection(reason)
            stopForegroundCompat()
            return
        }
        activeConfig = cfg
        protectionReason = null
        startedInfo = null
        setStatus(Status.STARTING)
        val base = FileNaming.baseName(SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()))
        val provider = object : OutputProvider {
            override fun open(part: Int): VideoOutput = store.create(cfg.saveTarget, cfg.folderUri, FileNaming.partName(base, part))
            override fun close(output: VideoOutput): Boolean = store.finish(output)
        }
        if (cfg.overlay && cfg.overlayLocation) startLocation()
        recorder.start(cfg, deviceDegrees, provider) {
            val loc = if (cfg.overlayLocation) lastLocation else null
            OverlayText.format(
                System.currentTimeMillis(),
                latitude = loc?.latitude,
                longitude = loc?.longitude,
                speedMps = if (loc != null && loc.hasSpeed()) loc.speed else null,
            )
        }
        if (cfg.loopCapacityGb > 0) io.execute { store.enforceLoop(settings, cfg.saveTarget, cfg.folderUri, cfg.loopCapacityGb, emptySet()) }
    }

    fun stopRecording() {
        if (status == Status.RECORDING || status == Status.STARTING) {
            setStatus(Status.STOPPING)
            recorder.stop()
        } else if (status == Status.IDLE) {
            stopForegroundCompat()
            stopSelf()
        }
    }

    override fun onStarted(info: StartedInfo) {
        startedInfo = info
        setStatus(Status.RECORDING)
        startProtectionMonitor()
    }

    override fun onPartSaved(name: String) {
        val cfg = activeConfig ?: return
        if (cfg.loopCapacityGb > 0) {
            io.execute { store.enforceLoop(settings, cfg.saveTarget, cfg.folderUri, cfg.loopCapacityGb, setOf(name)) }
        }
    }

    override fun onFinished(result: RecordingResult) {
        stopProtectionMonitor()
        stopLocation()
        val cfg = activeConfig
        val text = describe(result, cfg)
        settings.lastResult = text
        if (result.savedFiles > 0) {
            Toast.makeText(this, getString(R.string.toast_saved, result.savedFiles), Toast.LENGTH_SHORT).show()
        }
        if (cfg != null && cfg.loopCapacityGb > 0) {
            io.execute { store.enforceLoop(settings, cfg.saveTarget, cfg.folderUri, cfg.loopCapacityGb, emptySet()) }
        }
        val protection = protectionReason
        activeConfig = null
        setStatus(Status.IDLE)
        listeners.toList().forEach {
            it.onSaved(result.savedFiles)
            it.onResult(text, protection)
        }
        stopForegroundCompat()
        if (listeners.isEmpty()) stopSelf()
    }

    private fun describe(result: RecordingResult, cfg: RecordingConfig?): String {
        val where = when (cfg?.saveTarget) {
            SaveTarget.FOLDER -> store.folderLabel(cfg.folderUri)
            null -> ""
            else -> cfg.saveTarget.relativePath.trimEnd('/')
        }
        val sb = StringBuilder()
        val err = result.error
        if (protectionReason != null) {
            sb.append(getString(protectionText(protectionReason!!)))
        } else if (err != null) {
            sb.append(getString(errorText(err)))
        }
        if (result.savedFiles > 0) {
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(getString(R.string.result_saved, result.savedFiles, where))
        } else if (sb.isEmpty()) {
            sb.append(getString(R.string.result_nothing))
        }
        if (result.fallback) sb.append('\n').append(getString(R.string.result_fallback))
        return sb.toString()
    }

    // ---------------------------------------------------------------- P2 protection

    private var thermalListener: PowerManager.OnThermalStatusChangedListener? = null

    private val protectionTick = object : Runnable {
        override fun run() {
            if (status != Status.RECORDING) return
            val cfg = activeConfig ?: return
            val reason = protectionCheck(cfg)
            if (reason != null) protectiveStop(reason) else main.postDelayed(this, PROTECTION_INTERVAL_MS)
        }
    }

    private fun startProtectionMonitor() {
        main.removeCallbacks(protectionTick)
        main.postDelayed(protectionTick, PROTECTION_INTERVAL_MS)
        val pm = getSystemService(PowerManager::class.java)
        val l = PowerManager.OnThermalStatusChangedListener { s ->
            if (s >= ProtectionPolicy.THERMAL_SEVERE && status == Status.RECORDING) protectiveStop(StopReason.THERMAL)
        }
        thermalListener = l
        try {
            pm.addThermalStatusListener(mainExecutor, l)
        } catch (_: Exception) {
        }
    }

    private fun stopProtectionMonitor() {
        main.removeCallbacks(protectionTick)
        thermalListener?.let {
            try {
                getSystemService(PowerManager::class.java).removeThermalStatusListener(it)
            } catch (_: Exception) {
            }
        }
        thermalListener = null
    }

    private fun protectionCheck(cfg: RecordingConfig): StopReason? {
        val thermal = try {
            getSystemService(PowerManager::class.java).currentThermalStatus
        } catch (e: Exception) {
            0
        }
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        // Loop recording frees space by itself, so the storage rule only applies without it.
        val free = if (cfg.loopCapacityGb > 0) -1L else store.freeBytes()
        return ProtectionPolicy.check(thermal, percent, plugged, free)
    }

    private fun protectiveStop(reason: StopReason) {
        if (status != Status.RECORDING) return
        protectionReason = reason
        settings.protectionStop = reason.key
        stopRecording()
    }

    private fun reportProtection(reason: StopReason) {
        settings.protectionStop = reason.key
        val text = getString(protectionText(reason))
        settings.lastResult = text
        listeners.toList().forEach { it.onResult(text, reason) }
        if (listeners.isEmpty()) stopSelf()
    }

    // ---------------------------------------------------------------- P7 location

    private val locationListener = LocationListener { loc -> lastLocation = loc }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        val lm = getSystemService(LocationManager::class.java) ?: return
        try {
            lastLocation = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, Looper.getMainLooper())
            }
        } catch (_: Exception) {
        }
    }

    private fun stopLocation() {
        try {
            getSystemService(LocationManager::class.java)?.removeUpdates(locationListener)
        } catch (_: Exception) {
        }
        lastLocation = null
    }

    // ---------------------------------------------------------------- notification

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL, getString(R.string.channel_recording), NotificationManager.IMPORTANCE_LOW)
        ch.setShowBadge(false)
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, RecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = if (status == Status.STOPPING) R.string.notification_saving else R.string.notification_recording
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_rec)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(text))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, getString(R.string.action_stop), stop).build())
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return builder.build()
    }

    private fun goForeground(audio: Boolean) {
        val micGranted = audio && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
            (if (micGranted) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
        try {
            startForeground(NOTIFICATION_ID, buildNotification(), type)
            foreground = true
        } catch (_: Exception) {
            foreground = false
        }
    }

    private fun updateNotification() {
        if (!foreground) return
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
        } catch (_: Exception) {
        }
    }

    private fun stopForegroundCompat() {
        if (foreground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foreground = false
        }
    }

    override fun onDestroy() {
        stopProtectionMonitor()
        stopLocation()
        recorder.shutdown()
        io.shutdown()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.okamejiiya.blackcam.START"
        const val ACTION_STOP = "com.okamejiiya.blackcam.STOP"
        const val EXTRA_DEGREES = "degrees"
        const val EXTRA_AUDIO = "audio"
        private const val CHANNEL = "recording"
        private const val NOTIFICATION_ID = 1
        private const val PROTECTION_INTERVAL_MS = 15_000L

        fun start(context: Context, degrees: Int, audio: Boolean) {
            val i = Intent(context, RecordingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_DEGREES, degrees)
                .putExtra(EXTRA_AUDIO, audio)
            context.startForegroundService(i)
        }

        fun protectionText(r: StopReason): Int = when (r) {
            StopReason.THERMAL -> R.string.protect_thermal
            StopReason.BATTERY -> R.string.protect_battery
            StopReason.STORAGE -> R.string.protect_storage
        }

        fun errorText(e: RecorderError): Int = when (e) {
            RecorderError.CAMERA -> R.string.err_camera
            RecorderError.RECORDER -> R.string.err_recorder
            RecorderError.UNSUPPORTED -> R.string.err_unsupported
            RecorderError.STORAGE_FULL -> R.string.err_storage_full
            RecorderError.SAVE_TARGET -> R.string.err_save_target
            RecorderError.PERMISSION -> R.string.err_permission
            RecorderError.NO_CAMERA -> R.string.err_no_camera
        }
    }
}
