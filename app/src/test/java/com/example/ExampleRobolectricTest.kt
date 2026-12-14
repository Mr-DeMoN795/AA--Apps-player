package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.CarStageMode
import com.example.data.DisplayPreset
import com.example.virtualstage.VirtualStageBus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `app name matches AutoStage`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("AutoStage", appName)
  }

  @Test
  fun `android auto services are declared in manifest`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pm = context.packageManager

    val carServices = pm.queryIntentServices(Intent("androidx.car.app.CarAppService"), 0)
    assertTrue(
      "Expected AutoStageCarAppService to be discoverable by Android Auto",
      carServices.any { it.serviceInfo.packageName == context.packageName },
    )

    val mediaServices =
      pm.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0)
    assertTrue(
      "Expected AutoStageMediaService to be discoverable by Android Auto Media Browser",
      mediaServices.any { it.serviceInfo.packageName == context.packageName },
    )
  }

  @Test
  fun `virtual stage bus updates display and mode state`() {
    VirtualStageBus.setDisplayPreset(DisplayPreset.CAR_ULTRAWIDE)
    VirtualStageBus.setStageMode(CarStageMode.MEDIA_THEATER)
    val state = VirtualStageBus.displayState.value
    assertEquals(DisplayPreset.CAR_ULTRAWIDE, state.displayPreset)
    assertEquals(CarStageMode.MEDIA_THEATER, state.stageMode)
  }
}
