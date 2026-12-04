package com.smartx.cinema.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.smartx.cinema.synchronization.PlayerStatus
import com.smartx.cinema.synchronization.SyncCoordinator
import com.smartx.cinema.synchronization.VideoMedia
import com.smartx.cinema.synchronization.VideoPlatform
import org.json.JSONObject

class HostWebPlayerController {
  private var webView: WebView? = null
  private var currentVideoKey: String? = null

  internal fun attach(view: WebView) {
    webView = view
  }

  internal fun detach() {
    webView = null
  }

  fun play() {
    webView?.post { webView?.evaluateJavascript("window.smartxPlay && window.smartxPlay();", null) }
  }

  fun pause() {
    webView?.post { webView?.evaluateJavascript("window.smartxPause && window.smartxPause();", null) }
  }

  fun seekTo(seconds: Double) {
    val safe = seconds.coerceAtLeast(0.0)
    webView?.post {
      webView?.evaluateJavascript("window.smartxSeek && window.smartxSeek($safe);", null)
    }
  }

  fun setVolume(volume: Int, muted: Boolean) {
    val v = volume.coerceIn(0, 100)
    webView?.post {
      webView?.evaluateJavascript(
        "window.smartxSetVolume && window.smartxSetVolume($v, $muted);",
        null,
      )
    }
  }

  internal fun shouldLoad(videoKey: String): Boolean {
    if (currentVideoKey == videoKey) return false
    currentVideoKey = videoKey
    return true
  }

  internal fun resetLoadedKey() {
    currentVideoKey = null
  }
}

