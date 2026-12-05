package com.smartx.cinema.synchronization

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth for Host-to-Viewer playback synchronization.
 * Ensures Host remains authoritative and prevents feedback loops.
 */
class SyncCoordinator {

  private val _playbackState = MutableStateFlow(HostPlaybackState())
  val playbackState: StateFlow<HostPlaybackState> = _playbackState.asStateFlow()

  private val _outboundEvents = MutableSharedFlow<SyncMessage>(extraBufferCapacity = 64)
  val outboundEvents: SharedFlow<SyncMessage> = _outboundEvents.asSharedFlow()

  private var lastHeartbeatAtMs: Long = 0L

  fun loadVideo(video: VideoMedia) {
    val prev = _playbackState.value
    val hadPrevious = prev.currentVideo != null
    _playbackState.value =
      prev.copy(
        currentVideo = video,
        status = PlayerStatus.LOADING,
        positionSec = 0.0,
        durationSec = 0.0,
        errorMessage = null,
        statusNotice =
          if (video.platform == VideoPlatform.FACEBOOK) {
            "Facebook video is loading via official embed..."
          } else {
            null
          },
        facebookStage = FacebookPlaybackStage.OFFICIAL_EMBED,
        facebookApiConnected = false,
        playbackAttempt = prev.playbackAttempt + 1,
      )
    val eventType = if (hadPrevious) SyncEventType.VIDEO_CHANGED else SyncEventType.VIDEO_LOADED
    emitSync(eventType)
  }

  fun updateTitleFromPlayer(title: String) {
    val current = _playbackState.value.currentVideo ?: return
    val cleaned = title.trim()
    if (cleaned.isNotEmpty() && cleaned != current.title) {
      _playbackState.value =
        _playbackState.value.copy(currentVideo = current.copy(title = cleaned))
    }
  }

  fun onHostPlay(positionSec: Double? = null) {
    val pos = positionSec ?: _playbackState.value.positionSec
    _playbackState.value =
      _playbackState.value.copy(
        status = PlayerStatus.PLAYING,
        positionSec = pos,
        errorMessage = null,
      )
    emitSync(SyncEventType.PLAY)
  }

  fun onHostPause(positionSec: Double? = null) {
    val pos = positionSec ?: _playbackState.value.positionSec
    _playbackState.value =
      _playbackState.value.copy(
        status = PlayerStatus.PAUSED,
        positionSec = pos,
      )
    emitSync(SyncEventType.PAUSE)
  }

  fun onHostSeek(targetSec: Double) {
    val clamped = targetSec.coerceAtLeast(0.0)
    _playbackState.value = _playbackState.value.copy(positionSec = clamped)
    emitSync(SyncEventType.SEEK)
  }

  fun onHostVolumeChanged(volume: Int, muted: Boolean = _playbackState.value.isMuted) {
    val clamped = volume.coerceIn(0, 100)
    _playbackState.value = _playbackState.value.copy(volume = clamped, isMuted = muted)
    emitSync(SyncEventType.VOLUME_CHANGED)
  }

  fun onPlayerReady(durationSec: Double) {
    val current = _playbackState.value
    _playbackState.value =
      current.copy(
        status = if (current.status == PlayerStatus.LOADING) PlayerStatus.READY else current.status,
        durationSec = durationSec.coerceAtLeast(0.0),
        errorMessage = null,
      )
  }

  fun onFacebookApiReady(durationSec: Double) {
    val current = _playbackState.value
    if (current.currentVideo?.platform != VideoPlatform.FACEBOOK) return
    _playbackState.value =
      current.copy(
        status = PlayerStatus.READY,
        durationSec = durationSec.coerceAtLeast(0.0),
        facebookStage = FacebookPlaybackStage.OFFICIAL_EMBED,
        facebookApiConnected = true,
        statusNotice = "Facebook Embedded Player connected with synchronized playback controls.",
        errorMessage = null,
      )
  }

  fun transitionFacebookStage(
    stage: FacebookPlaybackStage,
    notice: String? = null,
    errorMessage: String? = null,
  ) {
    val current = _playbackState.value
    if (current.currentVideo?.platform != VideoPlatform.FACEBOOK) return
    if (current.facebookStage == stage && errorMessage == null && notice == current.statusNotice) {
      return
    }
    val nextStatus =
      when (stage) {
        FacebookPlaybackStage.OFFICIAL_EMBED -> PlayerStatus.LOADING
        FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW -> PlayerStatus.LOADING
        FacebookPlaybackStage.EXTERNAL_FALLBACK -> PlayerStatus.ERROR
      }
    val warningText =
      when (stage) {
        FacebookPlaybackStage.OFFICIAL_EMBED -> current.currentVideo.compatibilityWarning
        FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW ->
          "Direct Facebook Page Playback active inside Host WebView. Facebook does not provide remote sync controls for full web pages."
        FacebookPlaybackStage.EXTERNAL_FALLBACK ->
          "External playback opens outside SmartX Cinema and does not support SmartX Cinema's synchronized playback controls."
      }
    val updatedVideo = current.currentVideo.copy(compatibilityWarning = warningText)
    _playbackState.value =
      current.copy(
        currentVideo = updatedVideo,
        status = nextStatus,
        facebookStage = stage,
        facebookApiConnected =
          if (stage == FacebookPlaybackStage.OFFICIAL_EMBED) current.facebookApiConnected else false,
        statusNotice = notice,
        errorMessage = errorMessage,
        playbackAttempt = current.playbackAttempt + 1,
      )
    emitSync(SyncEventType.VIDEO_CHANGED)
  }

