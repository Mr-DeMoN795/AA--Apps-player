package com.example.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.car.app.connection.CarConnection
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.bluetooth.BluetoothAudioRouter
import com.example.data.BluetoothRouteState
import com.example.data.CarStageMode
import com.example.data.DisplayPreset
import com.example.data.InstalledAppsRepository
import com.example.data.MediaQueueEntry
import com.example.data.PhoneAppInfo
import com.example.data.StagePreferences
import com.example.data.StagePreferencesRepository
import com.example.data.VirtualDisplayState
import com.example.media.AutoStageMediaService
import com.example.virtualstage.AppLaunchHelper
import com.example.virtualstage.StageCommand
import com.example.virtualstage.VirtualMirrorService
import com.example.virtualstage.VirtualStageBus
import com.example.virtualstage.VirtualTouchAccessibilityService
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
  COCKPIT("Cockpit"),
  MEDIA("Media Deck"),
  SETTINGS("BT & Stage"),
}

data class MediaPlayerUiState(
  val isConnected: Boolean = false,
  val isPlaying: Boolean = false,
  val currentTitle: String = "No Media Selected",
  val currentSubtitle: String = "Pick a video or audio track to stream to Car & Bluetooth",
  val isVideo: Boolean = false,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val queue: List<MediaQueueEntry> = emptyList(),
)

class AutoStageViewModel(application: Application) : AndroidViewModel(application) {

  private val context = application.applicationContext
  private val prefsRepo = StagePreferencesRepository(context)
  private val appsRepo = InstalledAppsRepository(context)
  private val btRouter = BluetoothAudioRouter(context)

