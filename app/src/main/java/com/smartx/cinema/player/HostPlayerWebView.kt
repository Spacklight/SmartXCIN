package com.smartx.cinema.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.smartx.cinema.synchronization.CinemaJson
import com.smartx.cinema.synchronization.PlayerStatus
import com.smartx.cinema.synchronization.SyncCoordinator
import com.smartx.cinema.synchronization.VideoMedia
import com.smartx.cinema.synchronization.VideoPlatform

private const val HOST_APP_ORIGIN = "https://com.aistudio.smartxcinema.xkqvmw"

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

  @JavascriptInterface
  fun onFacebookError(message: String) {
    mainHandler(
      Runnable {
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
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        settings.apply {
          javaScriptEnabled = true
          domStorageEnabled = true
          mediaPlaybackRequiresUserGesture = false
          mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
          loadWithOverviewMode = true
          useWideViewPort = true
          javaScriptCanOpenWindowsAutomatically = false
        }
        webChromeClient = WebChromeClient()
        webViewClient =
          object : WebViewClient() {
            override fun onReceivedError(
              view: WebView?,
              request: WebResourceRequest?,
              error: WebResourceError?,
            ) {
              val url = request?.url?.toString() ?: ""
              if (request?.isForMainFrame == true) {
                syncCoordinator.onPlayerStatusChanged(
                  PlayerStatus.ERROR,
                  "Network error loading video player (${error?.description ?: "offline"}).",
                )
              } else if (url.contains("facebook.com/plugins/video.php")) {
                syncCoordinator.onPlayerStatusChanged(
                  PlayerStatus.ERROR,
                  "Facebook blocked embedding this video (${error?.description ?: "restricted"}).",
                )
              }
            }

            override fun onReceivedHttpError(
              view: WebView?,
              request: WebResourceRequest?,
              errorResponse: WebResourceResponse?,
            ) {
              val url = request?.url?.toString() ?: ""
              val status = errorResponse?.statusCode ?: 0
              if (url.contains("facebook.com/plugins/video.php") && status >= 400) {
                syncCoordinator.onPlayerStatusChanged(
                  PlayerStatus.ERROR,
                  "Facebook refused to embed this video (HTTP $status). Ensure the video is public and allows embedding.",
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
        wv.loadDataWithBaseURL("$HOST_APP_ORIGIN/", html, "text/html", "utf-8", null)
      }
      VideoPlatform.FACEBOOK -> {
        val html = buildFacebookHostHtml(video.originalUrl, video.embedUrl)
        wv.loadDataWithBaseURL("$HOST_APP_ORIGIN/", html, "text/html", "utf-8", null)
        syncCoordinator.onPlayerReady(0.0)
      }
    }
  }
}

private fun buildYouTubeHostHtml(videoId: String): String {
  val safeId = CinemaJson.quote(videoId)
  val safeOrigin = CinemaJson.quote(HOST_APP_ORIGIN)
  return """
    <!DOCTYPE html>
    <html>
    <head>
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
      <meta name="referrer" content="strict-origin-when-cross-origin" />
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
          }, 1000);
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
              enablejsapi: 1,
              origin: $safeOrigin
            },
            events: {
              onReady: function(ev) {
                var iframe = ev.target.getIframe ? ev.target.getIframe() : null;
                if (iframe) iframe.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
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
                SmartXBridge.onError(ev.data || 150);
              }
            }
          });
        }
      </script>
    </body>
    </html>
  """.trimIndent()
}

private fun buildFacebookHostHtml(originalUrl: String, embedUrl: String): String {
  val safeHref = CinemaJson.quote(originalUrl)
  val safeEmbed = CinemaJson.quote(embedUrl)
  return """
    <!DOCTYPE html>
    <html>
    <head>
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
      <meta name="referrer" content="strict-origin-when-cross-origin" />
      <style>
        html, body {
          margin: 0; padding: 0; width: 100%; height: 100%;
          background: #090909; color: #FFFFFF;
          font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
          overflow: hidden; display: flex; align-items: center; justify-content: center;
        }
        #fb-wrap { width: 100%; height: 100%; display: flex; align-items: center; justify-content: center; background: #090909; }
        .fb-video, iframe { width: 100% !important; height: 100% !important; border: 0; background: #090909; }
        #fb-fallback {
          display: none; position: absolute; inset: 0; background: #090909;
          flex-direction: column; align-items: center; justify-content: center;
          padding: 20px; text-align: center;
        }
        #fb-fallback h3 { margin: 0 0 8px 0; font-size: 16px; color: #EF4444; }
        #fb-fallback p { margin: 0; font-size: 13px; color: #A1A1AA; line-height: 1.4; max-width: 340px; }
      </style>
    </head>
    <body>
      <div id="fb-root"></div>
      <div id="fb-wrap">
        <div id="fb-xfbml-target" class="fb-video" data-allowfullscreen="true" data-autoplay="false" data-show-text="false"></div>
      </div>
      <div id="fb-fallback">
        <h3>Facebook Embed Unavailable</h3>
        <p>Facebook blocked embedding for this link. Only public Facebook videos and reels with embedding enabled by the creator can play in an embed.</p>
      </div>
      <script>
        var target = document.getElementById('fb-xfbml-target');
        target.setAttribute('data-href', $safeHref);
        var rendered = false;

        function mountFallbackIframe() {
          if (rendered) return;
          var wrap = document.getElementById('fb-wrap');
          wrap.innerHTML = '';
          var iframe = document.createElement('iframe');
          iframe.src = $safeEmbed;
          iframe.setAttribute('allow', 'autoplay; clipboard-write; encrypted-media; picture-in-picture; web-share; fullscreen');
          iframe.setAttribute('allowfullscreen', 'true');
          iframe.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
          iframe.onload = function() {
            rendered = true;
          };
          iframe.onerror = function() {
            document.getElementById('fb-fallback').style.display = 'flex';
            SmartXBridge.onFacebookError('Facebook blocked embedding for this video.');
          };
          wrap.appendChild(iframe);
        }

        window.fbAsyncInit = function() {
          if (window.FB) {
            FB.Event.subscribe('xfbml.render', function() {
              rendered = true;
            });
            FB.XFBML.parse(document.getElementById('fb-wrap'));
          }
        };

        var js = document.createElement('script');
        js.async = true;
        js.defer = true;
        js.crossOrigin = 'anonymous';
        js.src = 'https://connect.facebook.net/en_US/sdk.js#xfbml=1&version=v21.0';
        js.onerror = mountFallbackIframe;
        document.head.appendChild(js);

        setTimeout(function() {
          var hasIframe = document.querySelector('#fb-wrap iframe');
          if (!hasIframe) {
            mountFallbackIframe();
          }
        }, 3500);
      </script>
    </body>
    </html>
  """.trimIndent()
}
