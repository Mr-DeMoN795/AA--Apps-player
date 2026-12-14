package com.example.car

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import com.example.virtualstage.StageCommand
import com.example.virtualstage.VirtualStageBus

class CarAppPickerScreen(carContext: CarContext) : Screen(carContext) {

  override fun onGetTemplate(): Template {
    val apps = VirtualStageBus.installedApps.value
    val listBuilder = ItemList.Builder()

    val displayedApps = apps.take(24)
    if (displayedApps.isEmpty()) {
      listBuilder.setNoItemsMessage("No launchable phone apps found. Open AutoStage on phone.")
    } else {
      displayedApps.forEach { app ->
        val rowBuilder =
          Row.Builder()
            .setTitle(app.label)
            .addText(
              if (app.hasNativeCarSupport) "Android Auto Ready • Tap to run in stage"
              else "Phone App • Virtualized for Car Stage"
            )
            .setOnClickListener {
              VirtualStageBus.emitCommand(StageCommand.LaunchPhoneApp(app.packageName, app.label))
              screenManager.pop()
            }

        app.icon?.let { drawable ->
          val bitmap = drawableToBitmap(drawable, 72, 72)
          rowBuilder.setImage(
            CarIcon.Builder(IconCompat.createWithBitmap(bitmap)).build(),
            Row.IMAGE_TYPE_ICON,
          )
        }
        listBuilder.addItem(rowBuilder.build())
      }
    }

    return ListTemplate.Builder()
      .setTitle("Phone Apps (${apps.size})")
      .setHeaderAction(Action.BACK)
      .setSingleList(listBuilder.build())
      .build()
  }

  private fun drawableToBitmap(drawable: Drawable, width: Int, height: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
  }
}
