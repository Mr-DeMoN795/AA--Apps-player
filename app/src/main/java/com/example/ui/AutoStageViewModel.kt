package com.example.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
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
  APPS("App Stage"),
  MEDIA("Media Deck"),
  SETTINGS("BT & Stage"),
}

enum class AppFilter(val label: String) {
  ALL("All Apps"),
  PINNED("Pinned"),
  NON_AUTO("Non-Auto Apps"),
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

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _appFilter = MutableStateFlow(AppFilter.ALL)
  val appFilter: StateFlow<AppFilter> = _appFilter.asStateFlow()

  private val _allApps = MutableStateFlow<List<PhoneAppInfo>>(emptyList())
  val filteredApps: StateFlow<List<PhoneAppInfo>> =
    combine(_allApps, _searchQuery, _appFilter) { apps, query, filter ->
        apps
          .filter { app ->
            when (filter) {
              AppFilter.ALL -> true
              AppFilter.PINNED -> app.isPinned
              AppFilter.NON_AUTO -> !app.hasNativeCarSupport
            }
          }
          .filter { app ->
            query.isBlank() ||
              app.label.contains(query, ignoreCase = true) ||
              app.packageName.contains(query, ignoreCase = true)
          }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _mediaUiState = MutableStateFlow(MediaPlayerUiState())
  val mediaUiState: StateFlow<MediaPlayerUiState> = _mediaUiState.asStateFlow()

  private val _mediaControllerFlow = MutableStateFlow<MediaController?>(null)
  val mediaControllerFlow: StateFlow<MediaController?> = _mediaControllerFlow.asStateFlow()

  private var controllerFuture: ListenableFuture<MediaController>? = null
  private val carConnection = CarConnection(context)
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
    carConnection.type.observeForever(carConnectionObserver)
    connectMediaController()
    refreshSystemStatuses()

    viewModelScope.launch {
      prefsRepo.preferencesFlow.collectLatest { prefs ->
        VirtualStageBus.setDisplayPreset(prefs.displayPreset)
        btRouter.setAudioFocusLock(prefs.audioFocusLock)
        val apps = appsRepo.loadLaunchableApps(prefs.pinnedPackages)
        _allApps.value = apps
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

  fun updateSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun setAppFilter(filter: AppFilter) {
    _appFilter.value = filter
  }

  fun refreshSystemStatuses() {
    btRouter.refreshState()
    VirtualStageBus.setAccessibilityActive(VirtualTouchAccessibilityService.isServiceEnabled(context))
  }

  fun refreshInstalledApps() {
    viewModelScope.launch {
      val apps = appsRepo.loadLaunchableApps(preferences.value.pinnedPackages)
      _allApps.value = apps
      VirtualStageBus.updateInstalledApps(apps)
    }
  }

  fun togglePinApp(packageName: String) {
    viewModelScope.launch { prefsRepo.togglePinnedPackage(packageName) }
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

  fun setShowFloatingCarNav(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setShowFloatingCarNav(enabled) }
  }

  fun setStageMode(mode: CarStageMode) {
    VirtualStageBus.emitCommand(StageCommand.SetStageMode(mode))
  }

  fun createScreenCaptureIntent(): Intent {
    val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    return mgr.createScreenCaptureIntent()
  }

  fun startProjection(resultCode: Int, data: Intent) {
    VirtualMirrorService.start(context, resultCode, data)
  }

  fun stopProjection() {
    VirtualMirrorService.stop(context)
  }

  fun launchPhoneApp(app: PhoneAppInfo, requestProjectionIfNeeded: () -> Unit) {
    val state = displayState.value
    if (!state.isProjectionRunning && preferences.value.autoMirrorOnAppLaunch) {
      VirtualStageBus.setActiveApp(app.packageName, app.label)
      requestProjectionIfNeeded()
      return
    }
    AppLaunchHelper.launchAppForVirtualStage(context, app.packageName, app.label)
    VirtualStageBus.emitCommand(StageCommand.SetStageMode(CarStageMode.LIVE_MIRROR))
  }

  fun launchPendingOrDirect(appPackage: String, appLabel: String) {
    AppLaunchHelper.launchAppForVirtualStage(context, appPackage, appLabel)
    VirtualStageBus.emitCommand(StageCommand.SetStageMode(CarStageMode.LIVE_MIRROR))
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
    carConnection.type.removeObserver(carConnectionObserver)
    btRouter.stopMonitoring()
    controllerFuture?.let { MediaController.releaseFuture(it) }
    controllerFuture = null
    super.onCleared()
  }
}
