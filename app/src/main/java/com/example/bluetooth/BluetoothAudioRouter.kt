package com.example.bluetooth

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.BluetoothRouteState
import com.example.virtualstage.VirtualStageBus

class BluetoothAudioRouter(private val context: Context) {

  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val bluetoothManager =
    context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

  private var focusRequest: AudioFocusRequest? = null
  private var isFocusLocked = false

  private val deviceCallback =
    object : AudioDeviceCallback() {
      override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
        refreshState()
      }

      override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
        refreshState()
      }
    }

  fun startMonitoring() {
    audioManager.registerAudioDeviceCallback(deviceCallback, null)
    refreshState()
  }

  fun stopMonitoring() {
    audioManager.unregisterAudioDeviceCallback(deviceCallback)
    abandonAudioFocus()
  }

  fun setAudioFocusLock(enabled: Boolean) {
    isFocusLocked = enabled
    if (enabled) {
      requestMediaAudioFocus()
    } else {
      abandonAudioFocus()
    }
    refreshState()
  }

  fun requestMediaAudioFocus(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val attributes =
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build()
      val req =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
          .setAudioAttributes(attributes)
          .setAcceptsDelayedFocusGain(true)
          .setWillPauseWhenDucked(false)
          .setOnAudioFocusChangeListener { /* Keep routing telemetry responsive */ }
          .build()
      focusRequest = req
      return audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    } else {
      @Suppress("DEPRECATION")
      return audioManager.requestAudioFocus(
        null,
        AudioManager.STREAM_MUSIC,
        AudioManager.AUDIOFOCUS_GAIN,
      ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }
  }

  fun abandonAudioFocus() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
      focusRequest = null
    } else {
      @Suppress("DEPRECATION") audioManager.abandonAudioFocus(null)
    }
  }

  fun adjustMediaVolume(delta: Int) {
    val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    val target = (current + delta).coerceIn(0, max)
    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    refreshState()
  }

  fun setMediaVolume(volume: Int) {
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volume.coerceIn(0, max), 0)
    refreshState()
  }

  fun openBluetoothSettings() {
    val intent =
      Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    context.startActivity(intent)
  }

  fun refreshState(): BluetoothRouteState {
    val hasBtPermission =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }

    val btAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    val isBtEnabled = btAdapter?.isEnabled == true

    val outputDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val btAudioDevice =
      outputDevices.firstOrNull { device ->
        device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
          (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            device.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
          (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
      }

    val connectedBtName =
      if (btAudioDevice != null) {
        btAudioDevice.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Car Bluetooth Audio"
      } else if (hasBtPermission && btAdapter != null && isBtEnabled) {
        try {
          val a2dpState = btAdapter.getProfileConnectionState(BluetoothProfile.A2DP)
          if (a2dpState == BluetoothProfile.STATE_CONNECTED) "Connected A2DP Head Unit"
          else "No Car BT Connected"
        } catch (_: SecurityException) {
          "Bluetooth Permission Needed"
        }
      } else {
        "No Car BT Connected"
      }

    val transportLabel =
      when (btAudioDevice?.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP Stereo"
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth LE Audio"
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Car Link"
        else -> "Phone Speaker"
      }

    val sampleRate =
      btAudioDevice?.sampleRates?.maxOrNull()?.takeIf { it > 0 } ?: 48000
    val channels =
      btAudioDevice?.channelCounts?.maxOrNull()?.takeIf { it > 0 } ?: 2

    val state =
      BluetoothRouteState(
        isBluetoothEnabled = isBtEnabled,
        isCarAudioConnected = btAudioDevice != null,
        connectedDeviceName = connectedBtName,
        transportLabel = transportLabel,
        sampleRateHz = sampleRate,
        channelCount = channels,
        currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
        maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1),
        isAudioFocusLocked = isFocusLocked,
        hasBluetoothPermission = hasBtPermission,
      )
    VirtualStageBus.updateBluetoothState(state)
    return state
  }
}
