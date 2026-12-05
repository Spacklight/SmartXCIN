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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CinemaAccent
import com.example.ui.theme.CinemaAccentContainer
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
import com.smartx.cinema.synchronization.FacebookPlaybackStage
import com.smartx.cinema.synchronization.HostPlaybackState
import com.smartx.cinema.synchronization.SyncCoordinator
import com.smartx.cinema.synchronization.VideoMedia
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
  onRetryFacebook: () -> Unit,
  onSwitchDirectFacebook: () -> Unit,
  onOpenSources: () -> Unit,
  onStartLiveStream: () -> Unit = {},
  onStopLiveStream: () -> Unit = {},
  onReconnectLiveStream: () -> Unit = {},
  onOpenStage: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val playback = uiState.playbackState
  val video = playback.currentVideo
  val streamState = uiState.liveStreamState
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current

  val sharedPlayerContent =
    remember(playerController, syncCoordinator) {
      movableContentOf {
        currentVideo: VideoMedia?,
        stage: FacebookPlaybackStage,
        attempt: Int ->
        HostVideoWebView(
          video = currentVideo,
          facebookStage = stage,
          playbackAttempt = attempt,
          controller = playerController,
          syncCoordinator = syncCoordinator,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

  BackHandler(enabled = uiState.isPlayerFullscreen) {
    onSetFullscreen(false)
  }

  val hasRemoteControls =
    video != null &&
      (video.platform == VideoPlatform.YOUTUBE ||
        (video.platform == VideoPlatform.FACEBOOK &&
          playback.facebookStage == FacebookPlaybackStage.OFFICIAL_EMBED &&
          playback.facebookApiConnected))

  if (uiState.isPlayerFullscreen && video != null) {
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
      sharedPlayerContent(video, playback.facebookStage, playback.playbackAttempt)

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
        if (hasRemoteControls) {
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
        // Video Stage (yields to CinemaStageActivity while isolated fullscreen capture is active)
        if (uiState.isStageActivityVisible) {
          CinemaSurfaceCard {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Streaming in Isolated Fullscreen Stage",
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text = "Playback is isolated in Cinema Stage so only the video is captured.",
                style = MaterialTheme.typography.bodyMedium,
                color = CinemaTextSecondary,
              )
            }
          }
        } else if (
          !(video.platform == VideoPlatform.FACEBOOK &&
            playback.facebookStage == FacebookPlaybackStage.EXTERNAL_FALLBACK)
        ) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .aspectRatio(
                  if (
                    video.platform == VideoPlatform.FACEBOOK &&
                      playback.facebookStage == FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW
                  ) {
                    4f / 3f
                  } else {
                    16f / 9f
                  }
                )
                .clip(RoundedCornerShape(20.dp))
                .background(CinemaBgPrimary)
          ) {
            sharedPlayerContent(video, playback.facebookStage, playback.playbackAttempt)
          }
        }

        LiveStreamControlCard(
          streamState = streamState,
          viewerAuthenticated = uiState.securityState.activeViewer != null,
          hasVideoLoaded = true,
          onStartLiveStream = onStartLiveStream,
          onStopLiveStream = onStopLiveStream,
          onReconnectLiveStream = onReconnectLiveStream,
          onOpenStage = onOpenStage,
        )

        // Level 3 External Browser Fallback Card (Facebook)
        if (
          video.platform == VideoPlatform.FACEBOOK &&
            playback.facebookStage == FacebookPlaybackStage.EXTERNAL_FALLBACK
        ) {
          FacebookExternalFallbackCard(
            video = video,
            errorReason = playback.errorMessage,
            onOpenChrome = { ExternalBrowserLauncher.openInChrome(context, video.originalUrl) },
            onOpenOtherBrowser = {
              ExternalBrowserLauncher.openInAnotherBrowser(context, video.originalUrl)
            },
            onRetry = onRetryFacebook,
          )
        } else {
          // Live status notice (loading, auth needed, official API ready, etc.)
          playback.statusNotice?.let { notice ->
            CinemaSurfaceCard(containerColor = CinemaAccentContainer) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  Icons.Filled.Info,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                  text = notice,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }
            }
          }

          // YouTube / Generic Error Banner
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
        }

        video.compatibilityWarning?.let { warn ->
          if (playback.facebookStage != FacebookPlaybackStage.EXTERNAL_FALLBACK) {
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
              val modeLabel =
                when {
                  video.platform == VideoPlatform.YOUTUBE -> "YOUTUBE • ${playback.status.name}"
                  playback.facebookStage == FacebookPlaybackStage.OFFICIAL_EMBED ->
                    "FACEBOOK (OFFICIAL EMBED) • ${playback.status.name}"
                  playback.facebookStage == FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW ->
                    "FACEBOOK (DIRECT WEBVIEW) • ${playback.status.name}"
                  else -> "FACEBOOK (BROWSER FALLBACK)"
                }
              Text(
                text = modeLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = CinemaTextSecondary,
              )
            }

            if (playback.facebookStage != FacebookPlaybackStage.EXTERNAL_FALLBACK) {
              IconButton(
                onClick = { onSetFullscreen(true) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("enter_fullscreen_button"),
              ) {
                Icon(Icons.Filled.Fullscreen, contentDescription = "Full Screen")
              }
            }
          }

          if (hasRemoteControls) {
            HostTransportControls(
              playback = playback,
              onPlay = onPlay,
              onPause = onPause,
              onSeekTo = onSeekTo,
              onSeekRelative = onSeekRelative,
              onVolumeChange = onVolumeChange,
              onToggleMute = onToggleMute,
            )
          } else if (
            video.platform == VideoPlatform.FACEBOOK &&
              playback.facebookStage != FacebookPlaybackStage.EXTERNAL_FALLBACK
          ) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (playback.facebookStage == FacebookPlaybackStage.OFFICIAL_EMBED) {
                OutlinedButton(
                  onClick = onSwitchDirectFacebook,
                  modifier = Modifier.weight(1f).height(48.dp).testTag("switch_direct_facebook_button"),
                ) {
                  Text("Use Direct Page View", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              } else {
                OutlinedButton(
                  onClick = onRetryFacebook,
                  modifier = Modifier.weight(1f).height(48.dp).testTag("retry_facebook_embed_button"),
                ) {
                  Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.size(6.dp))
                  Text("Retry Inside App", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              OutlinedButton(
                onClick = { ExternalBrowserLauncher.openInChrome(context, video.originalUrl) },
                modifier = Modifier.weight(1f).height(48.dp).testTag("quick_open_chrome_button"),
              ) {
                Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Open in Browser", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FacebookExternalFallbackCard(
  video: VideoMedia,
  errorReason: String?,
  onOpenChrome: () -> Unit,
  onOpenOtherBrowser: () -> Unit,
  onRetry: () -> Unit,
) {
  CinemaSurfaceCard(containerColor = CinemaErrorContainer) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = CinemaError)
        Text(
          text = "Facebook could not play this video inside SmartX Cinema. Would you like to open it in your browser?",
          style = MaterialTheme.typography.titleMedium,
          color = CinemaError,
        )
      }

      if (!errorReason.isNullOrBlank()) {
        Text(
          text = "Details: $errorReason",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onErrorContainer,
        )
      }

      Text(
        text =
          "External playback opens outside SmartX Cinema and does not support SmartX Cinema's synchronized playback controls.",
        style = MaterialTheme.typography.bodyMedium,
        color = CinemaWarning,
      )

      Text(
        text = video.originalUrl,
        style = MaterialTheme.typography.labelSmall,
        color = CinemaTextSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      Button(
        onClick = onOpenChrome,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("fallback_open_chrome_button"),
        colors = ButtonDefaults.buttonColors(containerColor = CinemaAccent),
      ) {
        Icon(Icons.Filled.OpenInBrowser, contentDescription = null)
        Spacer(modifier = Modifier.size(8.dp))
        Text("Open in Chrome")
      }

      OutlinedButton(
        onClick = onOpenOtherBrowser,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fallback_open_other_browser_button"),
      ) {
        Icon(Icons.Filled.OpenInNew, contentDescription = null)
        Spacer(modifier = Modifier.size(8.dp))
        Text("Open in Another Browser")
      }

      OutlinedButton(
        onClick = onRetry,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fallback_retry_cinema_button"),
      ) {
        Icon(Icons.Filled.Refresh, contentDescription = null)
        Spacer(modifier = Modifier.size(8.dp))
        Text("Retry inside SmartX Cinema")
      }
    }
  }
}

@Composable
private fun HostTransportControls(
  playback: HostPlaybackState,
  onPlay: () -> Unit,
  onPause: () -> Unit,
  onSeekTo: (Double) -> Unit,
  onSeekRelative: (Double) -> Unit,
  onVolumeChange: (Int) -> Unit,
  onToggleMute: () -> Unit,
) {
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
