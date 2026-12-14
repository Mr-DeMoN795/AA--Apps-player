package com.example.car

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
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

  override val savedStateRegistry: SavedStateRegistry
    get() = savedStateController.savedStateRegistry

  override fun onCreateScreen(intent: Intent): Screen {
    savedStateController.performAttach()
    savedStateController.performRestore(Bundle())

    VirtualStageBus.updateCarConnection(true, "Connected to Android Auto")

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
      val prefs = StagePreferencesRepository(carContext).preferencesFlow.first()
      val apps = InstalledAppsRepository(carContext).loadLaunchableApps(prefs.pinnedPackages)
      VirtualStageBus.updateInstalledApps(apps)
    }

    lifecycleScope.launch {
      VirtualStageBus.commands.collect { command ->
        when (command) {
          is StageCommand.ToggleStageMode -> {
            val next =
              if (VirtualStageBus.displayState.value.stageMode == CarStageMode.LIVE_MIRROR) {
                CarStageMode.VIRTUAL_DESKTOP
              } else {
                CarStageMode.LIVE_MIRROR
              }
            VirtualStageBus.setStageMode(next)
            surfaceController?.syncStageMode(next)
          }
          is StageCommand.SetStageMode -> {
            VirtualStageBus.setStageMode(command.mode)
            surfaceController?.syncStageMode(command.mode)
          }
          is StageCommand.LaunchPhoneApp -> {
            AppLaunchHelper.launchAppForVirtualStage(
              carContext,
              command.packageName,
              command.label,
            )
            VirtualStageBus.setStageMode(CarStageMode.LIVE_MIRROR)
            surfaceController?.syncStageMode(CarStageMode.LIVE_MIRROR)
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

    return CarStageScreen(carContext)
  }
}
