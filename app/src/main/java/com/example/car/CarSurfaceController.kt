package com.example.car

import android.app.Presentation
import android.content.Context
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.view.Surface
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface as ComposeSurface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.data.CarStageMode
import com.example.virtualstage.VirtualStageBus
import com.example.virtualstage.VirtualTouchAccessibilityService

class CarSurfaceController(private val session: AutoStageSession) : SurfaceCallback {

  private var currentContainer: SurfaceContainer? = null
  private var virtualDisplay: VirtualDisplay? = null
  private var presentation: Presentation? = null

  override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
    currentContainer = surfaceContainer
    VirtualStageBus.updateCarSurface(
      surfaceContainer.surface,
      surfaceContainer.width,
      surfaceContainer.height,
      surfaceContainer.dpi,
    )
    syncStageMode(VirtualStageBus.displayState.value.stageMode)
  }

  override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
    releaseDesktopPresentation()
    currentContainer = null
    VirtualStageBus.updateCarSurface(null, 0, 0, 0)
  }

  override fun onVisibleAreaChanged(visibleArea: Rect) = Unit

  override fun onStableAreaChanged(stableArea: Rect) = Unit

  override fun onClick(x: Float, y: Float) {
    val container = currentContainer ?: return
    val touchService = VirtualTouchAccessibilityService.instance
    if (touchService != null) {
      touchService.dispatchCarTap(x, y, container.width, container.height)
    } else {
      VirtualStageBus.setLastTouchDebug("Car tap (${x.toInt()}, ${y.toInt()}) - enable Virtual Touch")
    }
  }

  override fun onScroll(distanceX: Float, distanceY: Float) {
    val container = currentContainer ?: return
    VirtualTouchAccessibilityService.instance?.dispatchCarScroll(
      distanceX,
      distanceY,
      container.width,
      container.height,
    )
  }

  override fun onFling(velocityX: Float, velocityY: Float) {
    val container = currentContainer ?: return
    VirtualTouchAccessibilityService.instance?.dispatchCarScroll(
      velocityX * 0.08f,
      velocityY * 0.08f,
      container.width,
      container.height,
    )
  }

  fun syncStageMode(mode: CarStageMode) {
    val container = currentContainer ?: return
    val surface: Surface = container.surface ?: return

    if (mode == CarStageMode.LIVE_MIRROR && VirtualStageBus.displayState.value.isProjectionRunning) {
      releaseDesktopPresentation()
      VirtualStageBus.updateCarSurface(surface, container.width, container.height, container.dpi)
    } else {
      showDesktopPresentation(container)
    }
  }

  private fun showDesktopPresentation(container: SurfaceContainer) {
    val surface = container.surface ?: return
    if (presentation != null) return

    val dm = session.carContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    val width = container.width.coerceAtLeast(640)
    val height = container.height.coerceAtLeast(360)
    val dpi = container.dpi.coerceIn(120, 420)

    virtualDisplay =
      dm.createVirtualDisplay("AutoStageCarDesktop", width, height, dpi, surface, 0)

    val display = virtualDisplay?.display ?: return
    val composeView =
      ComposeView(session.carContext).apply {
        setViewTreeLifecycleOwner(session)
        setViewTreeSavedStateRegistryOwner(session)
        setContent { CarVirtualCockpitSurface() }
      }

    presentation =
      Presentation(session.carContext, display).apply {
        setContentView(composeView)
        show()
      }
  }

  private fun releaseDesktopPresentation() {
    try {
      presentation?.dismiss()
    } catch (_: Exception) {}
    presentation = null
    try {
      virtualDisplay?.release()
    } catch (_: Exception) {}
    virtualDisplay = null
  }

  fun releaseAll() {
    releaseDesktopPresentation()
    currentContainer = null
  }
}

@Composable
private fun CarVirtualCockpitSurface() {
  val displayState by VirtualStageBus.displayState.collectAsState()
  val btState by VirtualStageBus.bluetoothState.collectAsState()
  val apps by VirtualStageBus.installedApps.collectAsState()

  val bgBrush =
    Brush.linearGradient(
      colors = listOf(Color(0xFF070A10), Color(0xFF0F172A), Color(0xFF09121E))
    )

  Box(modifier = Modifier.fillMaxSize().background(bgBrush).padding(24.dp)) {
    Column(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      // Top telemetry bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier =
              Modifier.size(12.dp)
                .clip(CircleShape)
                .background(
                  if (displayState.isProjectionRunning) Color(0xFF10B981) else Color(0xFF22D3EE)
                )
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "AUTOSTAGE VIRTUAL ENVIRONMENT",
            color = Color(0xFF22D3EE),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
          )
        }

        ComposeSurface(
          color = Color(0xFF162032),
          shape = RoundedCornerShape(12.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.BluetoothAudio,
              contentDescription = "Bluetooth audio status",
              tint = if (btState.isCarAudioConnected) Color(0xFFF59E0B) else Color(0xFF94A3B8),
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "${btState.connectedDeviceName} • ${btState.sampleRateHz / 1000}kHz",
              color = Color.White,
              fontSize = 13.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      // Center stage overview cards
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        CarHudTile(
          modifier = Modifier.weight(1f),
          icon = Icons.Rounded.Apps,
          accent = Color(0xFF22D3EE),
          title = "${apps.size} Phone Apps Ready",
          subtitle =
            displayState.activeAppLabel?.let { "Last staged: $it" }
              ?: "Tap Apps above to launch any app",
        )
        CarHudTile(
          modifier = Modifier.weight(1f),
          icon = Icons.Rounded.CastConnected,
          accent = if (displayState.isProjectionRunning) Color(0xFF10B981) else Color(0xFFF59E0B),
          title =
            if (displayState.isProjectionRunning) "Projection Active" else "Projection Standby",
          subtitle =
            if (displayState.isProjectionRunning) {
              "Tap Mirror button to switch to live screen"
            } else {
              "Start Virtual Screen on phone to mirror apps"
            },
        )
        CarHudTile(
          modifier = Modifier.weight(1f),
          icon = Icons.Rounded.TouchApp,
          accent = if (displayState.isAccessibilityActive) Color(0xFF10B981) else Color(0xFF94A3B8),
          title =
            if (displayState.isAccessibilityActive) "Touch Injection Ready" else "Touch Setup Needed",
          subtitle = displayState.lastTouchDebug,
        )
      }

      // Bottom Bluetooth audio meter
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "BLUETOOTH STREAM BRIDGE (${btState.transportLabel})",
            color = Color(0xFF94A3B8),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "VOL ${btState.currentVolume}/${btState.maxVolume}",
            color = Color(0xFFF59E0B),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
          progress = {
            if (displayState.audioLevelDb > 0.02f) displayState.audioLevelDb
            else (btState.currentVolume.toFloat() / btState.maxVolume.toFloat()).coerceIn(0f, 1f)
          },
          modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
          color = Color(0xFF22D3EE),
          trackColor = Color(0xFF1E293B),
        )
      }
    }
  }
}

@Composable
private fun CarHudTile(
  modifier: Modifier = Modifier,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  accent: Color,
  title: String,
  subtitle: String,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .background(Color(0xFF111827).copy(alpha = 0.9f))
        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
        .padding(18.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = title,
      tint = accent,
      modifier = Modifier.size(28.dp),
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = title,
      color = Color.White,
      fontSize = 16.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = subtitle,
      color = Color(0xFF94A3B8),
      fontSize = 13.sp,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
