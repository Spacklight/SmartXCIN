package com.smartx.cinema

import com.smartx.cinema.synchronization.AudioCaptureMode
import com.smartx.cinema.synchronization.CinemaJson
import com.smartx.cinema.synchronization.InboundSignal
import com.smartx.cinema.synchronization.LiveStreamStatus
import com.smartx.cinema.synchronization.SignalType
import com.smartx.cinema.synchronization.WebRtcSignalingCoordinator
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebRtcSignalingTest {

  @Test
  fun `cinema json safely round-trips large multiline WebRTC SDP without stack overflow`() {
    val largeSdp =
      buildString {
        append("v=0\r\no=- 123456789 2 IN IP4 127.0.0.1\r\ns=-\r\nt=0 0\r\n")
        repeat(120) { idx ->
          append("a=rtpmap:${96 + (idx % 20)} VP8/90000\r\n")
          append("a=fmtp:${96 + (idx % 20)} x-google-start-bitrate=2000;idx=$idx\r\n")
        }
      }
    assertTrue(largeSdp.length > 4096)

    val json =
      CinemaJson.obj(
        "type" to SignalType.WEBRTC_OFFER.name,
        "streamId" to "stream-42",
        "sdp" to largeSdp,
        "sdpMLineIndex" to 1,
        "protectedContent" to true,
      )

    assertEquals(SignalType.WEBRTC_OFFER.name, CinemaJson.extractStringField(json, "type"))
    assertEquals("stream-42", CinemaJson.extractStringField(json, "streamId"))
    assertEquals(largeSdp, CinemaJson.extractStringField(json, "sdp"))
    assertEquals(1, CinemaJson.extractIntField(json, "sdpMLineIndex", -1))
    assertTrue(CinemaJson.extractBooleanField(json, "protectedContent", false))
  }

  @Test
  fun `signaling coordinator manages offer, lifecycle events, protected errors, and inbound viewer signals`() =
    runTest {
      val coordinator = WebRtcSignalingCoordinator()

      val connEvent = async(start = CoroutineStart.UNDISPATCHED) { coordinator.inboundSignals.first() }
      coordinator.onViewerWebSocketOpened()
      assertEquals(InboundSignal.ViewerConnected, connEvent.await())
      assertTrue(coordinator.streamState.value.isViewerWebSocketOpen)

      val offerEvent = async(start = CoroutineStart.UNDISPATCHED) { coordinator.outboundSignals.first() }
      coordinator.sendOffer(
        streamId = "s1",
        sdp = "v=0\r\ns=SmartX",
        videoTitle = "Live Test Video",
        platform = "YOUTUBE",
        audioEnabled = true,
        width = 1280,
        height = 720,
      )
      val offer = offerEvent.await()
      assertEquals(SignalType.WEBRTC_OFFER, offer.type)
      assertEquals("s1", offer.streamId)
      assertEquals("v=0\r\ns=SmartX", offer.sdp)

      val startedEvent =
        async(start = CoroutineStart.UNDISPATCHED) { coordinator.outboundSignals.first() }
      coordinator.notifyStreamStarted(
        streamId = "s1",
        videoTitle = "Live Test Video",
        platform = "YOUTUBE",
        audioEnabled = true,
        audioMode = AudioCaptureMode.INTERNAL_PLAYBACK,
        width = 1280,
        height = 720,
      )
      val started = startedEvent.await()
      assertEquals(SignalType.STREAM_STARTED, started.type)
      assertEquals(LiveStreamStatus.STREAMING, coordinator.streamState.value.status)
      assertTrue(coordinator.streamState.value.isActive)
      assertNotNull(coordinator.buildActiveStreamSnapshotJson())

      val pausedEvent =
        async(start = CoroutineStart.UNDISPATCHED) { coordinator.outboundSignals.first() }
      coordinator.notifyStreamPaused("s1")
      assertEquals(SignalType.STREAM_PAUSED, pausedEvent.await().type)
      assertEquals(LiveStreamStatus.PAUSED, coordinator.streamState.value.status)

      val resumedEvent =
        async(start = CoroutineStart.UNDISPATCHED) { coordinator.outboundSignals.first() }
      coordinator.notifyStreamResumed("s1")
      assertEquals(SignalType.STREAM_RESUMED, resumedEvent.await().type)
      assertEquals(LiveStreamStatus.STREAMING, coordinator.streamState.value.status)

      // Inbound Answer
      val answerSignal =
        coordinator.handleInboundJson(
          CinemaJson.obj(
            "type" to SignalType.WEBRTC_ANSWER.name,
            "streamId" to "s1",
            "sdp" to "v=0\r\ns=Answer",
          )
        )
      assertEquals(InboundSignal.WebRtcAnswer("s1", "v=0\r\ns=Answer"), answerSignal)

      // Inbound ICE Candidate
      val iceSignal =
        coordinator.handleInboundJson(
          CinemaJson.obj(
            "type" to SignalType.ICE_CANDIDATE.name,
            "streamId" to "s1",
            "candidate" to "candidate:1 1 udp 2122260223 192.168.43.10 50000 typ host",
            "sdpMid" to "0",
            "sdpMLineIndex" to 0,
          )
        )
      assertEquals(
        InboundSignal.IceCandidate(
          streamId = "s1",
          candidate = "candidate:1 1 udp 2122260223 192.168.43.10 50000 typ host",
          sdpMid = "0",
          sdpMLineIndex = 0,
        ),
        iceSignal,
      )

      // Inbound Reconnect Request
      val reconnectSignal =
        coordinator.handleInboundJson(
          CinemaJson.obj(
            "type" to SignalType.STREAM_RECONNECT_REQUEST.name,
            "streamId" to "s1",
            "reason" to "ICE disconnected",
          )
        )
      assertEquals(
        InboundSignal.StreamReconnectRequest("s1", "ICE disconnected"),
        reconnectSignal,
      )

      // Unauthorized Viewer playback control messages are rejected
      assertNull(coordinator.handleInboundJson("""{"type":"SEEK","positionSec":99}"""))

      // Protected content error notification
      val errEvent = async(start = CoroutineStart.UNDISPATCHED) { coordinator.outboundSignals.first() }
      coordinator.notifyStreamError("Protected DRM content cannot be captured.", protectedContent = true)
      val err = errEvent.await()
      assertEquals(SignalType.STREAM_ERROR, err.type)
      assertTrue(err.protectedContent)
      assertTrue(coordinator.streamState.value.isProtectedContentBlocked)

      // Stop resets active stream
      coordinator.notifyStreamStopped("User ended live stream")
      assertFalse(coordinator.streamState.value.isActive)
      assertNull(coordinator.buildActiveStreamSnapshotJson())

      val disconnEvent =
        async(start = CoroutineStart.UNDISPATCHED) { coordinator.inboundSignals.first() }
      coordinator.onViewerWebSocketClosed("Closed")
      assertEquals(InboundSignal.ViewerDisconnected("Closed"), disconnEvent.await())
      assertFalse(coordinator.streamState.value.isViewerWebSocketOpen)
    }
}
