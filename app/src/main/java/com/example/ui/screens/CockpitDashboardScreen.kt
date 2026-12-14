package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BluetoothRouteState
import com.example.data.CarStageMode
import com.example.data.VirtualDisplayState
import com.example.ui.theme.AlertRose
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitCard
import com.example.ui.theme.CockpitElevated
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.SignalAmber

@Composable
fun CockpitDashboardScreen(
  displayState: VirtualDisplayState,
  bluetoothState: BluetoothRouteState,
  hasNotificationPermission: Boolean,
  hasBluetoothPermission: Boolean,
  hasAudioCapturePermission: Boolean,
  onToggleProjection: () -> Unit,
  onSelectStageMode: (CarStageMode) -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  onRequestBluetoothPermission: () -> Unit,
  onOpenBluetoothSettings: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onRequestAudioCapturePermission: () -> Unit,
  onVirtualBack: () -> Unit,
  onVirtualHome: () -> Unit,
  onVirtualRecents: () -> Unit,
  onNavigateToApps: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 700.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Hero Stage Card
      item {
        HeroCockpitCard(
          displayState = displayState,
          bluetoothState = bluetoothState,
          onToggleProjection = onToggleProjection,
          onNavigateToApps = onNavigateToApps,
        )
      }

      // Stage Mode Selector
      item {
        StageModeSelectorCard(
          currentMode = displayState.stageMode,
          isProjectionRunning = displayState.isProjectionRunning,
          onSelectMode = onSelectStageMode,
        )
      }

      // Virtual Head-Unit Navigation Controls
      item {
        VirtualNavDeckCard(
          lastTouchDebug = displayState.lastTouchDebug,
          isAccessibilityActive = displayState.isAccessibilityActive,
          onVirtualBack = onVirtualBack,
          onVirtualHome = onVirtualHome,
          onVirtualRecents = onVirtualRecents,
        )
      }

      // System Readiness Checklist
      item {
        ReadinessChecklistCard(
          displayState = displayState,
          bluetoothState = bluetoothState,
          hasNotificationPermission = hasNotificationPermission,
          hasBluetoothPermission = hasBluetoothPermission,
          hasAudioCapturePermission = hasAudioCapturePermission,
          onToggleProjection = onToggleProjection,
          onOpenAccessibilitySettings = onOpenAccessibilitySettings,
          onRequestBluetoothPermission = onRequestBluetoothPermission,
          onOpenBluetoothSettings = onOpenBluetoothSettings,
          onRequestNotificationPermission = onRequestNotificationPermission,
          onRequestAudioCapturePermission = onRequestAudioCapturePermission,
        )
      }
    }
  }
}

