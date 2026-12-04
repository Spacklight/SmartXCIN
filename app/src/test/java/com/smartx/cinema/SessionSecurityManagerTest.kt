package com.smartx.cinema

import com.smartx.cinema.security.AuthResult
import com.smartx.cinema.security.SessionSecurityManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionSecurityManagerTest {

  @Test
  fun `generates 6 digit pin and enforces single viewer and single use`() {
    var now = 1_000_000L
    val manager = SessionSecurityManager(timeProvider = { now })
    val initial = manager.state.value
    assertEquals(6, initial.pin.length)
    assertTrue(initial.pin.all { it.isDigit() })

    val first = manager.authenticateWithPin(initial.pin, "192.168.1.50", "Chrome")
    assertTrue(first is AuthResult.Success)
    val ticket = (first as AuthResult.Success).wsTicket
    assertNotNull(manager.validateWebSocketTicket(ticket))

    // Second viewer attempt must be blocked while one viewer is connected
    val second = manager.authenticateWithPin(initial.pin, "192.168.1.51", "Safari")
    assertTrue(second is AuthResult.AlreadyOccupied)

    // Disconnect viewer rotates credentials and invalidates old ticket
    assertTrue(manager.disconnectActiveViewer())
    assertNull(manager.validateWebSocketTicket(ticket))
    val rotated = manager.state.value
    assertNotEquals(initial.qrPayload, rotated.qrPayload)
  }

  @Test
  fun `rate limits repeated invalid pin attempts`() {
    var now = 10_000L
    val manager = SessionSecurityManager(timeProvider = { now })

    repeat(SessionSecurityManager.MAX_FAILED_ATTEMPTS - 1) {
      val res = manager.authenticateWithPin("000000", "192.168.1.99", "Browser")
      // In case random pin happened to be 000000, rotate once
      if (res is AuthResult.Success) return
      assertTrue(res is AuthResult.InvalidCredential)
    }

    val locked = manager.authenticateWithPin("000000", "192.168.1.99", "Browser")
    assertTrue(locked is AuthResult.RateLimited)

    // After lockout window expires, retries are allowed again
    now += SessionSecurityManager.LOCKOUT_WINDOW_MS + 1_000L
    val validPin = manager.state.value.pin
    val recovered = manager.authenticateWithPin(validPin, "192.168.1.99", "Browser")
    assertTrue(recovered is AuthResult.Success)
  }

  @Test
  fun `expires qr credentials after configured ttl`() {
    var now = 50_000L
    val manager = SessionSecurityManager(timeProvider = { now })
    manager.setQrTtlSeconds(120L)
    val qrPayload = manager.state.value.qrPayload

    now += 121_000L
    val res = manager.authenticateWithQr(qrPayload, "192.168.1.25", "Chrome")
    assertTrue(res is AuthResult.Expired)
  }
}
