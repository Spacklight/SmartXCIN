package com.smartx.cinema

import com.smartx.cinema.security.SessionSecurityManager
import com.smartx.cinema.server.LocalCinemaServer
import com.smartx.cinema.server.ServerStatus
import com.smartx.cinema.synchronization.CinemaJson
import com.smartx.cinema.synchronization.SyncCoordinator
import com.smartx.cinema.synchronization.VideoMedia
import com.smartx.cinema.synchronization.VideoPlatform
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocalCinemaServerIntegrationTest {

  private var port: Int = 0
  private lateinit var securityManager: SessionSecurityManager
  private lateinit var syncCoordinator: SyncCoordinator
  private lateinit var server: LocalCinemaServer

  @Before
  fun setUp() {
    port = ServerSocket(0).use { it.localPort }
    securityManager = SessionSecurityManager()
    syncCoordinator = SyncCoordinator()
    server = LocalCinemaServer(securityManager, syncCoordinator, port)
    assertTrue(server.start())
    assertTrue(server.serverStatus.value is ServerStatus.Running)
  }

  @After
  fun tearDown() {
    server.stop()
    assertTrue(server.serverStatus.value is ServerStatus.Stopped)
  }

  @Test
  fun `serves viewer html, health check, and enforces pin auth and single viewer`() {
    val viewerHtml = getText("http://127.0.0.1:$port/")
    assertTrue(viewerHtml.contains("SmartX Cinema"))
    assertTrue(viewerHtml.contains("CONNECT / WATCH"))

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

  private fun getText(urlStr: String): String {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
      connectTimeout = 3000
      readTimeout = 3000
    }
    return conn.inputStream.bufferedReader().use { it.readText() }
  }

  private fun postJson(urlStr: String, jsonBody: String): Pair<Int, String> {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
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
