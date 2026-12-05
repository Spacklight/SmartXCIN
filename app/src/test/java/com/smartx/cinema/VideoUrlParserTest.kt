package com.smartx.cinema

import com.smartx.cinema.player.CinemaDebugLog
import com.smartx.cinema.player.VideoParseResult
import com.smartx.cinema.player.VideoUrlParser
import com.smartx.cinema.synchronization.VideoPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoUrlParserTest {

  @Test
  fun `parses standard youtube watch url`() {
    val result = VideoUrlParser.parseYouTubeUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
    assertTrue(result is VideoParseResult.Valid)
    val media = (result as VideoParseResult.Valid).media
    assertEquals(VideoPlatform.YOUTUBE, media.platform)
    assertEquals("dQw4w9WgXcQ", media.videoId)
    assertEquals("https://www.youtube.com/embed/dQw4w9WgXcQ", media.embedUrl)
  }

  @Test
  fun `parses youtu_be short url and shorts url`() {
    val shortRes = VideoUrlParser.parseYouTubeUrl("https://youtu.be/M7lc1UVf-VE?t=12")
    assertTrue(shortRes is VideoParseResult.Valid)
    assertEquals("M7lc1UVf-VE", (shortRes as VideoParseResult.Valid).media.videoId)

    val shortsRes = VideoUrlParser.parseYouTubeUrl("https://youtube.com/shorts/aqz-KE-bpKQ")
    assertTrue(shortsRes is VideoParseResult.Valid)
    assertEquals("aqz-KE-bpKQ", (shortsRes as VideoParseResult.Valid).media.videoId)
  }

  @Test
  fun `rejects invalid youtube url and empty input`() {
    assertTrue(VideoUrlParser.parseYouTubeUrl("") is VideoParseResult.Invalid)
    assertTrue(
      VideoUrlParser.parseYouTubeUrl("https://vimeo.com/123456") is VideoParseResult.Invalid
    )
    assertTrue(
      VideoUrlParser.parseYouTubeUrl("https://www.youtube.com/watch?v=short")
        is VideoParseResult.Invalid
    )
  }

  @Test
  fun `parses all common facebook video url formats`() {
    val urls =
      listOf(
        "https://facebook.com/watch/?v=10153231379946729",
        "https://www.facebook.com/watch/?v=10153231379946729",
        "https://facebook.com/nasa/videos/9876543210123",
        "https://www.facebook.com/nasa/videos/9876543210123/?mibextid=rS40aB7S9Ucbxw6v",
        "https://fb.watch/abcDEF1234/",
        "https://www.facebook.com/reel/9876543210",
        "https://www.facebook.com/share/v/15XyZ9AbCd/",
        "https://www.facebook.com/video.php?v=10153231379946729",
      )

    urls.forEach { url ->
      val res = VideoUrlParser.parseFacebookUrl(url)
      assertTrue("Expected valid Facebook URL for $url", res is VideoParseResult.Valid)
      val media = (res as VideoParseResult.Valid).media
      assertEquals(VideoPlatform.FACEBOOK, media.platform)
      assertEquals(url, media.originalUrl)
      assertTrue(media.embedUrl.startsWith("https://www.facebook.com/plugins/video.php?href="))
      assertNotNull(media.compatibilityWarning)
    }
  }

  @Test
  fun `preserves original facebook url when canonicalized after redirect`() {
    val original = "https://fb.watch/abc123XYZ/"
    val redirected = "https://www.facebook.com/reel/555666777888?fbclid=IwAR012345"
    val res = VideoUrlParser.parseFacebookUrl(redirected, preservedOriginalUrl = original)
    assertTrue(res is VideoParseResult.Valid)
    val media = (res as VideoParseResult.Valid).media
    assertEquals(original, media.originalUrl)
    assertEquals(redirected, media.resolvedUrl)
    assertEquals("555666777888", media.videoId)
    assertFalse(media.embedUrl.contains("fbclid"))
  }

  @Test
  fun `rejects non facebook and non video facebook urls`() {
    assertTrue(
      VideoUrlParser.parseFacebookUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        is VideoParseResult.Invalid
    )
    assertTrue(
      VideoUrlParser.parseFacebookUrl("https://www.facebook.com/zuck")
        is VideoParseResult.Invalid
    )
    assertTrue(
      VideoUrlParser.parseFacebookUrl("https://l.facebook.com/l.php?u=https%3A%2F%2Fexample.com")
        is VideoParseResult.Invalid
    )
    assertTrue(
      VideoUrlParser.parseFacebookUrl("ftp://www.facebook.com/watch/?v=123456")
        is VideoParseResult.Invalid
    )
  }

  @Test
  fun `detects facebook login url and redacts sensitive tokens in debug logs`() {
    assertTrue(VideoUrlParser.isFacebookLoginUrl("https://m.facebook.com/login.php?next=..."))
    assertFalse(VideoUrlParser.isFacebookLoginUrl("https://www.facebook.com/watch/?v=12345"))

    val redacted =
      CinemaDebugLog.sanitize("Failed loading cookie c_user=100012345; xs=secret_abc; token=xyz")
    assertFalse(redacted.contains("100012345"))
    assertFalse(redacted.contains("secret_abc"))
    assertTrue(redacted.contains("[REDACTED]"))
  }

  @Test
  fun `maps youtube embed restriction error codes clearly`() {
    val msg150 = VideoUrlParser.mapYouTubeErrorCode(150)
    val msg153 = VideoUrlParser.mapYouTubeErrorCode(153)
    assertTrue(msg150.contains("disabled", ignoreCase = true))
    assertTrue(msg153.contains("153", ignoreCase = true))
  }

  @Test
  fun `detects blocked facebook embed framing headers`() {
    val blockedXfo = VideoUrlParser.evaluateFacebookEmbedHeaders(200, "DENY", null)
    assertNotNull(blockedXfo)
    assertTrue(blockedXfo!!.contains("X-Frame-Options", ignoreCase = true))

    val blockedCsp =
      VideoUrlParser.evaluateFacebookEmbedHeaders(200, null, "frame-ancestors 'none'")
    assertNotNull(blockedCsp)

    val allowed =
      VideoUrlParser.evaluateFacebookEmbedHeaders(200, null, "frame-ancestors https: *")
    assertEquals(null, allowed)
  }
}
