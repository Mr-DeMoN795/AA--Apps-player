package com.example.car

import android.app.Presentation
import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import androidx.car.app.CarToast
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface as ComposeSurface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.data.CarStageMode
import com.example.virtualstage.StageCommand
import com.example.virtualstage.VirtualStageBus
import com.example.virtualstage.VirtualTouchAccessibilityService
import java.util.concurrent.ConcurrentHashMap

class CarSurfaceController(private val session: AutoStageSession) : SurfaceCallback {

  private var currentContainer: SurfaceContainer? = null
  private var virtualDisplay: VirtualDisplay? = null
  private var presentation: Presentation? = null
  private var usingDirectFallback = false

  private var highlightedButtonId by mutableStateOf<String?>(null)
  private var topBarBottomPx = 0f
  private var mirrorBounds = RectF()
  private val topBarButtonBounds = ConcurrentHashMap<String, RectF>()
  private var mirrorTextureSurface: Surface? = null
  private var activeSurfaceTexture: SurfaceTexture? = null
  private var lastViewW = 0
  private var lastViewH = 0

  private val mainHandler = Handler(Looper.getMainLooper())
  private var pendingSizeRunnable: Runnable? = null
  private val clearHighlightRunnable = Runnable { highlightedButtonId = null }

  override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
    if (currentContainer?.surface !== surfaceContainer.surface) {
      releaseStagePresentation()
    }
    currentContainer = surfaceContainer
    usingDirectFallback = false
    ensureStagePresentation(surfaceContainer)
    syncStageMode(VirtualStageBus.displayState.value.stageMode)
  }

  override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
    pendingSizeRunnable?.let { mainHandler.removeCallbacks(it) }
    pendingSizeRunnable = null
    mainHandler.removeCallbacks(clearHighlightRunnable)
    VirtualStageBus.notifyDetachMirrorSurface()
    releaseStagePresentation()
    currentContainer = null
    VirtualStageBus.updateCarSurface(null, 0, 0, 0)
  }

  override fun onVisibleAreaChanged(visibleArea: Rect) = Unit

  override fun onStableAreaChanged(stableArea: Rect) = Unit

  override fun onClick(x: Float, y: Float) {
    val container = currentContainer ?: return
    val state = VirtualStageBus.displayState.value

    if (state.stageMode == CarStageMode.LIVE_MIRROR && state.isProjectionRunning) {
      if (topBarBottomPx > 0f && y <= topBarBottomPx + 12f) {
        val hitButton =
          topBarButtonBounds.entries.firstOrNull { (_, rect) ->
            x >= rect.left - 14f &&
              x <= rect.right + 14f &&
              y >= rect.top - 12f &&
              y <= rect.bottom + 14f
          }
        if (hitButton != null) {
          handleTopBarAction(hitButton.key)
        }
        return
      }

      val (mirrorX, mirrorY, mirrorW, mirrorH) = resolveMirrorTapCoords(x, y, container)
      val touchService = VirtualTouchAccessibilityService.instance
      if (touchService != null) {
        touchService.dispatchCarTap(mirrorX, mirrorY, mirrorW, mirrorH)
      } else {
        VirtualStageBus.setLastTouchDebug(
          "Tap (${mirrorX.toInt()}, ${mirrorY.toInt()}) - enable Virtual Touch"
        )
      }
      return
    }

    if (state.isProjectionRunning) {
      VirtualStageBus.emitCommand(StageCommand.SetStageMode(CarStageMode.LIVE_MIRROR))
    }
  }

  override fun onScroll(distanceX: Float, distanceY: Float) {
    val container = currentContainer ?: return
    val state = VirtualStageBus.displayState.value
    if (state.stageMode != CarStageMode.LIVE_MIRROR || !state.isProjectionRunning) return

    val mirrorW = mirrorBounds.width().toInt().takeIf { it > 0 } ?: container.width
    val mirrorH = mirrorBounds.height().toInt().takeIf { it > 0 } ?: container.height
    VirtualTouchAccessibilityService.instance?.queueCarScroll(distanceX, distanceY, mirrorW, mirrorH)
  }

  override fun onFling(velocityX: Float, velocityY: Float) {
    val container = currentContainer ?: return
    val state = VirtualStageBus.displayState.value
    if (state.stageMode != CarStageMode.LIVE_MIRROR || !state.isProjectionRunning) return

    val mirrorW = mirrorBounds.width().toInt().takeIf { it > 0 } ?: container.width
    val mirrorH = mirrorBounds.height().toInt().takeIf { it > 0 } ?: container.height
    VirtualTouchAccessibilityService.instance?.dispatchCarFling(
      velocityX,
      velocityY,
      mirrorW,
      mirrorH,
    )
  }

  fun syncStageMode(mode: CarStageMode) {
    val container = currentContainer ?: return
    val surface: Surface = container.surface ?: return
    if (usingDirectFallback) {
      if (mode == CarStageMode.LIVE_MIRROR && VirtualStageBus.displayState.value.isProjectionRunning) {
        VirtualStageBus.updateCarSurface(surface, container.width, container.height, container.dpi)
      } else {
        VirtualStageBus.notifyDetachMirrorSurface()
        drawFallbackHud(surface, container.width.coerceAtLeast(640), container.height.coerceAtLeast(360))
      }
      return
    }
    ensureStagePresentation(container)
  }

  private fun handleTopBarAction(actionId: String) {
    highlightedButtonId = actionId
    mainHandler.removeCallbacks(clearHighlightRunnable)
    mainHandler.postDelayed(clearHighlightRunnable, 200L)

    val touchService = VirtualTouchAccessibilityService.instance
    if (touchService == null) {
      CarToast.makeText(
        session.carContext,
        "Enable AutoStage Virtual Touch in Accessibility Settings",
        CarToast.LENGTH_SHORT,
      ).show()
      return
    }

    when (actionId) {
      BTN_BACK -> touchService.dispatchBack()
      BTN_HOME -> touchService.dispatchHome()
      BTN_RECENTS -> touchService.dispatchRecents()
    }
  }

  private fun resolveMirrorTapCoords(
    carX: Float,
    carY: Float,
    container: SurfaceContainer,
  ): CarTapArea {
    val mw = mirrorBounds.width()
    val mh = mirrorBounds.height()
    return if (mw > 0f && mh > 0f) {
      CarTapArea(
        x = (carX - mirrorBounds.left).coerceIn(0f, mw),
        y = (carY - mirrorBounds.top).coerceIn(0f, mh),
        width = mw.toInt(),
        height = mh.toInt(),
      )
    } else {
      CarTapArea(carX, carY, container.width, container.height)
    }
  }

  private fun ensureStagePresentation(container: SurfaceContainer) {
    val surface = container.surface ?: return
    if (presentation != null) return

    try {
      val dm = session.carContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
      val width = container.width.coerceAtLeast(640)
      val height = container.height.coerceAtLeast(360)
      val dpi = container.dpi.coerceIn(120, 420)

      val createdVirtualDisplay =
        dm.createVirtualDisplay("AutoStageCarDesktop", width, height, dpi, surface, 0)
      virtualDisplay = createdVirtualDisplay

      val display = createdVirtualDisplay?.display
      if (display == null) {
        usingDirectFallback = true
        releaseStagePresentation()
        drawFallbackHud(surface, width, height)
        return
      }

      val pres = Presentation(session.carContext, display)
      pres.window?.decorView?.let { decor ->
        decor.setViewTreeLifecycleOwner(session)
        decor.setViewTreeSavedStateRegistryOwner(session)
      }
      val composeView =
        ComposeView(pres.context).apply {
          setViewTreeLifecycleOwner(session)
          setViewTreeSavedStateRegistryOwner(session)
          setContent {
            CarStageSurfaceRoot(
              highlightedButtonId = highlightedButtonId,
              onTopBarBottomChanged = { bottomPx -> topBarBottomPx = bottomPx },
              onButtonBoundsChanged = { id, rect -> topBarButtonBounds[id] = rect },
              onMirrorBoundsChanged = { rect -> mirrorBounds = rect },
              onTextureSurfaceAvailable = { st, w, h ->
                pendingSizeRunnable?.let { mainHandler.removeCallbacks(it) }
                pendingSizeRunnable = null
                activeSurfaceTexture = st
                lastViewW = w
                lastViewH = h
                mirrorTextureSurface?.release()
                val texSurface = Surface(st)
                mirrorTextureSurface = texSurface
                applyPresetToMirrorSurface(st, texSurface, w, h, container.dpi)
              },
              onTextureSurfaceSizeChanged = { w, h ->
                lastViewW = w
                lastViewH = h
                pendingSizeRunnable?.let { mainHandler.removeCallbacks(it) }
                val runnable = Runnable {
                  val st = activeSurfaceTexture
                  val texSurface = mirrorTextureSurface
                  if (st != null && texSurface != null && texSurface.isValid) {
                    applyPresetToMirrorSurface(st, texSurface, w, h, container.dpi)
                  }
                }
                pendingSizeRunnable = runnable
                mainHandler.postDelayed(runnable, 50L)
              },
              onPresetChanged = {
                val st = activeSurfaceTexture
                val texSurface = mirrorTextureSurface
                if (st != null && texSurface != null && texSurface.isValid && lastViewW > 0 && lastViewH > 0) {
                  applyPresetToMirrorSurface(st, texSurface, lastViewW, lastViewH, container.dpi)
                }
              },
              onTextureSurfaceDestroyed = {
                pendingSizeRunnable?.let { mainHandler.removeCallbacks(it) }
                pendingSizeRunnable = null
                activeSurfaceTexture = null
                lastViewW = 0
                lastViewH = 0
                VirtualStageBus.notifyDetachMirrorSurface()
                VirtualStageBus.updateCarSurface(null, 0, 0, 0)
                mirrorTextureSurface?.release()
                mirrorTextureSurface = null
              },
            )
          }
        }
      pres.setContentView(composeView)
      pres.show()
      presentation = pres
    } catch (_: Throwable) {
      usingDirectFallback = true
      releaseStagePresentation()
      val state = VirtualStageBus.displayState.value
      if (state.stageMode == CarStageMode.LIVE_MIRROR && state.isProjectionRunning) {
        VirtualStageBus.updateCarSurface(surface, container.width, container.height, container.dpi)
      } else {
        drawFallbackHud(
          surface,
          container.width.coerceAtLeast(640),
          container.height.coerceAtLeast(360),
        )
      }
    }
  }

  private fun applyPresetToMirrorSurface(
    st: SurfaceTexture,
    surface: Surface,
    viewW: Int,
    viewH: Int,
    containerDpi: Int,
  ) {
    val preset = VirtualStageBus.displayState.value.displayPreset
    val (renderW, renderH, renderDpi) = preset.resolveTargetSize(viewW, viewH, containerDpi)
    try {
      st.setDefaultBufferSize(renderW, renderH)
    } catch (_: Throwable) {}
    VirtualStageBus.updateCarSurface(surface, renderW, renderH, renderDpi)
  }

  private fun drawFallbackHud(surface: Surface, width: Int, height: Int) {
    if (!surface.isValid) return
    var canvas: android.graphics.Canvas? = null
    try {
      canvas = surface.lockCanvas(null)
      canvas.drawColor(android.graphics.Color.rgb(7, 10, 16))
      val titlePaint =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
          color = android.graphics.Color.rgb(34, 211, 238)
          textSize = (height * 0.065f).coerceIn(24f, 44f)
          isFakeBoldText = true
        }
      val bodyPaint =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
          color = android.graphics.Color.WHITE
          textSize = (height * 0.045f).coerceIn(18f, 30f)
        }
      canvas.drawText("AUTOSTAGE VIRTUAL ENVIRONMENT", width * 0.06f, height * 0.25f, titlePaint)
      val state = VirtualStageBus.displayState.value
      val status =
        if (state.isProjectionRunning) "Live Mirror Ready • Tap Mirror button"
        else "Start Virtual Stage on your phone to mirror apps"
      canvas.drawText(status, width * 0.06f, height * 0.42f, bodyPaint)
    } catch (_: Throwable) {
    } finally {
      if (canvas != null) {
        try {
          surface.unlockCanvasAndPost(canvas)
        } catch (_: Throwable) {}
      }
    }
  }

  private fun releaseStagePresentation() {
    VirtualStageBus.notifyDetachMirrorSurface()
    activeSurfaceTexture = null
    lastViewW = 0
    lastViewH = 0
    mirrorTextureSurface?.release()
    mirrorTextureSurface = null
    try {
      presentation?.dismiss()
    } catch (_: Exception) {}
    presentation = null
    try {
      virtualDisplay?.release()
    } catch (_: Exception) {}
    virtualDisplay = null
    topBarBottomPx = 0f
    topBarButtonBounds.clear()
  }

  fun releaseAll() {
    pendingSizeRunnable?.let { mainHandler.removeCallbacks(it) }
    pendingSizeRunnable = null
    mainHandler.removeCallbacks(clearHighlightRunnable)
    releaseStagePresentation()
    currentContainer = null
  }

  private data class CarTapArea(val x: Float, val y: Float, val width: Int, val height: Int)

  companion object {
    private const val BTN_BACK = "back"
    private const val BTN_HOME = "home"
    private const val BTN_RECENTS = "recents"
  }
}

