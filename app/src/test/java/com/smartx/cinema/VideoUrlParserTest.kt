package com.smartx.cinema

import com.smartx.cinema.player.VideoParseResult
import com.smartx.cinema.player.VideoUrlParser
import com.smartx.cinema.synchronization.VideoPlatform
import org.junit.Assert.assertEquals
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
  fun `parses facebook watch and reel urls with compatibility warning`() {
    val watch = VideoUrlParser.parseFacebookUrl("https://www.facebook.com/watch/?v=10153231379946729")
    assertTrue(watch is VideoParseResult.Valid)
    val media = (watch as VideoParseResult.Valid).media
    assertEquals(VideoPlatform.FACEBOOK, media.platform)
    assertTrue(media.embedUrl.contains("https://www.facebook.com/plugins/video.php?href="))
    assertNotNull(media.compatibilityWarning)

    val reel = VideoUrlParser.parseFacebookUrl("https://www.facebook.com/reel/9876543210")
    assertTrue(reel is VideoParseResult.Valid)
  }

  @Test
  fun `rejects non facebook url`() {
    val result = VideoUrlParser.parseFacebookUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
    assertTrue(result is VideoParseResult.Invalid)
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
