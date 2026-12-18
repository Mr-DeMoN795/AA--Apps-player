package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.PhoneAppInfo
import com.example.ui.AppTab
import com.example.ui.AutoStageViewModel
import com.example.ui.screens.BluetoothAndDisplaySettingsScreen
import com.example.ui.screens.CockpitDashboardScreen
import com.example.ui.screens.MediaDeckScreen
import com.example.ui.theme.AutoStageTheme
import com.example.ui.theme.CockpitCard
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private var promptRequestState by mutableStateOf<Triple<Boolean, String?, String?>>(Triple(false, null, null))

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    updatePromptFromIntent(intent)
    setContent {
      AutoStageTheme {
        val (shouldPrompt, pkg, label) = promptRequestState
        AutoStageApp(
          promptProjectionPackage = pkg,
          promptProjectionLabel = label,
          shouldPromptProjection = shouldPrompt,
          onPromptHandled = { promptRequestState = Triple(false, null, null) },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    updatePromptFromIntent(intent)
  }

  private fun updatePromptFromIntent(intent: Intent?) {
    if (intent?.getBooleanExtra(EXTRA_PROMPT_PROJECTION, false) == true) {
      promptRequestState =
        Triple(
          true,
          intent.getStringExtra(EXTRA_LAUNCH_PACKAGE),
          intent.getStringExtra(EXTRA_LAUNCH_LABEL),
        )
    }
  }

  companion object {
    const val EXTRA_PROMPT_PROJECTION = "extra_prompt_projection"
    const val EXTRA_LAUNCH_PACKAGE = "extra_launch_package"
    const val EXTRA_LAUNCH_LABEL = "extra_launch_label"
  }
}

@Composable
fun AutoStageApp(
  viewModel: AutoStageViewModel = viewModel(),
  promptProjectionPackage: String? = null,
  promptProjectionLabel: String? = null,
  shouldPromptProjection: Boolean = false,
  onPromptHandled: () -> Unit = {},
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
  val displayState by viewModel.displayState.collectAsStateWithLifecycle()
  val bluetoothState by viewModel.bluetoothState.collectAsStateWithLifecycle()
  val preferences by viewModel.preferences.collectAsStateWithLifecycle()
  val mediaUiState by viewModel.mediaUiState.collectAsStateWithLifecycle()
  val mediaController by viewModel.mediaControllerFlow.collectAsStateWithLifecycle()

  var pendingAppToLaunch by remember { mutableStateOf<PhoneAppInfo?>(null) }

  var hasNotificationPermission by remember {
    mutableStateOf(
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else true
    )
  }
  var hasBluetoothPermission by remember {
    mutableStateOf(
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
          PackageManager.PERMISSION_GRANTED
      } else true
    )
  }
  var hasAudioCapturePermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    )
  }

  val projectionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val data = result.data
      if (result.resultCode == Activity.RESULT_OK && data != null) {
        val pending = pendingAppToLaunch
        pendingAppToLaunch = null
        viewModel.startProjection(
          resultCode = result.resultCode,
          data = data,
          launchPackage = pending?.packageName,
          launchLabel = pending?.label,
        )
        scope.launch { snackbarHostState.showSnackbar("Virtual Display Stage started") }
      } else {
        pendingAppToLaunch = null
        scope.launch { snackbarHostState.showSnackbar("Screen projection permission cancelled") }
      }
    }

  androidx.compose.runtime.LaunchedEffect(shouldPromptProjection, promptProjectionPackage) {
    if (shouldPromptProjection) {
      onPromptHandled()
      if (!displayState.isProjectionRunning) {
        if (!promptProjectionPackage.isNullOrBlank()) {
          pendingAppToLaunch =
            PhoneAppInfo(
              packageName = promptProjectionPackage,
              activityName = "",
              label = promptProjectionLabel ?: promptProjectionPackage,
              icon = null,
              hasNativeCarSupport = false,
            )
        }
        projectionLauncher.launch(viewModel.createScreenCaptureIntent())
      }
    }
  }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasNotificationPermission = granted
    }

  val bluetoothPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasBluetoothPermission = granted
      viewModel.refreshSystemStatuses()
    }

  val audioPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasAudioCapturePermission = granted
    }

  val videoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        viewModel.addAndPlayMedia(uri, isVideo = true)
      }
    }

  val audioPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.addAndPlayMedia(uri, isVideo = false)
      }
    }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSystemStatuses()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  BackHandler(enabled = selectedTab != AppTab.COCKPIT) { viewModel.selectTab(AppTab.COCKPIT) }

  val toggleProjection: () -> Unit = {
    if (displayState.isProjectionRunning) {
      viewModel.stopProjection()
    } else {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
      projectionLauncher.launch(viewModel.createScreenCaptureIntent())
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = CockpitVoid,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useNavigationRail) {
          NavigationBar(containerColor = CockpitCard) {
            AppTab.entries.forEach { tab ->
              val selected = tab == selectedTab
              NavigationBarItem(
                selected = selected,
                onClick = { viewModel.selectTab(tab) },
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                icon = {
                  Icon(
                    imageVector = tabIcon(tab, selected),
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = ElectricCyan,
                    selectedTextColor = ElectricCyan,
                    indicatorColor = CyanContainer,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary,
                  ),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useNavigationRail) {
          NavigationRail(
            modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing),
            containerColor = CockpitCard,
          ) {
            AppTab.entries.forEach { tab ->
              val selected = tab == selectedTab
              NavigationRailItem(
                selected = selected,
                onClick = { viewModel.selectTab(tab) },
                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                icon = {
                  Icon(
                    imageVector = tabIcon(tab, selected),
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = ElectricCyan,
                    selectedTextColor = ElectricCyan,
                    indicatorColor = CyanContainer,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary,
                  ),
              )
            }
          }
        }

        when (selectedTab) {
          AppTab.COCKPIT ->
            CockpitDashboardScreen(
              displayState = displayState,
              bluetoothState = bluetoothState,
              hasNotificationPermission = hasNotificationPermission,
              hasBluetoothPermission = hasBluetoothPermission,
              hasAudioCapturePermission = hasAudioCapturePermission,
              onToggleProjection = toggleProjection,
              onSelectStageMode = viewModel::setStageMode,
              onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
              onRequestBluetoothPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                  bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                }
              },
              onOpenBluetoothSettings = viewModel::openBluetoothSettings,
              onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
              },
              onRequestAudioCapturePermission = {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              },
              onVirtualBack = viewModel::dispatchVirtualBack,
              onVirtualHome = viewModel::dispatchVirtualHome,
              onVirtualRecents = viewModel::dispatchVirtualRecents,
            )

          AppTab.MEDIA ->
            MediaDeckScreen(
              mediaUiState = mediaUiState,
              mediaController = mediaController,
              bluetoothState = bluetoothState,
              onPickVideo = {
                videoPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
              },
              onPickAudio = { audioPickerLauncher.launch(arrayOf("audio/*")) },
              onTogglePlayPause = viewModel::togglePlayPause,
              onSeekTo = viewModel::seekTo,
              onSkipNext = viewModel::skipNext,
              onSkipPrevious = viewModel::skipPrevious,
              onPlayQueueItem = viewModel::playQueueItem,
              onSetBluetoothVolume = viewModel::setBluetoothVolume,
            )

          AppTab.SETTINGS ->
            BluetoothAndDisplaySettingsScreen(
              preferences = preferences,
              bluetoothState = bluetoothState,
              onSelectPreset = viewModel::setDisplayPreset,
              onToggleAudioFocusLock = viewModel::setAudioFocusLock,
              onToggleAutoMirror = viewModel::setAutoMirrorOnLaunch,
              onToggleForceLandscape = viewModel::setForceLandscapeWhileMirroring,
              onOpenBluetoothSettings = viewModel::openBluetoothSettings,
              onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
            )
        }
      }
    }
  }
}

private fun tabIcon(tab: AppTab, selected: Boolean) =
  when (tab) {
    AppTab.COCKPIT -> if (selected) Icons.Rounded.DirectionsCar else Icons.Outlined.DirectionsCar
    AppTab.MEDIA -> if (selected) Icons.Rounded.PlayCircle else Icons.Outlined.PlayCircle
    AppTab.SETTINGS -> if (selected) Icons.Rounded.Bluetooth else Icons.Outlined.Bluetooth
  }
