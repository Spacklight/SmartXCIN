package com.smartx.cinema.ui

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.CinemaAccent
import com.example.ui.theme.CinemaAccentContainer
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaError
import com.example.ui.theme.CinemaErrorContainer
import com.example.ui.theme.CinemaTextSecondary
import com.smartx.cinema.synchronization.VideoPlatform

@Composable
fun SourcesScreen(
  uiState: CinemaUiState,
  onSelectTab: (VideoSourceTab) -> Unit,
  onYoutubeUrlChanged: (String) -> Unit,
  onFacebookUrlChanged: (String) -> Unit,
  onSubmitYoutubeUrl: () -> Unit,
  onSubmitFacebookUrl: () -> Unit,
  onBrowserVisitedUrl: (String?, String?) -> Unit,
  onLoadBrowserVideo: () -> Unit,
  onLoadRecentVideo: (com.smartx.cinema.player.RecentVideoEntry) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Video Selection",
        style = MaterialTheme.typography.headlineMedium,
      )

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        val tabs =
          listOf(
            VideoSourceTab.YOUTUBE_URL to "YouTube URL",
            VideoSourceTab.YOUTUBE_BROWSER to "Browse YT",
            VideoSourceTab.FACEBOOK_URL to "Facebook",
          )
        tabs.forEachIndexed { index, (tab, label) ->
          SegmentedButton(
            selected = uiState.selectedSourceTab == tab,
            onClick = { onSelectTab(tab) },
            shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
            modifier = Modifier.testTag("source_tab_${tab.name.lowercase()}"),
          ) {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }

      when (uiState.selectedSourceTab) {
        VideoSourceTab.YOUTUBE_BROWSER -> {
          YouTubeBrowserPane(
            detectedUrl = uiState.browserDetectedUrl,
            detectedTitle = uiState.browserDetectedTitle,
            onVisitedUrl = onBrowserVisitedUrl,
            onLoadDetected = onLoadBrowserVideo,
            modifier = Modifier.weight(1f),
          )
        }

        VideoSourceTab.YOUTUBE_URL -> {
          Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            CinemaSurfaceCard {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Filled.VideoLibrary, contentDescription = null, tint = CinemaAccent)
                Text("Paste YouTube URL", style = MaterialTheme.typography.titleMedium)
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "Supports youtube.com/watch?v=, youtu.be/, and youtube.com/shorts/",
                style = MaterialTheme.typography.bodyMedium,
                color = CinemaTextSecondary,
              )
              Spacer(modifier = Modifier.height(12.dp))
              OutlinedTextField(
                value = uiState.youtubeUrlInput,
                onValueChange = onYoutubeUrlChanged,
                label = { Text("YouTube Video URL") },
                placeholder = { Text("https://www.youtube.com/watch?v=...") },
                singleLine = true,
                trailingIcon = {
                  IconButton(
                    onClick = {
                      pasteFromClipboard(context)?.let { onYoutubeUrlChanged(it) }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = "Paste URL")
                  }
                },
                modifier = Modifier.fillMaxWidth().testTag("youtube_url_input"),
              )

              uiState.urlErrorMessage?.let { err ->
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(12.dp))
                      .background(CinemaErrorContainer)
                      .padding(12.dp)
                ) {
                  Text(text = err, style = MaterialTheme.typography.bodyMedium, color = CinemaError)
                }
              }

              Spacer(modifier = Modifier.height(14.dp))
              Button(
                onClick = onSubmitYoutubeUrl,
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("load_youtube_url_button"),
                colors = ButtonDefaults.buttonColors(containerColor = CinemaAccent),
              ) {
                Icon(Icons.Filled.Cast, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text("Load & Sync YouTube Video")
              }
            }

            RecentVideosCard(
              entries = uiState.recentVideos,
              onSelect = onLoadRecentVideo,
            )
          }
        }

        VideoSourceTab.FACEBOOK_URL -> {
          Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            CinemaSurfaceCard {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Filled.Link, contentDescription = null, tint = CinemaAccent)
                Text("Paste Facebook Video URL", style = MaterialTheme.typography.titleMedium)
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text =
                  "Supports watch/?v=, username/videos/id, reel/, share/v/, and fb.watch links. SmartX Cinema first tries Meta's official Embedded Video Player, then falls back to Direct Facebook Page Playback in WebView or an external browser.",
                style = MaterialTheme.typography.bodyMedium,
                color = CinemaTextSecondary,
              )
              Spacer(modifier = Modifier.height(12.dp))
              OutlinedTextField(
                value = uiState.facebookUrlInput,
                onValueChange = onFacebookUrlChanged,
                label = { Text("Facebook Video URL") },
                placeholder = { Text("https://www.facebook.com/watch/?v=...") },
                singleLine = true,
                trailingIcon = {
                  IconButton(
                    onClick = {
                      pasteFromClipboard(context)?.let { onFacebookUrlChanged(it) }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = "Paste URL")
                  }
                },
                modifier = Modifier.fillMaxWidth().testTag("facebook_url_input"),
              )

              uiState.urlErrorMessage?.let { err ->
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(12.dp))
                      .background(CinemaErrorContainer)
                      .padding(12.dp)
                ) {
                  Text(text = err, style = MaterialTheme.typography.bodyMedium, color = CinemaError)
                }
              }

              Spacer(modifier = Modifier.height(12.dp))
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CinemaAccentContainer)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  Icons.Filled.Info,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                  text =
                    "Note: Synchronized play/pause/seek works when Facebook's official Embedded Video Player API connects. If a video requires Direct Page View or external browser fallback, remote sync is unavailable.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
              }

              Spacer(modifier = Modifier.height(14.dp))
              Button(
                onClick = onSubmitFacebookUrl,
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("load_facebook_url_button"),
                colors = ButtonDefaults.buttonColors(containerColor = CinemaAccent),
              ) {
                Icon(Icons.Filled.Cast, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text("Load Official Facebook Embed")
              }
            }

            RecentVideosCard(
              entries = uiState.recentVideos,
              onSelect = onLoadRecentVideo,
            )
          }
        }
      }
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeBrowserPane(
  detectedUrl: String?,
  detectedTitle: String?,
  onVisitedUrl: (String?, String?) -> Unit,
  onLoadDetected: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val webViewRef = remember { arrayOfNulls<WebView>(1) }

  DisposableEffect(Unit) {
    onDispose {
      webViewRef[0]?.apply {
        stopLoading()
        loadUrl("about:blank")
        destroy()
      }
      webViewRef[0] = null
    }
  }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .clip(RoundedCornerShape(20.dp))
        .background(CinemaCard),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row {
        IconButton(
          onClick = { if (webViewRef[0]?.canGoBack() == true) webViewRef[0]?.goBack() },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Browser Back")
        }
        IconButton(
          onClick = { if (webViewRef[0]?.canGoForward() == true) webViewRef[0]?.goForward() },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Browser Forward")
        }
        IconButton(
          onClick = { webViewRef[0]?.loadUrl("https://m.youtube.com") },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(Icons.Filled.Home, contentDescription = "YouTube Home")
        }
      }
      IconButton(
        onClick = { webViewRef[0]?.reload() },
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(Icons.Filled.Refresh, contentDescription = "Reload Page")
      }
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
          WebView(context).apply {
            setBackgroundColor(Color.parseColor("#090909"))
            settings.apply {
              javaScriptEnabled = true
              domStorageEnabled = true
              mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            webChromeClient = WebChromeClient()
            webViewClient =
              object : WebViewClient() {
                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                  super.doUpdateVisitedHistory(view, url, isReload)
                  onVisitedUrl(url, view?.title)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                  super.onPageFinished(view, url)
                  onVisitedUrl(url, view?.title)
                }
              }
            loadUrl("https://m.youtube.com")
            webViewRef[0] = this
          }
        },
      )

      if (!detectedUrl.isNullOrBlank()) {
        Button(
          onClick = onLoadDetected,
          modifier =
            Modifier
              .align(Alignment.BottomCenter)
              .padding(14.dp)
              .fillMaxWidth()
              .height(52.dp)
              .testTag("cast_detected_youtube_button"),
          colors = ButtonDefaults.buttonColors(containerColor = CinemaAccent),
        ) {
          Icon(Icons.Filled.PlayCircle, contentDescription = null)
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text =
              if (!detectedTitle.isNullOrBlank()) "Cast: $detectedTitle"
              else "Cast Detected YouTube Video",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun RecentVideosCard(
  entries: List<com.smartx.cinema.player.RecentVideoEntry>,
  onSelect: (com.smartx.cinema.player.RecentVideoEntry) -> Unit,
) {
  CinemaSurfaceCard {
    Text(text = "Recent Videos", style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(8.dp))
    if (entries.isEmpty()) {
      Text(
        text = "Recently loaded YouTube and Facebook videos will appear here for quick replay.",
        style = MaterialTheme.typography.bodyMedium,
        color = CinemaTextSecondary,
      )
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        entries.forEach { entry ->
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CinemaCard)
                .clickable { onSelect(entry) }
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              Icons.Filled.PlayCircle,
              contentDescription = null,
              tint = CinemaAccent,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = entry.title.ifBlank { entry.url },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${entry.platform.name} • ${entry.url}",
                style = MaterialTheme.typography.bodyMedium,
                color = CinemaTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}

private fun pasteFromClipboard(context: Context): String? {
  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  val clip = cm.primaryClip ?: return null
  if (clip.itemCount <= 0) return null
  return clip.getItemAt(0).coerceToText(context)?.toString()
}
