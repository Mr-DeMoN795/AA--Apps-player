package com.example.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.example.data.CarStageMode
import com.example.virtualstage.StageCommand
import com.example.virtualstage.VirtualStageBus
import kotlinx.coroutines.launch

class CarStageScreen(carContext: CarContext) : Screen(carContext) {

  init {
    lifecycleScope.launch {
      VirtualStageBus.displayState.collect { invalidate() }
    }
  }

  override fun onGetTemplate(): Template {
    val state = VirtualStageBus.displayState.value
    val isMirror = state.stageMode == CarStageMode.LIVE_MIRROR

    val mirrorAction =
      Action.Builder()
        .setTitle(if (isMirror) "Desktop" else "Mirror")
        .setBackgroundColor(if (isMirror) CarColor.GREEN else CarColor.PRIMARY)
        .setOnClickListener { VirtualStageBus.emitCommand(StageCommand.ToggleStageMode) }
        .build()

    val appsAction =
      Action.Builder()
        .setTitle("Apps")
        .setOnClickListener { screenManager.push(CarAppPickerScreen(carContext)) }
        .build()

    val mediaAction =
      Action.Builder()
        .setTitle("Media")
        .setOnClickListener { screenManager.push(CarMediaControlScreen(carContext)) }
        .build()

    val actionStrip =
      ActionStrip.Builder()
        .addAction(appsAction)
        .addAction(mediaAction)
        .addAction(mirrorAction)
        .build()

    val backIcon =
      CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_attribution))
        .build()

    val mapActionStrip =
      ActionStrip.Builder()
        .addAction(Action.PAN)
        .addAction(
          Action.Builder()
            .setTitle("Back")
            .setOnClickListener { VirtualStageBus.emitCommand(StageCommand.VirtualBack) }
            .build()
        )
        .addAction(
          Action.Builder()
            .setTitle("Home")
            .setOnClickListener { VirtualStageBus.emitCommand(StageCommand.VirtualHome) }
            .build()
        )
        .addAction(
          Action.Builder()
            .setIcon(backIcon)
            .setOnClickListener { screenManager.push(CarAppPickerScreen(carContext)) }
            .build()
        )
        .build()

    return NavigationTemplate.Builder()
      .setActionStrip(actionStrip)
      .setMapActionStrip(mapActionStrip)
      .build()
  }
}
