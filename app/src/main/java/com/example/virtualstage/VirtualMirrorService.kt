package com.example.virtualstage

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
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

class VirtualMirrorService : Service() {

  private var mediaProjection: MediaProjection? = null
  private var virtualDisplay: VirtualDisplay? = null
  private var currentWidth = 1280
  private var currentHeight = 720
  private var currentDpi = 200

  private val projectionCallback =
    object : MediaProjection.Callback() {
      override fun onStop() {
        stopMirroringInternal()
      }

      override fun onCapturedContentResize(width: Int, height: Int) {
        val carState = VirtualStageBus.displayState.value
        if (carState.carSurfaceWidth > 0 && carState.carSurfaceHeight > 0) {
          return
        }
        if (width > 0 && height > 0 && (width != currentWidth || height != currentHeight)) {
          currentWidth = width
          currentHeight = height
          virtualDisplay?.resize(width, height, currentDpi)
        }
      }

      override fun onCapturedContentVisibilityChanged(isVisible: Boolean) = Unit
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
    VirtualStageBus.onDetachMirrorSurface = {
      virtualDisplay?.surface = null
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
        val launchPkg = intent.getStringExtra(EXTRA_LAUNCH_PACKAGE)
        val launchLabel = intent.getStringExtra(EXTRA_LAUNCH_LABEL)

        if (resultCode != Activity.RESULT_OK || resultData == null) {
          stopSelf()
          return START_NOT_STICKY
        }

        startForegroundSafely()
        initializeProjection(resultCode, resultData, launchPkg, launchLabel)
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

  private fun initializeProjection(
    resultCode: Int,
    data: Intent,
    launchPackage: String?,
    launchLabel: String?,
  ) {
    val projectionManager =
      getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    mediaProjection?.unregisterCallback(projectionCallback)
    mediaProjection?.stop()
    virtualDisplay?.release()
    virtualDisplay = null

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

    currentWidth = if (carState.carSurfaceWidth > 0) carState.carSurfaceWidth else fallbackW
    currentHeight = if (carState.carSurfaceHeight > 0) carState.carSurfaceHeight else fallbackH
    currentDpi = if (carState.carSurfaceDpi > 0) carState.carSurfaceDpi else fallbackDpi

    VirtualStageBus.setProjectionRunning(true)
    VirtualStageBus.emitCommand(StageCommand.SetStageMode(CarStageMode.LIVE_MIRROR))

    val targetSurface = VirtualStageBus.carSurface ?: previewSurface
    createOrUpdateVirtualDisplay(targetSurface, currentWidth, currentHeight, currentDpi)

    if (!launchPackage.isNullOrBlank()) {
      AppLaunchHelper.launchAppForVirtualStage(
        this,
        launchPackage,
        launchLabel ?: launchPackage,
      )
    }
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
    val safeW = width.coerceIn(480, 2560)
    val safeH = height.coerceIn(360, 1440)
    val safeDpi = dpi.coerceIn(160, 480)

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
      virtualDisplay?.surface = surface
    }
  }

  private fun resolveMetrics(preset: DisplayPreset): Triple<Int, Int, Int> {
    if (preset != DisplayPreset.AUTO_ADAPTIVE) {
      return Triple(preset.width, preset.height, preset.densityDpi)
    }
    val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bounds = wm.maximumWindowMetrics.bounds
      Triple(bounds.width().coerceIn(1280, 2560), bounds.height().coerceIn(720, 1440), 240)
    } else {
      val metrics = DisplayMetrics()
      @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(metrics)
      Triple(metrics.widthPixels.coerceIn(1280, 2560), metrics.heightPixels.coerceIn(720, 1440), 240)
    }
  }

  private fun stopMirroringInternal() {
    VirtualStageBus.setAudioLevelDb(0f)
    virtualDisplay?.release()
    virtualDisplay = null
    mediaProjection?.unregisterCallback(projectionCallback)
    mediaProjection?.stop()
    mediaProjection = null
    VirtualStageBus.setProjectionRunning(false)
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  override fun onDestroy() {
    VirtualStageBus.onCarSurfaceChanged = null
    VirtualStageBus.onDetachMirrorSurface = null
    stopMirroringInternal()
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
    const val EXTRA_LAUNCH_PACKAGE = "extra_launch_package"
    const val EXTRA_LAUNCH_LABEL = "extra_launch_label"
    private const val CHANNEL_ID = "autostage_mirror_channel"
    private const val NOTIFICATION_ID = 4201

    @Volatile var previewSurface: Surface? = null

    fun start(
      context: Context,
      resultCode: Int,
      data: Intent,
      launchPackage: String? = null,
      launchLabel: String? = null,
    ) {
      val intent =
        Intent(context, VirtualMirrorService::class.java).apply {
          action = ACTION_START
          putExtra(EXTRA_RESULT_CODE, resultCode)
          putExtra(EXTRA_RESULT_DATA, data)
          if (!launchPackage.isNullOrBlank()) {
            putExtra(EXTRA_LAUNCH_PACKAGE, launchPackage)
            putExtra(EXTRA_LAUNCH_LABEL, launchLabel ?: launchPackage)
          }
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