  fun retryFacebookPlayback() {
    val current = _playbackState.value
    val video = current.currentVideo ?: return
    if (video.platform != VideoPlatform.FACEBOOK) return
    _playbackState.value =
      current.copy(
        currentVideo =
          video.copy(
            compatibilityWarning =
              "SmartX Cinema tries Meta's official Embedded Video Player first and falls back to Direct Facebook Page Playback if embedding is blocked."
          ),
        status = PlayerStatus.LOADING,
        facebookStage = FacebookPlaybackStage.OFFICIAL_EMBED,
        facebookApiConnected = false,
        statusNotice = "Retrying Facebook video inside SmartX Cinema...",
        errorMessage = null,
        playbackAttempt = current.playbackAttempt + 1,
      )
    emitSync(SyncEventType.VIDEO_CHANGED)
  }

  fun setStatusNotice(notice: String?) {
    _playbackState.value = _playbackState.value.copy(statusNotice = notice)
  }

  fun onPlayerProgress(positionSec: Double, durationSec: Double) {
    val current = _playbackState.value
    _playbackState.value =
      current.copy(
        positionSec = positionSec.coerceAtLeast(0.0),
        durationSec = if (durationSec > 0.0) durationSec else current.durationSec,
      )
    val now = System.currentTimeMillis()
    if (current.isPlaying && now - lastHeartbeatAtMs >= 4_000L) {
      lastHeartbeatAtMs = now
      emitSync(SyncEventType.PLAYBACK_POSITION)
    }
  }

  fun onPlayerStatusChanged(status: PlayerStatus, errorMessage: String? = null) {
    val prev = _playbackState.value.status
    _playbackState.value =
      _playbackState.value.copy(
        status = status,
        errorMessage = errorMessage,
        statusNotice =
          if (status == PlayerStatus.READY && _playbackState.value.facebookStage == FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW && _playbackState.value.statusNotice?.contains("authentication", ignoreCase = true) != true) {
            "Playing direct Facebook page in Host WebView. Tap play inside the page if needed."
          } else if (status == PlayerStatus.PLAYING) {
            null
          } else {
            _playbackState.value.statusNotice
          },
      )
    if (status == PlayerStatus.PLAYING && prev != PlayerStatus.PLAYING) {
      emitSync(SyncEventType.PLAY)
    } else if (status == PlayerStatus.PAUSED && prev == PlayerStatus.PLAYING) {
      emitSync(SyncEventType.PAUSE)
    }
  }

  fun notifySessionEnded() {
    _playbackState.value =
      _playbackState.value.copy(status = PlayerStatus.PAUSED)
    _outboundEvents.tryEmit(
      SyncMessage(
        type = SyncEventType.SESSION_ENDED,
        timestampMs = System.currentTimeMillis(),
      )
    )
  }

  fun buildSnapshotMessage(): SyncMessage? {
    val state = _playbackState.value
    val video = state.currentVideo ?: return null
    return SyncMessage(
      type = SyncEventType.VIDEO_LOADED,
      platform = video.platform,
      videoId = video.videoId,
      originalUrl = video.originalUrl,
      resolvedUrl = video.resolvedUrl,
      embedUrl = video.embedUrl,
      playbackMode = resolvePlaybackMode(state),
      title = video.title,
      positionSec = state.positionSec,
      durationSec = state.durationSec,
      isPlaying = state.isPlaying,
      volume = state.volume,
      muted = state.isMuted,
      warning = video.compatibilityWarning,
      timestampMs = System.currentTimeMillis(),
    )
  }

  private fun resolvePlaybackMode(state: HostPlaybackState): String {
    val video = state.currentVideo ?: return ""
    return when (video.platform) {
      VideoPlatform.YOUTUBE -> "YOUTUBE"
      VideoPlatform.FACEBOOK ->
        when (state.facebookStage) {
          FacebookPlaybackStage.OFFICIAL_EMBED -> "FACEBOOK_EMBED"
          FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW -> "FACEBOOK_DIRECT_WEBVIEW"
          FacebookPlaybackStage.EXTERNAL_FALLBACK -> "FACEBOOK_EXTERNAL_FALLBACK"
        }
    }
  }

  private fun emitSync(type: SyncEventType) {
    val state = _playbackState.value
    val video = state.currentVideo
    _outboundEvents.tryEmit(
      SyncMessage(
        type = type,
        platform = video?.platform,
        videoId = video?.videoId ?: "",
        originalUrl = video?.originalUrl ?: "",
        resolvedUrl = video?.resolvedUrl ?: "",
        embedUrl = video?.embedUrl ?: "",
        playbackMode = resolvePlaybackMode(state),
        title = video?.title ?: "",
        positionSec = state.positionSec,
        durationSec = state.durationSec,
        isPlaying = state.isPlaying,
        volume = state.volume,
        muted = state.isMuted,
        warning = video?.compatibilityWarning,
        timestampMs = System.currentTimeMillis(),
      )
    )
  }
}
