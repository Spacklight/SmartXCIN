package com.smartx.cinema.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartx.cinema.SmartXCinemaApp
import com.smartx.cinema.network.NetworkStatus
import com.smartx.cinema.player.CinemaDebugLog
import com.smartx.cinema.player.RecentVideoEntry
import com.smartx.cinema.player.VideoParseResult
import com.smartx.cinema.player.VideoUrlParser
import com.smartx.cinema.security.SecurityCredentialsState
import com.smartx.cinema.server.ServerStatus
import com.smartx.cinema.synchronization.HostPlaybackState
import com.smartx.cinema.synchronization.LiveStreamState
import com.smartx.cinema.synchronization.VideoMedia
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class VideoSourceTab {
  YOUTUBE_BROWSER,
  YOUTUBE_URL,
  FACEBOOK_URL,
}

data class CinemaUiState(
  val serverStatus: ServerStatus = ServerStatus.Stopped,
  val networkStatus: NetworkStatus = NetworkStatus(),
  val securityState: SecurityCredentialsState = SecurityCredentialsState(),
  val playbackState: HostPlaybackState = HostPlaybackState(),
  val recentVideos: List<RecentVideoEntry> = emptyList(),
  val selectedSourceTab: VideoSourceTab = VideoSourceTab.YOUTUBE_URL,
  val youtubeUrlInput: String = "",
  val facebookUrlInput: String = "",
  val urlErrorMessage: String? = null,
  val browserDetectedUrl: String? = null,
  val browserDetectedTitle: String? = null,
  val qrRemainingSeconds: Long = 0L,
  val isPlayerFullscreen: Boolean = false,
  val liveStreamState: LiveStreamState = LiveStreamState(),
  val isStageActivityVisible: Boolean = false,
)

class CinemaViewModel(application: Application) : AndroidViewModel(application) {

  val hostManager = (application as SmartXCinemaApp).hostManager

  private data class LocalFormState(
    val selectedSourceTab: VideoSourceTab = VideoSourceTab.YOUTUBE_URL,
    val youtubeUrlInput: String = "",
    val facebookUrlInput: String = "",
    val urlErrorMessage: String? = null,
    val browserDetectedUrl: String? = null,
    val browserDetectedTitle: String? = null,
    val qrRemainingSeconds: Long = 300L,
    val isPlayerFullscreen: Boolean = false,
  )

  private val formState = MutableStateFlow(LocalFormState())

