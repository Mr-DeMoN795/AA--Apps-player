package com.example.car

import android.content.ComponentName
import android.os.Bundle
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.media.AutoStageMediaService
import com.example.virtualstage.VirtualStageBus
import com.google.common.util.concurrent.ListenableFuture

class CarMediaControlScreen(carContext: CarContext) : Screen(carContext) {

  private var controllerFuture: ListenableFuture<MediaController>? = null
  private var mediaController: MediaController? = null

  init {
    lifecycle.addObserver(
      object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
          val token = SessionToken(carContext, ComponentName(carContext, AutoStageMediaService::class.java))
          val future = MediaController.Builder(carContext, token).buildAsync()
          controllerFuture = future
          future.addListener(
            {
              try {
                val controller = future.get()
                mediaController = controller
                controller.addListener(
                  object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                      invalidate()
                    }

                    override fun onMediaMetadataChanged(
                      mediaMetadata: androidx.media3.common.MediaMetadata
                    ) {
                      invalidate()
                    }
                  }
                )
                invalidate()
              } catch (_: Exception) {}
            },
            ContextCompat.getMainExecutor(carContext),
          )
        }

        override fun onStop(owner: LifecycleOwner) {
          controllerFuture?.let { MediaController.releaseFuture(it) }
          controllerFuture = null
          mediaController = null
        }
      }
    )
  }

  override fun onGetTemplate(): Template {
    val btState = VirtualStageBus.bluetoothState.value
    val controller = mediaController
    val isPlaying = controller?.isPlaying == true
    val title =
      controller?.mediaMetadata?.title?.toString()?.takeIf { it.isNotBlank() }
        ?: "Bluetooth Media Bridge"
    val artist =
      controller?.mediaMetadata?.artist?.toString()?.takeIf { it.isNotBlank() }
        ?: "${btState.connectedDeviceName} (${btState.transportLabel})"

    val paneBuilder =
      Pane.Builder()
        .addRow(
          Row.Builder()
            .setTitle(title)
            .addText(artist)
            .build()
        )
        .addRow(
          Row.Builder()
            .setTitle("Audio Route & Stream")
            .addText(
              "${btState.sampleRateHz / 1000} kHz • ${btState.channelCount}ch • Vol ${btState.currentVolume}/${btState.maxVolume}"
            )
            .build()
        )
        .addAction(
          Action.Builder()
            .setTitle(if (isPlaying) "Pause" else "Play")
            .setFlags(Action.FLAG_PRIMARY)
            .setBackgroundColor(CarColor.PRIMARY)
            .setOnClickListener {
              controller?.let {
                if (it.isPlaying) it.pause() else it.play()
                invalidate()
              }
            }
            .build()
        )
        .addAction(
          Action.Builder()
            .setTitle("Next")
            .setOnClickListener {
              controller?.seekToNext()
              invalidate()
            }
            .build()
        )

    return PaneTemplate.Builder(paneBuilder.build())
      .setTitle("AutoStage Media Deck")
      .setHeaderAction(Action.BACK)
      .build()
  }
}
