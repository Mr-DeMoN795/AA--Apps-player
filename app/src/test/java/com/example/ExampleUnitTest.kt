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
}
