package com.smartx.cinema.synchronization

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Pure-Kotlin bidirectional signaling coordinator bridging the embedded Ktor WebSocket server and
 * the Host WebRTC pipeline. Keeps Host state authoritative and tracks Viewer socket connectivity.
 */
class WebRtcSignalingCoordinator {

  private val _streamState = MutableStateFlow(LiveStreamState())
  val streamState: StateFlow<LiveStreamState> = _streamState.asStateFlow()

  private val _outboundSignals = MutableSharedFlow<OutboundSignalMessage>(extraBufferCapacity = 128)
  val outboundSignals: SharedFlow<OutboundSignalMessage> = _outboundSignals.asSharedFlow()

  private val _inboundSignals = MutableSharedFlow<InboundSignal>(extraBufferCapacity = 128)
  val inboundSignals: SharedFlow<InboundSignal> = _inboundSignals.asSharedFlow()

  @Volatile private var lastActiveOffer: OutboundSignalMessage? = null

  fun updateState(transform: (LiveStreamState) -> LiveStreamState) {
    _streamState.update(transform)
  }

  fun onViewerWebSocketOpened() {
    _streamState.update { it.copy(isViewerWebSocketOpen = true) }
    _inboundSignals.tryEmit(InboundSignal.ViewerConnected)
  }

  fun onViewerWebSocketClosed(reason: String = "Viewer WebSocket disconnected") {
    _streamState.update {
      it.copy(
        isViewerWebSocketOpen = false,
        isPeerConnected = false,
      )
    }
    _inboundSignals.tryEmit(InboundSignal.ViewerDisconnected(reason))
  }

  fun sendOffer(
    streamId: String,
    sdp: String,
    videoTitle: String,
    platform: String,
    audioEnabled: Boolean,
    width: Int,
    height: Int,
  ) {
    val msg =
      OutboundSignalMessage(
        type = SignalType.WEBRTC_OFFER,
        streamId = streamId,
        sdp = sdp,
        videoTitle = videoTitle,
        platform = platform,
        audioEnabled = audioEnabled,
        width = width,
        height = height,
      )
    lastActiveOffer = msg
    _outboundSignals.tryEmit(msg)
  }

  fun sendIceCandidate(
    streamId: String,
    candidate: String,
    sdpMid: String,
    sdpMLineIndex: Int,
  ) {
    _outboundSignals.tryEmit(
      OutboundSignalMessage(
        type = SignalType.ICE_CANDIDATE,
        streamId = streamId,
        candidate = candidate,
        sdpMid = sdpMid,
        sdpMLineIndex = sdpMLineIndex,
      )
    )
  }

  fun notifyStreamStarted(
    streamId: String,
    videoTitle: String,
    platform: String,
    audioEnabled: Boolean,
    audioMode: AudioCaptureMode,
    width: Int,
    height: Int,
    message: String = "Live cinema stream active.",
  ) {
    _streamState.update {
      it.copy(
        status = LiveStreamStatus.STREAMING,
        streamId = streamId,
        audioMode = audioMode,
        videoWidth = width,
        videoHeight = height,
        isProtectedContentBlocked = false,
        statusMessage = message,
        errorMessage = null,
      )
    }
    _outboundSignals.tryEmit(
      OutboundSignalMessage(
        type = SignalType.STREAM_STARTED,
        streamId = streamId,
        videoTitle = videoTitle,
        platform = platform,
        audioEnabled = audioEnabled,
        audioMode = audioMode.name,
        width = width,
        height = height,
        message = message,
      )
    )
  }

  fun notifyStreamPaused(streamId: String, message: String = "Host paused playback.") {
    _streamState.update {
      if (!it.isActive) it
      else it.copy(status = LiveStreamStatus.PAUSED, statusMessage = message)
    }
    _outboundSignals.tryEmit(
      OutboundSignalMessage(
        type = SignalType.STREAM_PAUSED,
        streamId = streamId,
        message = message,
      )
    )
  }

  fun notifyStreamResumed(streamId: String, message: String = "Live cinema stream resumed.") {
    _streamState.update {
      if (!it.isActive) it
      else it.copy(status = LiveStreamStatus.STREAMING, statusMessage = message)
    }
    _outboundSignals.tryEmit(
      OutboundSignalMessage(
        type = SignalType.STREAM_RESUMED,
        streamId = streamId,
        message = message,
      )
    )
  }

