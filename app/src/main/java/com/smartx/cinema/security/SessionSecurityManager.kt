package com.smartx.cinema.security

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import com.smartx.cinema.synchronization.CinemaJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ViewerSession(
  val sessionId: String,
  val wsTicket: String,
  val remoteAddress: String,
  val userAgent: String,
  val connectedAtMs: Long,
)

data class SecurityCredentialsState(
  val sessionId: String = "",
  val qrPayload: String = "",
  val pin: String = "",
  val qrExpiresAtMs: Long = 0L,
  val ttlSeconds: Long = 300L,
  val credentialsConsumed: Boolean = false,
  val activeViewer: ViewerSession? = null,
  val failedAttemptsCount: Int = 0,
  val isRateLimited: Boolean = false,
)

sealed interface AuthResult {
  data class Success(val wsTicket: String, val sessionId: String) : AuthResult

  data class RateLimited(val retryAfterSeconds: Long) : AuthResult

  data object AlreadyOccupied : AuthResult

  data object Expired : AuthResult

  data object InvalidCredential : AuthResult
}

/**
 * Cryptographic session security manager for local wireless SmartX Cinema pairing.
 *
 * Security guarantees:
 * - CSPRNG (`SecureRandom`) for QR token, PIN, and WebSocket ticket generation.
 * - Single-use credentials: QR token and PIN are invalidated immediately upon first valid login.
 * - Single-viewer enforcement: rejects concurrent viewers with `AlreadyOccupied`.
 * - Rate-limiting on failed PIN/QR attempts per client address.
 * - Constant-time byte comparison (`MessageDigest.isEqual`) to avoid timing side-channels.
 */
