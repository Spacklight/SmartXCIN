package com.smartx.cinema.player

import com.smartx.cinema.synchronization.VideoMedia
import com.smartx.cinema.synchronization.VideoPlatform
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface VideoParseResult {
  data class Valid(val media: VideoMedia) : VideoParseResult

  data class Invalid(val message: String) : VideoParseResult
}

object VideoUrlParser {

  private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
  private val FACEBOOK_HOSTS =
    setOf(
      "facebook.com",
      "www.facebook.com",
      "m.facebook.com",
      "web.facebook.com",
      "fb.watch",
    )
  private val YOUTUBE_HOSTS =
    setOf(
      "youtube.com",
      "www.youtube.com",
      "m.youtube.com",
      "music.youtube.com",
      "youtu.be",
      "www.youtu.be",
      "youtube-nocookie.com",
      "www.youtube-nocookie.com",
    )

  fun parseYouTubeUrl(rawInput: String): VideoParseResult {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      return VideoParseResult.Invalid("Please enter or paste a YouTube video URL.")
    }

    val normalized =
      if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed
      else "https://$trimmed"

    val uri =
      try {
        URI(normalized)
      } catch (_: Exception) {
        return VideoParseResult.Invalid("The URL format is invalid.")
      }

    val host = uri.host?.lowercase()
      ?: return VideoParseResult.Invalid("Missing domain name in YouTube URL.")
    if (host !in YOUTUBE_HOSTS) {
      return VideoParseResult.Invalid("Please enter a valid youtube.com or youtu.be URL.")
    }

    val path = uri.path ?: ""
    val segments = path.split('/').filter { it.isNotBlank() }
    val queryParams = parseQueryParams(uri.rawQuery)

    val videoId: String? =
      when {
        host.endsWith("youtu.be") -> segments.firstOrNull()
        path.startsWith("/shorts/") && segments.size >= 2 -> segments[1]
        path.startsWith("/embed/") && segments.size >= 2 -> segments[1]
        path.startsWith("/live/") && segments.size >= 2 -> segments[1]
        path.startsWith("/v/") && segments.size >= 2 -> segments[1]
        queryParams["v"] != null -> queryParams["v"]
        else -> null
      }

    if (videoId.isNullOrBlank() || !YOUTUBE_ID_REGEX.matches(videoId)) {
      return VideoParseResult.Invalid(
        "Could not find a valid 11-character YouTube video ID. Supported formats: watch?v=, youtu.be/, or shorts/."
      )
    }

