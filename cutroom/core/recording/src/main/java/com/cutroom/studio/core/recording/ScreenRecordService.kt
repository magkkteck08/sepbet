package com.cutroom.studio.core.recording

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScreenRecordService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var muxerRecorder: MediaMuxerRecorder? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputUri: Uri? = null
    private var outputFileName: String? = null

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overlayTimerView: TextView? = null
    private var overlayPauseBtn: TextView? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var isPaused = false
    private var isStopping = false
    private var elapsedSeconds = 0L

    private val timerRunnable = object : Runnable {
        override fun run() {
            if (!isPaused && muxerRecorder != null) {
                elapsedSeconds += 1
                RecordingStateManager.onTick(elapsedSeconds)
                overlayTimerView?.text = formatDuration(elapsedSeconds)
                updateNotification()
            }
            if (muxerRecorder != null) {
                mainHandler.postDelayed(this, 1000L)
            }
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopRecordingAndShutdown()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_PAUSE -> handlePause()
            ACTION_RESUME -> handleResume()
            ACTION_STOP -> stopRecordingAndShutdown()
        }
        return START_NOT_STICKY
    }

    private fun handleStart(intent: Intent) {
        if (muxerRecorder != null) return
        isStopping = false
        isPaused = false
        elapsedSeconds = 0L

        val audioName = intent.getStringExtra(EXTRA_AUDIO_MODE) ?: RecordingAudioMode.MICROPHONE.name
        val audioMode = runCatching { RecordingAudioMode.valueOf(audioName) }.getOrDefault(RecordingAudioMode.MICROPHONE)
        val hasMicPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val needsMicType = hasMicPerm && audioMode != RecordingAudioMode.MUTE

        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && needsMicType) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            RecordingStateManager.onError("Screen capture permission was not granted.")
            stopSelf()
            return
        }

        val resName = intent.getStringExtra(EXTRA_RESOLUTION) ?: RecordingResolution.FHD_1080.name
        val resolution = runCatching { RecordingResolution.valueOf(resName) }.getOrDefault(RecordingResolution.FHD_1080)
        val fps = intent.getIntExtra(EXTRA_FPS, 30)
        val isLandscape = intent.getBooleanExtra(EXTRA_LANDSCAPE, false)
        val codecName = intent.getStringExtra(EXTRA_CODEC) ?: RecordingCodec.H264.name
        val codec = runCatching { RecordingCodec.valueOf(codecName) }.getOrDefault(RecordingCodec.H264)
        val config = RecordingConfig(resolution, fps, isLandscape, audioMode, codec)

        try {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("Unable to initialize MediaProjection")
            mediaProjection = projection
            projection.registerCallback(projectionCallback, mainHandler)

            val pfd = openOutputFileDescriptor()
            outputPfd = pfd

            val dm = resources.displayMetrics
            val (capW, capH) = config.resolveCaptureSize(dm.widthPixels, dm.heightPixels)
            val recorder = MediaMuxerRecorder(config, capW, capH, pfd.fileDescriptor, projection)
            recorder.prepare()
            muxerRecorder = recorder

            virtualDisplay = projection.createVirtualDisplay(
                "CutroomCapture",
                capW,
                capH,
                dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.inputSurface,
                null,
                mainHandler
            )

            recorder.start()
            RecordingStateManager.onStarted()
            showFloatingControlsIfPermitted()
            mainHandler.postDelayed(timerRunnable, 1000L)
            updateNotification()
        } catch (t: Throwable) {
            RecordingStateManager.onError("Recording failed: ${t.localizedMessage ?: t.javaClass.simpleName}")
            cleanupResources(discardOutput = true)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun openOutputFileDescriptor(): ParcelFileDescriptor {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "Cutroom_$stamp.mp4"
        outputFileName = fileName
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Cutroom")
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create MediaStore entry")
            outputUri = uri
            contentResolver.openFileDescriptor(uri, "rw")
                ?: throw IllegalStateException("Could not open output file descriptor")
        } else {
            val dir = File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Cutroom").apply { mkdirs() }
            val file = File(dir, fileName)
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE)
        }
    }

    private fun handlePause() {
        if (muxerRecorder == null || isPaused) return
        muxerRecorder?.pause()
        isPaused = true
        overlayPauseBtn?.text = "Resume"
        RecordingStateManager.onPaused()
        updateNotification()
    }

    private fun handleResume() {
        if (muxerRecorder == null || !isPaused) return
        muxerRecorder?.resume()
        isPaused = false
        overlayPauseBtn?.text = "Pause"
        RecordingStateManager.onResumed()
        updateNotification()
    }

    private fun stopRecordingAndShutdown() {
        if (isStopping) return
        isStopping = true
        mainHandler.removeCallbacks(timerRunnable)
        val savedName = outputFileName
        cleanupResources(discardOutput = false)
        RecordingStateManager.onStopped(savedName?.let { "Movies/Cutroom/$it" })
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupResources(discardOutput: Boolean) {
        removeFloatingControls()
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { muxerRecorder?.stop() }
        muxerRecorder = null
        runCatching { outputPfd?.close() }
        outputPfd = null
        if (discardOutput && outputUri != null) {
            runCatching { contentResolver.delete(outputUri!!, null, null) }
        }
        outputUri = null
        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null
    }

    private fun showFloatingControlsIfPermitted() {
        if (!Settings.canDrawOverlays(this)) return
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(24, 14, 24, 14)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6121214"))
                cornerRadius = 48f
                setStroke(2, Color.parseColor("#D4A24C"))
            }
        }

        val timerTv = TextView(this).apply {
            text = "00:00"
            setTextColor(Color.parseColor("#E5484D"))
            textSize = 13f
            setPadding(0, 0, 20, 0)
        }
        overlayTimerView = timerTv

        val pauseBtn = TextView(this).apply {
            text = "Pause"
            setTextColor(Color.parseColor("#F4F4F6"))
            textSize = 13f
            setPadding(16, 6, 16, 6)
            setOnClickListener { if (isPaused) handleResume() else handlePause() }
        }
        overlayPauseBtn = pauseBtn

        val stopBtn = TextView(this).apply {
            text = "Stop"
            setTextColor(Color.parseColor("#D4A24C"))
            textSize = 13f
            setPadding(16, 6, 8, 6)
            setOnClickListener { stopRecordingAndShutdown() }
        }

        container.addView(timerTv)
        container.addView(pauseBtn)
        container.addView(stopBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 28
            y = 140
        }

        var initX = 0; var initY = 0; var touchX = 0f; var touchY = 0f
        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { initX = params.x; initY = params.y; touchX = event.rawX; touchY = event.rawY; false }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initX + (event.rawX - touchX).toInt()
                    params.y = initY + (event.rawY - touchY).toInt()
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                else -> false
            }
        }

        runCatching { wm.addView(container, params); overlayView = container }
    }

    private fun removeFloatingControls() {
        overlayView?.let { runCatching { windowManager?.removeView(it) } }
        overlayView = null; overlayTimerView = null; overlayPauseBtn = null
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, "Cutroom Recording", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Active screen recording controls"
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val toggleAction = if (isPaused) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = if (isPaused) "Resume" else "Pause"
        val toggleIntent = PendingIntent.getService(this, 101, Intent(this, ScreenRecordService::class.java).apply { action = toggleAction }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stopIntent = PendingIntent.getService(this, 102, Intent(this, ScreenRecordService::class.java).apply { action = ACTION_STOP }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = if (isPaused) "Cutroom Paused (${formatDuration(elapsedSeconds)})" else "Cutroom Recording (${formatDuration(elapsedSeconds)})"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText("Tap Stop to save MP4 to Movies/Cutroom")
            .setOngoing(true)
            .addAction(0, toggleLabel, toggleIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(timerRunnable)
        if (!isStopping && muxerRecorder != null) {
            cleanupResources(discardOutput = false)
            RecordingStateManager.onStopped(outputFileName?.let { "Movies/Cutroom/$it" })
        }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "cutroom_recording_channel"
        private const val NOTIFICATION_ID = 4101
        const val ACTION_START = "com.cutroom.studio.action.RECORD_START"
        const val ACTION_PAUSE = "com.cutroom.studio.action.RECORD_PAUSE"
        const val ACTION_RESUME = "com.cutroom.studio.action.RECORD_RESUME"
        const val ACTION_STOP = "com.cutroom.studio.action.RECORD_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_RESOLUTION = "extra_resolution"
        const val EXTRA_FPS = "extra_fps"
        const val EXTRA_LANDSCAPE = "extra_landscape"
        const val EXTRA_AUDIO_MODE = "extra_audio_mode"
        const val EXTRA_CODEC = "extra_codec"

        fun start(context: Context, resultCode: Int, resultData: Intent, config: RecordingConfig) {
            val intent = Intent(context, ScreenRecordService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
                putExtra(EXTRA_RESOLUTION, config.resolution.name)
                putExtra(EXTRA_FPS, config.fps)
                putExtra(EXTRA_LANDSCAPE, config.isLandscape)
                putExtra(EXTRA_AUDIO_MODE, config.audioMode.name)
                putExtra(EXTRA_CODEC, config.codec.name)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) { context.startService(Intent(context, ScreenRecordService::class.java).apply { action = ACTION_PAUSE }) }
        fun resume(context: Context) { context.startService(Intent(context, ScreenRecordService::class.java).apply { action = ACTION_RESUME }) }
        fun stop(context: Context) { context.startService(Intent(context, ScreenRecordService::class.java).apply { action = ACTION_STOP }) }
        fun formatDuration(seconds: Long): String = String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
    }
}
