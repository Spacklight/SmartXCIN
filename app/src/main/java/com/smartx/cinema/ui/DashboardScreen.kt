package com.smartx.cinema.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CinemaAccent
import com.example.ui.theme.CinemaBgPrimary
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaError
import com.example.ui.theme.CinemaErrorContainer
import com.example.ui.theme.CinemaSuccess
import com.example.ui.theme.CinemaTextSecondary
import com.example.ui.theme.CinemaWarning
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.smartx.cinema.server.ServerStatus

@Composable
fun DashboardScreen(
  uiState: CinemaUiState,
  onStartServer: () -> Unit,
  onStopServer: () -> Unit,
  onOpenPlayer: () -> Unit,
  onOpenConnections: () -> Unit,
  onOpenSources: () -> Unit,
  onRefreshNetwork: () -> Unit,
  onDisconnectViewer: () -> Unit,
  onStartLiveStream: () -> Unit = {},
  onStopLiveStream: () -> Unit = {},
  onOpenStage: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val isRunning = uiState.serverStatus is ServerStatus.Running
  val isStarting = uiState.serverStatus is ServerStatus.Starting
  val streamActive = uiState.liveStreamState.isActive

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
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Hero Branding Banner
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(RoundedCornerShape(24.dp))
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_cinema_hero),
          contentDescription = "SmartX Cinema screening room backdrop",
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors =
                    listOf(
                      Color.Black.copy(alpha = 0.25f),
                      CinemaBgPrimary.copy(alpha = 0.92f),
                    )
                )
              )
        )
        Column(
          modifier = Modifier.fillMaxSize().padding(20.dp),
          verticalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            StatusBadge(
              label =
                when (uiState.serverStatus) {
                  is ServerStatus.Running -> "Server Active • Port ${uiState.serverStatus.port}"
                  ServerStatus.Starting -> "Starting Server…"
                  is ServerStatus.Failed -> "Server Error"
                  ServerStatus.Stopped -> "Server Offline"
                },
              dotColor =
                when (uiState.serverStatus) {
                  is ServerStatus.Running -> CinemaSuccess
                  ServerStatus.Starting -> CinemaWarning
                  is ServerStatus.Failed -> CinemaError
                  ServerStatus.Stopped -> CinemaTextSecondary
                },
              modifier = Modifier.testTag("server_status_badge"),
            )
          }

          Column {
            Text(
              text = "SmartX Cinema",
              style = MaterialTheme.typography.displaySmall,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = "Private wireless cinema host for local Wi-Fi & Hotspot",
              style = MaterialTheme.typography.bodyMedium,
              color = CinemaTextSecondary,
            )
          }
        }
      }

      if (uiState.serverStatus is ServerStatus.Failed) {
        CinemaSurfaceCard(containerColor = CinemaErrorContainer) {
          Text(
            text = "Server Startup Failed",
            style = MaterialTheme.typography.titleMedium,
            color = CinemaError,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = uiState.serverStatus.reason,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      // Primary Server & Navigation Actions
      CinemaSurfaceCard {
        Text(
          text = "Host Session Controls",
          style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Button(
            onClick = onStartServer,
            enabled = !isRunning && !isStarting,
            modifier =
              Modifier
                .weight(1f)
                .height(52.dp)
                .testTag("start_server_button"),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = CinemaAccent,
                disabledContainerColor = CinemaCard,
              ),
          ) {
            Icon(Icons.Filled.PowerSettingsNew, contentDescription = null)
            Spacer(modifier = Modifier.size(8.dp))
            Text(context.getString(R.string.start_server))
          }

          OutlinedButton(
            onClick = onStopServer,
            enabled = isRunning || isStarting,
            modifier =
              Modifier
                .weight(1f)
                .height(52.dp)
                .testTag("stop_server_button"),
          ) {
            Icon(Icons.Filled.Stop, contentDescription = null)
            Spacer(modifier = Modifier.size(8.dp))
            Text(context.getString(R.string.stop_server))
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          FilledTonalButton(
            onClick = onOpenPlayer,
            modifier =
              Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("open_video_player_button"),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = CinemaCard,
                contentColor = MaterialTheme.colorScheme.onSurface,
              ),
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.size(6.dp))
            Text("Video Player", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }

          FilledTonalButton(
            onClick = onOpenConnections,
            modifier =
              Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("connection_management_button"),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = CinemaCard,
                contentColor = MaterialTheme.colorScheme.onSurface,
              ),
          ) {
            Icon(Icons.Filled.CastConnected, contentDescription = null)
            Spacer(modifier = Modifier.size(6.dp))
            Text("Connections", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        if (uiState.playbackState.currentVideo != null || streamActive) {
          Spacer(modifier = Modifier.height(10.dp))
          if (streamActive) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Button(
                onClick = onOpenStage,
                modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_open_stage_button"),
                colors = ButtonDefaults.buttonColors(containerColor = CinemaAccent),
              ) {
                Text("Open Stage", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(
                onClick = onStopLiveStream,
                modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_stop_stream_button"),
              ) {
                Text("Stop Stream", color = CinemaError, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          } else {
            Button(
              onClick = onStartLiveStream,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dashboard_start_stream_button"),
              colors = ButtonDefaults.buttonColors(containerColor = CinemaAccent),
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = null)
              Spacer(modifier = Modifier.size(6.dp))
              Text("Stream Live to Viewer (WebRTC)")
            }
          }
        }
      }

      // Local Connection Address Card
      CinemaSurfaceCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Filled.Router,
              contentDescription = null,
              tint = CinemaAccent,
            )
            Text(
              text = "Viewer Access URL",
              style = MaterialTheme.typography.titleMedium,
            )
          }
          IconButton(
            onClick = onRefreshNetwork,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_network_button"),
          ) {
            Icon(
              Icons.Filled.Refresh,
              contentDescription = "Refresh local network addresses",
              tint = CinemaTextSecondary,
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val primaryUrl = uiState.networkStatus.primaryUrl
        if (primaryUrl != null) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CinemaCard)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = primaryUrl,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = CinemaSuccess,
              )
              uiState.networkStatus.domainUrl?.let { domainUrl ->
                Text(
                  text = "Verified mDNS: $domainUrl",
                  style = MaterialTheme.typography.bodyMedium,
                  color = CinemaTextSecondary,
                )
              }
            }
            IconButton(
              onClick = { copyTextToClipboard(context, "Viewer URL", primaryUrl) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("dashboard_copy_url_button"),
            ) {
              Icon(
                Icons.Filled.ContentCopy,
                contentDescription = context.getString(R.string.copy_url),
                tint = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        } else {
          Text(
            text = uiState.networkStatus.statusMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = CinemaWarning,
          )
        }
      }

      // Current Video & Connected Viewer Cards
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        CinemaSurfaceCard(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.Movie, contentDescription = null, tint = CinemaAccent)
            Text(text = "Current Video", style = MaterialTheme.typography.titleSmall)
          }
          Spacer(modifier = Modifier.height(8.dp))
          val video = uiState.playbackState.currentVideo
          if (video != null) {
            Text(
              text = video.title,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "${video.platform.name} • ${uiState.playbackState.status.name}",
              style = MaterialTheme.typography.bodyMedium,
              color = CinemaTextSecondary,
            )
          } else {
            Text(
              text = "No video loaded",
              style = MaterialTheme.typography.bodyMedium,
              color = CinemaTextSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            FilledTonalButton(
              onClick = onOpenSources,
              modifier = Modifier.fillMaxWidth().testTag("select_video_shortcut_button"),
            ) {
              Text("Select Video")
            }
          }
        }

        CinemaSurfaceCard(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Filled.Devices,
              contentDescription = null,
              tint =
                if (uiState.securityState.activeViewer != null) CinemaSuccess
                else CinemaTextSecondary,
            )
            Text(text = "Viewer", style = MaterialTheme.typography.titleSmall)
          }
          Spacer(modifier = Modifier.height(8.dp))
          val viewer = uiState.securityState.activeViewer
          if (viewer != null) {
            Text(
              text = "1 / 1 Connected",
              style = MaterialTheme.typography.titleMedium,
              color = CinemaSuccess,
              fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = viewer.remoteAddress,
              style = MaterialTheme.typography.labelSmall,
              color = CinemaTextSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
              onClick = onDisconnectViewer,
              modifier = Modifier.fillMaxWidth().testTag("dashboard_disconnect_viewer_button"),
            ) {
              Text("Disconnect")
            }
          } else {
            Text(
              text = "0 / 1 Connected",
              style = MaterialTheme.typography.titleMedium,
              color = CinemaTextSecondary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "PIN: ${uiState.securityState.pin}",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = CinemaAccent,
            )
          }
        }
      }

      // Guided Hotspot & Wi-Fi Setup Card
      CinemaSurfaceCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Filled.WifiTethering, contentDescription = null, tint = CinemaAccent)
          Text(text = "Hotspot & Local Wi-Fi Setup", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text =
            "Android requires enabling Portable Hotspot manually in System Settings, or connecting both devices to the same local Wi-Fi router.",
          style = MaterialTheme.typography.bodyMedium,
          color = CinemaTextSecondary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = {
              val hotspotIntent =
                Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
                  addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
              runCatching { context.startActivity(hotspotIntent) }.onFailure {
                runCatching {
                  context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                  )
                }
              }
            },
            modifier = Modifier.weight(1f).height(48.dp).testTag("open_hotspot_settings_button"),
          ) {
            Icon(Icons.Filled.WifiTethering, contentDescription = null)
            Spacer(modifier = Modifier.size(6.dp))
            Text("Hotspot Settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = {
              runCatching {
                context.startActivity(
                  Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
              }
            },
            modifier = Modifier.weight(1f).height(48.dp).testTag("open_wifi_settings_button"),
          ) {
            Icon(Icons.Filled.SettingsEthernet, contentDescription = null)
            Spacer(modifier = Modifier.size(6.dp))
            Text("Wi-Fi Settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}
