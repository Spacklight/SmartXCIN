package com.smartx.cinema.synchronization

/**
 * Lightweight, pure-Kotlin JSON builder and flat-object parser that executes identically on Android
 * and standard JVM unit tests without requiring Android's `org.json` runtime stubs.
 */
object CinemaJson {

  fun escapeString(value: String): String {
    val sb = StringBuilder(value.length + 4)
    for (ch in value) {
      when (ch) {
        '"' -> sb.append("\\\"")
        '\\' -> sb.append("\\\\")
        '\b' -> sb.append("\\b")
        '\u000C' -> sb.append("\\f")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> {
          if (ch.code < 0x20) {
            sb.append(String.format("\\u%04x", ch.code))
          } else {
            sb.append(ch)
          }
        }
      }
    }
    return sb.toString()
  }

  fun quote(value: String): String = "\"${escapeString(value)}\""

  fun obj(vararg fields: Pair<String, Any?>): String {
    val sb = StringBuilder("{")
    var first = true
    for ((k, v) in fields) {
      if (!first) sb.append(',')
      first = false
      sb.append(quote(k)).append(':')
      when (v) {
        null -> sb.append("null")
        is Boolean, is Int, is Long, is Double, is Float -> sb.append(v.toString())
        else -> sb.append(quote(v.toString()))
      }
    }
    sb.append('}')
    return sb.toString()
  }

  fun extractStringField(json: String, fieldName: String): String {
    val trimmed = json.trim()
    if (!trimmed.startsWith("{")) return ""
    val keyPattern = Regex("\"${Regex.escape(fieldName)}\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    val match = keyPattern.find(trimmed) ?: return ""
    return unescape(match.groupValues[1])
  }

  private fun unescape(raw: String): String {
    val sb = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
      val c = raw[i]
      if (c == '\\' && i + 1 < raw.length) {
        when (val next = raw[i + 1]) {
          '"' -> sb.append('"')
          '\\' -> sb.append('\\')
          '/' -> sb.append('/')
          'b' -> sb.append('\b')
          'f' -> sb.append('\u000C')
          'n' -> sb.append('\n')
          'r' -> sb.append('\r')
          't' -> sb.append('\t')
          'u' -> {
            if (i + 5 < raw.length) {
              val hex = raw.substring(i + 2, i + 6)
              hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
              i += 4
            }
          }
          else -> sb.append(next)
        }
        i += 2
      } else {
        sb.append(c)
        i += 1
      }
    }
    return sb.toString()
  }
}