@Composable
private fun CarStageSurfaceRoot(
  highlightedButtonId: String?,
  onTopBarBottomChanged: (Float) -> Unit,
  onButtonBoundsChanged: (String, RectF) -> Unit,
  onMirrorBoundsChanged: (RectF) -> Unit,
  onTextureSurfaceAvailable: (SurfaceTexture, Int, Int) -> Unit,
  onTextureSurfaceSizeChanged: (Int, Int) -> Unit,
  onPresetChanged: () -> Unit,
  onTextureSurfaceDestroyed: () -> Unit,
) {
  val displayState by VirtualStageBus.displayState.collectAsState()
  val isMirrorActive =
    displayState.stageMode == CarStageMode.LIVE_MIRROR && displayState.isProjectionRunning

  LaunchedEffect(displayState.displayPreset, isMirrorActive) {
    if (isMirrorActive) {
      onPresetChanged()
    }
  }

  if (!isMirrorActive) {
    CarVirtualCockpitSurface()
    return
  }

  Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
    // Always-visible compact centered 3-button bar above the mirrored viewport
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(44.dp)
          .background(Color(0xFF070B14))
          .padding(horizontal = 12.dp, vertical = 5.dp)
          .onGloballyPositioned { coords ->
            onTopBarBottomChanged(coords.boundsInRoot().bottom)
          },
      contentAlignment = Alignment.Center,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CarCompactNavPill(
          id = "back",
          icon = Icons.AutoMirrored.Rounded.ArrowBack,
          label = "Back",
          accent = Color(0xFF22D3EE),
          isHighlighted = highlightedButtonId == "back",
          onBoundsChanged = onButtonBoundsChanged,
        )
        CarCompactNavPill(
          id = "home",
          icon = Icons.Rounded.Home,
          label = "Home",
          accent = Color(0xFF38BDF8),
          isHighlighted = highlightedButtonId == "home",
          onBoundsChanged = onButtonBoundsChanged,
        )
        CarCompactNavPill(
          id = "recents",
          icon = Icons.Rounded.Layers,
          label = "Recents",
          accent = Color(0xFFA78BFA),
          isHighlighted = highlightedButtonId == "recents",
          onBoundsChanged = onButtonBoundsChanged,
        )
      }
    }

    Box(
      modifier =
        Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { coords ->
          val b = coords.boundsInRoot()
          onMirrorBoundsChanged(RectF(b.left, b.top, b.right, b.bottom))
        }
    ) {
      AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
          TextureView(ctx).apply {
            layoutParams =
              ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
            surfaceTextureListener =
              object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(
                  surface: SurfaceTexture,
                  width: Int,
                  height: Int,
                ) {
                  onTextureSurfaceAvailable(surface, width, height)
                }

                override fun onSurfaceTextureSizeChanged(
                  surface: SurfaceTexture,
                  width: Int,
                  height: Int,
                ) {
                  onTextureSurfaceSizeChanged(width, height)
                }

                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                  onTextureSurfaceDestroyed()
                  return true
                }

                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
              }
          }
        },
      )
    }
  }
}

