package com.smartx.cinema.player

import android.util.Log
import com.example.BuildConfig

internal object CinemaDebugLog {
  private const val TAG = "SmartXCinemaPlayback"

  private val SENSITIVE_PATTERNS =
    listOf(
      Regex("(?i)(c_user|xs|fr|datr|sb|cookie|session|token|access_token|secret|password)=[^;\\s&]+"),
      Regex("(?i)Authorization:\\s*\\S+"),
    )

  fun d(message: String) {
    if (BuildConfig.DEBUG) {
      Log.d(TAG, sanitize(message))
    }
  }

  fun w(message: String, throwable: Throwable? = null) {
    if (BuildConfig.DEBUG) {
      if (throwable != null) {
        Log.w(TAG, sanitize(message), throwable)
      } else {
        Log.w(TAG, sanitize(message))
      }
    }
  }

  fun sanitize(raw: String): String {
    var clean = raw
    SENSITIVE_PATTERNS.forEach { regex ->
      clean = regex.replace(clean) { match ->
        val eqIdx = match.value.indexOf('=')
        if (eqIdx > 0) "${match.value.substring(0, eqIdx)}=[REDACTED]"
        else "[REDACTED]"
      }
    }
    return clean.take(400)
  }
}