    return VideoParseResult.Valid(
      VideoMedia(
        platform = VideoPlatform.YOUTUBE,
        originalUrl = normalized,
        videoId = videoId,
        embedUrl = "https://www.youtube.com/embed/$videoId",
        title = "YouTube Video ($videoId)",
        compatibilityWarning = null,
      )
    )
  }

  fun parseFacebookUrl(rawInput: String): VideoParseResult {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      return VideoParseResult.Invalid("Please enter or paste a Facebook video URL.")
    }

    val normalized =
      if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed
      else "https://$trimmed"

    val uri =
      try {
        URI(normalized)
      } catch (_: Exception) {
        return VideoParseResult.Invalid("The Facebook URL format is invalid.")
      }

    val host = uri.host?.lowercase()
      ?: return VideoParseResult.Invalid("Missing domain name in Facebook URL.")
    if (host !in FACEBOOK_HOSTS) {
      return VideoParseResult.Invalid("Please enter a valid facebook.com or fb.watch video URL.")
    }

    val path = uri.path ?: ""
    val queryParams = parseQueryParams(uri.rawQuery)
    val looksLikeVideo =
      host == "fb.watch" ||
        path.contains("/videos/") ||
        path.contains("/reel/") ||
        path.startsWith("/watch") && !queryParams["v"].isNullOrBlank() ||
        path.contains("/share/v/") ||
        path.contains("/share/r/")

    if (!looksLikeVideo) {
      return VideoParseResult.Invalid(
        "URL does not appear to reference a Facebook video, reel, or watch link."
      )
    }

    val encodedHref = URLEncoder.encode(normalized, StandardCharsets.UTF_8.name())
    val embedUrl =
      "https://www.facebook.com/plugins/video.php?href=$encodedHref&show_text=false&width=1280"
    val extractedId =
      queryParams["v"]
        ?: path.split('/').lastOrNull { it.isNotBlank() }
        ?: "fb-video"

    val shortlinkExtra =
      if (host == "fb.watch") {
        " Shortlinks (fb.watch) or private posts may fail to embed if Facebook requires login."
      } else {
        ""
      }

    return VideoParseResult.Valid(
      VideoMedia(
        platform = VideoPlatform.FACEBOOK,
        originalUrl = normalized,
        videoId = extractedId,
        embedUrl = embedUrl,
        title = "Facebook Video",
        compatibilityWarning =
          "Facebook uses its official Video Plugin embed, which restricts remote play/pause/seek synchronization across devices.$shortlinkExtra",
      )
    )
  }

  suspend fun resolveFacebookCanonicalUrl(rawInput: String): String =
    withContext(Dispatchers.IO) {
      val initial =
        if (rawInput.trim().startsWith("http://") || rawInput.trim().startsWith("https://")) {
          rawInput.trim()
        } else {
          "https://${rawInput.trim()}"
        }
      var current = initial
      try {
        val uri = URI(current)
        val host = uri.host?.lowercase() ?: return@withContext current
        val needsResolve =
          host == "fb.watch" ||
            (uri.path ?: "").contains("/share/v/") ||
            (uri.path ?: "").contains("/share/r/")
        if (!needsResolve) return@withContext current

        repeat(5) {
          val parsed = URI(current)
          val parsedHost = parsed.host?.lowercase() ?: return@withContext current
          if (parsed.scheme?.lowercase() != "https" || parsedHost !in FACEBOOK_HOSTS) {
            return@withContext initial
          }
          val conn =
            (URL(current).openConnection() as HttpURLConnection).apply {
              instanceFollowRedirects = false
              requestMethod = "GET"
              connectTimeout = 4000
              readTimeout = 4000
              setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36",
              )
            }
          val code = conn.responseCode
          val location = conn.getHeaderField("Location")
          conn.disconnect()
          if (code in 300..399 && !location.isNullOrBlank()) {
            val nextUri = parsed.resolve(location)
            val nextHost = nextUri.host?.lowercase() ?: return@withContext current
            if (nextUri.scheme?.lowercase() == "https" && nextHost in FACEBOOK_HOSTS) {
              current = nextUri.toString().substringBefore("#")
            } else {
              return@withContext current
            }
          } else {
            return@withContext current
          }
        }
      } catch (_: Exception) {
        return@withContext initial
      }
      current
    }

  suspend fun checkFacebookEmbedAvailability(embedUrl: String): String? =
    withContext(Dispatchers.IO) {
      try {
        val parsed = URI(embedUrl)
        val host = parsed.host?.lowercase() ?: return@withContext null
        if (parsed.scheme?.lowercase() != "https" || host !in FACEBOOK_HOSTS) {
          return@withContext null
        }
        val conn =
          (URL(embedUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            requestMethod = "GET"
            connectTimeout = 4000
            readTimeout = 4000
            setRequestProperty(
              "User-Agent",
              "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36",
            )
            setRequestProperty("Referer", "https://www.facebook.com/")
          }
        val code = conn.responseCode
        val xFrameOptions = conn.getHeaderField("X-Frame-Options")
        val csp = conn.getHeaderField("Content-Security-Policy")
        conn.disconnect()
        evaluateFacebookEmbedHeaders(code, xFrameOptions, csp)
      } catch (_: Exception) {
        null
      }
    }

  internal fun evaluateFacebookEmbedHeaders(
    statusCode: Int,
    xFrameOptions: String?,
    contentSecurityPolicy: String?,
  ): String? {
    if (statusCode >= 400) {
      return "Facebook refused to load this video embed (HTTP $statusCode). Make sure the video is public."
    }
    val xfo = xFrameOptions?.trim()?.uppercase()
    if (xfo == "DENY" || xfo == "SAMEORIGIN") {
      return "Facebook blocked embedding for this video (X-Frame-Options: $xfo). Only public videos with creator embedding enabled can play in an embed."
    }
    val cspLower = contentSecurityPolicy?.lowercase() ?: ""
    val frameAncestorsMatch = Regex("frame-ancestors\\s+([^;]+)").find(cspLower)
    if (frameAncestorsMatch != null) {
      val directive = frameAncestorsMatch.groupValues[1].trim()
      if (directive == "'none'" || directive == "'self'") {
        return "Facebook blocked cross-site embedding for this video (frame-ancestors policy). Only public embeddable videos are supported."
      }
    }
    return null
  }

  fun mapYouTubeErrorCode(code: Int): String {
    return when (code) {
      2 -> "Invalid YouTube video ID or playback parameter."
      5 -> "HTML5 video player error. Check network connectivity or retry."
      100 -> "This YouTube video was removed, is private, or does not exist."
      101, 150, 152, 153 ->
        "Embedding is restricted or disabled by the video owner / origin policy (Error $code). Try another public embeddable video."
      else -> "YouTube playback unavailable (Error $code). The video may be region-restricted or require sign-in."
    }
  }

  private fun parseQueryParams(rawQuery: String?): Map<String, String> {
    if (rawQuery.isNullOrBlank()) return emptyMap()
    return rawQuery
      .split('&')
      .mapNotNull { pair ->
        val idx = pair.indexOf('=')
        if (idx <= 0) null
        else {
          val k = pair.substring(0, idx)
          val v = pair.substring(idx + 1)
          k to v
        }
      }
      .toMap()
  }
}
