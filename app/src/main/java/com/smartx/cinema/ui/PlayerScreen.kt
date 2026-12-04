package com.smartx.cinema.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CinemaAccent
import com.example.ui.theme.CinemaBgPrimary
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaError
import com.example.ui.theme.CinemaErrorContainer
import com.example.ui.theme.CinemaSuccess
import com.example.ui.theme.CinemaTextSecondary
import com.example.ui.theme.CinemaWarning
import com.example.ui.theme.CinemaWarningContainer
import com.smartx.cinema.player.HostVideoWebView
import com.smartx.cinema.player.HostWebPlayerController
import com.smartx.cinema.synchronization.PlayerStatus
import com.smartx.cinema.synchronization.SyncCoordinator
import com.smartx.cinema.synchronization.VideoPlatform

@Composable
fun PlayerScreen(
  uiState: CinemaUiState,
  playerController: HostWebPlayerController,
  syncCoordinator: SyncCoordinator,
  onPlay: () -> Unit,
  onPause: () -> Unit,
  onSeekTo: (Double) -> Unit,
  onSeekRelative: (Double) -> Unit,
  onVolumeChange: (Int) -> Unit,
  onToggleMute: () -> Unit,
  onSetFullscreen: (Boolean) -> Unit,
  onOpenSources: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val playback = uiState.playbackState
  val video = playback.currentVideo
  val uriHandler = LocalUriHandler.current

  val sharedPlayerContent = remember(playerController, syncCoordinator) {
    movableContentOf { currentVideo: com.smartx.cinema.synchronization.VideoMedia? ->
      HostVideoWebView(
        video = currentVideo,
        controller = playerController,
        syncCoordinator = syncCoordinator,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }

  BackHandler(enabled = uiState.isPlayerFullscreen) {
    onSetFullscreen(false)
  }

  if (uiState.isPlayerFullscreen && video != null) {
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
      sharedPlayerContent(video)

      Row(
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .padding(20.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (video.platform == VideoPlatform.YOUTUBE) {
          IconButton(
            onClick = { onSeekRelative(-10.0) },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Filled.Replay10, contentDescription = "Seek back 10s", tint = Color.White)
          }
          IconButton(
            onClick = { if (playback.isPlaying) onPause() else onPlay() },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = if (playback.isPlaying) "Pause" else "Play",
              tint = Color.White,
            )
          }
          IconButton(
            onClick = { onSeekRelative(10.0) },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Filled.Forward10, contentDescription = "Seek forward 10s", tint = Color.White)
          }
        }
        IconButton(
          onClick = { onSetFullscreen(false) },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("exit_fullscreen_button"),
        ) {
          Icon(Icons.Filled.FullscreenExit, contentDescription = "Exit Full Screen", tint = Color.White)
        }
      }
    }
    return
  }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Cinema Player", style = MaterialTheme.typography.headlineMedium)
        StatusBadge(
          label =
            if (uiState.securityState.activeViewer != null) "Viewer Synced"
            else "Host Preview",
          dotColor =
            if (uiState.securityState.activeViewer != null) CinemaSuccess
            else CinemaTextSecondary,
        )
      }

      if (video == null) {
        CinemaSurfaceCard {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              Icons.Filled.Movie,
              contentDescription = null,
              tint = CinemaAccent,
              modifier = Modifier.size(48.dp),
            )
            Text(text = "No Video Selected", style = MaterialTheme.typography.headlineSmall)
            Text(
              text =
                "Browse YouTube or paste a YouTube or Facebook video URL to begin synchronized screening.",
              style = MaterialTheme.typography.bodyMedium,
              color = CinemaTextSecondary,
            )
            Button(
              onClick = onOpenSources,
              modifier = Modifier.height(50.dp).testTag("player_select_video_button"),
              colors = ButtonDefaults.buttonColors(containerColor = CinemaAccent),
            ) {
              Text("Choose Video Source")
            }
          }
        }
      } else {
        // Video Stage
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .aspectRatio(16f / 9f)
              .clip(RoundedCornerShape(20.dp))
              .background(CinemaBgPrimary)
        ) {
          sharedPlayerContent(video)
        }

        // Error or Compatibility Banner
        playback.errorMessage?.let { err ->
          CinemaSurfaceCard(containerColor = CinemaErrorContainer) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = CinemaError)
                Text(text = err, style = MaterialTheme.typography.bodyMedium, color = CinemaError)
              }
              OutlinedButton(
                onClick = { runCatching { uriHandler.openUri(video.originalUrl) } },
                modifier = Modifier.height(48.dp).testTag("open_external_video_button"),
              ) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = CinemaError)
                Spacer(modifier = Modifier.size(8.dp))
                Text("Open Original Link in Browser", color = CinemaError)
              }
            }
          }
        }

        video.compatibilityWarning?.let { warn ->
          CinemaSurfaceCard(containerColor = CinemaWarningContainer) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.Filled.Warning, contentDescription = null, tint = CinemaWarning)
              Text(text = warn, style = MaterialTheme.typography.bodyMedium, color = CinemaWarning)
            }
          }
        }

        // Host Playback Controls Card
        CinemaSurfaceCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = "${video.platform.name} • ${playback.status.name}",
                style = MaterialTheme.typography.bodyMedium,
                color = CinemaTextSecondary,
              )
            }

            IconButton(
              onClick = { onSetFullscreen(true) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("enter_fullscreen_button"),
            ) {
              Icon(Icons.Filled.Fullscreen, contentDescription = "Full Screen")
            }
          }

          if (video.platform == VideoPlatform.YOUTUBE) {
            Spacer(modifier = Modifier.height(12.dp))

            var isScrubbing by remember { mutableStateOf(false) }
            var scrubPos by remember { mutableFloatStateOf(0f) }
            val duration = playback.durationSec.toFloat().coerceAtLeast(1f)
            val sliderValue =
              if (isScrubbing) scrubPos
              else playback.positionSec.toFloat().coerceIn(0f, duration)

            Slider(
              value = sliderValue,
              onValueChange = {
                isScrubbing = true
                scrubPos = it
              },
              onValueChangeFinished = {
                isScrubbing = false
                onSeekTo(scrubPos.toDouble())
              },
              valueRange = 0f..duration,
              colors =
                SliderDefaults.colors(
                  thumbColor = CinemaAccent,
                  activeTrackColor = CinemaAccent,
                  inactiveTrackColor = CinemaCard,
                ),
              modifier = Modifier.fillMaxWidth().testTag("playback_seek_slider"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = formatDurationSeconds(sliderValue.toDouble()),
                style = MaterialTheme.typography.labelSmall,
                color = CinemaTextSecondary,
              )
              Text(
                text = formatDurationSeconds(playback.durationSec),
                style = MaterialTheme.typography.labelSmall,
                color = CinemaTextSecondary,
              )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = { onSeekRelative(-10.0) },
                modifier = Modifier.size(56.dp).testTag("seek_backward_button"),
              ) {
                Icon(
                  Icons.Filled.Replay10,
                  contentDescription = "Seek backward 10 seconds",
                  modifier = Modifier.size(30.dp),
                )
              }

              Spacer(modifier = Modifier.size(16.dp))

              FilledIconButton(
                onClick = { if (playback.isPlaying) onPause() else onPlay() },
                modifier =
                  Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .testTag("play_pause_button"),
                colors =
                  IconButtonDefaults.filledIconButtonColors(
                    containerColor = CinemaAccent,
                    contentColor = Color.White,
                  ),
              ) {
                Icon(
                  if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                  contentDescription = if (playback.isPlaying) "Pause" else "Play",
                  modifier = Modifier.size(34.dp),
                )
              }

              Spacer(modifier = Modifier.size(16.dp))

              IconButton(
                onClick = { onSeekRelative(10.0) },
                modifier = Modifier.size(56.dp).testTag("seek_forward_button"),
              ) {
                Icon(
                  Icons.Filled.Forward10,
                  contentDescription = "Seek forward 10 seconds",
                  modifier = Modifier.size(30.dp),
                )
              }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Volume Control Row
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              IconButton(
                onClick = onToggleMute,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("volume_mute_button"),
              ) {
                Icon(
                  if (playback.isMuted || playback.volume == 0) Icons.AutoMirrored.Filled.VolumeOff
                  else Icons.AutoMirrored.Filled.VolumeUp,
                  contentDescription = if (playback.isMuted) "Unmute" else "Mute",
                  tint = CinemaTextSecondary,
                )
              }
              Slider(
                value = if (playback.isMuted) 0f else playback.volume.toFloat(),
                onValueChange = { onVolumeChange(it.toInt()) },
                valueRange = 0f..100f,
                colors =
                  SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.onSurface,
                    activeTrackColor = CinemaAccent,
                    inactiveTrackColor = CinemaCard,
                  ),
                modifier = Modifier.weight(1f).testTag("volume_slider"),
              )
              Text(
                text = if (playback.isMuted) "Muted" else "${playback.volume}%",
                style = MaterialTheme.typography.labelSmall,
                color = CinemaTextSecondary,
              )
            }
          }
        }
      }
    }
  }
}
