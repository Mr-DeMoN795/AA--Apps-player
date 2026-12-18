package com.example.virtualstage

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Path
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.example.data.CarStageMode
import kotlin.math.hypot

class VirtualTouchAccessibilityService : AccessibilityService() {

  private val mainHandler = Handler(Looper.getMainLooper())
  private var isGestureRunning = false
  private var pendingScrollDx = 0f
  private var pendingScrollDy = 0f
  private var pendingMirrorW = 0
  private var pendingMirrorH = 0
  private var scrollFlushScheduled = false

  private var orientationOverlayView: View? = null

  private val scrollFlushRunnable = Runnable {
    scrollFlushScheduled = false
    flushPendingScroll()
  }

  override fun onServiceConnected() {
    super.onServiceConnected()
    instance = this
    VirtualStageBus.setAccessibilityActive(true)
    VirtualStageBus.onOrientationSyncNeeded = { mainHandler.post { syncLandscapeLock() } }
    syncLandscapeLock()
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    val pkg = event?.packageName?.toString()
    if (
      !pkg.isNullOrBlank() &&
        pkg != packageName &&
        !pkg.startsWith("com.android.systemui") &&
        pkg != VirtualStageBus.displayState.value.activeAppPackage
    ) {
      val label =
        VirtualStageBus.installedApps.value.firstOrNull { it.packageName == pkg }?.label ?: pkg
      VirtualStageBus.setActiveApp(pkg, label)
    }
  }

  override fun onInterrupt() {
    detachLandscapeOverlay()
    VirtualStageBus.setAccessibilityActive(false)
  }

  override fun onDestroy() {
    super.onDestroy()
    VirtualStageBus.onOrientationSyncNeeded = null
    detachLandscapeOverlay()
    mainHandler.removeCallbacksAndMessages(null)
    if (instance === this) {
      instance = null
    }
    VirtualStageBus.setAccessibilityActive(false)
  }

  fun syncLandscapeLock() {
    val state = VirtualStageBus.displayState.value
    val shouldLock =
      state.isProjectionRunning &&
        state.stageMode == CarStageMode.LIVE_MIRROR &&
        state.forceLandscapeWhileMirroring
    if (shouldLock) {
      attachLandscapeOverlay()
    } else {
      detachLandscapeOverlay()
    }
  }

  private fun attachLandscapeOverlay() {
    if (orientationOverlayView != null) return
    try {
      val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
      val view = View(this).apply { alpha = 0f }
      val params =
        WindowManager.LayoutParams(
            1,
            1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
              WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
              WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
              WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
          )
          .apply {
            gravity = Gravity.TOP or Gravity.START
            screenOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
          }
      wm.addView(view, params)
      orientationOverlayView = view
    } catch (_: Throwable) {
      orientationOverlayView = null
    }
  }

  private fun detachLandscapeOverlay() {
    val view = orientationOverlayView ?: return
    orientationOverlayView = null
    try {
      val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
      wm.removeViewImmediate(view)
    } catch (_: Throwable) {}
  }

  fun dispatchCarTap(carX: Float, carY: Float, mirrorWidth: Int, mirrorHeight: Int): Boolean {
    mainHandler.removeCallbacks(scrollFlushRunnable)
    scrollFlushScheduled = false
    pendingScrollDx = 0f
    pendingScrollDy = 0f

    val (phoneX, phoneY) = mapCarToPhoneCoordinates(carX, carY, mirrorWidth, mirrorHeight)
    val path = Path().apply { moveTo(phoneX, phoneY) }
    val stroke = GestureDescription.StrokeDescription(path, 0L, 55L)
    val gesture = GestureDescription.Builder().addStroke(stroke).build()
    isGestureRunning = true
    val dispatched =
      dispatchGesture(
        gesture,
        object : GestureResultCallback() {
          override fun onCompleted(gestureDescription: GestureDescription?) {
            isGestureRunning = false
            VirtualStageBus.setLastTouchDebug("Tap -> (${phoneX.toInt()}, ${phoneY.toInt()})")
          }

          override fun onCancelled(gestureDescription: GestureDescription?) {
            isGestureRunning = false
            VirtualStageBus.setLastTouchDebug("Tap cancelled")
          }
        },
        mainHandler,
      )
    if (!dispatched) {
      isGestureRunning = false
    }
    return dispatched
  }