@Composable
private fun CarCompactNavPill(
  id: String,
  icon: ImageVector,
  label: String,
  accent: Color,
  isHighlighted: Boolean,
  onBoundsChanged: (String, RectF) -> Unit,
) {
  Row(
    modifier =
      Modifier.width(98.dp)
        .height(34.dp)
        .clip(RoundedCornerShape(17.dp))
        .background(if (isHighlighted) accent.copy(alpha = 0.28f) else Color(0xFF141E30))
        .border(
          width = 1.dp,
          color = if (isHighlighted) accent else accent.copy(alpha = 0.45f),
          shape = RoundedCornerShape(17.dp),
        )
        .padding(horizontal = 10.dp)
        .onGloballyPositioned { coords ->
          val b = coords.boundsInRoot()
          onBoundsChanged(id, RectF(b.left, b.top, b.right, b.bottom))
        },
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = accent,
      modifier = Modifier.size(16.dp),
    )
    Spacer(modifier = Modifier.width(5.dp))
    Text(
      text = label,
      color = Color.White,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun CarVirtualCockpitSurface() {
  val displayState by VirtualStageBus.displayState.collectAsState()
  val btState by VirtualStageBus.bluetoothState.collectAsState()

  val bgBrush =
    Brush.linearGradient(
      colors = listOf(Color(0xFF070A10), Color(0xFF0F172A), Color(0xFF09121E))
    )

  Box(modifier = Modifier.fillMaxSize().background(bgBrush).padding(24.dp)) {
    Column(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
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

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        CarHudTile(
          modifier = Modifier.weight(1f),
          icon = Icons.Rounded.CastConnected,
          accent = if (displayState.isProjectionRunning) Color(0xFF10B981) else Color(0xFFF59E0B),
          title =
            if (displayState.isProjectionRunning) "Projection Active" else "Projection Standby",
          subtitle =
            if (displayState.isProjectionRunning) {
              "Tap here or Mirror above to view live phone screen"
            } else {
              "Tap Start Virtual Stage on phone to mirror apps"
            },
        )
        CarHudTile(
          modifier = Modifier.weight(1f),
          icon = Icons.Rounded.TouchApp,
          accent = if (displayState.isAccessibilityActive) Color(0xFF10B981) else Color(0xFF94A3B8),
          title =
            if (displayState.isAccessibilityActive) "Touch Injection Ready" else "Touch Setup Needed",
          subtitle =
            displayState.activeAppLabel?.let { "Active: $it • ${displayState.lastTouchDebug}" }
              ?: displayState.lastTouchDebug,
        )
      }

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
  icon: ImageVector,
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