  val preferences: StateFlow<StagePreferences> =
    prefsRepo.preferencesFlow.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      StagePreferences(),
    )

  val displayState: StateFlow<VirtualDisplayState> = VirtualStageBus.displayState
  val bluetoothState: StateFlow<BluetoothRouteState> = VirtualStageBus.bluetoothState

  private val _selectedTab = MutableStateFlow(AppTab.COCKPIT)
  val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

  private val _mediaUiState = MutableStateFlow(MediaPlayerUiState())
  val mediaUiState: StateFlow<MediaPlayerUiState> = _mediaUiState.asStateFlow()

  private val _mediaControllerFlow = MutableStateFlow<MediaController?>(null)
  val mediaControllerFlow: StateFlow<MediaController?> = _mediaControllerFlow.asStateFlow()

  private var controllerFuture: ListenableFuture<MediaController>? = null
  private var carConnection: CarConnection? = null
  private var isObservingCarConnection = false
  private val carConnectionObserver =
    Observer<Int> { connectionType ->
      val (connected, label) =
        when (connectionType) {
          CarConnection.CONNECTION_TYPE_PROJECTION -> true to "Connected (Android Auto Projection)"
          CarConnection.CONNECTION_TYPE_NATIVE -> true to "Connected (Automotive OS)"
          else -> false to "Standby (Connect USB or Wireless AA)"
        }
      VirtualStageBus.updateCarConnection(connected, label)
    }

  init {
    btRouter.startMonitoring()
    ensureCarConnectionObserver()
    connectMediaController()
    refreshSystemStatuses()

    viewModelScope.launch {
      prefsRepo.preferencesFlow.collectLatest { prefs ->
        VirtualStageBus.setDisplayPreset(prefs.displayPreset)
        VirtualStageBus.setForceLandscapeWhileMirroring(prefs.forceLandscapeWhileMirroring)
        btRouter.setAudioFocusLock(prefs.audioFocusLock)
        val apps = appsRepo.loadLaunchableApps(prefs.pinnedPackages)
        VirtualStageBus.updateInstalledApps(apps)
      }
    }

    viewModelScope.launch {
      while (isActive) {
        val controller = _mediaControllerFlow.value
        if (controller != null && controller.isPlaying) {
          _mediaUiState.update {
            it.copy(
              positionMs = controller.currentPosition.coerceAtLeast(0L),
              durationMs = controller.duration.coerceAtLeast(0L),
            )
          }
        }
        delay(500L)
      }
    }
  }

  fun selectTab(tab: AppTab) {
    _selectedTab.value = tab
  }

  fun refreshSystemStatuses() {
    ensureCarConnectionObserver()
    btRouter.refreshState()
    VirtualStageBus.setAccessibilityActive(VirtualTouchAccessibilityService.isServiceEnabled(context))
  }

  private fun ensureCarConnectionObserver() {
    if (isObservingCarConnection) return
    if (!isCarConnectionProviderAvailable()) {
      VirtualStageBus.updateCarConnection(false, "Standby (Connect USB or Wireless AA)")
      return
    }
    val connection = carConnection ?: CarConnection(context).also { carConnection = it }
    connection.type.observeForever(carConnectionObserver)
    isObservingCarConnection = true
  }

  private fun isCarConnectionProviderAvailable(): Boolean {
    val pm = context.packageManager
    if (pm.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) {
      return true
    }
    val providerInfo =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.resolveContentProvider(
          CAR_CONNECTION_AUTHORITY,
          PackageManager.ComponentInfoFlags.of(0L),
        )
      } else {
        @Suppress("DEPRECATION") pm.resolveContentProvider(CAR_CONNECTION_AUTHORITY, 0)
      }
    return providerInfo != null
  }

  fun setDisplayPreset(preset: DisplayPreset) {
    viewModelScope.launch { prefsRepo.setDisplayPreset(preset) }
  }

  fun setAudioFocusLock(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setAudioFocusLock(enabled) }
  }

  fun setAutoMirrorOnLaunch(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setAutoMirrorOnLaunch(enabled) }
  }

  fun setForceLandscapeWhileMirroring(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setForceLandscapeWhileMirroring(enabled) }
  }

  fun setStageMode(mode: CarStageMode) {
    VirtualStageBus.emitCommand(StageCommand.SetStageMode(mode))
  }

  fun createScreenCaptureIntent(): Intent {
    val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    return mgr.createScreenCaptureIntent()
  }

  fun startProjection(
    resultCode: Int,
    data: Intent,
    launchPackage: String? = null,
    launchLabel: String? = null,
  ) {
    VirtualMirrorService.start(context, resultCode, data, launchPackage, launchLabel)
  }

  fun stopProjection() {
    VirtualMirrorService.stop(context)
  }

  fun dispatchVirtualBack() {
    VirtualStageBus.emitCommand(StageCommand.VirtualBack)
  }

  fun dispatchVirtualHome() {
    VirtualStageBus.emitCommand(StageCommand.VirtualHome)
  }

  fun dispatchVirtualRecents() {
    VirtualStageBus.emitCommand(StageCommand.VirtualRecents)
  }

  fun openAccessibilitySettings() {
    VirtualTouchAccessibilityService.openAccessibilitySettings(context)
  }

  fun openBluetoothSettings() {
    btRouter.openBluetoothSettings()
  }

  fun setBluetoothVolume(volume: Int) {
    btRouter.setMediaVolume(volume)
  }

  fun addAndPlayMedia(uri: Uri, isVideo: Boolean) {
    try {
      context.contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    } catch (_: Exception) {}

    val title = resolveDisplayName(context, uri) ?: if (isVideo) "Staged Video" else "Staged Audio"
    val subtitle = if (isVideo) "Video Stream • Bluetooth + Stage" else "Audio Stream • Bluetooth A2DP"
    val entry =
      MediaQueueEntry(
        id = uri.toString(),
        uriString = uri.toString(),
        title = title,
        subtitle = subtitle,
        isVideo = isVideo,
      )

    viewModelScope.launch { prefsRepo.saveLastMedia(uri.toString(), title, isVideo) }

    val controller = _mediaControllerFlow.value ?: return
    val mediaItem =
      MediaItem.Builder()
        .setMediaId(entry.id)
        .setUri(uri)
        .setMediaMetadata(
          MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(subtitle)
            .build()
        )
        .build()

    controller.setMediaItem(mediaItem)
    controller.prepare()
    controller.play()

    _mediaUiState.update { current ->
      val updatedQueue = (listOf(entry) + current.queue.filterNot { it.id == entry.id }).take(12)
      current.copy(
        currentTitle = title,
        currentSubtitle = subtitle,
        isVideo = isVideo,
        queue = updatedQueue,
      )
    }
  }

  fun playQueueItem(entry: MediaQueueEntry) {
    val controller = _mediaControllerFlow.value ?: return
    val mediaItem =
      MediaItem.Builder()
        .setMediaId(entry.id)
        .setUri(Uri.parse(entry.uriString))
        .setMediaMetadata(
          MediaMetadata.Builder().setTitle(entry.title).setArtist(entry.subtitle).build()
        )
        .build()
    controller.setMediaItem(mediaItem)
    controller.prepare()
    controller.play()
    _mediaUiState.update {
      it.copy(
        currentTitle = entry.title,
        currentSubtitle = entry.subtitle,
        isVideo = entry.isVideo,
      )
    }
  }

  fun togglePlayPause() {
    val controller = _mediaControllerFlow.value ?: return
    if (controller.isPlaying) controller.pause() else controller.play()
  }

  fun seekTo(positionMs: Long) {
    _mediaControllerFlow.value?.seekTo(positionMs)
    _mediaUiState.update { it.copy(positionMs = positionMs) }
  }

  fun skipNext() {
    _mediaControllerFlow.value?.seekToNext()
  }

  fun skipPrevious() {
    _mediaControllerFlow.value?.seekToPrevious()
  }

  private fun connectMediaController() {
    val token = SessionToken(context, ComponentName(context, AutoStageMediaService::class.java))
    val future = MediaController.Builder(context, token).buildAsync()
    controllerFuture = future
    future.addListener(
      {
        try {
          val controller = future.get()
          _mediaControllerFlow.value = controller
          _mediaUiState.update {
            it.copy(
              isConnected = true,
              isPlaying = controller.isPlaying,
              durationMs = controller.duration.coerceAtLeast(0L),
              positionMs = controller.currentPosition.coerceAtLeast(0L),
            )
          }
          controller.addListener(
            object : Player.Listener {
              override fun onIsPlayingChanged(isPlaying: Boolean) {
                _mediaUiState.update { it.copy(isPlaying = isPlaying) }
              }

              override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                val title = mediaMetadata.title?.toString()
                if (!title.isNullOrBlank()) {
                  _mediaUiState.update {
                    it.copy(
                      currentTitle = title,
                      currentSubtitle = mediaMetadata.artist?.toString() ?: it.currentSubtitle,
                    )
                  }
                }
              }

              override fun onPlaybackStateChanged(playbackState: Int) {
                _mediaUiState.update {
                  it.copy(durationMs = controller.duration.coerceAtLeast(0L))
                }
              }
            }
          )
        } catch (_: Exception) {}
      },
      ContextCompat.getMainExecutor(context),
    )
  }

  private fun resolveDisplayName(context: Context, uri: Uri): String? {
    return try {
      context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
      }
    } catch (_: Exception) {
      uri.lastPathSegment
    }
  }

  override fun onCleared() {
    if (isObservingCarConnection) {
      carConnection?.type?.removeObserver(carConnectionObserver)
      isObservingCarConnection = false
    }
    btRouter.stopMonitoring()
    controllerFuture?.let { MediaController.releaseFuture(it) }
    controllerFuture = null
    super.onCleared()
  }

  companion object {
    private const val CAR_CONNECTION_AUTHORITY = "androidx.car.app.connection"
  }
}
