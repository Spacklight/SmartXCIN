package com.smartx.cinema.ui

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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CinemaAccent
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaError
import com.example.ui.theme.CinemaSuccess
import com.example.ui.theme.CinemaTextSecondary
import com.example.ui.theme.CinemaWarning
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.smartx.cinema.security.QrCodeGenerator
import com.smartx.cinema.server.ServerStatus

@Composable
fun ConnectionsScreen(
  uiState: CinemaUiState,
  onRegenerateCredentials: () -> Unit,
  onSetQrTtlSeconds: (Long) -> Unit,
  onDisconnectViewer: () -> Unit,
  onRefreshNetwork: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val sec = uiState.securityState
  val net = uiState.networkStatus

  val qrBitmap =
    remember(sec.qrPayload) {
      if (sec.qrPayload.isNotBlank()) {
        QrCodeGenerator.generateQrBitmap(sec.qrPayload, sizePx = 560).asImageBitmap()
      } else {
        null
      }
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
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = "Connection Management",
        style = MaterialTheme.typography.headlineMedium,
      )

      // Network URLs & mDNS Card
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
            Icon(Icons.Filled.Wifi, contentDescription = null, tint = CinemaAccent)
            Text(text = "Local Viewer Addresses", style = MaterialTheme.typography.titleMedium)
          }
          IconButton(
            onClick = onRefreshNetwork,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = "Refresh Network")
          }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text =
            "Port ${net.serverPort} • Server ${if (uiState.serverStatus is ServerStatus.Running) "Active" else "Stopped"}",
          style = MaterialTheme.typography.bodyMedium,
          color = CinemaTextSecondary,
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (net.addresses.isEmpty()) {
          Text(
            text = net.statusMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = CinemaWarning,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            net.addresses.forEach { addr ->
              val url = "http://${addr.ipAddress}:${net.serverPort}"
              AddressCopyRow(
                label = "${addr.kind.name} (${addr.interfaceName})",
                url = url,
                onCopy = { copyTextToClipboard(context, "Viewer URL", url) },
                tag = "copy_ip_${addr.ipAddress}",
              )
            }

            net.domainUrl?.let { verifiedDomainUrl ->
              AddressCopyRow(
                label = "Verified mDNS Local Hostname",
                url = verifiedDomainUrl,
                onCopy = { copyTextToClipboard(context, "mDNS URL", verifiedDomainUrl) },
                tag = "copy_mdns_url",
              )
            }
              ?: Text(
                text =
                  "mDNS hostname (cinema.local) is hidden because this network or device has not verified .local resolution. Use the direct IP address above.",
                style = MaterialTheme.typography.bodyMedium,
                color = CinemaTextSecondary,
              )
          }
        }
      }

      // QR & PIN Security Card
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
            Icon(Icons.Filled.QrCode2, contentDescription = null, tint = CinemaAccent)
            Text(text = "Viewer Authentication", style = MaterialTheme.typography.titleMedium)
          }

          val badgeText =
            when {
              sec.activeViewer != null -> "Session Paired"
              sec.credentialsConsumed -> "Used"
              uiState.qrRemainingSeconds <= 0L -> "QR Expired"
              else -> "Expires in ${formatDurationSeconds(uiState.qrRemainingSeconds.toDouble())}"
            }
          val badgeColor =
            when {
              sec.activeViewer != null -> CinemaSuccess
              sec.credentialsConsumed || uiState.qrRemainingSeconds <= 0L -> CinemaError
              else -> CinemaAccent
            }
          StatusBadge(label = badgeText, dotColor = badgeColor)
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (qrBitmap != null) {
          Box(
            modifier =
              Modifier
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(14.dp)
                .testTag("qr_code_image")
          ) {
            Image(
              bitmap = qrBitmap,
              contentDescription = "Temporary session security QR code",
              modifier = Modifier.size(210.dp),
            )
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Security PIN Row
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(CinemaCard)
              .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column {
            Text(
              text = "Single-Use Security PIN",
              style = MaterialTheme.typography.bodyMedium,
              color = CinemaTextSecondary,
            )
            Text(
              text = sec.pin.chunked(3).joinToString(" "),
              style =
                MaterialTheme.typography.headlineMedium.copy(
                  fontFamily = JetBrainsMonoFontFamily,
                  letterSpacing = 3.sp,
                ),
              fontWeight = FontWeight.Bold,
              modifier = Modifier.testTag("security_pin_text"),
            )
          }
          IconButton(
            onClick = { copyTextToClipboard(context, "Security PIN", sec.pin) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_pin_button"),
          ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy PIN")
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
          text = "QR Token Expiration",
          style = MaterialTheme.typography.titleSmall,
          color = CinemaTextSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(120L to "2 min", 300L to "5 min", 600L to "10 min").forEach { (ttl, label) ->
            FilterChip(
              selected = sec.ttlSeconds == ttl,
              onClick = { onSetQrTtlSeconds(ttl) },
              label = { Text(label) },
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = onRegenerateCredentials,
          modifier =
            Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("regenerate_credentials_button"),
          colors = ButtonDefaults.buttonColors(containerColor = CinemaAccent),
        ) {
          Icon(Icons.Filled.Refresh, contentDescription = null)
          Spacer(modifier = Modifier.size(8.dp))
          Text(context.getString(R.string.regenerate_credentials))
        }
      }

      // Active Viewer Management
      CinemaSurfaceCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Filled.Devices, contentDescription = null, tint = CinemaAccent)
          Text(text = "Active Viewer Session", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(10.dp))

        val viewer = sec.activeViewer
        if (viewer != null) {
          Text(
            text = "Connected IP: ${viewer.remoteAddress}",
            style = MaterialTheme.typography.titleSmall,
            color = CinemaSuccess,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Browser: ${viewer.userAgent}",
            style = MaterialTheme.typography.bodyMedium,
            color = CinemaTextSecondary,
          )
          Spacer(modifier = Modifier.height(12.dp))
          OutlinedButton(
            onClick = onDisconnectViewer,
            modifier =
              Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("disconnect_viewer_button"),
          ) {
            Text(context.getString(R.string.disconnect_viewer))
          }
        } else {
          Text(
            text = "No Viewer connected (1 slot available). Failed PIN/QR attempts are rate-limited automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = CinemaTextSecondary,
          )
        }
      }

      // Viewer Connection Guide & Security Note
      CinemaSurfaceCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Filled.Security, contentDescription = null, tint = CinemaAccent)
          Text(text = "Viewer Instructions & Local Security", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text =
            "1. Connect the Viewer phone/tablet/PC to this device's Hotspot or the same Wi-Fi network.\n" +
              "2. Open a browser (Chrome, Edge, Safari) and enter the Local Viewer Address above.\n" +
              "3. Press CONNECT / WATCH, then scan the QR code or enter the 6-digit PIN.\n" +
              "4. Confirm Full-Screen Mode on the Viewer and start Stream Live on the Host to watch real-time video & audio via WebRTC.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(
            Icons.Filled.Lock,
            contentDescription = null,
            tint = CinemaTextSecondary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text =
              "Local Transport Notice: Local LAN HTTP/WebSocket traffic is unencrypted on the Wi-Fi link. Use WPA2/WPA3 on your Wi-Fi or Hotspot; session tokens are single-use and never persisted.",
            style = MaterialTheme.typography.bodyMedium,
            color = CinemaTextSecondary,
          )
        }
      }
    }
  }
}

@Composable
private fun AddressCopyRow(
  label: String,
  url: String,
  onCopy: () -> Unit,
  tag: String,
) {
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
      Text(text = label, style = MaterialTheme.typography.bodyMedium, color = CinemaTextSecondary)
      Text(
        text = url,
        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
        color = CinemaSuccess,
      )
    }
    IconButton(
      onClick = onCopy,
      modifier = Modifier.minimumInteractiveComponentSize().testTag(tag),
    ) {
      Icon(Icons.Filled.ContentCopy, contentDescription = "Copy $url")
    }
  }
}
