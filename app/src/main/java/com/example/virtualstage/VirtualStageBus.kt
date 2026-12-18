package com.example.virtualstage

import android.view.Surface
import com.example.data.BluetoothRouteState
import com.example.data.CarStageMode
import com.example.data.DisplayPreset
import com.example.data.PhoneAppInfo
import com.example.data.VirtualDisplayState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface StageCommand {
  data object ToggleStageMode : StageCommand

  data class SetStageMode(val mode: CarStageMode) : StageCommand

  data class LaunchPhoneApp(val packageName: String, val label: String) : StageCommand

  data object VirtualBack : StageCommand

  data object VirtualHome : StageCommand

  data object VirtualRecents : StageCommand

  data object ToggleMediaPlayPause : StageCommand

  data object MediaNext : StageCommand

  data object MediaPrevious : StageCommand
}

object VirtualStageBus {

  private val _displayState = MutableStateFlow(VirtualDisplayState())
  val displayState: StateFlow<VirtualDisplayState> = _displayState.asStateFlow()

  private val _bluetoothState = MutableStateFlow(BluetoothRouteState())
  val bluetoothState: StateFlow<BluetoothRouteState> = _bluetoothState.asStateFlow()

  private val _installedApps = MutableStateFlow<List<PhoneAppInfo>>(emptyList())
  val installedApps: StateFlow<List<PhoneAppInfo>> = _installedApps.asStateFlow()

  private val _commands = MutableSharedFlow<StageCommand>(extraBufferCapacity = 32)
  val commands: SharedFlow<StageCommand> = _commands.asSharedFlow()

  @Volatile var carSurface: Surface? = null
    private set

  @Volatile var onCarSurfaceChanged: ((Surface?, Int, Int, Int) -> Unit)? = null
  @Volatile var onDetachMirrorSurface: (() -> Unit)? = null
  @Volatile var onOrientationSyncNeeded: (() -> Unit)? = null

  fun updateCarConnection(connected: Boolean, label: String) {
    _displayState.update { it.copy(isCarConnected = connected, carConnectionLabel = label) }
  }

  fun updateCarSurface(surface: Surface?, width: Int, height: Int, dpi: Int) {
    carSurface = surface
    _displayState.update {
      it.copy(
        isCarSurfaceReady = surface != null,
        carSurfaceWidth = width,
        carSurfaceHeight = height,
        carSurfaceDpi = dpi,
      )
    }
    onCarSurfaceChanged?.invoke(surface, width, height, dpi)
  }

  fun notifyDetachMirrorSurface() {
    onDetachMirrorSurface?.invoke()
  }

  fun setProjectionRunning(running: Boolean) {
    _displayState.update {
      it.copy(
        isProjectionRunning = running,
        stageMode = if (running) CarStageMode.LIVE_MIRROR else CarStageMode.VIRTUAL_DESKTOP,
      )
    }
    onOrientationSyncNeeded?.invoke()
  }

  fun setAccessibilityActive(active: Boolean) {
    _displayState.update { it.copy(isAccessibilityActive = active) }
  }

  fun setStageMode(mode: CarStageMode) {
    _displayState.update { it.copy(stageMode = mode) }
    onOrientationSyncNeeded?.invoke()
  }

  fun setForceLandscapeWhileMirroring(enabled: Boolean) {
    _displayState.update { it.copy(forceLandscapeWhileMirroring = enabled) }
    onOrientationSyncNeeded?.invoke()
  }

  fun setActiveApp(packageName: String?, label: String?) {
    _displayState.update { it.copy(activeAppPackage = packageName, activeAppLabel = label) }
  }

  fun setDisplayPreset(preset: DisplayPreset) {
    _displayState.update { it.copy(displayPreset = preset) }
  }

  fun setAudioLevelDb(level: Float) {
    _displayState.update { it.copy(audioLevelDb = level) }
  }

  fun setLastTouchDebug(info: String) {
    _displayState.update { it.copy(lastTouchDebug = info) }
  }

  fun updateBluetoothState(state: BluetoothRouteState) {
    _bluetoothState.value = state
  }

  fun updateInstalledApps(apps: List<PhoneAppInfo>) {
    _installedApps.value = apps
  }

  fun emitCommand(command: StageCommand) {
    _commands.tryEmit(command)
  }
}