  val uiState: StateFlow<CinemaUiState> =
    combine(
      hostManager.localServer.serverStatus,
      hostManager.networkDiscoveryManager.networkStatus,
      hostManager.securityManager.state,
      hostManager.syncCoordinator.playbackState,
      hostManager.recentVideosRepository.recentVideos,
      hostManager.signalingCoordinator.streamState,
      hostManager.stageActivityVisible,
      formState,
    ) { arr ->
      @Suppress("UNCHECKED_CAST")
      val local = arr[7] as LocalFormState
      CinemaUiState(
        serverStatus = arr[0] as ServerStatus,
        networkStatus = arr[1] as NetworkStatus,
        securityState = arr[2] as SecurityCredentialsState,
        playbackState = arr[3] as HostPlaybackState,
        recentVideos = arr[4] as List<RecentVideoEntry>,
        liveStreamState = arr[5] as LiveStreamState,
        isStageActivityVisible = arr[6] as Boolean,
        selectedSourceTab = local.selectedSourceTab,
        youtubeUrlInput = local.youtubeUrlInput,
        facebookUrlInput = local.facebookUrlInput,
        urlErrorMessage = local.urlErrorMessage,
        browserDetectedUrl = local.browserDetectedUrl,
        browserDetectedTitle = local.browserDetectedTitle,
        qrRemainingSeconds = local.qrRemainingSeconds,
        isPlayerFullscreen = local.isPlayerFullscreen,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = CinemaUiState(),
    )

  init {
    hostManager.networkDiscoveryManager.refreshNow()
    viewModelScope.launch {
      while (isActive) {
        val expiresAt = hostManager.securityManager.state.value.qrExpiresAtMs
        val rem = ((expiresAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        formState.update { it.copy(qrRemainingSeconds = rem) }
        delay(1_000L)
      }
    }
  }

  fun startServer() {
    hostManager.startHostServer()
  }

  fun stopServer() {
    hostManager.stopHostServer()
  }

  fun refreshNetwork() {
    hostManager.networkDiscoveryManager.refreshNow()
  }

  fun selectSourceTab(tab: VideoSourceTab) {
    formState.update { it.copy(selectedSourceTab = tab, urlErrorMessage = null) }
  }

  fun updateYoutubeUrlInput(value: String) {
    formState.update { it.copy(youtubeUrlInput = value, urlErrorMessage = null) }
  }

  fun updateFacebookUrlInput(value: String) {
    formState.update { it.copy(facebookUrlInput = value, urlErrorMessage = null) }
  }

  fun clearUrlError() {
    formState.update { it.copy(urlErrorMessage = null) }
  }

  fun onBrowserVisitedUrl(url: String?, title: String?) {
    if (url.isNullOrBlank()) return
    when (VideoUrlParser.parseYouTubeUrl(url)) {
      is VideoParseResult.Valid -> {
        formState.update {
          it.copy(
            browserDetectedUrl = url,
            browserDetectedTitle = title?.removeSuffix(" - YouTube")?.trim(),
          )
        }
      }
      is VideoParseResult.Invalid -> {
        // Keep previous valid video or clear if navigated away from watch/shorts
        if (!url.contains("watch") && !url.contains("/shorts/")) {
          formState.update { it.copy(browserDetectedUrl = null, browserDetectedTitle = null) }
        }
      }
    }
  }

  fun submitYoutubeUrl(onLoaded: () -> Unit) {
    when (val res = VideoUrlParser.parseYouTubeUrl(formState.value.youtubeUrlInput)) {
      is VideoParseResult.Valid -> {
        loadMedia(res.media)
        onLoaded()
      }
      is VideoParseResult.Invalid -> {
        formState.update { it.copy(urlErrorMessage = res.message) }
      }
    }
  }

  fun submitFacebookUrl(onLoaded: () -> Unit) {
    val raw = formState.value.facebookUrlInput
    when (val initial = VideoUrlParser.parseFacebookUrl(raw)) {
      is VideoParseResult.Invalid -> {
        formState.update { it.copy(urlErrorMessage = initial.message) }
      }
      is VideoParseResult.Valid -> {
        viewModelScope.launch {
          val canonicalUrl = VideoUrlParser.resolveFacebookCanonicalUrl(raw)
          val resolved =
            VideoUrlParser.parseFacebookUrl(
              rawInput = canonicalUrl,
              preservedOriginalUrl = initial.media.originalUrl,
            )
          val media = (resolved as? VideoParseResult.Valid)?.media ?: initial.media
          loadMedia(media)
          onLoaded()

          // Non-blocking framing header check: if Meta explicitly forbids iframe framing
          // (X-Frame-Options: DENY/SAMEORIGIN or frame-ancestors 'none'/'self'), skip waiting for
          // Level 1 SDK timeout and switch immediately to Level 2 Direct Facebook Page Playback.
          val blockedReason = VideoUrlParser.checkFacebookEmbedAvailability(media.embedUrl)
          val current = hostManager.syncCoordinator.playbackState.value
          if (
            blockedReason != null &&
              current.currentVideo?.originalUrl == media.originalUrl &&
              current.facebookStage == com.smartx.cinema.synchronization.FacebookPlaybackStage.OFFICIAL_EMBED &&
              !current.facebookApiConnected
          ) {
            CinemaDebugLog.w("Level 1 embed preflight blocked ($blockedReason); transitioning to Level 2 direct WebView")
            hostManager.syncCoordinator.transitionFacebookStage(
              stage = com.smartx.cinema.synchronization.FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW,
              notice = "$blockedReason Opening direct Facebook page inside SmartX Cinema...",
            )
          }
        }
      }
    }
  }

  fun retryFacebookPlayback() {
    hostManager.playerController.resetLoadedKey()
    hostManager.syncCoordinator.retryFacebookPlayback()
  }

  fun switchToDirectFacebookPlayback() {
    hostManager.syncCoordinator.transitionFacebookStage(
      stage = com.smartx.cinema.synchronization.FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW,
      notice = "Switched to Direct Facebook Page Playback inside SmartX Cinema.",
    )
  }

  fun loadBrowserDetectedVideo(onLoaded: () -> Unit) {
    val url = formState.value.browserDetectedUrl ?: return
    val detectedTitle = formState.value.browserDetectedTitle
    when (val res = VideoUrlParser.parseYouTubeUrl(url)) {
      is VideoParseResult.Valid -> {
        val media =
          if (!detectedTitle.isNullOrBlank()) res.media.copy(title = detectedTitle) else res.media
        loadMedia(media)
        onLoaded()
      }
      is VideoParseResult.Invalid -> {
        formState.update { it.copy(urlErrorMessage = res.message) }
      }
    }
  }

  fun loadRecentVideo(entry: RecentVideoEntry, onLoaded: () -> Unit) {
    when (entry.platform) {
      com.smartx.cinema.synchronization.VideoPlatform.YOUTUBE -> {
        val result = VideoUrlParser.parseYouTubeUrl(entry.url)
        if (result is VideoParseResult.Valid) {
          val media =
            if (entry.title.isNotBlank()) result.media.copy(title = entry.title) else result.media
          loadMedia(media)
          onLoaded()
        }
      }
      com.smartx.cinema.synchronization.VideoPlatform.FACEBOOK -> {
        formState.update { it.copy(facebookUrlInput = entry.url, urlErrorMessage = null) }
        submitFacebookUrl(onLoaded)
      }
    }
  }

  private fun loadMedia(media: VideoMedia) {
    formState.update { it.copy(urlErrorMessage = null) }
    hostManager.syncCoordinator.loadVideo(media)
    viewModelScope.launch {
      hostManager.recentVideosRepository.recordVideo(
        url = media.originalUrl,
        title = media.title,
        platform = media.platform,
      )
    }
  }

  fun playVideo() {
    hostManager.playerController.play()
    hostManager.syncCoordinator.onHostPlay()
  }

  fun pauseVideo() {
    hostManager.playerController.pause()
    hostManager.syncCoordinator.onHostPause()
  }

  fun seekTo(seconds: Double) {
    val clamped = seconds.coerceAtLeast(0.0)
    hostManager.playerController.seekTo(clamped)
    hostManager.syncCoordinator.onHostSeek(clamped)
  }

  fun seekRelative(deltaSeconds: Double) {
    val cur = uiState.value.playbackState.positionSec
    val dur = uiState.value.playbackState.durationSec
    val target =
      if (dur > 0.0) (cur + deltaSeconds).coerceIn(0.0, dur)
      else (cur + deltaSeconds).coerceAtLeast(0.0)
    seekTo(target)
  }

  fun setVolume(volume: Int) {
    val v = volume.coerceIn(0, 100)
    val muted = v == 0
    hostManager.playerController.setVolume(v, muted)
    hostManager.syncCoordinator.onHostVolumeChanged(v, muted)
  }

  fun toggleMute() {
    val current = uiState.value.playbackState
    val nextMuted = !current.isMuted
    hostManager.playerController.setVolume(current.volume, nextMuted)
    hostManager.syncCoordinator.onHostVolumeChanged(current.volume, nextMuted)
  }

  fun setFullscreen(fullscreen: Boolean) {
    formState.update { it.copy(isPlayerFullscreen = fullscreen) }
  }

  fun regenerateCredentials() {
    hostManager.securityManager.rotateCredentials()
  }

  fun setQrTtlSeconds(seconds: Long) {
    hostManager.securityManager.setQrTtlSeconds(seconds)
  }

  fun disconnectViewer() {
    hostManager.localServer.kickActiveViewer()
  }

  fun startLiveStream(projectionPermissionData: Intent) {
    hostManager.startLiveStream(projectionPermissionData)
  }

  fun onMediaProjectionCancelled() {
    hostManager.signalingCoordinator.updateState {
      it.copy(
        status = com.smartx.cinema.synchronization.LiveStreamStatus.IDLE,
        statusMessage = "Screen capture permission was cancelled. Playback remains local on Host.",
      )
    }
  }

  fun stopLiveStream() {
    hostManager.stopLiveStream("Host stopped live streaming.")
  }

  fun reconnectLiveStream() {
    hostManager.reconnectLiveStream()
  }
}