  fun queueCarScroll(
    distanceX: Float,
    distanceY: Float,
    mirrorWidth: Int,
    mirrorHeight: Int,
  ) {
    // SurfaceCallback.onScroll delivers (old - new), so negate to get finger travel direction.
    pendingScrollDx += -distanceX
    pendingScrollDy += -distanceY
    pendingMirrorW = mirrorWidth
    pendingMirrorH = mirrorHeight

    if (!isGestureRunning && !scrollFlushScheduled) {
      scrollFlushScheduled = true
      mainHandler.postDelayed(scrollFlushRunnable, 45L)
    }
  }

  fun dispatchCarFling(
    velocityX: Float,
    velocityY: Float,
    mirrorWidth: Int,
    mirrorHeight: Int,
  ): Boolean {
    mainHandler.removeCallbacks(scrollFlushRunnable)
    scrollFlushScheduled = false
    val totalDx = pendingScrollDx + velocityX * 0.16f
    val totalDy = pendingScrollDy + velocityY * 0.16f
    pendingScrollDx = 0f
    pendingScrollDy = 0f
    return executePhoneSwipe(totalDx, totalDy, mirrorWidth, mirrorHeight, durationMs = 175L)
  }

  private fun flushPendingScroll() {
    if (isGestureRunning) return
    val dx = pendingScrollDx
    val dy = pendingScrollDy
    if (hypot(dx, dy) < 10f) {
      pendingScrollDx = 0f
      pendingScrollDy = 0f
      return
    }
    pendingScrollDx = 0f
    pendingScrollDy = 0f
    executePhoneSwipe(dx, dy, pendingMirrorW, pendingMirrorH, durationMs = 95L)
  }

