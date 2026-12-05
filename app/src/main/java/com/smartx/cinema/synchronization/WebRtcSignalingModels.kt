package com.smartx.cinema.synchronization

enum class LiveStreamStatus {
  IDLE,
  REQUESTING_PERMISSION,
  STARTING,
  NEGOTIATING,
  STREAMING,
  PAUSED,
  RECONNECTING,
  ERROR,
}

enum class AudioCaptureMode {
  INTERNAL_PLAYBACK,
  VIDEO_ONLY_PERMISSION_DENIED,
  VIDEO_ONLY_API_UNSUPPORTED,
  VIDEO_ONLY_BLOCKED_BY_SOURCE,
  DISABLED,
}

enum class SignalType {
  WEBRTC_OFFER,
  WEBRTC_ANSWER,
  ICE_CANDIDATE,
  STREAM_STARTED,
  STREAM_PAUSED,
  STREAM_RESUMED,
  STREAM_STOPPED,
  STREAM_ERROR,
  VIEWER_DISCONNECTED,
  HOST_DISCONNECTED,
  STREAM_RECONNECT_REQUEST,
}

data class LiveStreamState(
  val status: LiveStreamStatus = LiveStreamStatus.IDLE,
  val streamId: String = "",
  val audioMode: AudioCaptureMode = AudioCaptureMode.DISABLED,
  val isViewerWebSocketOpen: Boolean = false,
  val isPeerConnected: Boolean = false,
  val isProtectedContentBlocked: Boolean = false,
  val videoWidth: Int = 1280,
  val videoHeight: Int = 720,
  val targetBitrateKbps: Int = 2500,
  val framesSent: Long = 0L,
  val packetLossPercent: Double = 0.0,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
) {
  val isActive: Boolean
    get() =
      status == LiveStreamStatus.STARTING ||
        status == LiveStreamStatus.NEGOTIATING ||
        status == LiveStreamStatus.STREAMING ||
        status == LiveStreamStatus.PAUSED ||
        status == LiveStreamStatus.RECONNECTING
}

data class OutboundSignalMessage(
  val type: SignalType,
  val streamId: String = "",
  val sdp: String = "",
  val candidate: String = "",
  val sdpMid: String = "",
  val sdpMLineIndex: Int = 0,
  val videoTitle: String = "",
  val platform: String = "",
  val audioEnabled: Boolean = false,
  val audioMode: String = "",
  val width: Int = 0,
  val height: Int = 0,
  val protectedContent: Boolean = false,
  val message: String = "",
  val timestampMs: Long = System.currentTimeMillis(),
) {
  fun toJson(): String {
    return CinemaJson.obj(
      "type" to type.name,
      "streamId" to streamId,
      "sdp" to sdp,
      "candidate" to candidate,
      "sdpMid" to sdpMid,
      "sdpMLineIndex" to sdpMLineIndex,
      "videoTitle" to videoTitle,
      "platform" to platform,
      "audioEnabled" to audioEnabled,
      "audioMode" to audioMode,
      "width" to width,
      "height" to height,
      "protectedContent" to protectedContent,
      "message" to message,
      "timestampMs" to timestampMs,
    )
  }
}

sealed interface InboundSignal {
  data class WebRtcAnswer(
    val streamId: String,
    val sdp: String,
  ) : InboundSignal

  data class IceCandidate(
    val streamId: String,
    val candidate: String,
    val sdpMid: String,
    val sdpMLineIndex: Int,
  ) : InboundSignal

  data class StreamReconnectRequest(
    val streamId: String,
    val reason: String,
  ) : InboundSignal

  data class ViewerDisconnected(
    val reason: String,
  ) : InboundSignal

  data object ViewerConnected : InboundSignal
}