private class SmartXHostJsBridge(
  private val syncCoordinator: SyncCoordinator,
  private val mainHandler: (Runnable) -> Unit,
) {
  @JavascriptInterface
  fun onReady(durationSec: Double) {
    mainHandler(Runnable { syncCoordinator.onPlayerReady(durationSec) })
  }

  @JavascriptInterface
  fun onStateChange(ytState: Int, positionSec: Double, durationSec: Double) {
    mainHandler(
      Runnable {
        val status =
          when (ytState) {
            -1 -> PlayerStatus.READY
            0 -> PlayerStatus.ENDED
            1 -> PlayerStatus.PLAYING
            2 -> PlayerStatus.PAUSED
            3 -> PlayerStatus.BUFFERING
            5 -> PlayerStatus.READY
            else -> PlayerStatus.IDLE
          }
        syncCoordinator.onPlayerProgress(positionSec, durationSec)
        syncCoordinator.onPlayerStatusChanged(status)
      }
    )
  }

  @JavascriptInterface
  fun onProgress(positionSec: Double, durationSec: Double) {
    mainHandler(Runnable { syncCoordinator.onPlayerProgress(positionSec, durationSec) })
  }

  @JavascriptInterface
  fun onTitle(title: String) {
    mainHandler(Runnable { syncCoordinator.updateTitleFromPlayer(title) })
  }

  @JavascriptInterface
  fun onError(errorCode: Int) {
    mainHandler(
      Runnable {
        val message = VideoUrlParser.mapYouTubeErrorCode(errorCode)
        syncCoordinator.onPlayerStatusChanged(PlayerStatus.ERROR, message)
      }
    )
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HostVideoWebView(
  video: VideoMedia?,
  controller: HostWebPlayerController,
  syncCoordinator: SyncCoordinator,
  modifier: Modifier = Modifier,
) {
  val webViewRef = remember { arrayOfNulls<WebView>(1) }

  DisposableEffect(Unit) {
    onDispose {
      controller.detach()
      controller.resetLoadedKey()
      webViewRef[0]?.apply {
        stopLoading()
        loadUrl("about:blank")
        destroy()
      }
      webViewRef[0] = null
    }
  }

  AndroidView(
    modifier = modifier,
    factory = { context: Context ->
      WebView(context).apply {
        setBackgroundColor(Color.parseColor("#090909"))
        settings.apply {
          javaScriptEnabled = true
          domStorageEnabled = true
          mediaPlaybackRequiresUserGesture = false
          mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
          loadWithOverviewMode = true
          useWideViewPort = true
        }
        webChromeClient = WebChromeClient()
        webViewClient =
          object : WebViewClient() {
            override fun onReceivedError(
              view: WebView?,
              request: WebResourceRequest?,
              error: WebResourceError?,
            ) {
              if (request?.isForMainFrame == true) {
                syncCoordinator.onPlayerStatusChanged(
                  PlayerStatus.ERROR,
                  "Network error loading video player (${error?.description ?: "offline"}).",
                )
              }
            }
          }
        addJavascriptInterface(
          SmartXHostJsBridge(syncCoordinator) { post(it) },
          "SmartXBridge",
        )
        controller.attach(this)
        webViewRef[0] = this
      }
    },
  )

  LaunchedEffect(video?.platform, video?.videoId, video?.embedUrl) {
    val wv = webViewRef[0] ?: return@LaunchedEffect
    if (video == null) {
      controller.resetLoadedKey()
      wv.loadUrl("about:blank")
      return@LaunchedEffect
    }
    val key = "${video.platform}:${video.videoId}:${video.embedUrl}"
    if (!controller.shouldLoad(key)) return@LaunchedEffect

    when (video.platform) {
      VideoPlatform.YOUTUBE -> {
        val html = buildYouTubeHostHtml(video.videoId)
        wv.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "utf-8", null)
      }
      VideoPlatform.FACEBOOK -> {
        val html = buildFacebookHostHtml(video.embedUrl)
        wv.loadDataWithBaseURL("https://www.facebook.com", html, "text/html", "utf-8", null)
        syncCoordinator.onPlayerReady(0.0)
      }
    }
  }
}

private fun buildYouTubeHostHtml(videoId: String): String {
  val safeId = JSONObject.quote(videoId)
  return """
    <!DOCTYPE html>
    <html>
    <head>
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
      <style>
        html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #090909; overflow: hidden; }
        #player { width: 100%; height: 100%; }
      </style>
    </head>
    <body>
      <div id="player"></div>
      <script>
        var player = null;
        var progressTimer = null;

        function startProgressTimer() {
          if (progressTimer) clearInterval(progressTimer);
          progressTimer = setInterval(function() {
            if (player && typeof player.getCurrentTime === 'function') {
              var t = player.getCurrentTime() || 0;
              var d = player.getDuration() || 0;
              SmartXBridge.onProgress(t, d);
            }
          }, 800);
        }

        window.smartxPlay = function() { if (player && player.playVideo) player.playVideo(); };
        window.smartxPause = function() { if (player && player.pauseVideo) player.pauseVideo(); };
        window.smartxSeek = function(sec) { if (player && player.seekTo) player.seekTo(sec, true); };
        window.smartxSetVolume = function(vol, muted) {
          if (!player) return;
          if (muted) { player.mute(); } else { player.unMute(); player.setVolume(vol); }
        };

        var tag = document.createElement('script');
        tag.src = 'https://www.youtube.com/iframe_api';
        tag.onerror = function() { SmartXBridge.onError(5); };
        document.head.appendChild(tag);

        function onYouTubeIframeAPIReady() {
          player = new YT.Player('player', {
            videoId: $safeId,
            playerVars: {
              autoplay: 0,
              controls: 1,
              rel: 0,
              modestbranding: 1,
              playsinline: 1,
              origin: 'https://www.youtube.com'
            },
            events: {
              onReady: function(ev) {
                var d = ev.target.getDuration() || 0;
                var data = ev.target.getVideoData ? ev.target.getVideoData() : null;
                if (data && data.title) SmartXBridge.onTitle(data.title);
                SmartXBridge.onReady(d);
                startProgressTimer();
              },
              onStateChange: function(ev) {
                var t = ev.target.getCurrentTime ? ev.target.getCurrentTime() : 0;
                var d = ev.target.getDuration ? ev.target.getDuration() : 0;
                var data = ev.target.getVideoData ? ev.target.getVideoData() : null;
                if (data && data.title) SmartXBridge.onTitle(data.title);
                SmartXBridge.onStateChange(ev.data, t, d);
              },
              onError: function(ev) {
                SmartXBridge.onError(ev.data || 5);
              }
            }
          });
        }
      </script>
    </body>
    </html>
  """.trimIndent()
}

private fun buildFacebookHostHtml(embedUrl: String): String {
  val safeSrc = JSONObject.quote(embedUrl)
  return """
    <!DOCTYPE html>
    <html>
    <head>
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
      <style>
        html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #090909; overflow: hidden; display: flex; align-items: center; justify-content: center; }
        iframe { width: 100%; height: 100%; border: 0; }
      </style>
    </head>
    <body>
      <iframe id="fb-frame" allow="autoplay; clipboard-write; encrypted-media; picture-in-picture; web-share; fullscreen" allowfullscreen="true"></iframe>
      <script>
        document.getElementById('fb-frame').src = $safeSrc;
      </script>
    </body>
    </html>
  """.trimIndent()
}
