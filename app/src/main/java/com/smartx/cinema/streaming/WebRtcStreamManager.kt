package com.smartx.cinema.streaming

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import com.smartx.cinema.player.CinemaDebugLog
import com.smartx.cinema.synchronization.AudioCaptureMode
import com.smartx.cinema.synchronization.InboundSignal
import com.smartx.cinema.synchronization.LiveStreamStatus
import com.smartx.cinema.synchronization.SyncCoordinator
import com.smartx.cinema.synchronization.WebRtcSignalingCoordinator
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.ExternalAudioProcessingFactory
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RTCStatsReport
import org.webrtc.RtpParameters
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * Host WebRTC live media capture and peer streaming coordinator.
 *
 * Captures Host screen/video output via [MediaProjection] + [ScreenCapturerAndroid] and internal
 * playback audio via [PlaybackAudioCaptureController], encodes them through WebRTC's MediaCodec
 * hardware pipeline, and streams directly over the local Wi-Fi/Hotspot LAN to the authenticated
 * browser Viewer with zero external tunnels or STUN/TURN dependencies.
 */
class WebRtcStreamManager(
  private val appContext: Context,
  private val signalingCoordinator: WebRtcSignalingCoordinator,
  private val syncCoordinator: SyncCoordinator,
  private val onProjectionStopped: () -> Unit,
) {

  companion object {
    private const val STREAM_LABEL = "smartx_cinema_stream"
    private const val VIDEO_TRACK_ID = "smartx_video_0"
    private const val AUDIO_TRACK_ID = "smartx_audio_0"
    private const val TARGET_FPS = 30
    private const val MAX_DIMENSION_PX = 1280
    private const val DEFAULT_MAX_BITRATE_BPS = 3_000_000
    private const val REDUCED_BITRATE_BPS = 1_400_000
    private const val LOW_BITRATE_BPS = 750_000
    private const val MIN_BITRATE_BPS = 350_000

    private val peerFactoryInitialized = AtomicBoolean(false)
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val lock = Any()

  private var eglBase: EglBase? = null
  private var peerConnectionFactory: PeerConnectionFactory? = null
  private var audioDeviceModule: JavaAudioDeviceModule? = null
  private var externalApmFactory: ExternalAudioProcessingFactory? = null
  private var audioCaptureController: PlaybackAudioCaptureController? = null

  private var surfaceTextureHelper: SurfaceTextureHelper? = null
  private var screenCapturer: ScreenCapturerAndroid? = null
  private var videoSource: VideoSource? = null
  private var videoTrack: VideoTrack? = null
  private var audioSource: AudioSource? = null
  private var audioTrack: AudioTrack? = null

  private var peerConnection: PeerConnection? = null
  private var videoSender: RtpSender? = null
  private var activeStreamId: String = ""
  private var captureWidth: Int = 1280
  private var captureHeight: Int = 720
  private var currentMaxBitrateBps: Int = DEFAULT_MAX_BITRATE_BPS
  private var prevPacketsSent: Long = 0L
  private var prevPacketsLost: Long = 0L

  private var signalingListenerJob: Job? = null
  private var statsMonitorJob: Job? = null
  private var playbackStateJob: Job? = null

  init {
    observeInboundSignals()
    observePlaybackState()
  }

  fun startStreaming(permissionData: Intent) {
    synchronized(lock) {
      stopStreamingInternal(notifyViewer = false, reason = "Restarting live stream")

      val streamId = UUID.randomUUID().toString().take(8)
      activeStreamId = streamId
      currentMaxBitrateBps = DEFAULT_MAX_BITRATE_BPS
      prevPacketsSent = 0L
      prevPacketsLost = 0L

      signalingCoordinator.updateState {
        it.copy(
          status = LiveStreamStatus.STARTING,
          streamId = streamId,
          isProtectedContentBlocked = false,
          errorMessage = null,
          statusMessage = "Starting hardware video & audio capture...",
        )
      }

      try {
        ensureFactoryInitialized()
        val factory = requireNotNull(peerConnectionFactory)
        val egl = requireNotNull(eglBase)

        val dims = computeCaptureDimensions()
        captureWidth = dims.first
        captureHeight = dims.second

        val projectionCallback =
          object : MediaProjection.Callback() {
            override fun onStop() {
              CinemaDebugLog.w("MediaProjection stopped by OS or user")
              scope.launch {
                stopStreaming("Screen sharing stopped by system or user.")
                mainHandler.post { onProjectionStopped() }
              }
            }

            override fun onCapturedContentResize(width: Int, height: Int) {
              if (width > 0 && height > 0) {
                val scaled = scaleToMaxDimension(width, height)
                captureWidth = scaled.first
                captureHeight = scaled.second
                runCatching {
                  screenCapturer?.changeCaptureFormat(captureWidth, captureHeight, TARGET_FPS)
                }
                signalingCoordinator.updateState {
                  it.copy(videoWidth = captureWidth, videoHeight = captureHeight)
                }
              }
            }
          }

        val capturer = ScreenCapturerAndroid(permissionData, projectionCallback)
        val texHelper = SurfaceTextureHelper.create("SmartXCaptureThread", egl.eglBaseContext)
        val vSource = factory.createVideoSource(capturer.isScreencast)
        capturer.initialize(texHelper, appContext, vSource.capturerObserver)
        capturer.startCapture(captureWidth, captureHeight, TARGET_FPS)

        val projection = capturer.mediaProjection
        audioCaptureController?.attachMediaProjection(projection)

        val vTrack = factory.createVideoTrack(VIDEO_TRACK_ID, vSource).apply { setEnabled(true) }
        val aConstraints =
          MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "false"))
          }
        val aSource = factory.createAudioSource(aConstraints)
        val aTrack = factory.createAudioTrack(AUDIO_TRACK_ID, aSource).apply { setEnabled(true) }

        screenCapturer = capturer
        surfaceTextureHelper = texHelper
        videoSource = vSource
        videoTrack = vTrack
        audioSource = aSource
        audioTrack = aTrack

        val currentVideo = syncCoordinator.playbackState.value.currentVideo
        val audioActive =
          signalingCoordinator.streamState.value.audioMode == AudioCaptureMode.INTERNAL_PLAYBACK
        signalingCoordinator.notifyStreamStarted(
          streamId = streamId,
          videoTitle = currentVideo?.title ?: "Live Screening",
          platform = currentVideo?.platform?.name ?: "",
          audioEnabled = audioActive,
          audioMode = signalingCoordinator.streamState.value.audioMode,
          width = captureWidth,
          height = captureHeight,
          message =
            if (signalingCoordinator.streamState.value.isViewerWebSocketOpen) {
              "Connecting WebRTC peer to Viewer..."
            } else {
              "Capturing live video — waiting for Viewer to join."
            },
        )

        if (signalingCoordinator.streamState.value.isViewerWebSocketOpen) {
          negotiateWithViewer()
        }
      } catch (e: SecurityException) {
        CinemaDebugLog.w("MediaProjection SecurityException: ${e.message}")
        stopStreamingInternal(notifyViewer = false, reason = "Capture permission error")
        signalingCoordinator.notifyStreamError(
          error = "Screen capture permission is invalid or foreground service was blocked (${e.message})."
        )
        mainHandler.post { onProjectionStopped() }
      } catch (e: Exception) {
        CinemaDebugLog.w("Failed to start WebRTC streaming: ${e.message}")
        stopStreamingInternal(notifyViewer = false, reason = "Capture start failure")
        signalingCoordinator.notifyStreamError(
          error = "Could not start live streaming (${e.message ?: "encoder unavailable"})."
        )
        mainHandler.post { onProjectionStopped() }
      }
    }
  }

  fun reconnectPeer() {
    synchronized(lock) {
      if (screenCapturer == null || videoTrack == null) return
      signalingCoordinator.updateState {
        it.copy(status = LiveStreamStatus.RECONNECTING, statusMessage = "Reconnecting live stream…")
      }
      negotiateWithViewer()
    }
  }

  fun reportProtectedContentDetected(reason: String) {
    signalingCoordinator.notifyStreamError(error = reason, protectedContent = true)
  }

  fun stopStreaming(reason: String = "Host stopped live streaming.") {
    synchronized(lock) {
      stopStreamingInternal(notifyViewer = true, reason = reason)
    }
  }

  fun release() {
    signalingListenerJob?.cancel()
    playbackStateJob?.cancel()
    synchronized(lock) {
      stopStreamingInternal(notifyViewer = true, reason = "Host closed application")
      disposeFactory()
    }
  }

  private fun observeInboundSignals() {
    signalingListenerJob?.cancel()
    signalingListenerJob =
      scope.launch {
        signalingCoordinator.inboundSignals.collect { signal ->
          when (signal) {
            is InboundSignal.ViewerConnected -> {
              synchronized(lock) {
                if (screenCapturer != null && videoTrack != null) {
                  CinemaDebugLog.d("Viewer connected while capture active; initiating WebRTC offer")
                  negotiateWithViewer()
                }
              }
            }
            is InboundSignal.StreamReconnectRequest -> {
              synchronized(lock) {
                if (screenCapturer != null && videoTrack != null) {
                  CinemaDebugLog.d("Viewer requested stream reconnect: ${signal.reason}")
                  negotiateWithViewer()
                }
              }
            }
            is InboundSignal.WebRtcAnswer -> {
              handleRemoteAnswer(signal)
            }
            is InboundSignal.IceCandidate -> {
              handleRemoteIceCandidate(signal)
            }
            is InboundSignal.ViewerDisconnected -> {
              synchronized(lock) {
                closePeerOnly()
                if (screenCapturer != null) {
                  signalingCoordinator.updateState {
                    it.copy(
                      status = LiveStreamStatus.STREAMING,
                      isPeerConnected = false,
                      statusMessage = "Viewer disconnected — capture ready for reconnect.",
                    )
                  }
                }
              }
            }
          }
        }
      }
  }

  private fun observePlaybackState() {
    playbackStateJob?.cancel()
    playbackStateJob =
      scope.launch {
        syncCoordinator.playbackState.collect { playState ->
          val pausedNow = playState.status == com.smartx.cinema.synchronization.PlayerStatus.PAUSED
          audioCaptureController?.setMutedOrPaused(
            isMuted = playState.isMuted,
            isPaused = pausedNow,
          )
          val currentStream = signalingCoordinator.streamState.value
          if (currentStream.isActive && activeStreamId.isNotEmpty()) {
            if (pausedNow && currentStream.status == LiveStreamStatus.STREAMING) {
              signalingCoordinator.notifyStreamPaused(activeStreamId)
            } else if (playState.isPlaying && currentStream.status == LiveStreamStatus.PAUSED) {
              signalingCoordinator.notifyStreamResumed(activeStreamId)
            }
          }
        }
      }
  }

  private fun negotiateWithViewer() {
    closePeerOnly()
    val factory = peerConnectionFactory ?: return
    val vTrack = videoTrack ?: return
    val aTrack = audioTrack ?: return

    signalingCoordinator.updateState {
      it.copy(
        status = LiveStreamStatus.NEGOTIATING,
        isPeerConnected = false,
        statusMessage = "Negotiating WebRTC peer connection…",
      )
    }

    val rtcConfig =
      PeerConnection.RTCConfiguration(emptyList()).apply {
        bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
        rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
        continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
      }

    val pc =
      factory.createPeerConnection(
        rtcConfig,
        object : PeerConnection.Observer {
          override fun onIceCandidate(candidate: IceCandidate) {
            signalingCoordinator.sendIceCandidate(
              streamId = activeStreamId,
              candidate = candidate.sdp,
              sdpMid = candidate.sdpMid ?: "0",
              sdpMLineIndex = candidate.sdpMLineIndex,
            )
          }

          override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
            CinemaDebugLog.d("Host WebRTC ICE state=$newState")
            when (newState) {
              PeerConnection.IceConnectionState.CONNECTED,
              PeerConnection.IceConnectionState.COMPLETED -> {
                signalingCoordinator.updateState {
                  it.copy(
                    status = LiveStreamStatus.STREAMING,
                    isPeerConnected = true,
                    statusMessage = "Streaming live audio & video to Viewer.",
                    errorMessage = null,
                  )
                }
                startStatsMonitor()
              }
              PeerConnection.IceConnectionState.DISCONNECTED -> {
                signalingCoordinator.updateState {
                  if (!it.isActive) it
                  else
                    it.copy(
                      status = LiveStreamStatus.RECONNECTING,
                      isPeerConnected = false,
                      statusMessage = "Network interruption detected. Attempting recovery…",
                    )
                }
              }
              PeerConnection.IceConnectionState.FAILED -> {
                signalingCoordinator.updateState {
                  if (!it.isActive) it
                  else
                    it.copy(
                      status = LiveStreamStatus.RECONNECTING,
                      isPeerConnected = false,
                      statusMessage = "Local peer link dropped. Tap Reconnect or check Wi-Fi.",
                    )
                }
              }
              else -> Unit
            }
          }

          override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
            CinemaDebugLog.d("Host PeerConnection state=$newState")
          }

          override fun onSignalingChange(newState: PeerConnection.SignalingState) = Unit
          override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
          override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState) = Unit
          override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
          override fun onAddStream(stream: MediaStream) = Unit
          override fun onRemoveStream(stream: MediaStream) = Unit
          override fun onDataChannel(dataChannel: DataChannel) = Unit
          override fun onRenegotiationNeeded() = Unit
          override fun onAddTrack(receiver: org.webrtc.RtpReceiver, mediaStreams: Array<out MediaStream>) =
            Unit
          override fun onTrack(transceiver: RtpTransceiver) = Unit
        },
      )

    if (pc == null) {
      signalingCoordinator.notifyStreamError("Unable to initialize WebRTC PeerConnection.")
      return
    }

    val vSender = pc.addTrack(vTrack, listOf(STREAM_LABEL))
    pc.addTrack(aTrack, listOf(STREAM_LABEL))
    videoSender = vSender
    applyAdaptiveVideoBitrate(vSender, DEFAULT_MAX_BITRATE_BPS)
    peerConnection = pc

    val offerConstraints =
      MediaConstraints().apply {
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
      }

    pc.createOffer(
      object : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) {
          pc.setLocalDescription(
            object : SdpObserver {
              override fun onSetSuccess() {
                val play = syncCoordinator.playbackState.value
                val audioOn =
                  signalingCoordinator.streamState.value.audioMode == AudioCaptureMode.INTERNAL_PLAYBACK
                signalingCoordinator.sendOffer(
                  streamId = activeStreamId,
                  sdp = desc.description,
                  videoTitle = play.currentVideo?.title ?: "Live Screening",
                  platform = play.currentVideo?.platform?.name ?: "",
                  audioEnabled = audioOn,
                  width = captureWidth,
                  height = captureHeight,
                )
              }

              override fun onSetFailure(err: String) {
                CinemaDebugLog.w("setLocalDescription failed: $err")
                signalingCoordinator.notifyStreamError("WebRTC local SDP error: $err")
              }

              override fun onCreateSuccess(p0: SessionDescription?) = Unit
              override fun onCreateFailure(p0: String?) = Unit
            },
            desc,
          )
        }

        override fun onCreateFailure(err: String) {
          CinemaDebugLog.w("createOffer failed: $err")
          signalingCoordinator.notifyStreamError("WebRTC offer creation failed: $err")
        }

        override fun onSetSuccess() = Unit
        override fun onSetFailure(p0: String?) = Unit
      },
      offerConstraints,
    )
  }

  private fun handleRemoteAnswer(answer: InboundSignal.WebRtcAnswer) {
    synchronized(lock) {
      val pc = peerConnection ?: return
      if (answer.streamId.isNotBlank() && answer.streamId != activeStreamId) return
      val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, answer.sdp)
      pc.setRemoteDescription(
        object : SdpObserver {
          override fun onSetSuccess() {
            CinemaDebugLog.d("Host setRemoteDescription(ANSWER) succeeded")
          }

          override fun onSetFailure(err: String) {
            CinemaDebugLog.w("Host setRemoteDescription(ANSWER) failed: $err")
          }

          override fun onCreateSuccess(p0: SessionDescription?) = Unit
          override fun onCreateFailure(p0: String?) = Unit
        },
        remoteDesc,
      )
    }
  }

  private fun handleRemoteIceCandidate(ice: InboundSignal.IceCandidate) {
    synchronized(lock) {
      val pc = peerConnection ?: return
      if (ice.streamId.isNotBlank() && ice.streamId != activeStreamId) return
      pc.addIceCandidate(
        IceCandidate(ice.sdpMid.ifBlank { "0" }, ice.sdpMLineIndex, ice.candidate)
      )
    }
  }

  private fun startStatsMonitor() {
    statsMonitorJob?.cancel()
    statsMonitorJob =
      scope.launch {
        while (isActive) {
          delay(3_000L)
          val pc = synchronized(lock) { peerConnection } ?: break
          pc.getStats { report -> evaluateStatsAndAdaptBitrate(report) }
        }
      }
  }

  private fun evaluateStatsAndAdaptBitrate(report: RTCStatsReport) {
    var totalPacketsSent = 0L
    var totalPacketsLost = 0L
    var framesSent = 0L

    for (stats in report.statsMap.values) {
      when (stats.type) {
        "outbound-rtp" -> {
          val kind = stats.members["kind"]?.toString() ?: stats.members["mediaType"]?.toString()
          if (kind == "video") {
            (stats.members["packetsSent"] as? Number)?.let { totalPacketsSent = it.toLong() }
            (stats.members["framesSent"] as? Number)?.let { framesSent = it.toLong() }
          }
        }
        "remote-inbound-rtp" -> {
          val kind = stats.members["kind"]?.toString()
          if (kind == "video") {
            (stats.members["packetsLost"] as? Number)?.let { totalPacketsLost = it.toLong() }
          }
        }
      }
    }

    val deltaSent = (totalPacketsSent - prevPacketsSent).coerceAtLeast(0L)
    val deltaLost = (totalPacketsLost - prevPacketsLost).coerceAtLeast(0L)
    prevPacketsSent = totalPacketsSent
    prevPacketsLost = totalPacketsLost

    val totalWindow = deltaSent + deltaLost
    val lossPct = if (totalWindow > 0L) (deltaLost.toDouble() / totalWindow.toDouble()) * 100.0 else 0.0

    val nextBitrate =
      when {
        lossPct >= 10.0 -> LOW_BITRATE_BPS
        lossPct >= 4.0 -> REDUCED_BITRATE_BPS
        lossPct < 1.5 && currentMaxBitrateBps < DEFAULT_MAX_BITRATE_BPS -> {
          (currentMaxBitrateBps + 350_000).coerceAtMost(DEFAULT_MAX_BITRATE_BPS)
        }
        else -> currentMaxBitrateBps
      }

    if (nextBitrate != currentMaxBitrateBps) {
      currentMaxBitrateBps = nextBitrate
      synchronized(lock) {
        videoSender?.let { applyAdaptiveVideoBitrate(it, nextBitrate) }
      }
    }

    val lowNetworkNotice =
      if (lossPct >= 8.0) {
        "Weak Wi-Fi/Hotspot signal (${lossPct.toInt()}% loss) — adapting bitrate to ${nextBitrate / 1000} kbps."
      } else {
        null
      }

    signalingCoordinator.updateState {
      if (!it.isActive) it
      else
        it.copy(
          framesSent = framesSent,
          packetLossPercent = lossPct,
          targetBitrateKbps = nextBitrate / 1000,
          statusMessage = lowNetworkNotice ?: it.statusMessage,
        )
    }
  }

  private fun applyAdaptiveVideoBitrate(sender: RtpSender, maxBitrateBps: Int) {
    runCatching {
      val params = sender.parameters
      params.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
      params.encodings.forEach { enc ->
        enc.maxBitrateBps = maxBitrateBps
        enc.minBitrateBps = MIN_BITRATE_BPS
        enc.maxFramerate = TARGET_FPS
      }
      sender.parameters = params
    }
  }

  private fun ensureFactoryInitialized() {
    if (peerConnectionFactory != null) return

    if (peerFactoryInitialized.compareAndSet(false, true)) {
      PeerConnectionFactory.initialize(
        PeerConnectionFactory.InitializationOptions.builder(appContext)
          .setEnableInternalTracer(false)
          .createInitializationOptions()
      )
    }

    val egl = EglBase.create()
    val audioCtrl =
      PlaybackAudioCaptureController(appContext) { mode, message ->
        signalingCoordinator.updateState {
          it.copy(
            audioMode = mode,
            statusMessage = message ?: it.statusMessage,
          )
        }
      }
    val apmFactory =
      ExternalAudioProcessingFactory().apply {
        setCapturePostProcessing(audioCtrl)
      }
    val adm =
      JavaAudioDeviceModule.builder(appContext)
        .setSampleRate(48_000)
        .setInputSampleRate(48_000)
        .setUseStereoInput(true)
        .setUseHardwareAcousticEchoCanceler(false)
        .setUseHardwareNoiseSuppressor(false)
        .createAudioDeviceModule()
    // Mute microphone hardware input unconditionally so only internal playback PCM reaches WebRTC.
    adm.setMicrophoneMute(true)

    val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
    val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)

    val factory =
      PeerConnectionFactory.builder()
        .setAudioDeviceModule(adm)
        .setAudioProcessingFactory(apmFactory)
        .setVideoEncoderFactory(encoderFactory)
        .setVideoDecoderFactory(decoderFactory)
        .createPeerConnectionFactory()

    eglBase = egl
    audioCaptureController = audioCtrl
    externalApmFactory = apmFactory
    audioDeviceModule = adm
    peerConnectionFactory = factory
  }

  private fun closePeerOnly() {
    statsMonitorJob?.cancel()
    statsMonitorJob = null
    videoSender = null
    runCatching { peerConnection?.close() }
    runCatching { peerConnection?.dispose() }
    peerConnection = null
  }

  private fun stopStreamingInternal(notifyViewer: Boolean, reason: String) {
    closePeerOnly()
    activeStreamId = ""
    audioCaptureController?.stopCapture()
    audioCaptureController?.attachMediaProjection(null)

    runCatching { screenCapturer?.stopCapture() }
    runCatching { screenCapturer?.dispose() }
    screenCapturer = null

    runCatching { videoTrack?.setEnabled(false) }
    runCatching { videoTrack?.dispose() }
    videoTrack = null
    runCatching { videoSource?.dispose() }
    videoSource = null

    runCatching { audioTrack?.setEnabled(false) }
    runCatching { audioTrack?.dispose() }
    audioTrack = null
    runCatching { audioSource?.dispose() }
    audioSource = null

    runCatching { surfaceTextureHelper?.dispose() }
    surfaceTextureHelper = null

    if (notifyViewer) {
      signalingCoordinator.notifyStreamStopped(reason)
    }
  }

  private fun disposeFactory() {
    runCatching { peerConnectionFactory?.dispose() }
    peerConnectionFactory = null
    runCatching { audioDeviceModule?.release() }
    audioDeviceModule = null
    runCatching { externalApmFactory?.destroy() }
    externalApmFactory = null
    audioCaptureController = null
    runCatching { eglBase?.release() }
    eglBase = null
  }

  private fun computeCaptureDimensions(): Pair<Int, Int> {
    val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val rawW: Int
    val rawH: Int
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
      val bounds = wm.currentWindowMetrics.bounds
      rawW = bounds.width().coerceAtLeast(720)
      rawH = bounds.height().coerceAtLeast(720)
    } else {
      val dm = appContext.resources.displayMetrics
      rawW = dm.widthPixels.coerceAtLeast(720)
      rawH = dm.heightPixels.coerceAtLeast(720)
    }
    return scaleToMaxDimension(rawW, rawH)
  }

  private fun scaleToMaxDimension(width: Int, height: Int): Pair<Int, Int> {
    val maxSide = maxOf(width, height)
    val scale = if (maxSide > MAX_DIMENSION_PX) MAX_DIMENSION_PX.toFloat() / maxSide.toFloat() else 1f
    val w = ((width * scale).toInt() / 16) * 16
    val h = ((height * scale).toInt() / 16) * 16
    return Pair(w.coerceAtLeast(320), h.coerceAtLeast(240))
  }
}
