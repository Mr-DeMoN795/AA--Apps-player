package com.example

import com.example.data.CarStageMode
import com.example.data.DisplayPreset
import com.example.virtualstage.VirtualStageBus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun virtualStageBus_updatesPresetAndMode() {
    VirtualStageBus.setDisplayPreset(DisplayPreset.CAR_ULTRAWIDE)
    VirtualStageBus.setStageMode(CarStageMode.MEDIA_THEATER)
    val state = VirtualStageBus.displayState.value
    assertEquals(DisplayPreset.CAR_ULTRAWIDE, state.displayPreset)
    assertEquals(CarStageMode.MEDIA_THEATER, state.stageMode)
  }

  @Test
  fun virtualStageBus_updatesCarSurfaceDimensions() {
    VirtualStageBus.updateCarSurface(null, 1680, 720, 220)
    val state = VirtualStageBus.displayState.value
    assertEquals(1680, state.carSurfaceWidth)
    assertEquals(720, state.carSurfaceHeight)
    assertEquals(220, state.carSurfaceDpi)
    assertTrue(!state.isCarSurfaceReady)
  }

  @Test
  fun displayPreset_resolveTargetSize_scalesUpLowResCarViewport() {
    val (hdW, hdH, hdDpi) = DisplayPreset.CAR_WIDESCREEN.resolveTargetSize(800, 350, 160)
    val (autoW, autoH, autoDpi) = DisplayPreset.AUTO_ADAPTIVE.resolveTargetSize(800, 350, 160)
    val (crispW, crispH, crispDpi) = DisplayPreset.CRISP_HD.resolveTargetSize(800, 350, 160)

    assertTrue(hdW > 800 && hdH >= 720)
    assertTrue(autoH > hdH && autoDpi >= 240)
    assertTrue(crispW >= autoW && crispDpi >= 320)
    assertEquals(0, crispW % 2)
    assertEquals(0, crispH % 2)
  }

  @Test
  fun virtualStageBus_togglesForceLandscapeWhileMirroring() {
    var notified = false
    VirtualStageBus.onOrientationSyncNeeded = { notified = true }
    VirtualStageBus.setForceLandscapeWhileMirroring(false)
    assertTrue(!VirtualStageBus.displayState.value.forceLandscapeWhileMirroring)
    assertTrue(notified)

    notified = false
    VirtualStageBus.setForceLandscapeWhileMirroring(true)
    assertTrue(VirtualStageBus.displayState.value.forceLandscapeWhileMirroring)
    assertTrue(notified)
    VirtualStageBus.onOrientationSyncNeeded = null
  }
}