  fun notifyStreamStopped(reason: String = "Host stopped live streaming.") {
    val prevId = _streamState.value.streamId
    lastActiveOffer = null
    _streamState.update {
      LiveStreamState(
        isViewerWebSocketOpen = it.isViewerWebSocketOpen,
        statusMessage = reason,
      )
    }
    _outboundSignals.tryEmit(
      OutboundSignalMessage(
        type = SignalType.STREAM_STOPPED,
        streamId = prevId,
        message = reason,
      )
    )
  }

  fun notifyStreamError(
    error: String,
    protectedContent: Boolean = false,
  ) {
    val prevId = _streamState.value.streamId
    lastActiveOffer = null
    _streamState.update {
      it.copy(
        status = LiveStreamStatus.ERROR,
        isPeerConnected = false,
        isProtectedContentBlocked = protectedContent,
        errorMessage = error,
      )
    }
    _outboundSignals.tryEmit(
      OutboundSignalMessage(
        type = SignalType.STREAM_ERROR,
        streamId = prevId,
        protectedContent = protectedContent,
        message = error,
      )
    )
  }

  fun notifyHostDisconnected(reason: String = "Host ended the screening session.") {
    val prevId = _streamState.value.streamId
    lastActiveOffer = null
    _streamState.update { LiveStreamState(statusMessage = reason) }
    _outboundSignals.tryEmit(
      OutboundSignalMessage(
        type = SignalType.HOST_DISCONNECTED,
        streamId = prevId,
        message = reason,
      )
    )
  }

  fun buildActiveStreamSnapshotJson(): String? {
    val state = _streamState.value
    if (!state.isActive) return null
    return lastActiveOffer?.toJson()
      ?: OutboundSignalMessage(
        type = SignalType.STREAM_STARTED,
        streamId = state.streamId,
        audioEnabled = state.audioMode == AudioCaptureMode.INTERNAL_PLAYBACK,
        audioMode = state.audioMode.name,
        width = state.videoWidth,
        height = state.videoHeight,
        message = state.statusMessage ?: "Live stream active.",
      ).toJson()
  }

  /**
   * Parses an inbound JSON WebSocket frame sent by the authenticated Viewer.
   *Playback control mutations from Viewer remain intentionally ignored.
   */
  fun handleInboundJson(rawJson: String): InboundSignal? {
    val type = CinemaJson.extractStringField(rawJson, "type")
    if (type.isBlank()) return null
    val signal: InboundSignal? =
      when (type) {
        SignalType.WEBRTC_ANSWER.name -> {
          val sdp = CinemaJson.extractStringField(rawJson, "sdp")
          val streamId = CinemaJson.extractStringField(rawJson, "streamId")
          if (sdp.isBlank()) null else InboundSignal.WebRtcAnswer(streamId = streamId, sdp = sdp)
        }
        SignalType.ICE_CANDIDATE.name -> {
          val candidate = CinemaJson.extractStringField(rawJson, "candidate")
          val sdpMid = CinemaJson.extractStringField(rawJson, "sdpMid")
          val sdpMLineIndex = CinemaJson.extractIntField(rawJson, "sdpMLineIndex", 0).coerceAtLeast(0)
          val streamId = CinemaJson.extractStringField(rawJson, "streamId")
          if (candidate.isBlank()) null
          else
            InboundSignal.IceCandidate(
              streamId = streamId,
              candidate = candidate,
              sdpMid = sdpMid,
              sdpMLineIndex = sdpMLineIndex,
            )
        }
        SignalType.STREAM_RECONNECT_REQUEST.name -> {
          val streamId = CinemaJson.extractStringField(rawJson, "streamId")
          val reason =
            CinemaJson.extractStringField(rawJson, "reason")
              .ifBlank { "Viewer requested stream reconnect." }
          InboundSignal.StreamReconnectRequest(streamId = streamId, reason = reason)
        }
        else -> null
      }
    if (signal != null) {
      _inboundSignals.tryEmit(signal)
    }
    return signal
  }
}
