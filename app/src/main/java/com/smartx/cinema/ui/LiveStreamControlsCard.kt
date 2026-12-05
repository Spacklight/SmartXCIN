package com.smartx.cinema.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CinemaAccent
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaError
import com.example.ui.theme.CinemaErrorContainer
import com.example.ui.theme.CinemaSuccess
import com.example.ui.theme.CinemaTextSecondary
import com.example.ui.theme.CinemaWarning
import com.example.ui.theme.CinemaWarningContainer
import com.smartx.cinema.synchronization.AudioCaptureMode
import com.smartx.cinema.synchronization.LiveStreamState
import com.smartx.cinema.synchronization.LiveStreamStatus

@Composable
fun LiveStreamControlCard(
  streamState: LiveStreamState,
  viewerAuthenticated: Boolean,
  hasVideoLoaded: Boolean,
  onStartLiveStream: () -> Unit,
  onStopLiveStream: () -> Unit,
  onReconnectLiveStream: () -> Unit,
  onOpenStage: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusLabel =
    when (streamState.status) {
      LiveStreamStatus.IDLE -> "Idle"
      LiveStreamStatus.REQUESTING_PERMISSION -> "Awaiting Permission"
      LiveStreamStatus.STARTING -> "Starting Capture"
      LiveStreamStatus.NEGOTIATING -> "Connecting WebRTC"
      LiveStreamStatus.STREAMING ->
        if (streamState.isPeerConnected) "Live Streaming" else "Waiting for Viewer"
      LiveStreamStatus.PAUSED -> "Paused by Host"
      LiveStreamStatus.RECONNECTING -> "Reconnecting…"
      LiveStreamStatus.ERROR -> "Stream Error"
    }

  val statusColor =
    when {
      streamState.isPeerConnected && streamState.status == LiveStreamStatus.STREAMING -> CinemaSuccess
      streamState.status == LiveStreamStatus.PAUSED ||
        streamState.status == LiveStreamStatus.RECONNECTING -> CinemaWarning
      streamState.status == LiveStreamStatus.ERROR -> CinemaError
      streamState.isActive -> CinemaAccent
      else -> CinemaTextSecondary
    }

  CinemaSurfaceCard(modifier = modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Filled.Cast, contentDescription = null, tint = CinemaAccent)
          Text(text = "Live WebRTC Broadcast", style = MaterialTheme.typography.titleMedium)
        }
        StatusBadge(
          label = statusLabel,
          dotColor = statusColor,
          modifier = Modifier.testTag("live_stream_status_badge"),
        )
      }

      if (streamState.isActive) {
        val audioLabel =
          when (streamState.audioMode) {
            AudioCaptureMode.INTERNAL_PLAYBACK -> "Video + Internal Playback Audio"
            AudioCaptureMode.VIDEO_ONLY_PERMISSION_DENIED ->
              "Video Only (Audio Permission Denied)"
            AudioCaptureMode.VIDEO_ONLY_API_UNSUPPORTED ->
              "Video Only (Android 10+ Required for Audio)"
            AudioCaptureMode.VIDEO_ONLY_BLOCKED_BY_SOURCE ->
              "Video Only (Source Blocked Audio Capture)"
            AudioCaptureMode.DISABLED -> "Initializing Audio…"
          }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            Icons.Filled.GraphicEq,
            contentDescription = null,
            tint = CinemaTextSecondary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text =
              "${streamState.videoWidth}x${streamState.videoHeight} • ${streamState.targetBitrateKbps} kbps • $audioLabel",
            style = MaterialTheme.typography.bodyMedium,
            color = CinemaTextSecondary,
          )
        }
      } else {
        Text(
          text =
            if (viewerAuthenticated) {
              "Viewer is paired. Start live streaming to broadcast Host video and internal audio directly over WebRTC."
            } else {
              "Start live streaming in an isolated fullscreen stage so the Viewer receives actual WebRTC video & audio over Wi-Fi."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = CinemaTextSecondary,
        )
      }

      streamState.statusMessage?.let { msg ->
        Text(
          text = msg,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      if (streamState.isProtectedContentBlocked) {
        CinemaSurfaceCard(containerColor = CinemaWarningContainer) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = CinemaWarning)
            Text(
              text =
                "Protected or DRM-restricted media cannot be captured on Android. Screen capture will appear blank or silent for protected streams.",
              style = MaterialTheme.typography.bodyMedium,
              color = CinemaWarning,
            )
          }
        }
      }

      streamState.errorMessage?.let { err ->
        CinemaSurfaceCard(containerColor = CinemaErrorContainer) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = CinemaError)
            Text(text = err, style = MaterialTheme.typography.bodyMedium, color = CinemaError)
          }
        }
      }

      if (!streamState.isActive) {
        Button(
          onClick = onStartLiveStream,
          enabled = hasVideoLoaded,
          modifier =
            Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("start_live_stream_button"),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = CinemaAccent,
              disabledContainerColor = CinemaCard,
            ),
        ) {
          Icon(Icons.Filled.Cast, contentDescription = null)
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            if (hasVideoLoaded) "Stream Live to Viewer" else "Load a Video to Stream",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          FilledTonalButton(
            onClick = onOpenStage,
            modifier = Modifier.weight(1f).height(48.dp).testTag("open_stage_button"),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = CinemaAccent,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          ) {
            Icon(Icons.Filled.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text("Fullscreen Stage", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }

          OutlinedButton(
            onClick = onStopLiveStream,
            modifier = Modifier.weight(1f).height(48.dp).testTag("stop_live_stream_button"),
          ) {
            Icon(
              Icons.Filled.StopScreenShare,
              contentDescription = null,
              tint = CinemaError,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text("Stop Stream", color = CinemaError, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        if (!streamState.isPeerConnected || streamState.status == LiveStreamStatus.RECONNECTING) {
          OutlinedButton(
            onClick = onReconnectLiveStream,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reconnect_live_stream_button"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text("Reconnect WebRTC Stream")
          }
        }
      }
    }
  }
}
