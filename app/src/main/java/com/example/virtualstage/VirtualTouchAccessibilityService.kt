package com.example.virtualstage

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

class VirtualTouchAccessibilityService : AccessibilityService() {

  override fun onServiceConnected() {
    super.onServiceConnected()
    instance = this
    VirtualStageBus.setAccessibilityActive(true)
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    val pkg = event?.packageName?.toString()
    if (!pkg.isNullOrBlank() && pkg != packageName && !pkg.startsWith("com.android.systemui")) {
      VirtualStageBus.setActiveApp(pkg, VirtualStageBus.displayState.value.activeAppLabel ?: pkg)
    }
  }

  override fun onInterrupt() {
    VirtualStageBus.setAccessibilityActive(false)
  }

  override fun onDestroy() {
    super.onDestroy()
    if (instance === this) {
      instance = null
    }
    VirtualStageBus.setAccessibilityActive(false)
  }

  fun dispatchCarTap(carX: Float, carY: Float, carWidth: Int, carHeight: Int): Boolean {
    val (phoneX, phoneY) = mapCarToPhoneCoordinates(carX, carY, carWidth, carHeight)
    val path = Path().apply { moveTo(phoneX, phoneY) }
    val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
    val gesture = GestureDescription.Builder().addStroke(stroke).build()
    VirtualStageBus.setLastTouchDebug("Tap -> (${phoneX.toInt()}, ${phoneY.toInt()})")
    return dispatchGesture(gesture, null, null)
  }

  fun dispatchCarScroll(
    distanceX: Float,
    distanceY: Float,
    carWidth: Int,
    carHeight: Int,
  ): Boolean {
    val (phoneW, phoneH) = getPhoneDisplayBounds()
    val startX = phoneW * 0.5f
    val startY = phoneH * 0.55f

    val scaleX = if (carWidth > 0) phoneW / carWidth.toFloat() else 1f
    val scaleY = if (carHeight > 0) phoneH / carHeight.toFloat() else 1f
    val dx = (-distanceX * scaleX).coerceIn(-phoneW * 0.4f, phoneW * 0.4f)
    val dy = (-distanceY * scaleY).coerceIn(-phoneH * 0.4f, phoneH * 0.4f)

    val endX = (startX + dx).coerceIn(20f, phoneW - 20f)
    val endY = (startY + dy).coerceIn(20f, phoneH - 20f)

    val path =
      Path().apply {
        moveTo(startX, startY)
        lineTo(endX, endY)
      }
    val stroke = GestureDescription.StrokeDescription(path, 0L, 140L)
    val gesture = GestureDescription.Builder().addStroke(stroke).build()
    VirtualStageBus.setLastTouchDebug("Scroll -> (${dx.toInt()}, ${dy.toInt()})")
    return dispatchGesture(gesture, null, null)
  }

  fun dispatchBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

  fun dispatchHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

  fun dispatchRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

  private fun mapCarToPhoneCoordinates(
    carX: Float,
    carY: Float,
    carWidth: Int,
    carHeight: Int,
  ): Pair<Float, Float> {
    val (phoneW, phoneH) = getPhoneDisplayBounds()
    val normX = if (carWidth > 0) (carX / carWidth.toFloat()).coerceIn(0f, 1f) else 0.5f
    val normY = if (carHeight > 0) (carY / carHeight.toFloat()).coerceIn(0f, 1f) else 0.5f
    return (normX * phoneW) to (normY * phoneH)
  }

  private fun getPhoneDisplayBounds(): Pair<Float, Float> {
    val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bounds = wm.maximumWindowMetrics.bounds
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
