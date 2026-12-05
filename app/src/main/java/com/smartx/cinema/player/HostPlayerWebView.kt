package com.smartx.cinema.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.smartx.cinema.synchronization.FacebookPlaybackStage
import com.smartx.cinema.synchronization.PlayerStatus
import com.smartx.cinema.synchronization.SyncCoordinator
import com.smartx.cinema.synchronization.VideoMedia
import com.smartx.cinema.synchronization.VideoPlatform

class HostWebPlayerController {
  private var webView: WebView? = null
  private var currentLoadKey: String? = null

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

  internal fun shouldLoad(loadKey: String): Boolean {
    if (currentLoadKey == loadKey) return false
    currentLoadKey = loadKey
    return true
  }

  internal fun resetLoadedKey() {
    currentLoadKey = null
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
        CinemaDebugLog.w("YouTube JS bridge error code=$errorCode")
        val message = VideoUrlParser.mapYouTubeErrorCode(errorCode)
        syncCoordinator.onPlayerStatusChanged(PlayerStatus.ERROR, message)
      }
    )
  }

  @JavascriptInterface
  fun onFacebookApiReady(durationSec: Double) {
    mainHandler(
      Runnable {
        CinemaDebugLog.d("Level 1 Facebook Embedded Video Player API ready (duration=$durationSec)")
        syncCoordinator.onFacebookApiReady(durationSec)
      }
    )
  }

  @JavascriptInterface
  fun onFacebookPlaybackEvent(eventName: String, positionSec: Double, durationSec: Double) {
    mainHandler(
      Runnable {
        val status =
          when (eventName) {
            "PLAYING" -> PlayerStatus.PLAYING
            "PAUSED" -> PlayerStatus.PAUSED
            "BUFFERING" -> PlayerStatus.BUFFERING
            "ENDED" -> PlayerStatus.ENDED
            else -> PlayerStatus.READY
          }
        syncCoordinator.onPlayerProgress(positionSec, durationSec)
        syncCoordinator.onPlayerStatusChanged(status)
      }
    )
  }

  @JavascriptInterface
  fun onFacebookEmbedFailed(reason: String) {
    mainHandler(
      Runnable {
        val state = syncCoordinator.playbackState.value
        if (
          state.currentVideo?.platform == VideoPlatform.FACEBOOK &&
            state.facebookStage == FacebookPlaybackStage.OFFICIAL_EMBED
        ) {
          CinemaDebugLog.w("Level 1 Facebook embed failed: $reason; falling back to Level 2 direct WebView")
          syncCoordinator.transitionFacebookStage(
            stage = FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW,
            notice = "$reason Switching to Direct Facebook Page Playback inside SmartX Cinema...",
          )
        }
      }
    )
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HostVideoWebView(
  video: VideoMedia?,
  facebookStage: FacebookPlaybackStage,
  playbackAttempt: Int,
  controller: HostWebPlayerController,
  syncCoordinator: SyncCoordinator,
  modifier: Modifier = Modifier,
) {
  val webViewRef = remember { arrayOfNulls<WebView>(1) }
  val customViewHolder = remember { arrayOfNulls<View>(1) }
  val customCallbackHolder = remember { arrayOfNulls<WebChromeClient.CustomViewCallback>(1) }

  DisposableEffect(Unit) {
    onDispose {
      customCallbackHolder[0]?.onCustomViewHidden()
      customCallbackHolder[0] = null
      customViewHolder[0] = null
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
      val rootContainer =
        FrameLayout(context).apply {
          setBackgroundColor(Color.parseColor("#090909"))
        }
      val fullscreenContainer =
        FrameLayout(context).apply {
          setBackgroundColor(Color.BLACK)
          visibility = View.GONE
        }

      val wv =
        WebView(context).apply {
          setBackgroundColor(Color.parseColor("#090909"))
          CookieManager.getInstance().setAcceptCookie(true)
          CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
          settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
          }

          webChromeClient =
            object : WebChromeClient() {
              override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null) {
                  callback?.onCustomViewHidden()
                  return
                }
                customCallbackHolder[0]?.onCustomViewHidden()
                customViewHolder[0]?.let { fullscreenContainer.removeView(it) }
                customViewHolder[0] = view
                customCallbackHolder[0] = callback
                fullscreenContainer.addView(
                  view,
                  FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                  ),
                )
                fullscreenContainer.visibility = View.VISIBLE
                this@apply.visibility = View.GONE
              }

              override fun onHideCustomView() {
                customViewHolder[0]?.let { fullscreenContainer.removeView(it) }
                customViewHolder[0] = null
                customCallbackHolder[0]?.onCustomViewHidden()
                customCallbackHolder[0] = null
                fullscreenContainer.visibility = View.GONE
                this@apply.visibility = View.VISIBLE
              }

              override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage != null) {
                  CinemaDebugLog.d(
                    "WebViewConsole[${consoleMessage.messageLevel()}]: ${consoleMessage.message()}"
                  )
                }
                return super.onConsoleMessage(consoleMessage)
              }
            }

          webViewClient =
            object : WebViewClient() {
              override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
              ): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: ""
                if (scheme == "http" || scheme == "https") {
                  return false
                }
                if (scheme == "intent") {
                  val fallbackUrl =
                    runCatching {
                      Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                        .getStringExtra("browser_fallback_url")
                    }.getOrNull()
                  if (
                    !fallbackUrl.isNullOrBlank() &&
                      (fallbackUrl.startsWith("https://") || fallbackUrl.startsWith("http://"))
                  ) {
                    CinemaDebugLog.d("Loading intent browser_fallback_url inside WebView")
                    view?.loadUrl(fallbackUrl)
                  }
                  return true
                }
                CinemaDebugLog.d("Blocked non-HTTP redirect scheme inside WebView: $scheme")
                return true
              }

              override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                val state = syncCoordinator.playbackState.value
                val currentVideo = state.currentVideo ?: return
                if (
                  currentVideo.platform == VideoPlatform.FACEBOOK &&
                    state.facebookStage == FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW
                ) {
                  val pageUrl = url ?: ""
                  if (pageUrl == "about:blank") return
                  val pageTitle = view?.title?.trim().orEmpty()
                  if (
                    pageTitle.isNotEmpty() &&
                      !pageTitle.equals("Facebook", ignoreCase = true) &&
                      !pageTitle.contains("Log in", ignoreCase = true)
                  ) {
                    syncCoordinator.updateTitleFromPlayer(pageTitle)
                  }
                  if (VideoUrlParser.isFacebookLoginUrl(pageUrl)) {
                    CinemaDebugLog.d("Level 2 WebView landed on Facebook login page")
                    syncCoordinator.setStatusNotice(
                      "Facebook video requires authentication. Sign in below inside SmartX Cinema, or use Open in Browser."
                    )
                  } else if (state.status != PlayerStatus.ERROR) {
                    syncCoordinator.onPlayerStatusChanged(PlayerStatus.READY)
                  }
                }
              }

              override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
              ) {
                val url = request?.url?.toString() ?: ""
                val isMain = request?.isForMainFrame == true
                val code = error?.errorCode ?: 0
                val desc = error?.description?.toString() ?: "connection error"
                if (code == ERROR_UNSUPPORTED_SCHEME || desc.contains("ERR_ABORTED", ignoreCase = true)) {
                  return
                }
                CinemaDebugLog.w("WebView error main=$isMain code=$code desc=$desc")

                val state = syncCoordinator.playbackState.value
                val currentVideo = state.currentVideo ?: return
                if (currentVideo.platform == VideoPlatform.YOUTUBE) {
                  if (isMain) {
                    syncCoordinator.onPlayerStatusChanged(
                      PlayerStatus.ERROR,
                      "Network error loading video player ($desc).",
                    )
                  }
                  return
                }

                when (state.facebookStage) {
                  FacebookPlaybackStage.OFFICIAL_EMBED -> {
                    if (
                      isMain ||
                        url.contains("facebook.com/plugins/video.php") ||
                        url.contains("connect.facebook.net")
                    ) {
                      syncCoordinator.transitionFacebookStage(
                        stage = FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW,
                        notice =
                          "Official Facebook embed unavailable ($desc). Switching to Direct Facebook Page Playback...",
                      )
                    }
                  }
                  FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW -> {
                    if (isMain) {
                      val friendly =
                        if (
                          code == ERROR_HOST_LOOKUP ||
                            code == ERROR_CONNECT ||
                            code == ERROR_TIMEOUT
                        ) {
                          "Network connection failed ($desc)."
                        } else {
                          "WebView playback failed ($desc)."
                        }
                      syncCoordinator.transitionFacebookStage(
                        stage = FacebookPlaybackStage.EXTERNAL_FALLBACK,
                        notice = "Browser fallback available.",
                        errorMessage = friendly,
                      )
                    }
                  }
                  FacebookPlaybackStage.EXTERNAL_FALLBACK -> Unit
                }
              }

              override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?,
              ) {
                val url = request?.url?.toString() ?: ""
                val status = errorResponse?.statusCode ?: 0
                if (status < 400) return
                val isMain = request?.isForMainFrame == true
                CinemaDebugLog.w("WebView HTTP error main=$isMain status=$status")

                val state = syncCoordinator.playbackState.value
                if (state.currentVideo?.platform != VideoPlatform.FACEBOOK) return

                when (state.facebookStage) {
                  FacebookPlaybackStage.OFFICIAL_EMBED -> {
                    if (
                      url.contains("facebook.com/plugins/video.php") ||
                        url.contains("connect.facebook.net")
                    ) {
                      syncCoordinator.transitionFacebookStage(
                        stage = FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW,
                        notice =
                          "This video cannot be embedded (HTTP $status). Opening Direct Facebook Page Playback...",
                      )
                    }
                  }
                  FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW -> {
                    if (isMain) {
                      val msg =
                        when (status) {
                          404, 410 -> "Video is unavailable (HTTP $status)."
                          401, 403 -> "Facebook video requires authentication or blocked playback (HTTP $status)."
                          else -> "WebView playback failed (HTTP $status)."
                        }
                      syncCoordinator.transitionFacebookStage(
                        stage = FacebookPlaybackStage.EXTERNAL_FALLBACK,
                        notice = "Browser fallback available.",
                        errorMessage = msg,
                      )
                    }
                  }
                  FacebookPlaybackStage.EXTERNAL_FALLBACK -> Unit
                }
              }

              override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
              ): Boolean {
                val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                  detail?.didCrash() == true
                } else {
                  false
                }
                CinemaDebugLog.w("WebView render process gone didCrash=$crashed")
                val state = syncCoordinator.playbackState.value
                if (state.currentVideo?.platform == VideoPlatform.FACEBOOK) {
                  syncCoordinator.transitionFacebookStage(
                    stage = FacebookPlaybackStage.EXTERNAL_FALLBACK,
                    notice = "Browser fallback available.",
                    errorMessage = "WebView playback failed (renderer restarted). Retry or open in browser.",
                  )
                } else {
                  syncCoordinator.onPlayerStatusChanged(
                    PlayerStatus.ERROR,
                    "Video player renderer stopped. Reload video to recover.",
                  )
                }
                return true
              }
            }

          addJavascriptInterface(
            SmartXHostJsBridge(syncCoordinator) { post(it) },
            "SmartXBridge",
          )
        }

      rootContainer.addView(
        wv,
        FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT,
        ),
      )
      rootContainer.addView(
        fullscreenContainer,
        FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT,
        ),
      )

      controller.attach(wv)
      webViewRef[0] = wv
      rootContainer
    },
  )

  LaunchedEffect(
    video?.platform,
    video?.videoId,
    video?.resolvedUrl,
    video?.embedUrl,
    facebookStage,
    playbackAttempt,
  ) {
    val wv = webViewRef[0] ?: return@LaunchedEffect
    if (video == null) {
      controller.resetLoadedKey()
      wv.loadUrl("about:blank")
      return@LaunchedEffect
    }
    val key =
      "${video.platform}:${video.videoId}:${video.resolvedUrl}:$facebookStage:$playbackAttempt"
    if (!controller.shouldLoad(key)) return@LaunchedEffect

    val curState = syncCoordinator.playbackState.value
    when (video.platform) {
      VideoPlatform.YOUTUBE -> {
        CinemaDebugLog.d("Loading YouTube Host IFrame Player id=${video.videoId}")
        val html =
          buildYouTubeHostHtml(
            videoId = video.videoId,
            initialPositionSec = curState.positionSec,
            autoPlay = curState.isPlaying,
            initialVolume = curState.volume,
            initialMuted = curState.isMuted,
          )
        wv.loadDataWithBaseURL("$HOST_APP_ORIGIN/", html, "text/html", "utf-8", null)
      }
      VideoPlatform.FACEBOOK -> {
        when (facebookStage) {
          FacebookPlaybackStage.OFFICIAL_EMBED -> {
            CinemaDebugLog.d("Level 1: Loading Meta Official Embedded Video Player")
            val targetHref = video.resolvedUrl.ifBlank { video.originalUrl }
            val html =
              buildFacebookHostHtml(
                videoHref = targetHref,
                initialPositionSec = curState.positionSec,
                autoPlay = curState.isPlaying,
                initialVolume = curState.volume,
                initialMuted = curState.isMuted,
              )
            wv.loadDataWithBaseURL("$HOST_APP_ORIGIN/", html, "text/html", "utf-8", null)
          }
          FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW -> {
            val directTarget = video.resolvedUrl.ifBlank { video.originalUrl }
            CinemaDebugLog.d("Level 2: Loading direct Facebook page inside Host WebView")
            wv.loadUrl(directTarget)
          }
          FacebookPlaybackStage.EXTERNAL_FALLBACK -> {
            CinemaDebugLog.d("Level 3: Showing external browser fallback UI")
            wv.stopLoading()
            wv.loadUrl("about:blank")
          }
        }
      }
    }
  }
}
