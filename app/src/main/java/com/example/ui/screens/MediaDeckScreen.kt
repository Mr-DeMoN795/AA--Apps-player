package com.example.ui.screens

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.ui.PlayerView
import com.example.data.BluetoothRouteState
import com.example.data.MediaQueueEntry
import com.example.ui.MediaPlayerUiState
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitCard
import com.example.ui.theme.CockpitElevated
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.SignalAmber
import java.util.Locale

@OptIn(UnstableApi::class)
@Composable
fun MediaDeckScreen(
  mediaUiState: MediaPlayerUiState,
  mediaController: MediaController?,
  bluetoothState: BluetoothRouteState,
  onPickVideo: () -> Unit,
  onPickAudio: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onSkipNext: () -> Unit,
  onSkipPrevious: () -> Unit,
  onPlayQueueItem: (MediaQueueEntry) -> Unit,
  onSetBluetoothVolume: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 700.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Column {
          Text(
            text = "Bluetooth Media Deck",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "Stream video to the car stage & audio cleanly over Bluetooth A2DP",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Video / Visualizer Stage Card
      item {
        Card(
          modifier = Modifier.fillMaxWidth().border(1.dp, CockpitBorder, RoundedCornerShape(20.dp)),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = CockpitCard),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .aspectRatio(16f / 9f)
                  .clip(RoundedCornerShape(14.dp))
                  .background(
                    Brush.linearGradient(listOf(CockpitVoid, CockpitElevated, CockpitVoid))
                  ),
              contentAlignment = Alignment.Center,
            ) {
              if (mediaUiState.isVideo && mediaController != null) {
                AndroidView(
                  factory = { ctx ->
                    PlayerView(ctx).apply {
                      useController = false
                      player = mediaController
                    }
                  },
                  update = { view ->
                    if (view.player !== mediaController) {
                      view.player = mediaController
                    }
                  },
                  modifier = Modifier.fillMaxSize(),
                )
              } else {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(20.dp),
                ) {
                  Box(
                    modifier =
                      Modifier.size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector =
                        if (mediaUiState.isVideo) Icons.Rounded.Movie else Icons.Rounded.Audiotrack,
                      contentDescription = "Media stage preview",
                      tint = ElectricCyan,
                      modifier = Modifier.size(34.dp),
                    )
                  }
                  Spacer(modifier = Modifier.height(12.dp))
                  Text(
                    text = mediaUiState.currentTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = mediaUiState.currentSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }

            // Seek Slider
            val duration = mediaUiState.durationMs.coerceAtLeast(1L)
            val position = mediaUiState.positionMs.coerceIn(0L, duration)
            Column {
              Slider(
                value = position.toFloat(),
                onValueChange = { onSeekTo(it.toLong()) },
                valueRange = 0f..duration.toFloat(),
                modifier = Modifier.fillMaxWidth().testTag("media_seek_slider"),
                colors =
                  SliderDefaults.colors(
                    thumbColor = ElectricCyan,
                    activeTrackColor = ElectricCyan,
                    inactiveTrackColor = CockpitElevated,
                  ),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(formatDuration(position), style = MonoTelemetryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatDuration(mediaUiState.durationMs), style = MonoTelemetryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }

            // Transport Buttons
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = onSkipPrevious,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("media_prev_button"),
              ) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous track", modifier = Modifier.size(32.dp))
              }
              Spacer(modifier = Modifier.width(16.dp))
              FilledIconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.size(60.dp).testTag("media_play_pause_button"),
                colors =
                  IconButtonDefaults.filledIconButtonColors(
                    containerColor = ElectricCyan,
                    contentColor = CockpitVoid,
                  ),
              ) {
                Icon(
                  imageVector =
                    if (mediaUiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription = if (mediaUiState.isPlaying) "Pause" else "Play",
                  modifier = Modifier.size(34.dp),
                )
              }
              Spacer(modifier = Modifier.width(16.dp))
              IconButton(
                onClick = onSkipNext,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("media_next_button"),
              ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next track", modifier = Modifier.size(32.dp))
              }
            }

            // Pick Media Buttons (Zero-permission Photo Picker & SAF)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = onPickVideo,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pick_video_button"),
                shape = RoundedCornerShape(12.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = ElectricCyan,
                  ),
              ) {
                Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Load Video")
              }
              FilledTonalButton(
                onClick = onPickAudio,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pick_audio_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Icon(Icons.Rounded.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Load Audio")
              }
            }
          }
        }
      }

      // Bluetooth Audio Route & Volume Card
      item {
        Card(
          modifier = Modifier.fillMaxWidth().border(1.dp, CockpitBorder, RoundedCornerShape(18.dp)),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = CockpitCard),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Rounded.BluetoothAudio,
                  contentDescription = null,
                  tint = SignalAmber,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text(
                    text = bluetoothState.connectedDeviceName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "${bluetoothState.transportLabel} • ${bluetoothState.sampleRateHz / 1000} kHz ${bluetoothState.channelCount}ch",
                    style = MonoTelemetryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.VolumeUp,
                contentDescription = "Media volume",
                tint = ElectricCyan,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Slider(
                value = bluetoothState.currentVolume.toFloat(),
                onValueChange = { onSetBluetoothVolume(it.toInt()) },
                valueRange = 0f..bluetoothState.maxVolume.toFloat().coerceAtLeast(1f),
                modifier = Modifier.weight(1f).testTag("bt_volume_slider"),
                colors =
                  SliderDefaults.colors(
                    thumbColor = SignalAmber,
                    activeTrackColor = SignalAmber,
                    inactiveTrackColor = CockpitElevated,
                  ),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "${bluetoothState.currentVolume}/${bluetoothState.maxVolume}",
                style = MonoTelemetryStyle,
                color = SignalAmber,
              )
            }
          }
        }
      }

      // Recent Staged Media Queue
      if (mediaUiState.queue.isNotEmpty()) {
        item {
          Text(
            text = "Recent Stage Streams",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        items(mediaUiState.queue, key = { it.id }) { entry ->
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onPlayQueueItem(entry) }
                .border(1.dp, CockpitBorder, RoundedCornerShape(14.dp)),
            color = CockpitCard,
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (entry.isVideo) Icons.Rounded.Movie else Icons.Rounded.Audiotrack,
                contentDescription = null,
                tint = ElectricCyan,
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = entry.title,
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = entry.subtitle,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

private fun formatDuration(ms: Long): String {
  if (ms <= 0L) return "00:00"
  val totalSeconds = ms / 1000L
  val minutes = totalSeconds / 60L
  val seconds = totalSeconds % 60L
  return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
