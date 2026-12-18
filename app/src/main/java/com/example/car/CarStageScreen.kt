package com.example.car

import android.graphics.Bitmap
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class CarStageScreen(carContext: CarContext) : Screen(carContext) {

  private val transparentActionIcon: CarIcon by lazy {
    val bmp = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build()
  }

  init {
    lifecycleScope.launch {
      VirtualStageBus.displayState
        .map { it.stageMode to it.isProjectionRunning }
        .distinctUntilChanged()
        .drop(1)
        .collect { invalidate() }
    }
  }

  override fun onGetTemplate(): Template {
    val state = VirtualStageBus.displayState.value
    val isMirror = state.stageMode == CarStageMode.LIVE_MIRROR && state.isProjectionRunning

    val mapActionStrip = ActionStrip.Builder().addAction(Action.PAN).build()

    if (isMirror) {
      // NavigationTemplate requires a non-empty ActionStrip; use a 1x1 transparent icon
      // so no custom menu button blocks the mirrored view while SurfaceCallback stays active.
      val hiddenActionStrip =
        ActionStrip.Builder()
          .addAction(
            Action.Builder()
              .setIcon(transparentActionIcon)
              .setOnClickListener { }
              .build()
          )
          .build()

      return NavigationTemplate.Builder()
        .setActionStrip(hiddenActionStrip)
        .setMapActionStrip(mapActionStrip)
        .build()
    }

    val mediaIcon =
      CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_media)).build()

    val desktopActionStrip =
      ActionStrip.Builder()
        .addAction(
          Action.Builder()
            .setIcon(mediaIcon)
            .setOnClickListener { screenManager.push(CarMediaControlScreen(carContext)) }
            .build()
        )
        .addAction(
          Action.Builder()
            .setTitle("Mirror")
            .setFlags(Action.FLAG_PRIMARY)
            .setBackgroundColor(CarColor.PRIMARY)
            .setOnClickListener { VirtualStageBus.emitCommand(StageCommand.ToggleStageMode) }
            .build()
        )
        .build()

    return NavigationTemplate.Builder()
      .setActionStrip(desktopActionStrip)
      .setMapActionStrip(mapActionStrip)
      .build()
  }
}