class SessionSecurityManager(
  private val timeProvider: () -> Long = { System.currentTimeMillis() },
  private val random: SecureRandom = SecureRandom(),
) {
  companion object {
    const val DEFAULT_QR_TTL_SECONDS = 300L
    const val MAX_FAILED_ATTEMPTS = 5
    const val LOCKOUT_WINDOW_MS = 60_000L
  }

  private val lock = Any()
  private var currentQrToken: String = ""
  private var currentPin: String = ""
  private var currentSessionId: String = ""
  private var qrExpiresAtMs: Long = 0L
  private var ttlSeconds: Long = DEFAULT_QR_TTL_SECONDS
  private var credentialsConsumed: Boolean = false
  private var activeViewer: ViewerSession? = null

  private data class AttemptBucket(var failures: Int = 0, var lockedUntilMs: Long = 0L)

  private val attemptBuckets = ConcurrentHashMap<String, AttemptBucket>()

  private val _state = MutableStateFlow(SecurityCredentialsState())
  val state: StateFlow<SecurityCredentialsState> = _state.asStateFlow()

  init {
    rotateCredentials(DEFAULT_QR_TTL_SECONDS)
  }

  fun setQrTtlSeconds(seconds: Long) {
    synchronized(lock) {
      ttlSeconds = seconds.coerceIn(60L, 1800L)
      rotateCredentialsLocked(ttlSeconds)
    }
  }

  fun rotateCredentials(newTtlSeconds: Long = ttlSeconds) {
    synchronized(lock) { rotateCredentialsLocked(newTtlSeconds) }
  }

  private fun rotateCredentialsLocked(newTtlSeconds: Long) {
    ttlSeconds = newTtlSeconds.coerceIn(60L, 1800L)
    currentSessionId = generateToken(16)
    currentQrToken = generateToken(32)
    currentPin = generatePin()
    qrExpiresAtMs = timeProvider() + ttlSeconds * 1000L
    credentialsConsumed = false
    emitStateLocked()
  }

  fun resetSession() {
    synchronized(lock) {
      activeViewer = null
      attemptBuckets.clear()
      rotateCredentialsLocked(ttlSeconds)
    }
  }

  fun disconnectActiveViewer(): Boolean {
    synchronized(lock) {
      val hadViewer = activeViewer != null
      activeViewer = null
      if (hadViewer) {
        rotateCredentialsLocked(ttlSeconds)
      } else {
        emitStateLocked()
      }
      return hadViewer
    }
  }

  fun authenticateWithPin(
    submittedPin: String,
    remoteAddress: String,
    userAgent: String,
  ): AuthResult {
    val sanitized = submittedPin.trim()
    return authenticateInternal(
      remoteAddress = remoteAddress,
      userAgent = userAgent,
      checkExpiry = false,
    ) {
      sanitized.length == 6 &&
        sanitized.all { it.isDigit() } &&
        constantTimeEquals(sanitized, currentPin)
    }
  }

  fun authenticateWithQr(
    rawQrContent: String,
    remoteAddress: String,
    userAgent: String,
  ): AuthResult {
    val extractedToken = extractTokenFromQrPayload(rawQrContent)
    return authenticateInternal(
      remoteAddress = remoteAddress,
      userAgent = userAgent,
      checkExpiry = true,
    ) {
      extractedToken.isNotEmpty() && constantTimeEquals(extractedToken, currentQrToken)
    }
  }

  fun validateWebSocketTicket(ticket: String?): ViewerSession? {
    if (ticket.isNullOrBlank()) return null
    synchronized(lock) {
      val viewer = activeViewer ?: return null
      return if (constantTimeEquals(ticket, viewer.wsTicket)) viewer else null
    }
  }

  fun onWebSocketClosed(wsTicket: String) {
    synchronized(lock) {
      val viewer = activeViewer ?: return
      if (constantTimeEquals(wsTicket, viewer.wsTicket)) {
        activeViewer = null
        rotateCredentialsLocked(ttlSeconds)
      }
    }
  }

  fun isQrExpired(): Boolean = synchronized(lock) { timeProvider() > qrExpiresAtMs }

  private inline fun authenticateInternal(
    remoteAddress: String,
    userAgent: String,
    checkExpiry: Boolean,
    verifier: () -> Boolean,
  ): AuthResult {
    synchronized(lock) {
      val now = timeProvider()
      val bucket = attemptBuckets.getOrPut(remoteAddress) { AttemptBucket() }
      if (bucket.lockedUntilMs > now) {
        val retryAfter = ((bucket.lockedUntilMs - now) / 1000L).coerceAtLeast(1L)
        emitStateLocked()
        return AuthResult.RateLimited(retryAfter)
      } else if (bucket.lockedUntilMs in 1..now) {
        bucket.failures = 0
        bucket.lockedUntilMs = 0L
      }

      if (activeViewer != null) {
        return AuthResult.AlreadyOccupied
      }

      if (credentialsConsumed) {
        return AuthResult.Expired
      }

      if (checkExpiry && now > qrExpiresAtMs) {
        return AuthResult.Expired
      }

      if (!verifier()) {
        bucket.failures += 1
        if (bucket.failures >= MAX_FAILED_ATTEMPTS) {
          bucket.lockedUntilMs = now + LOCKOUT_WINDOW_MS
          emitStateLocked()
          return AuthResult.RateLimited(LOCKOUT_WINDOW_MS / 1000L)
        }
        emitStateLocked()
        return AuthResult.InvalidCredential
      }

      // Valid credential: consume single-use credentials immediately and bind single viewer.
      bucket.failures = 0
      bucket.lockedUntilMs = 0L
      credentialsConsumed = true
      val wsTicket = generateToken(32)
      val viewer =
        ViewerSession(
          sessionId = currentSessionId,
          wsTicket = wsTicket,
          remoteAddress = remoteAddress,
          userAgent = userAgent.take(120),
          connectedAtMs = now,
        )
      activeViewer = viewer
      emitStateLocked()
      return AuthResult.Success(wsTicket = wsTicket, sessionId = currentSessionId)
    }
  }

  private fun emitStateLocked() {
    val now = timeProvider()
    val payload =
      CinemaJson.obj(
        "type" to "smartx-cinema-auth",
        "v" to 1,
        "session" to currentSessionId,
        "token" to currentQrToken,
      )

    val totalFailures = attemptBuckets.values.sumOf { it.failures }
    val anyLocked = attemptBuckets.values.any { it.lockedUntilMs > now }
    _state.value =
      SecurityCredentialsState(
        sessionId = currentSessionId,
        qrPayload = payload,
        pin = currentPin,
        qrExpiresAtMs = qrExpiresAtMs,
        ttlSeconds = ttlSeconds,
        credentialsConsumed = credentialsConsumed,
        activeViewer = activeViewer,
        failedAttemptsCount = totalFailures,
        isRateLimited = anyLocked,
      )
  }

  private fun generateToken(byteLength: Int): String {
    val bytes = ByteArray(byteLength)
    random.nextBytes(bytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
  }

  private fun generatePin(): String {
    val num = random.nextInt(1_000_000)
    return num.toString().padStart(6, '0')
  }

  private fun constantTimeEquals(a: String, b: String): Boolean {
    val bytesA = a.toByteArray(StandardCharsets.UTF_8)
    val bytesB = b.toByteArray(StandardCharsets.UTF_8)
    return MessageDigest.isEqual(bytesA, bytesB)
  }

  private fun extractTokenFromQrPayload(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.startsWith("{")) {
      return CinemaJson.extractStringField(trimmed, "token")
    }
    return trimmed
  }
}
