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
      "touch.facebook.com",
      "mbasic.facebook.com",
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
        resolvedUrl = normalized,
        videoId = videoId,
        embedUrl = "https://www.youtube.com/embed/$videoId",
        title = "YouTube Video ($videoId)",
        compatibilityWarning = null,
      )
    )
  }

  fun parseFacebookUrl(rawInput: String, preservedOriginalUrl: String? = null): VideoParseResult {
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

    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") {
      return VideoParseResult.Invalid("Only http:// or https:// Facebook URLs are supported.")
    }

    val host = uri.host?.lowercase()
      ?: return VideoParseResult.Invalid("Missing domain name in Facebook URL.")
    if (host !in FACEBOOK_HOSTS) {
      return VideoParseResult.Invalid("Please enter a valid facebook.com or fb.watch video URL.")
    }

    val path = uri.path ?: ""
    val segments = path.split('/').filter { it.isNotBlank() }
    val queryParams = parseQueryParams(uri.rawQuery)

    val looksLikeVideo =
      (host == "fb.watch" && segments.isNotEmpty()) ||
        path.contains("/videos/") ||
        path.contains("/reel/") ||
        path.contains("/reels/") ||
        (path.startsWith("/watch") && !queryParams["v"].isNullOrBlank()) ||
        (path.endsWith("/video.php") && !queryParams["v"].isNullOrBlank()) ||
        (path.contains("/share/v/") && segments.size >= 3) ||
        (path.contains("/share/r/") && segments.size >= 3)

    if (!looksLikeVideo) {
      return VideoParseResult.Invalid(
        "URL does not appear to reference a Facebook video, reel, watch link, or share link."
      )
    }

    val embedTargetUrl = sanitizeUrlForOfficialEmbed(normalized)
    val encodedHref = URLEncoder.encode(embedTargetUrl, StandardCharsets.UTF_8.name())
    val embedUrl =
      "https://www.facebook.com/plugins/video.php?href=$encodedHref&show_text=false"
    val extractedId =
      extractNumericId(queryParams["v"])
        ?: extractNumericIdFromPath(segments)
        ?: segments.lastOrNull()
        ?: "fb-video"

    val originalToKeep = preservedOriginalUrl?.trim()?.takeIf { it.isNotEmpty() } ?: normalized
    val shortlinkExtra =
      if (host == "fb.watch" || path.contains("/share/")) {
        " If embedding is restricted for this link, SmartX Cinema automatically switches to Direct Facebook Page Playback."
      } else {
        ""
      }

    return VideoParseResult.Valid(
      VideoMedia(
        platform = VideoPlatform.FACEBOOK,
        originalUrl = originalToKeep,
        resolvedUrl = normalized,
        videoId = extractedId,
        embedUrl = embedUrl,
        title = "Facebook Video",
        compatibilityWarning =
          "SmartX Cinema tries Meta's official Embedded Video Player first and falls back to Direct Facebook Page Playback if embedding is blocked.$shortlinkExtra",
      )
    )
  }

  suspend fun resolveFacebookCanonicalUrl(rawInput: String): String =
    withContext(Dispatchers.IO) {
      val trimmed = rawInput.trim()
      val initial =
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed
        else "https://$trimmed"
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
              val candidate = nextUri.toString().substringBefore("#")
              // Do not replace a video share URL with a login wall URL; preserve direct video reference
              if (isFacebookLoginUrl(candidate)) {
                return@withContext current
              }
              current = candidate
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
      return "This video cannot be embedded (HTTP $statusCode)."
    }
    val xfo = xFrameOptions?.trim()?.uppercase()
    if (xfo == "DENY" || xfo == "SAMEORIGIN") {
      return "Facebook blocked embedded playback (X-Frame-Options: $xfo)."
    }
    val cspLower = contentSecurityPolicy?.lowercase() ?: ""
    val frameAncestorsMatch = Regex("frame-ancestors\\s+([^;]+)").find(cspLower)
    if (frameAncestorsMatch != null) {
      val directive = frameAncestorsMatch.groupValues[1].trim()
      if (directive == "'none'" || directive == "'self'") {
        return "Facebook blocked embedded playback (frame-ancestors policy)."
      }
    }
    return null
  }

  fun isFacebookLoginUrl(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("/login") ||
      lower.contains("login.php") ||
      lower.contains("/checkpoint")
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

  private fun sanitizeUrlForOfficialEmbed(url: String): String {
    return try {
      val uri = URI(url)
      val host = uri.host?.lowercase() ?: return url
      val canonicalHost =
        when (host) {
          "m.facebook.com",
          "touch.facebook.com",
          "mbasic.facebook.com",
          "web.facebook.com",
          "facebook.com" -> "www.facebook.com"
          else -> host
        }
      val filteredQuery =
        uri.rawQuery
          ?.split('&')
          ?.filter { pair ->
            val key = pair.substringBefore('=').lowercase()
            key.isNotBlank() &&
              key != "fbclid" &&
              key != "mibextid" &&
              key != "ref" &&
              key != "refsrc"
          }
          ?.joinToString("&")
          ?.takeIf { it.isNotBlank() }

      URI("https", uri.userInfo, canonicalHost, uri.port, uri.path, filteredQuery, null).toString()
    } catch (_: Exception) {
      url
    }
  }

  private fun extractNumericId(candidate: String?): String? {
    val cleaned = candidate?.trim() ?: return null
    return cleaned.takeIf { it.all(Char::isDigit) && it.length >= 5 }
  }

  private fun extractNumericIdFromPath(segments: List<String>): String? {
    val videoIdx = segments.indexOfFirst { it == "videos" || it == "reel" || it == "reels" }
    if (videoIdx >= 0) {
      for (i in (videoIdx + 1) until segments.size) {
        val seg = segments[i]
        if (seg.all(Char::isDigit) && seg.length >= 5) return seg
      }
    }
    return segments.lastOrNull { it.all(Char::isDigit) && it.length >= 5 }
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
