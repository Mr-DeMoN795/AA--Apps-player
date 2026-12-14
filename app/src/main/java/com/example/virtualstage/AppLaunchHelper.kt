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
    val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)

    return try {
      if (targetDisplayId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(targetDisplayId)
        context.startActivity(launchIntent, options.toBundle())
      } else {
        context.startActivity(launchIntent)
      }
      VirtualStageBus.setActiveApp(packageName, label)
      true
    } catch (_: Exception) {
      try {
        context.startActivity(launchIntent)
        VirtualStageBus.setActiveApp(packageName, label)
        true
      } catch (_: Exception) {
        false
      }
    }
  }
}
