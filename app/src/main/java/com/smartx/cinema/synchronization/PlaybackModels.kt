package com.smartx.cinema.synchronization

enum class VideoPlatform {
  YOUTUBE,
  FACEBOOK,
}

enum class FacebookPlaybackStage {
  OFFICIAL_EMBED,
  DIRECT_PAGE_WEBVIEW,
  EXTERNAL_FALLBACK,
}

data class VideoMedia(
  val platform: VideoPlatform,
  val originalUrl: String,
  val resolvedUrl: String = originalUrl,
  val videoId: String,
  val embedUrl: String,
  val title: String,
  val compatibilityWarning: String? = null,
)

enum class SyncEventType {
  VIDEO_LOADED,
  VIDEO_CHANGED,
  PLAY,
  PAUSE,
  SEEK,
  VOLUME_CHANGED,
  PLAYBACK_POSITION,
  SESSION_ENDED,
}

enum class PlayerStatus {
  IDLE,
  LOADING,
  READY,
  PLAYING,
  PAUSED,
  BUFFERING,
  ENDED,
  ERROR,
}

data class SyncMessage(
  val type: SyncEventType,
  val platform: VideoPlatform? = null,
  val videoId: String = "",
  val originalUrl: String = "",
  val resolvedUrl: String = "",
  val embedUrl: String = "",
  val playbackMode: String = "",
  val title: String = "",
  val positionSec: Double = 0.0,
  val durationSec: Double = 0.0,
  val isPlaying: Boolean = false,
  val volume: Int = 100,
  val muted: Boolean = false,
  val warning: String? = null,
  val timestampMs: Long = System.currentTimeMillis(),
) {
  fun toJson(): String {
    return CinemaJson.obj(
      "type" to type.name,
      "platform" to (platform?.name ?: ""),
      "videoId" to videoId,
      "originalUrl" to originalUrl,
      "resolvedUrl" to resolvedUrl,
      "embedUrl" to embedUrl,
      "playbackMode" to playbackMode,
      "title" to title,
      "positionSec" to positionSec,
      "durationSec" to durationSec,
      "isPlaying" to isPlaying,
      "volume" to volume,
      "muted" to muted,
      "warning" to (warning ?: ""),
      "timestampMs" to timestampMs,
    )
  }
}

data class HostPlaybackState(
  val currentVideo: VideoMedia? = null,
  val status: PlayerStatus = PlayerStatus.IDLE,
  val positionSec: Double = 0.0,
  val durationSec: Double = 0.0,
  val volume: Int = 100,
  val isMuted: Boolean = false,
  val errorMessage: String? = null,
  val statusNotice: String? = null,
  val facebookStage: FacebookPlaybackStage = FacebookPlaybackStage.OFFICIAL_EMBED,
  val facebookApiConnected: Boolean = false,
  val playbackAttempt: Int = 0,
) {
  val isPlaying: Boolean
    get() = status == PlayerStatus.PLAYING
}
