package com.smartx.cinema.player

import com.smartx.cinema.synchronization.VideoMedia
import com.smartx.cinema.synchronization.VideoPlatform
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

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

  fun mapYouTubeErrorCode(code: Int): String {
    return when (code) {
      2 -> "Invalid YouTube video ID or playback parameter."
      5 -> "HTML5 video player error. Check network connectivity or retry."
      100 -> "This YouTube video was removed, is private, or does not exist."
      101, 150 ->
        "Embedding is disabled by the video owner or restricted due to age/copyright policy. SmartX Cinema respects platform embed rules."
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
