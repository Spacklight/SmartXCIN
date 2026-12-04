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
    val hadPrevious = _playbackState.value.currentVideo != null
    _playbackState.value =
      _playbackState.value.copy(
        currentVideo = video,
        status = PlayerStatus.LOADING,
        positionSec = 0.0,
        durationSec = 0.0,
        errorMessage = null,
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
      _playbackState.value.copy(status = status, errorMessage = errorMessage)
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
      embedUrl = video.embedUrl,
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

  private fun emitSync(type: SyncEventType) {
    val state = _playbackState.value
    val video = state.currentVideo
    _outboundEvents.tryEmit(
      SyncMessage(
        type = type,
        platform = video?.platform,
        videoId = video?.videoId ?: "",
        originalUrl = video?.originalUrl ?: "",
        embedUrl = video?.embedUrl ?: "",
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
