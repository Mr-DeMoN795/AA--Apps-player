package com.example.media

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.virtualstage.StageCommand
import com.example.virtualstage.VirtualStageBus
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

@OptIn(UnstableApi::class)
class AutoStageMediaService : MediaLibraryService() {

  private var mediaLibrarySession: MediaLibrarySession? = null
  private lateinit var player: ExoPlayer

  private val libraryCallback =
    object : MediaLibrarySession.Callback {
      override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
      ): MediaSession.ConnectionResult {
        val sessionCommands =
          MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
            .add(SessionCommand(CMD_TOGGLE_STAGE_MODE, Bundle.EMPTY))
            .add(SessionCommand(CMD_VIRTUAL_BACK, Bundle.EMPTY))
            .add(SessionCommand(CMD_VIRTUAL_HOME, Bundle.EMPTY))
            .build()
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
          .setAvailableSessionCommands(sessionCommands)
          .build()
      }

      override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
      ): ListenableFuture<SessionResult> {
        when (customCommand.customAction) {
          CMD_TOGGLE_STAGE_MODE -> VirtualStageBus.emitCommand(StageCommand.ToggleStageMode)
          CMD_VIRTUAL_BACK -> VirtualStageBus.emitCommand(StageCommand.VirtualBack)
          CMD_VIRTUAL_HOME -> VirtualStageBus.emitCommand(StageCommand.VirtualHome)
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
      }

      override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
      ): ListenableFuture<LibraryResult<MediaItem>> {
        val rootItem =
          MediaItem.Builder()
            .setMediaId(ROOT_ID)
            .setMediaMetadata(
              MediaMetadata.Builder()
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setTitle("AutoStage Media Bridge")
                .build()
            )
            .build()
        return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
      }

      override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
      ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
        if (parentId != ROOT_ID) {
          return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.of(), params))
        }
        val items = mutableListOf<MediaItem>()
        for (i in 0 until player.mediaItemCount) {
          val item = player.getMediaItemAt(i)
          val id = item.mediaId.ifBlank { "stage_item_$i" }
          val title = item.mediaMetadata.title ?: "Virtual Stage Stream #${i + 1}"
          items.add(
            item
              .buildUpon()
              .setMediaId(id)
              .setMediaMetadata(
                item.mediaMetadata
                  .buildUpon()
                  .setTitle(title)
                  .setIsBrowsable(false)
                  .setIsPlayable(true)
                  .build()
              )
              .build()
          )
        }
        if (items.isEmpty()) {
          items.add(
            MediaItem.Builder()
              .setMediaId(PLACEHOLDER_BRIDGE_ID)
              .setMediaMetadata(
                MediaMetadata.Builder()
                  .setTitle("Bluetooth Audio Bridge Ready")
                  .setArtist("Pick media or mirror any phone app")
                  .setIsBrowsable(false)
                  .setIsPlayable(true)
                  .build()
              )
              .build()
          )
        }
        return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
      }
    }

  override fun onCreate() {
    super.onCreate()
    val audioAttributes =
      AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    player =
      ExoPlayer.Builder(this)
        .setAudioAttributes(audioAttributes, true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    val sessionActivity =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    mediaLibrarySession =
      MediaLibrarySession.Builder(this, player, libraryCallback)
        .setSessionActivity(sessionActivity)
        .build()
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
    mediaLibrarySession

  override fun onDestroy() {
    mediaLibrarySession?.run {
      player.release()
      release()
      mediaLibrarySession = null
    }
    super.onDestroy()
  }

  companion object {
    const val ROOT_ID = "autostage_root"
    const val PLACEHOLDER_BRIDGE_ID = "autostage_bt_bridge"
    const val CMD_TOGGLE_STAGE_MODE = "com.example.media.TOGGLE_STAGE_MODE"
    const val CMD_VIRTUAL_BACK = "com.example.media.VIRTUAL_BACK"
    const val CMD_VIRTUAL_HOME = "com.example.media.VIRTUAL_HOME"
  }
}