  private fun executePhoneSwipe(
    carDx: Float,
    carDy: Float,
    mirrorWidth: Int,
    mirrorHeight: Int,
    durationMs: Long,
  ): Boolean {
    val (phoneW, phoneH) = getPhoneDisplayBounds()
    val scale = computeMirrorScale(phoneW, phoneH, mirrorWidth, mirrorHeight)
    var dx = (carDx / scale).coerceIn(-phoneW * 0.45f, phoneW * 0.45f)
    var dy = (carDy / scale).coerceIn(-phoneH * 0.45f, phoneH * 0.45f)

    val dist = hypot(dx, dy)
    if (dist < 1f) return false
    // Ensure small scroll bursts exceed Android's touch slop so apps reliably scroll.
    if (dist < 36f) {
      val boost = 36f / dist
      dx *= boost
      dy *= boost
    }

    val startX =
      when {
        dx > 40f -> phoneW * 0.30f
        dx < -40f -> phoneW * 0.70f
        else -> phoneW * 0.50f
      }
    val startY =
      when {
        dy > 40f -> phoneH * 0.34f
        dy < -40f -> phoneH * 0.66f
        else -> phoneH * 0.50f
      }

    val endX = (startX + dx).coerceIn(24f, phoneW - 24f)
    val endY = (startY + dy).coerceIn(24f, phoneH - 24f)

    val path =
      Path().apply {
        moveTo(startX, startY)
        lineTo(endX, endY)
      }
    val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(60L, 450L))
    val gesture = GestureDescription.Builder().addStroke(stroke).build()
    isGestureRunning = true
    val dispatched =
      dispatchGesture(
        gesture,
        object : GestureResultCallback() {
          override fun onCompleted(gestureDescription: GestureDescription?) {
            isGestureRunning = false
            VirtualStageBus.setLastTouchDebug("Swipe (${dx.toInt()}, ${dy.toInt()})")
            if (hypot(pendingScrollDx, pendingScrollDy) >= 12f) {
              flushPendingScroll()
            }
          }

          override fun onCancelled(gestureDescription: GestureDescription?) {
            isGestureRunning = false
            if (hypot(pendingScrollDx, pendingScrollDy) >= 12f) {
              flushPendingScroll()
            }
          }
        },
        mainHandler,
      )
    if (!dispatched) {
      isGestureRunning = false
    }
    return dispatched
  }

  fun dispatchBack(): Boolean {
    mainHandler.removeCallbacks(scrollFlushRunnable)
    scrollFlushScheduled = false
    pendingScrollDx = 0f
    pendingScrollDy = 0f
    val runAction = {
      val ok = performGlobalAction(GLOBAL_ACTION_BACK)
      VirtualStageBus.setLastTouchDebug("Back -> ${if (ok) "ok" else "fallback swipe"}")
      if (!ok) {
        val (phoneW, phoneH) = getPhoneDisplayBounds()
        val path =
          Path().apply {
            moveTo(12f, phoneH * 0.5f)
            lineTo((phoneW * 0.28f).coerceAtLeast(80f), phoneH * 0.5f)
          }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 140L)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, mainHandler)
      }
      ok
    }
    return if (Looper.myLooper() == Looper.getMainLooper()) {
      runAction()
    } else {
      mainHandler.post { runAction() }
      true
    }
  }

  fun dispatchHome(): Boolean {
    mainHandler.removeCallbacks(scrollFlushRunnable)
    scrollFlushScheduled = false
    pendingScrollDx = 0f
    pendingScrollDy = 0f
    return if (Looper.myLooper() == Looper.getMainLooper()) {
      val ok = performGlobalAction(GLOBAL_ACTION_HOME)
      VirtualStageBus.setLastTouchDebug("Home -> $ok")
      ok
    } else {
      mainHandler.post {
        val ok = performGlobalAction(GLOBAL_ACTION_HOME)
        VirtualStageBus.setLastTouchDebug("Home -> $ok")
      }
      true
    }
  }

  fun dispatchRecents(): Boolean {
    mainHandler.removeCallbacks(scrollFlushRunnable)
    scrollFlushScheduled = false
    pendingScrollDx = 0f
    pendingScrollDy = 0f
    return if (Looper.myLooper() == Looper.getMainLooper()) {
      val ok = performGlobalAction(GLOBAL_ACTION_RECENTS)
      VirtualStageBus.setLastTouchDebug("Recents -> $ok")
      ok
    } else {
      mainHandler.post {
        val ok = performGlobalAction(GLOBAL_ACTION_RECENTS)
        VirtualStageBus.setLastTouchDebug("Recents -> $ok")
      }
      true
    }
  }

  private fun computeMirrorScale(
    phoneW: Float,
    phoneH: Float,
    mirrorWidth: Int,
    mirrorHeight: Int,
  ): Float {
    if (mirrorWidth <= 0 || mirrorHeight <= 0) return 1f
    return minOf(mirrorWidth.toFloat() / phoneW, mirrorHeight.toFloat() / phoneH).coerceAtLeast(0.01f)
  }

  private fun mapCarToPhoneCoordinates(
    carX: Float,
    carY: Float,
    mirrorWidth: Int,
    mirrorHeight: Int,
  ): Pair<Float, Float> {
    val (phoneW, phoneH) = getPhoneDisplayBounds()
    if (mirrorWidth <= 0 || mirrorHeight <= 0) {
      return (phoneW * 0.5f) to (phoneH * 0.5f)
    }
    val scale = computeMirrorScale(phoneW, phoneH, mirrorWidth, mirrorHeight)
    val renderedW = phoneW * scale
    val renderedH = phoneH * scale
    val offsetX = (mirrorWidth.toFloat() - renderedW) * 0.5f
    val offsetY = (mirrorHeight.toFloat() - renderedH) * 0.5f
    val normX = ((carX - offsetX) / renderedW).coerceIn(0f, 1f)
    val normY = ((carY - offsetY) / renderedH).coerceIn(0f, 1f)
    return (normX * phoneW).coerceIn(1f, phoneW - 1f) to
      (normY * phoneH).coerceIn(1f, phoneH - 1f)
  }

  private fun getPhoneDisplayBounds(): Pair<Float, Float> {
    val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    val defaultDisplay = dm.getDisplay(Display.DEFAULT_DISPLAY)
    if (defaultDisplay != null) {
      val metrics = DisplayMetrics()
      @Suppress("DEPRECATION") defaultDisplay.getRealMetrics(metrics)
      if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
        return metrics.widthPixels.toFloat() to metrics.heightPixels.toFloat()
      }
    }
    val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bounds = wm.currentWindowMetrics.bounds
      bounds.width().toFloat().coerceAtLeast(1f) to bounds.height().toFloat().coerceAtLeast(1f)
    } else {
      val metrics = DisplayMetrics()
      @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(metrics)
      metrics.widthPixels.toFloat().coerceAtLeast(1f) to
        metrics.heightPixels.toFloat().coerceAtLeast(1f)
    }
  }

  companion object {
    @Volatile var instance: VirtualTouchAccessibilityService? = null
      private set

    fun isServiceEnabled(context: Context): Boolean {
      if (instance != null) return true
      val expectedComponent =
        ComponentName(context, VirtualTouchAccessibilityService::class.java).flattenToString()
      val enabledServices =
        Settings.Secure.getString(
          context.contentResolver,
          Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
      val splitter = TextUtils.SimpleStringSplitter(':')
      splitter.setString(enabledServices)
      while (splitter.hasNext()) {
        if (splitter.next().equals(expectedComponent, ignoreCase = true)) {
          return true
        }
      }
      return false
    }

    fun openAccessibilitySettings(context: Context) {
      val intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
    }
  }
}
