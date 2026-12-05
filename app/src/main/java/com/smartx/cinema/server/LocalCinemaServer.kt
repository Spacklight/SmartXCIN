package com.smartx.cinema.server

import android.graphics.BitmapFactory
import com.smartx.cinema.security.AuthResult
import com.smartx.cinema.security.QrCodeGenerator
import com.smartx.cinema.security.SessionSecurityManager
import com.smartx.cinema.synchronization.CinemaJson
import com.smartx.cinema.synchronization.SyncCoordinator
import com.smartx.cinema.synchronization.WebRtcSignalingCoordinator
import com.smartx.cinema.viewer.ViewerWebAssets
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.origin
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.close
import io.ktor.websocket.readText
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ServerStatus {
  data object Stopped : ServerStatus

  data object Starting : ServerStatus

  data class Running(val port: Int) : ServerStatus

  data class Failed(val reason: String) : ServerStatus
}

class LocalCinemaServer(
  private val securityManager: SessionSecurityManager,
  private val syncCoordinator: SyncCoordinator,
  private val port: Int = 5556,
  private val signalingCoordinator: WebRtcSignalingCoordinator = WebRtcSignalingCoordinator(),
) {
  companion object {
    private const val MAX_QR_IMAGE_BYTES = 5 * 1024 * 1024
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var engine: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
  private val activeSocketRef = AtomicReference<WebSocketSession?>(null)
  private var broadcastJob: Job? = null
  private var signalingBroadcastJob: Job? = null

  private val _serverStatus = MutableStateFlow<ServerStatus>(ServerStatus.Stopped)
  val serverStatus: StateFlow<ServerStatus> = _serverStatus.asStateFlow()

  fun start(): Boolean {
    if (_serverStatus.value is ServerStatus.Running || _serverStatus.value is ServerStatus.Starting) {
      return true
    }
    _serverStatus.value = ServerStatus.Starting
    return try {
      val server =
        embeddedServer(CIO, port = port, host = "0.0.0.0") {
          configureModule()
        }
      server.start(wait = false)
      engine = server
      startBroadcastCollector()
      _serverStatus.value = ServerStatus.Running(port)
      true
    } catch (e: Exception) {
      engine = null
      _serverStatus.value =
        ServerStatus.Failed(e.message ?: "Unable to start local server on port $port")
      false
    }
  }

  fun stop() {
    signalingCoordinator.notifyHostDisconnected()
    syncCoordinator.notifySessionEnded()
    broadcastJob?.cancel()
    broadcastJob = null
    signalingBroadcastJob?.cancel()
    signalingBroadcastJob = null
    val socket = activeSocketRef.getAndSet(null)
    if (socket != null) {
      scope.launch {
        try {
          socket.send(Frame.Text(CinemaJson.obj("type" to "HOST_DISCONNECTED", "message" to "Host stopped server.")))
          socket.close(CloseReason(CloseReason.Codes.NORMAL, "Host stopped server"))
        } catch (_: Exception) {}
      }
    }
    try {
      engine?.stop(gracePeriodMillis = 300L, timeoutMillis = 1500L)
    } catch (_: Exception) {}
    engine = null
    securityManager.resetSession()
    _serverStatus.value = ServerStatus.Stopped
  }

  fun kickActiveViewer() {
    val hadViewer = securityManager.disconnectActiveViewer()
    val socket = activeSocketRef.getAndSet(null)
    if (socket != null) {
      scope.launch {
        try {
          socket.send(Frame.Text(CinemaJson.obj("type" to "SESSION_ENDED")))
          socket.close(CloseReason(4001.toShort(), "Disconnected by Host"))
        } catch (_: Exception) {}
      }
    }
    signalingCoordinator.onViewerWebSocketClosed("Disconnected by Host")
    if (!hadViewer) {
      securityManager.rotateCredentials()
    }
  }

  private fun startBroadcastCollector() {
    broadcastJob?.cancel()
    broadcastJob =
      scope.launch {
        syncCoordinator.outboundEvents.collect { message ->
          val socket = activeSocketRef.get() ?: return@collect
          try {
            socket.send(Frame.Text(message.toJson()))
          } catch (_: Exception) {
            // Socket cleanup handled in webSocket lifecycle
          }
        }
      }
    signalingBroadcastJob?.cancel()
    signalingBroadcastJob =
      scope.launch {
        signalingCoordinator.outboundSignals.collect { signal ->
          val socket = activeSocketRef.get() ?: return@collect
          try {
            socket.send(Frame.Text(signal.toJson()))
          } catch (_: Exception) {
            // Socket cleanup handled in webSocket lifecycle
          }
        }
      }
  }

  private fun Application.configureModule() {
    install(WebSockets) {
      pingPeriod = 15.seconds
      timeout = 15.seconds
      maxFrameSize = 256_000L
      masking = false
    }

    routing {
      get("/") {
        call.response.header(HttpHeaders.CacheControl, "no-store, no-cache, must-revalidate")
        call.respondText(ViewerWebAssets.viewerHtml, ContentType.Text.Html)
      }

      get("/manifest.webmanifest") {
        call.respondText(
          ViewerWebAssets.webManifestJson,
          ContentType.Application.Json,
        )
      }

      get("/api/health") {
        val secState = securityManager.state.value
        val playback = syncCoordinator.playbackState.value
        val body =
          CinemaJson.obj(
            "status" to "ok",
            "port" to port,
            "viewerConnected" to (secState.activeViewer != null),
            "hasActiveVideo" to (playback.currentVideo != null),
          )
        call.respondText(body, ContentType.Application.Json)
      }

      get("/api/session") {
        val secState = securityManager.state.value
        val playback = syncCoordinator.playbackState.value
        val now = System.currentTimeMillis()
        val expiresIn = ((secState.qrExpiresAtMs - now) / 1000L).coerceAtLeast(0L)
        val streamState = signalingCoordinator.streamState.value
        val body =
          CinemaJson.obj(
            "sessionId" to secState.sessionId,
            "authRequired" to true,
            "viewerConnected" to (secState.activeViewer != null),
            "qrExpiresInSec" to expiresIn,
            "currentVideoTitle" to (playback.currentVideo?.title ?: ""),
            "streamActive" to streamState.isActive,
          )
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respondText(body, ContentType.Application.Json)
      }

      post("/api/auth/pin") {
        val remoteIp = call.request.origin.remoteAddress
        val userAgent = call.request.header(HttpHeaders.UserAgent) ?: "Unknown Browser"
        val rawBody = call.receiveText()
        val pin = CinemaJson.extractStringField(rawBody, "pin")
        val result = securityManager.authenticateWithPin(pin, remoteIp, userAgent)
        respondAuthResult(call, result)
      }

      post("/api/auth/qr") {
        val remoteIp = call.request.origin.remoteAddress
        val userAgent = call.request.header(HttpHeaders.UserAgent) ?: "Unknown Browser"
        val rawBody = call.receiveText()
        val qrPayload = CinemaJson.extractStringField(rawBody, "qrPayload")
        val result = securityManager.authenticateWithQr(qrPayload, remoteIp, userAgent)
        respondAuthResult(call, result)
      }

      post("/api/auth/qr-image") {
        val remoteIp = call.request.origin.remoteAddress
        val userAgent = call.request.header(HttpHeaders.UserAgent) ?: "Unknown Browser"
        val bytes = call.receive<ByteArray>()
        if (bytes.isEmpty() || bytes.size > MAX_QR_IMAGE_BYTES) {
          call.respondText(
            CinemaJson.obj("error" to "Invalid or oversized QR image."),
            ContentType.Application.Json,
            HttpStatusCode.BadRequest,
          )
          return@post
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        val decoded = bitmap?.let { QrCodeGenerator.decodeQrFromBitmap(it) }
        bitmap?.recycle()
        if (decoded.isNullOrBlank()) {
          call.respondText(
            CinemaJson.obj(
              "error" to "No readable QR code found in image. Try Security PIN or retake photo."
            ),
            ContentType.Application.Json,
            HttpStatusCode.BadRequest,
          )
          return@post
        }
        val result = securityManager.authenticateWithQr(decoded, remoteIp, userAgent)
        respondAuthResult(call, result)
      }

      webSocket("/ws/sync") {
        val ticket = call.request.queryParameters["ticket"]
        val session = securityManager.validateWebSocketTicket(ticket)
        if (session == null) {
          close(CloseReason(4003.toShort(), "Unauthorized WebSocket ticket"))
          return@webSocket
        }

        val previous = activeSocketRef.getAndSet(this)
        if (previous != null && previous !== this) {
          try {
            previous.close(CloseReason(4001.toShort(), "Superseded"))
          } catch (_: Exception) {}
        }

        signalingCoordinator.onViewerWebSocketOpened()
        try {
          syncCoordinator.buildSnapshotMessage()?.let { snapshot ->
            send(Frame.Text(snapshot.toJson()))
          }
          for (frame in incoming) {
            when (frame) {
              is Frame.Text -> {
                val payload = frame.readText()
                // Only WebRTC signaling & reconnect requests are accepted from Viewer;
                // playback controls remain strictly Host-authoritative.
                signalingCoordinator.handleInboundJson(payload)
              }
              is Frame.Close -> break
              else -> Unit
            }
          }
        } finally {
          val wasCurrent = activeSocketRef.compareAndSet(this, null)
          securityManager.onWebSocketClosed(session.wsTicket)
          if (wasCurrent) {
            signalingCoordinator.onViewerWebSocketClosed("Viewer WebSocket closed")
          }
        }
      }
    }
  }

  private suspend fun respondAuthResult(
    call: io.ktor.server.application.ApplicationCall,
    result: AuthResult,
  ) {
    call.response.header(HttpHeaders.CacheControl, "no-store")
    when (result) {
      is AuthResult.Success -> {
        val body =
          CinemaJson.obj(
            "wsTicket" to result.wsTicket,
            "sessionId" to result.sessionId,
          )
        call.respondText(body, ContentType.Application.Json, HttpStatusCode.OK)
      }
      is AuthResult.RateLimited -> {
        call.response.header(HttpHeaders.RetryAfter, result.retryAfterSeconds.toString())
        val body =
          CinemaJson.obj(
            "error" to
              "Too many invalid attempts. Please wait ${result.retryAfterSeconds}s before retrying."
          )
        call.respondText(body, ContentType.Application.Json, HttpStatusCode.TooManyRequests)
      }
      AuthResult.AlreadyOccupied -> {
        val body =
          CinemaJson.obj(
            "error" to "Another Viewer is already connected to this SmartX Cinema session."
          )
        call.respondText(body, ContentType.Application.Json, HttpStatusCode.Conflict)
      }
      AuthResult.Expired -> {
        val body =
          CinemaJson.obj(
            "error" to
              "This QR code or PIN has expired or was already used. Ask the Host to generate new credentials."
          )
        call.respondText(body, ContentType.Application.Json, HttpStatusCode.Gone)
      }
      AuthResult.InvalidCredential -> {
        val body = CinemaJson.obj("error" to "Invalid PIN or QR credential.")
        call.respondText(body, ContentType.Application.Json, HttpStatusCode.Unauthorized)
      }
    }
  }
}
