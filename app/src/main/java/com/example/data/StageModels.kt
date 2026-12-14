package com.example.data

import android.graphics.drawable.Drawable

enum class DisplayPreset(
  val label: String,
  val width: Int,
  val height: Int,
  val densityDpi: Int,
) {
  AUTO_ADAPTIVE("Auto Match", 1280, 720, 200),
  CAR_WIDESCREEN("Widescreen 16:9", 1280, 720, 213),
  CAR_ULTRAWIDE("Ultrawide 21:9", 1680, 720, 220),
  CRISP_HD("Crisp 1080p", 1920, 1080, 280),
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
  val isAudioFocusLocked: Boolean = true,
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
