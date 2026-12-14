package com.example.virtualstage

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Surface
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CarStageMode
import com.example.data.DisplayPreset
import kotlin.math.log10
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class VirtualMirrorService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var mediaProjection: MediaProjection? = null
  private var virtualDisplay: VirtualDisplay? = null
  private var audioCaptureJob: Job? = null
  private var activeTargetSurface: Surface? = null
  private var currentWidth = 1280
  private var currentHeight = 720
  private var currentDpi = 200

  private val projectionCallback =
    object : MediaProjection.Callback() {
      override fun onStop() {
        stopMirroringInternal()
      }

      override fun onCapturedContentResize(width: Int, height: Int) {
        if (width > 0 && height > 0) {
          currentWidth = width
          currentHeight = height
          virtualDisplay?.resize(width, height, currentDpi)
        }
      }

      override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
        // State can be observed if needed for UI optimization
      }
    }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
    VirtualStageBus.onCarSurfaceChanged = { surface, w, h, dpi ->
      if (VirtualStageBus.displayState.value.stageMode == CarStageMode.LIVE_MIRROR) {
        attachTargetSurface(surface, w, h, dpi)
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        stopMirroringInternal()
        return START_NOT_STICKY
      }
      ACTION_START -> {
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData: Intent? =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
          } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_RESULT_DATA)
          }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
          stopSelf()
          return START_NOT_STICKY
        }

        startForegroundSafely()
        initializeProjection(resultCode, resultData)
      }
    }
    return START_STICKY
  }

  private fun startForegroundSafely() {
    val notification = buildNotification()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ServiceCompat.startForeground(
        this,
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun initializeProjection(resultCode: Int, data: Intent) {
    val projectionManager =
      getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    mediaProjection?.unregisterCallback(projectionCallback)
    mediaProjection?.stop()

    val projection = projectionManager.getMediaProjection(resultCode, data)
    if (projection == null) {
      stopSelf()
      return
    }
    mediaProjection = projection
    projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

    val preset = VirtualStageBus.displayState.value.displayPreset
    val (fallbackW, fallbackH, fallbackDpi) = resolveMetrics(preset)
    val carState = VirtualStageBus.displayState.value
    val targetSurface = VirtualStageBus.carSurface ?: previewSurface

    currentWidth = if (carState.carSurfaceWidth > 0) carState.carSurfaceWidth else fallbackW
    currentHeight = if (carState.carSurfaceHeight > 0) carState.carSurfaceHeight else fallbackH
    currentDpi = if (carState.carSurfaceDpi > 0) carState.carSurfaceDpi else fallbackDpi

    createOrUpdateVirtualDisplay(targetSurface, currentWidth, currentHeight, currentDpi)
    VirtualStageBus.setProjectionRunning(true)
    startAudioLevelCaptureIfPermitted(projection)
  }

  fun attachTargetSurface(surface: Surface?, width: Int, height: Int, dpi: Int) {
    val target = surface ?: previewSurface
    if (width > 0 && height > 0) {
      currentWidth = width
      currentHeight = height
    }
    if (dpi > 0) currentDpi = dpi

    if (mediaProjection != null) {
      createOrUpdateVirtualDisplay(target, currentWidth, currentHeight, currentDpi)
    }
  }

  private fun createOrUpdateVirtualDisplay(
    surface: Surface?,
    width: Int,
    height: Int,
    dpi: Int,
  ) {
    val projection = mediaProjection ?: return
    val safeW = width.coerceAtLeast(320)
    val safeH = height.coerceAtLeast(240)
    val safeDpi = dpi.coerceIn(120, 480)

    if (virtualDisplay == null) {
      virtualDisplay =
        projection.createVirtualDisplay(
          "AutoStageVirtualDisplay",
          safeW,
          safeH,
          safeDpi,
          DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
          surface,
          null,
          Handler(Looper.getMainLooper()),
        )
    } else {
      virtualDisplay?.resize(safeW, safeH, safeDpi)
      if (activeTargetSurface !== surface) {
        virtualDisplay?.surface = surface
      }
    }
    activeTargetSurface = surface
  }

  @SuppressLint("MissingPermission")
  private fun startAudioLevelCaptureIfPermitted(projection: MediaProjection) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
    val hasRecordAudio =
      ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (!hasRecordAudio) return

    audioCaptureJob?.cancel()
    audioCaptureJob =
      serviceScope.launch(Dispatchers.IO) {
        var recorder: AudioRecord? = null
        try {
          val captureConfig =
            AudioPlaybackCaptureConfiguration.Builder(projection)
              .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
              .addMatchingUsage(AudioAttributes.USAGE_GAME)
              .build()

          val sampleRate = 44100
          val format =
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
              .build()

          val minBuffer =
            AudioRecord.getMinBufferSize(
              sampleRate,
              AudioFormat.CHANNEL_IN_MONO,
              AudioFormat.ENCODING_PCM_16BIT,
            )
          recorder =
            AudioRecord.Builder()
              .setAudioFormat(format)
              .setBufferSizeInBytes(minBuffer.coerceAtLeast(2048))
              .setAudioPlaybackCaptureConfig(captureConfig)
              .build()

          if (recorder.state != AudioRecord.STATE_INITIALIZED) return@launch
          recorder.startRecording()
          val buffer = ShortArray(1024)
          while (isActive) {
            val read = recorder.read(buffer, 0, buffer.size)
            if (read > 0) {
              var sumSq = 0.0
              for (i in 0 until read) {
                val sample = buffer[i].toDouble()
                sumSq += sample * sample
              }
              val rms = sqrt(sumSq / read)
              val normalized = if (rms > 1.0) (log10(rms / 32768.0) + 3.0f) / 3.0f else 0f
              VirtualStageBus.setAudioLevelDb(normalized.toFloat().coerceIn(0f, 1f))
            }
          }
        } catch (_: Exception) {
          VirtualStageBus.setAudioLevelDb(0f)
        } finally {
          try {
            recorder?.stop()
          } catch (_: Exception) {}
          recorder?.release()
        }
      }
  }

  private fun resolveMetrics(preset: DisplayPreset): Triple<Int, Int, Int> {
    if (preset != DisplayPreset.AUTO_ADAPTIVE) {
      return Triple(preset.width, preset.height, preset.densityDpi)
    }
    val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bounds = wm.maximumWindowMetrics.bounds
      Triple(bounds.width().coerceAtMost(1920), bounds.height().coerceAtMost(1080), 213)
    } else {
      val metrics = DisplayMetrics()
      @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(metrics)
      Triple(metrics.widthPixels.coerceAtMost(1920), metrics.heightPixels.coerceAtMost(1080), 213)
    }
  }

  private fun stopMirroringInternal() {
    audioCaptureJob?.cancel()
    audioCaptureJob = null
    VirtualStageBus.setAudioLevelDb(0f)
    virtualDisplay?.release()
    virtualDisplay = null
    activeTargetSurface = null
    mediaProjection?.unregisterCallback(projectionCallback)
    mediaProjection?.stop()
    mediaProjection = null
    VirtualStageBus.setProjectionRunning(false)
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  override fun onDestroy() {
    VirtualStageBus.onCarSurfaceChanged = null
    stopMirroringInternal()
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_mirror_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply { description = getString(R.string.notification_channel_mirror_desc) }
      getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
  }

  private fun buildNotification(): Notification {
    val openAppIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val stopIntent =
      PendingIntent.getService(
        this,
        1,
        Intent(this, VirtualMirrorService::class.java).apply { action = ACTION_STOP },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setContentTitle("AutoStage Virtual Display Active")
      .setContentText("Mirroring phone environment to Android Auto")
      .setSmallIcon(R.drawable.ic_car_attribution)
      .setContentIntent(openAppIntent)
      .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Mirror", stopIntent)
      .setOngoing(true)
      .build()
  }

  companion object {
    const val ACTION_START = "com.example.virtualstage.ACTION_START"
    const val ACTION_STOP = "com.example.virtualstage.ACTION_STOP"
    const val EXTRA_RESULT_CODE = "extra_result_code"
    const val EXTRA_RESULT_DATA = "extra_result_data"
    private const val CHANNEL_ID = "autostage_mirror_channel"
    private const val NOTIFICATION_ID = 4201

    @Volatile var previewSurface: Surface? = null

    fun start(context: Context, resultCode: Int, data: Intent) {
      val intent =
        Intent(context, VirtualMirrorService::class.java).apply {
          action = ACTION_START
          putExtra(EXTRA_RESULT_CODE, resultCode)
          putExtra(EXTRA_RESULT_DATA, data)
        }
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      val intent =
        Intent(context, VirtualMirrorService::class.java).apply { action = ACTION_STOP }
      context.startService(intent)
    }
  }
}