@Composable
private fun HeroCockpitCard(
  displayState: VirtualDisplayState,
  bluetoothState: BluetoothRouteState,
  onToggleProjection: () -> Unit,
  onNavigateToApps: () -> Unit,
) {
  val statusColor by
    animateColorAsState(
      targetValue =
        when {
          displayState.isProjectionRunning -> EmeraldLive
          displayState.isCarConnected -> ElectricCyan
          else -> SignalAmber
        },
      label = "status_color",
    )

  Card(
    modifier = Modifier.fillMaxWidth().border(1.dp, CockpitBorder, RoundedCornerShape(22.dp)),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = CockpitCard),
  ) {
    Column {
      Box(modifier = Modifier.fillMaxWidth().height(172.dp)) {
        Image(
          painter = painterResource(id = R.drawable.img_cockpit_hero),
          contentDescription = "AutoStage EV night cockpit banner",
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors =
                    listOf(
                      Color.Black.copy(alpha = 0.25f),
                      CockpitCard.copy(alpha = 0.85f),
                      CockpitCard,
                    )
                )
              )
        )

        // Top live connection pill
        Surface(
          modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
          shape = RoundedCornerShape(50),
          color = CockpitVoid.copy(alpha = 0.82f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                if (displayState.isProjectionRunning) "VIRTUAL STAGE LIVE"
                else if (displayState.isCarConnected) "ANDROID AUTO LINKED"
                else "COCKPIT STANDBY",
              style = MonoTelemetryStyle,
              color = statusColor,
            )
          }
        }

        // Bottom overlay title
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp)) {
          Text(
            text = "AutoStage Virtual Environment",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = displayState.carConnectionLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Telemetry strip
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(CockpitElevated)
              .padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "BLUETOOTH AUDIO",
              style = MonoTelemetryStyle,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = bluetoothState.connectedDeviceName,
              style = MaterialTheme.typography.labelLarge,
              color =
                if (bluetoothState.isCarAudioConnected) SignalAmber
                else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "CAR SURFACE",
              style = MonoTelemetryStyle,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text =
                if (displayState.carSurfaceWidth > 0)
                  "${displayState.carSurfaceWidth}x${displayState.carSurfaceHeight}"
                else displayState.displayPreset.label,
              style = MonoTelemetryStyle,
              color = ElectricCyan,
            )
          }
        }

        if (displayState.isProjectionRunning) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "STREAMING AUDIO BRIDGE",
                style = MonoTelemetryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = displayState.activeAppLabel ?: "Phone Display",
                style = MonoTelemetryStyle,
                color = EmeraldLive,
              )
            }
            LinearProgressIndicator(
              progress = { displayState.audioLevelDb.coerceIn(0.08f, 1f) },
              modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
              color = ElectricCyan,
              trackColor = CockpitVoid,
            )
          }
        }

        // Primary CTAs
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onToggleProjection,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("toggle_projection_button"),
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor =
                  if (displayState.isProjectionRunning) AlertRose else ElectricCyan,
                contentColor = if (displayState.isProjectionRunning) Color.White else CockpitVoid,
              ),
          ) {
            Icon(
              imageVector =
                if (displayState.isProjectionRunning) Icons.Rounded.StopCircle
                else Icons.Rounded.PlayCircle,
              contentDescription = null,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = if (displayState.isProjectionRunning) "Stop Virtual Stage" else "Start Virtual Stage",
              style = MaterialTheme.typography.labelLarge,
            )
          }

          FilledTonalButton(
            onClick = onNavigateToApps,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("open_app_stage_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(imageVector = Icons.Rounded.Apps, contentDescription = "Open App Stage")
            Spacer(modifier = Modifier.width(6.dp))
            Text("Apps")
          }
        }
      }
    }
  }
}

