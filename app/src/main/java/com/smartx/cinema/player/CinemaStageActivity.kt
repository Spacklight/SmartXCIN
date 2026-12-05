package com.smartx.cinema.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.CinemaAccent
import com.example.ui.theme.CinemaBgPrimary
import com.example.ui.theme.CinemaError
import com.example.ui.theme.CinemaSuccess
import com.example.ui.theme.CinemaWarning
import com.example.ui.theme.SmartXCinemaTheme
import com.smartx.cinema.SmartXCinemaApp
import com.smartx.cinema.synchronization.LiveStreamStatus
import kotlinx.coroutines.delay

/**
 * Isolated fullscreen Host stage Activity designed specifically for MediaProjection capture.
 * Displays strictly the video presentation without exposing pairing PINs, QR codes, IPs,
 * settings, or navigation chrome. Minimal playback/stop controls auto-hide after inactivity.
 */
class CinemaStageActivity : ComponentActivity() {

  companion object {
    fun launch(context: Context) {
      val intent =
        Intent(context, CinemaStageActivity::class.java).apply {
          addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
      context.startActivity(intent)
    }
  }

  private val hostManager
    get() = (application as SmartXCinemaApp).hostManager

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    hideSystemBars()

    setContent {
      SmartXCinemaTheme {
        CinemaStageScreen(
          hostManager = hostManager,
          onExitStage = { finish() },
        )
      }
    }
  }

  override fun onStart() {
    super.onStart()
    hostManager.setStageActivityVisible(true)
    hideSystemBars()
  }

  override fun onStop() {
    hostManager.setStageActivityVisible(false)
    super.onStop()
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) hideSystemBars()
  }

  private fun hideSystemBars() {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior =
      WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
  }
}

@Composable
private fun CinemaStageScreen(
  hostManager: com.smartx.cinema.services.CinemaHostManager,
  onExitStage: () -> Unit,
) {
  val playback by hostManager.syncCoordinator.playbackState.collectAsStateWithLifecycle()
  val streamState by hostManager.signalingCoordinator.streamState.collectAsStateWithLifecycle()

  var controlsVisible by remember { mutableStateOf(true) }

  LaunchedEffect(controlsVisible) {
    if (controlsVisible) {
      delay(2_800L)
      controlsVisible = false
    }
  }

  BackHandler {
    onExitStage()
  }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(CinemaBgPrimary)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
        ) {
          controlsVisible = !controlsVisible
        }
  ) {
    HostVideoWebView(
      video = playback.currentVideo,
      facebookStage = playback.facebookStage,
      playbackAttempt = playback.playbackAttempt,
      controller = hostManager.playerController,
      syncCoordinator = hostManager.syncCoordinator,
      modifier = Modifier.fillMaxSize(),
    )

    AnimatedVisibility(
      visible = controlsVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.78f),
        tonalElevation = 6.dp,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val dotColor =
            when {
              streamState.isPeerConnected -> CinemaSuccess
              streamState.status == LiveStreamStatus.RECONNECTING -> CinemaWarning
              streamState.status == LiveStreamStatus.ERROR -> CinemaError
              streamState.isActive -> CinemaAccent
              else -> Color.Gray
            }
          Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor))
          Text(
            text =
              when {
                streamState.isPeerConnected -> "Live"
                streamState.status == LiveStreamStatus.NEGOTIATING -> "Connecting"
                streamState.status == LiveStreamStatus.RECONNECTING -> "Reconnecting"
                streamState.isActive -> "Capturing"
                else -> "Preview"
              },
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
          )

          Spacer(modifier = Modifier.size(2.dp))

          IconButton(
            onClick = {
              if (playback.isPlaying) {
                hostManager.playerController.pause()
                hostManager.syncCoordinator.onHostPause()
              } else {
                hostManager.playerController.play()
                hostManager.syncCoordinator.onHostPlay()
              }
              controlsVisible = true
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("stage_play_pause_button"),
          ) {
            Icon(
              if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = if (playback.isPlaying) "Pause" else "Play",
              tint = Color.White,
            )
          }

          IconButton(
            onClick = {
              val nextMuted = !playback.isMuted
              hostManager.playerController.setVolume(playback.volume, nextMuted)
              hostManager.syncCoordinator.onHostVolumeChanged(playback.volume, nextMuted)
              controlsVisible = true
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("stage_mute_button"),
          ) {
            Icon(
              if (playback.isMuted) Icons.AutoMirrored.Filled.VolumeOff
              else Icons.AutoMirrored.Filled.VolumeUp,
              contentDescription = if (playback.isMuted) "Unmute" else "Mute",
              tint = Color.White,
            )
          }

          if (streamState.isActive && !streamState.isPeerConnected) {
            IconButton(
              onClick = {
                hostManager.reconnectLiveStream()
                controlsVisible = true
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("stage_reconnect_button"),
            ) {
              Icon(Icons.Filled.Refresh, contentDescription = "Reconnect stream", tint = Color.White)
            }
          }

          if (streamState.isActive) {
            IconButton(
              onClick = {
                hostManager.stopLiveStream("Host stopped live streaming.")
                onExitStage()
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("stage_stop_stream_button"),
            ) {
              Icon(
                Icons.Filled.StopScreenShare,
                contentDescription = "Stop live streaming",
                tint = CinemaError,
              )
            }
          }

          IconButton(
            onClick = onExitStage,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("stage_exit_button"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Exit fullscreen stage", tint = Color.White)
          }
        }
      }
    }
  }
}
