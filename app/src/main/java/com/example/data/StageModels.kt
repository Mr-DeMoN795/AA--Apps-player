package com.example.data

import android.graphics.drawable.Drawable

enum class DisplayPreset(
  val label: String,
  val width: Int,
  val height: Int,
  val densityDpi: Int,
) {
  AUTO_ADAPTIVE("Auto Match HD", 1920, 1080, 240),
  CAR_WIDESCREEN("HD 720p", 1280, 720, 213),
  CAR_ULTRAWIDE("Ultrawide 21:9", 1680, 720, 220),
  CRISP_HD("Crisp 1440p", 2560, 1440, 320);

  fun resolveTargetSize(viewWidth: Int, viewHeight: Int, fallbackDpi: Int): Triple<Int, Int, Int> {
    val safeViewW = viewWidth.coerceAtLeast(320)
    val safeViewH = viewHeight.coerceAtLeast(240)
    val aspect = (safeViewW.toFloat() / safeViewH.toFloat()).coerceIn(0.5f, 4.0f)

    var targetW: Int
    var targetH: Int
    when (this) {
      CAR_WIDESCREEN -> {
        targetH = maxOf(720, safeViewH)
        targetW = (targetH * aspect).toInt()
      }
      CAR_ULTRAWIDE -> {
        targetW = maxOf(1680, safeViewW)
        targetH = (targetW / aspect).toInt()
      }
      AUTO_ADAPTIVE -> {
        targetH = maxOf(1080, safeViewH)
        targetW = (targetH * aspect).toInt()
      }
      CRISP_HD -> {
        targetH = maxOf(1440, safeViewH)
        targetW = (targetH * aspect).toInt()
      }
    }

    if (targetW > 2560) {
      targetW = 2560
      targetH = (2560f / aspect).toInt()
    }
    if (targetH > 1440) {
      targetH = 1440
      targetW = (1440f * aspect).toInt()
    }

    // Align to even pixel counts for hardware scaler / buffer compatibility.
    val alignedW = (targetW.coerceIn(480, 2560)) and 1.inv()
    val alignedH = (targetH.coerceIn(360, 1440)) and 1.inv()
    val targetDpi = maxOf(densityDpi, fallbackDpi).coerceIn(160, 420)
    return Triple(alignedW, alignedH, targetDpi)
  }
}

enum class CarStageMode(val label: String) {
  VIRTUAL_DESKTOP("Virtual Desktop"),
  LIVE_MIRROR("Live App Mirror"),
  MEDIA_THEATER("Media Theater"),
}

data class PhoneAppInfo(
  val packageName: String,
  val activityName: String,
  val label: String,
  val icon: Drawable?,
  val hasNativeCarSupport: Boolean,
  val isPinned: Boolean = false,
)

data class BluetoothRouteState(
  val isBluetoothEnabled: Boolean = false,
  val isCarAudioConnected: Boolean = false,
  val connectedDeviceName: String = "No Car BT Connected",
  val transportLabel: String = "Phone Speaker",
  val sampleRateHz: Int = 48000,
  val channelCount: Int = 2,
  val currentVolume: Int = 0,
  val maxVolume: Int = 15,
  val isAudioFocusLocked: Boolean = false,
  val hasBluetoothPermission: Boolean = false,
)

data class VirtualDisplayState(
  val isCarConnected: Boolean = false,
  val carConnectionLabel: String = "Standby (Connect USB or Wireless AA)",
  val carSurfaceWidth: Int = 0,
  val carSurfaceHeight: Int = 0,
  val carSurfaceDpi: Int = 0,
  val isCarSurfaceReady: Boolean = false,
  val isProjectionRunning: Boolean = false,
  val isAccessibilityActive: Boolean = false,
  val stageMode: CarStageMode = CarStageMode.VIRTUAL_DESKTOP,
  val forceLandscapeWhileMirroring: Boolean = true,
  val activeAppPackage: String? = null,
  val activeAppLabel: String? = null,
  val audioLevelDb: Float = 0f,
  val lastTouchDebug: String = "Waiting for head-unit touch",
  val displayPreset: DisplayPreset = DisplayPreset.AUTO_ADAPTIVE,
)

data class MediaQueueEntry(
  val id: String,
  val uriString: String,
  val title: String,
  val subtitle: String,
  val isVideo: Boolean,
)