@Composable
private fun StageModeSelectorCard(
  currentMode: CarStageMode,
  isProjectionRunning: Boolean,
  onSelectMode: (CarStageMode) -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().border(1.dp, CockpitBorder, RoundedCornerShape(18.dp)),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = CockpitCard),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(
        text = "Car Display Mode",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CarStageMode.entries.forEach { mode ->
          val selected = mode == currentMode
          val enabled = mode != CarStageMode.LIVE_MIRROR || isProjectionRunning
          Surface(
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled) { onSelectMode(mode) }
                .border(
                  width = 1.dp,
                  color = if (selected) ElectricCyan else CockpitBorder,
                  shape = RoundedCornerShape(12.dp),
                )
                .testTag("stage_mode_${mode.name.lowercase()}"),
            color = if (selected) MaterialTheme.colorScheme.primaryContainer else CockpitElevated,
          ) {
            Column(
              modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(
                imageVector =
                  when (mode) {
                    CarStageMode.VIRTUAL_DESKTOP -> Icons.Rounded.DesktopWindows
                    CarStageMode.LIVE_MIRROR -> Icons.Rounded.CastConnected
                    CarStageMode.MEDIA_THEATER -> Icons.Rounded.BluetoothAudio
                  },
                contentDescription = mode.label,
                tint =
                  if (!enabled) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                  else if (selected) ElectricCyan
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = mode.label,
                style = MaterialTheme.typography.labelSmall,
                color =
                  if (!enabled) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                  else if (selected) ElectricCyan
                  else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun VirtualNavDeckCard(
  lastTouchDebug: String,
  isAccessibilityActive: Boolean,
  onVirtualBack: () -> Unit,
  onVirtualHome: () -> Unit,
  onVirtualRecents: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().border(1.dp, CockpitBorder, RoundedCornerShape(18.dp)),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = CockpitCard),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Virtual Phone Controls",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = if (isAccessibilityActive) "GESTURES ARMED" else "SETUP REQUIRED",
          style = MonoTelemetryStyle,
          color = if (isAccessibilityActive) EmeraldLive else SignalAmber,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onVirtualBack,
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("virtual_back_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          Spacer(Modifier.width(6.dp))
          Text("Back")
        }
        OutlinedButton(
          onClick = onVirtualHome,
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("virtual_home_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(Icons.Rounded.Home, contentDescription = "Home")
          Spacer(Modifier.width(6.dp))
          Text("Home")
        }
        OutlinedButton(
          onClick = onVirtualRecents,
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("virtual_recents_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(Icons.Rounded.Layers, contentDescription = "Recents")
          Spacer(Modifier.width(6.dp))
          Text("Apps")
        }
      }

      Text(
        text = "Last Head-Unit Input: $lastTouchDebug",
        style = MonoTelemetryStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ReadinessChecklistCard(
  displayState: VirtualDisplayState,
  bluetoothState: BluetoothRouteState,
  hasNotificationPermission: Boolean,
  hasBluetoothPermission: Boolean,
  hasAudioCapturePermission: Boolean,
  onToggleProjection: () -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  onRequestBluetoothPermission: () -> Unit,
  onOpenBluetoothSettings: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onRequestAudioCapturePermission: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().border(1.dp, CockpitBorder, RoundedCornerShape(18.dp)),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = CockpitCard),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = "Android Auto & System Readiness",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )

      ChecklistRow(
        icon = Icons.Rounded.DirectionsCar,
        title = "Android Auto Customize Launcher",
        subtitle = "CarAppService & MediaLibraryService registered in system",
        isReady = true,
        actionLabel = if (displayState.isCarConnected) "Linked" else "Ready",
        testTag = "readiness_aa_launcher",
        onClick = {},
      )

      ChecklistRow(
        icon = Icons.Rounded.Cast,
        title = "Virtual Display Projection",
        subtitle =
          if (displayState.isProjectionRunning) "Mirroring active to Car Surface"
          else "Grant screen projection to run non-Auto phone apps",
        isReady = displayState.isProjectionRunning,
        actionLabel = if (displayState.isProjectionRunning) "Active" else "Start",
        testTag = "readiness_projection",
        onClick = onToggleProjection,
      )

      ChecklistRow(
        icon = Icons.Rounded.TouchApp,
        title = "Virtual Touch Accessibility",
        subtitle =
          if (displayState.isAccessibilityActive) "Tap, swipe & scroll forwarding enabled"
          else "Enable AutoStage Virtual Touch in Accessibility Settings",
        isReady = displayState.isAccessibilityActive,
        actionLabel = if (displayState.isAccessibilityActive) "Enabled" else "Enable",
        testTag = "readiness_accessibility",
        onClick = onOpenAccessibilitySettings,
      )

      ChecklistRow(
        icon = Icons.Rounded.BluetoothAudio,
        title = "Bluetooth Car Audio Link",
        subtitle =
          if (!hasBluetoothPermission) "Grant Bluetooth Connect to inspect car A2DP head unit"
          else "${bluetoothState.connectedDeviceName} • ${bluetoothState.transportLabel}",
        isReady = hasBluetoothPermission && bluetoothState.isCarAudioConnected,
        actionLabel = if (!hasBluetoothPermission) "Permit" else "BT Settings",
        testTag = "readiness_bluetooth",
        onClick = {
          if (!hasBluetoothPermission) onRequestBluetoothPermission() else onOpenBluetoothSettings()
        },
      )

      if (!hasNotificationPermission) {
        ChecklistRow(
          icon = Icons.Rounded.CastConnected,
          title = "Foreground Stream Notification",
          subtitle = "Required on Android 13+ to display active mirror controls",
          isReady = false,
          actionLabel = "Grant",
          testTag = "readiness_notifications",
          onClick = onRequestNotificationPermission,
        )
      }

      if (!hasAudioCapturePermission) {
        ChecklistRow(
          icon = Icons.Rounded.BluetoothAudio,
          title = "Live App Audio Meter (Optional)",
          subtitle = "Enables real-time AudioPlaybackCapture telemetry",
          isReady = false,
          actionLabel = "Grant",
          testTag = "readiness_audio_capture",
          onClick = onRequestAudioCapturePermission,
        )
      }
    }
  }
}

@Composable
private fun ChecklistRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  isReady: Boolean,
  actionLabel: String,
  testTag: String,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(12.dp))
        .background(CockpitElevated)
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
      contentDescription = if (isReady) "Ready" else "Pending",
      tint = if (isReady) EmeraldLive else SignalAmber,
      modifier = Modifier.size(22.dp),
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = actionLabel,
        style = MonoTelemetryStyle,
        color = if (isReady) EmeraldLive else ElectricCyan,
      )
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}
