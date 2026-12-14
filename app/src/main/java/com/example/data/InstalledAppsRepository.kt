package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsRepository(private val context: Context) {

  suspend fun loadLaunchableApps(pinnedPackages: Set<String>): List<PhoneAppInfo> =
    withContext(Dispatchers.IO) {
      val pm = context.packageManager
      val launcherIntent =
        Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }

      val resolvedApps: List<ResolveInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
          @Suppress("DEPRECATION") pm.queryIntentActivities(launcherIntent, 0)
        }

      val carCapablePackages = findNativeCarPackages(pm)
      val ownPackage = context.packageName

      resolvedApps
        .asSequence()
        .filter { it.activityInfo.packageName != ownPackage }
        .distinctBy { it.activityInfo.packageName }
        .map { info ->
          val pkg = info.activityInfo.packageName
          val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
          val icon =
            try {
              info.loadIcon(pm)
            } catch (_: Exception) {
              null
            }
          PhoneAppInfo(
            packageName = pkg,
            activityName = info.activityInfo.name,
            label = label,
            icon = icon,
            hasNativeCarSupport = pkg in carCapablePackages,
            isPinned = pkg in pinnedPackages,
          )
        }
        .sortedWith(compareByDescending<PhoneAppInfo> { it.isPinned }.thenBy { it.label.lowercase() })
        .toList()
    }

  private fun findNativeCarPackages(pm: PackageManager): Set<String> {
    val carPackages = mutableSetOf<String>()
    val serviceIntents =
      listOf(
        Intent("androidx.car.app.CarAppService"),
        Intent("android.media.browse.MediaBrowserService"),
        Intent("androidx.media3.session.MediaLibraryService"),
      )
    serviceIntents.forEach { intent ->
      val services =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
          @Suppress("DEPRECATION") pm.queryIntentServices(intent, 0)
        }
      services.forEach { carPackages.add(it.serviceInfo.packageName) }
    }
    return carPackages
  }
}
