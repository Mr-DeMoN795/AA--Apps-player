package com.example.car

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import com.example.MainActivity
import com.example.data.CarStageMode
import com.example.data.InstalledAppsRepository
import com.example.data.StagePreferencesRepository
import com.example.virtualstage.AppLaunchHelper
import com.example.virtualstage.StageCommand
import com.example.virtualstage.VirtualStageBus
import com.example.virtualstage.VirtualTouchAccessibilityService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AutoStageCarAppService : CarAppService() {

  override fun createHostValidator(): HostValidator {
    return if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
      HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    } else {
      HostValidator.Builder(applicationContext)
        .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
        .build()
    }
  }

  override fun onCreateSession(sessionInfo: SessionInfo): Session {
    return AutoStageSession()
  }
}

class AutoStageSession : Session(), SavedStateRegistryOwner {

  private val savedStateController = SavedStateRegistryController.create(this)
  private var surfaceController: CarSurfaceController? = null
  private var isInitialized = false

  override val savedStateRegistry: SavedStateRegistry
    get() = savedStateController.savedStateRegistry

  init {
    savedStateController.performAttach()
    savedStateController.performRestore(Bundle())
  }

  override fun onCreateScreen(intent: Intent): Screen {
    VirtualStageBus.updateCarConnection(true, "Connected to Android Auto")

    if (!isInitialized) {
      isInitialized = true
      val controller = CarSurfaceController(this)
      surfaceController = controller
      carContext.getCarService(AppManager::class.java).setSurfaceCallback(controller)

      lifecycle.addObserver(
        object : DefaultLifecycleObserver {
          override fun onDestroy(owner: LifecycleOwner) {
            VirtualStageBus.updateCarConnection(false, "Standby (Connect USB or Wireless AA)")
            VirtualStageBus.updateCarSurface(null, 0, 0, 0)
            controller.releaseAll()
          }
        }
      )

      lifecycleScope.launch {
        try {
          val prefs = StagePreferencesRepository(carContext).preferencesFlow.first()
          VirtualStageBus.setForceLandscapeWhileMirroring(prefs.forceLandscapeWhileMirroring)
          val apps = InstalledAppsRepository(carContext).loadLaunchableApps(prefs.pinnedPackages)
          VirtualStageBus.updateInstalledApps(apps)
        } catch (_: Exception) {}
      }

      lifecycleScope.launch {
        VirtualStageBus.commands.collect { command ->
          when (command) {
            is StageCommand.ToggleStageMode -> {
              val current = VirtualStageBus.displayState.value
              val next =
                if (current.stageMode == CarStageMode.LIVE_MIRROR) {
                  CarStageMode.VIRTUAL_DESKTOP
                } else if (current.isProjectionRunning) {
                  CarStageMode.LIVE_MIRROR
                } else {
                  CarToast.makeText(
                    carContext,
                    "Tap Start Virtual Stage on phone first",
                    CarToast.LENGTH_SHORT,
                  ).show()
                  CarStageMode.VIRTUAL_DESKTOP
                }
              VirtualStageBus.setStageMode(next)
              surfaceController?.syncStageMode(next)
            }
            is StageCommand.SetStageMode -> {
              VirtualStageBus.setStageMode(command.mode)
              surfaceController?.syncStageMode(command.mode)
            }
            is StageCommand.LaunchPhoneApp -> {
              val isRunning = VirtualStageBus.displayState.value.isProjectionRunning
              if (!isRunning) {
                CarToast.makeText(
                  carContext,
                  "Approve screen mirror on phone to view ${command.label} in car",
                  CarToast.LENGTH_LONG,
                ).show()
                val promptIntent =
                  Intent(carContext, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(MainActivity.EXTRA_PROMPT_PROJECTION, true)
                    putExtra(MainActivity.EXTRA_LAUNCH_PACKAGE, command.packageName)
                    putExtra(MainActivity.EXTRA_LAUNCH_LABEL, command.label)
                  }
                val launcherCtx = VirtualTouchAccessibilityService.instance ?: carContext
                try {
                  launcherCtx.startActivity(promptIntent)
                } catch (_: Exception) {}
              } else {
                val launched =
                  AppLaunchHelper.launchAppForVirtualStage(
                    carContext,
                    command.packageName,
                    command.label,
                  )
                if (!launched) {
                  CarToast.makeText(
                    carContext,
                    "Enable AutoStage Virtual Touch in phone Accessibility Settings",
                    CarToast.LENGTH_LONG,
                  ).show()
                }
                VirtualStageBus.setStageMode(CarStageMode.LIVE_MIRROR)
                surfaceController?.syncStageMode(CarStageMode.LIVE_MIRROR)
              }
            }
            is StageCommand.VirtualBack -> {
              VirtualTouchAccessibilityService.instance?.dispatchBack()
            }
            is StageCommand.VirtualHome -> {
              VirtualTouchAccessibilityService.instance?.dispatchHome()
            }
            is StageCommand.VirtualRecents -> {
              VirtualTouchAccessibilityService.instance?.dispatchRecents()
            }
            else -> Unit
          }
        }
      }
    }

    return CarStageScreen(carContext)
  }
}
