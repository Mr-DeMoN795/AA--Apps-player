package com.example.virtualstage

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Build

object AppLaunchHelper {

  fun launchAppForVirtualStage(
    context: Context,
    packageName: String,
    label: String,
    targetDisplayId: Int? = null,
  ): Boolean {
    val launchContext = VirtualTouchAccessibilityService.instance ?: context
    val launchIntent =
      launchContext.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    launchIntent.addFlags(
      Intent.FLAG_ACTIVITY_NEW_TASK or
        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
        Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
    )

    return try {
      if (targetDisplayId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(targetDisplayId)
        launchContext.startActivity(launchIntent, options.toBundle())
      } else {
        launchContext.startActivity(launchIntent)
      }
      VirtualStageBus.setActiveApp(packageName, label)
      true
    } catch (_: Exception) {
      try {
        launchContext.startActivity(launchIntent)
        VirtualStageBus.setActiveApp(packageName, label)
        true
      } catch (_: Exception) {
        false
      }
    }
  }
}
