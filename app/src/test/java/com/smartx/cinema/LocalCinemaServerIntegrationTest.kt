package com.smartx.cinema

import com.smartx.cinema.security.SessionSecurityManager
import com.smartx.cinema.server.LocalCinemaServer
import com.smartx.cinema.server.ServerStatus
import com.smartx.cinema.synchronization.AudioCaptureMode
import com.smartx.cinema.synchronization.CinemaJson
import com.smartx.cinema.synchronization.InboundSignal
import com.smartx.cinema.synchronization.SignalType
import com.smartx.cinema.synchronization.SyncCoordinator
import com.smartx.cinema.synchronization.VideoMedia
import com.smartx.cinema.synchronization.VideoPlatform
import com.smartx.cinema.synchronization.WebRtcSignalingCoordinator
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URI
import java.net.URL
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocalCinemaServerIntegrationTest {

  private var port: Int = 0
  private lateinit var securityManager: SessionSecurityManager
  private lateinit var syncCoordinator: SyncCoordinator
  private lateinit var signalingCoordinator: WebRtcSignalingCoordinator
  private lateinit var server: LocalCinemaServer

  @Before
  fun setUp() {
    port = ServerSocket(0).use { it.localPort }
    securityManager = SessionSecurityManager()
    syncCoordinator = SyncCoordinator()
    signalingCoordinator = WebRtcSignalingCoordinator()
    server = LocalCinemaServer(securityManager, syncCoordinator, port, signalingCoordinator)
    assertTrue(server.start())
    assertTrue(server.serverStatus.value is ServerStatus.Running)
  }

  @After
  fun tearDown() {
    server.stop()
    assertTrue(server.serverStatus.value is ServerStatus.Stopped)
  }

  @Test
  fun `serves WebRTC viewer html, health check, and enforces pin auth and single viewer`() {
    val viewerHtml = getText("http://127.0.0.1:$port/")
    assertTrue(viewerHtml.contains("SmartX Cinema"))
    assertTrue(viewerHtml.contains("CONNECT / WATCH"))
    assertTrue(viewerHtml.contains("RTCPeerConnection"))
    assertTrue(viewerHtml.contains("WEBRTC_OFFER"))
    assertTrue(viewerHtml.contains("WEBRTC_ANSWER"))
    assertTrue(viewerHtml.contains("ICE_CANDIDATE"))
    assertTrue(viewerHtml.contains("STREAM_RECONNECT_REQUEST"))
    assertTrue(viewerHtml.contains("webrtc-video"))
    assertFalse(viewerHtml.contains("connect.facebook.net"))
    assertFalse(viewerHtml.contains("youtube.com/iframe_api"))

    syncCoordinator.loadVideo(
      VideoMedia(
        platform = VideoPlatform.YOUTUBE,
        originalUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        videoId = "dQw4w9WgXcQ",
        embedUrl = "https://www.youtube.com/embed/dQw4w9WgXcQ",
        title = "Demo Screening",
      )
    )

    val healthText = getText("http://127.0.0.1:$port/api/health")
    assertEquals("ok", CinemaJson.extractStringField(healthText, "status"))
    assertTrue(healthText.contains("\"port\":$port"))
    assertTrue(healthText.contains("\"hasActiveVideo\":true"))

    // Invalid PIN returns 401
    val badPin = if (securityManager.state.value.pin == "111111") "222222" else "111111"
    val badResp = postJson("http://127.0.0.1:$port/api/auth/pin", """{"pin":"$badPin"}""")
    assertEquals(401, badResp.first)

    // Valid PIN returns 200 and wsTicket
    val validPin = securityManager.state.value.pin
    val okResp = postJson("http://127.0.0.1:$port/api/auth/pin", """{"pin":"$validPin"}""")
    assertEquals(200, okResp.first)
    assertTrue(CinemaJson.extractStringField(okResp.second, "wsTicket").isNotBlank())

    // Second viewer attempt returns 409 Conflict
    val secondResp = postJson("http://127.0.0.1:$port/api/auth/pin", """{"pin":"$validPin"}""")
    assertEquals(409, secondResp.first)
  }

  @Test
  fun `authenticated websocket relays bidirectional WebRTC offer, answer, ice, and reconnect signals`() =
    runBlocking {
      val validPin = securityManager.state.value.pin
      val authResp = postJson("http://127.0.0.1:$port/api/auth/pin", """{"pin":"$validPin"}""")
      assertEquals(200, authResp.first)
      val ticket = CinemaJson.extractStringField(authResp.second, "wsTicket")
      assertTrue(ticket.isNotBlank())

      val receivedFrames = CopyOnWriteArrayList<String>()
      val offerLatch = CompletableFuture<String>()
      val startedLatch = CompletableFuture<String>()
      val hostIceLatch = CompletableFuture<String>()
      val closedLatch = CompletableFuture<Unit>()

      val ws =
        HttpClient.newHttpClient()
          .newWebSocketBuilder()
          .buildAsync(
            URI.create("ws://127.0.0.1:$port/ws/sync?ticket=$ticket"),
            object : WebSocket.Listener {
              private val buffer = StringBuilder()

              override fun onText(
                webSocket: WebSocket,
                data: CharSequence,
                last: Boolean,
              ): CompletionStage<*>? {
                buffer.append(data)
                if (last) {
                  val full = buffer.toString()
                  buffer.setLength(0)
                  receivedFrames.add(full)
                  when (CinemaJson.extractStringField(full, "type")) {
                    SignalType.WEBRTC_OFFER.name -> offerLatch.complete(full)
                    SignalType.STREAM_STARTED.name -> startedLatch.complete(full)
                    SignalType.ICE_CANDIDATE.name -> hostIceLatch.complete(full)
                  }
                }
                return super.onText(webSocket, data, last)
              }

              override fun onClose(
                webSocket: WebSocket,
                statusCode: Int,
                reason: String,
              ): CompletionStage<*>? {
                closedLatch.complete(Unit)
                return super.onClose(webSocket, statusCode, reason)
              }
            },
          )
          .get(5, TimeUnit.SECONDS)

      // Allow server coroutine collectors to subscribe
      var waitTries = 0
      while (!signalingCoordinator.streamState.value.isViewerWebSocketOpen && waitTries < 30) {
        Thread.sleep(50)
        waitTries++
      }
      assertTrue(signalingCoordinator.streamState.value.isViewerWebSocketOpen)

      // Host emits WEBRTC_OFFER, ICE_CANDIDATE, and STREAM_STARTED
      val largeSdp = "v=0\r\no=- 999 2 IN IP4 127.0.0.1\r\ns=SmartXLive\r\n" + "a=candidate:test\r\n".repeat(40)
      signalingCoordinator.sendOffer(
        streamId = "stream-int-1",
        sdp = largeSdp,
        videoTitle = "Facebook Live Clip",
        platform = "FACEBOOK",
        audioEnabled = true,
        width = 1280,
        height = 720,
      )
      signalingCoordinator.sendIceCandidate(
        streamId = "stream-int-1",
        candidate = "candidate:host 1 udp 2122260223 192.168.43.1 55000 typ host",
        sdpMid = "0",
        sdpMLineIndex = 0,
      )
      signalingCoordinator.notifyStreamStarted(
        streamId = "stream-int-1",
        videoTitle = "Facebook Live Clip",
        platform = "FACEBOOK",
        audioEnabled = true,
        audioMode = AudioCaptureMode.INTERNAL_PLAYBACK,
        width = 1280,
        height = 720,
      )

      val receivedOffer = offerLatch.get(5, TimeUnit.SECONDS)
      assertEquals(largeSdp, CinemaJson.extractStringField(receivedOffer, "sdp"))
      val receivedIce = hostIceLatch.get(5, TimeUnit.SECONDS)
      assertEquals("0", CinemaJson.extractStringField(receivedIce, "sdpMid"))
      val receivedStarted = startedLatch.get(5, TimeUnit.SECONDS)
      assertEquals("stream-int-1", CinemaJson.extractStringField(receivedStarted, "streamId"))

      // Viewer sends WEBRTC_ANSWER back to Host
      val answerDeferred =
        async(start = CoroutineStart.UNDISPATCHED) {
          withTimeout(5_000L) {
            signalingCoordinator.inboundSignals.filterIsInstance<InboundSignal.WebRtcAnswer>().first()
          }
        }
      ws.sendText(
          CinemaJson.obj(
            "type" to SignalType.WEBRTC_ANSWER.name,
            "streamId" to "stream-int-1",
            "sdp" to "v=0\r\ns=ViewerAnswer",
          ),
          true,
        )
        .get(3, TimeUnit.SECONDS)
      val answer = answerDeferred.await()
      assertEquals("stream-int-1", answer.streamId)
      assertEquals("v=0\r\ns=ViewerAnswer", answer.sdp)

      // Viewer sends ICE_CANDIDATE & STREAM_RECONNECT_REQUEST back to Host
      val iceDeferred =
        async(start = CoroutineStart.UNDISPATCHED) {
          withTimeout(5_000L) {
            signalingCoordinator.inboundSignals.filterIsInstance<InboundSignal.IceCandidate>().first()
          }
        }
      ws.sendText(
          CinemaJson.obj(
            "type" to SignalType.ICE_CANDIDATE.name,
            "streamId" to "stream-int-1",
            "candidate" to "candidate:viewer 1 udp 2122260223 192.168.43.20 51000 typ host",
            "sdpMid" to "1",
            "sdpMLineIndex" to 1,
          ),
          true,
        )
        .get(3, TimeUnit.SECONDS)
      val viewerIce = iceDeferred.await()
      assertEquals("1", viewerIce.sdpMid)
      assertEquals(1, viewerIce.sdpMLineIndex)

      val reconnectDeferred =
        async(start = CoroutineStart.UNDISPATCHED) {
          withTimeout(5_000L) {
            signalingCoordinator.inboundSignals
              .filterIsInstance<InboundSignal.StreamReconnectRequest>()
              .first()
          }
        }
      ws.sendText(
          CinemaJson.obj(
            "type" to SignalType.STREAM_RECONNECT_REQUEST.name,
            "streamId" to "stream-int-1",
            "reason" to "User clicked reconnect",
          ),
          true,
        )
        .get(3, TimeUnit.SECONDS)
      val reconnectReq = reconnectDeferred.await()
      assertEquals("stream-int-1", reconnectReq.streamId)
      assertEquals("User clicked reconnect", reconnectReq.reason)

      val disconnectedDeferred =
        async(start = CoroutineStart.UNDISPATCHED) {
          withTimeout(5_000L) {
            signalingCoordinator.inboundSignals
              .filterIsInstance<InboundSignal.ViewerDisconnected>()
              .first()
          }
        }
      ws.sendClose(WebSocket.NORMAL_CLOSURE, "Viewer left").get(3, TimeUnit.SECONDS)
      closedLatch.get(5, TimeUnit.SECONDS)
      disconnectedDeferred.await()
      assertFalse(signalingCoordinator.streamState.value.isViewerWebSocketOpen)
    }

  private fun getText(urlStr: String): String {
    val conn =
      (URL(urlStr).openConnection() as HttpURLConnection).apply {
        connectTimeout = 3000
        readTimeout = 3000
      }
    return conn.inputStream.bufferedReader().use { it.readText() }
  }

  private fun postJson(urlStr: String, jsonBody: String): Pair<Int, String> {
    val conn =
      (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        connectTimeout = 3000
        readTimeout = 3000
      }
    conn.outputStream.use { it.write(jsonBody.toByteArray()) }
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val text = stream.bufferedReader().use { it.readText() }
    return code to text
  }
}
