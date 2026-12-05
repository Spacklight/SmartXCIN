package com.smartx.cinema.synchronization

/**
 * Lightweight, pure-Kotlin JSON builder and O(n) single-pass flat-object parser that executes
 * identically on Android and JVM unit tests, safely handling large WebRTC SDP payloads without
 * regex backtracking.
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
    val raw = findRawValueToken(json, fieldName) ?: return ""
    if (raw.length < 2 || raw.first() != '"') return ""
    return unescape(raw.substring(1, raw.length - 1))
  }

  fun extractIntField(json: String, fieldName: String, defaultValue: Int = -1): Int {
    val raw = findRawValueToken(json, fieldName) ?: return defaultValue
    return raw.toIntOrNull() ?: defaultValue
  }

  fun extractBooleanField(json: String, fieldName: String, defaultValue: Boolean = false): Boolean {
    val raw = findRawValueToken(json, fieldName) ?: return defaultValue
    return when (raw) {
      "true" -> true
      "false" -> false
      else -> defaultValue
    }
  }

  private fun findRawValueToken(json: String, fieldName: String): String? {
    val n = json.length
    var i = skipWhitespace(json, 0)
    if (i >= n || json[i] != '{') return null
    i++
    while (i < n) {
      i = skipWhitespace(json, i)
      if (i >= n || json[i] == '}') return null
      if (json[i] == ',') {
        i++
        continue
      }
      if (json[i] != '"') return null
      val keyEnd = scanStringEnd(json, i)
      if (keyEnd < 0) return null
      val key = unescape(json.substring(i + 1, keyEnd))
      i = skipWhitespace(json, keyEnd + 1)
      if (i >= n || json[i] != ':') return null
      i = skipWhitespace(json, i + 1)
      if (i >= n) return null

      val valStart = i
      val valEnd = scanValueEnd(json, valStart)
      if (valEnd < 0) return null
      if (key == fieldName) {
        return json.substring(valStart, valEnd).trim()
      }
      i = valEnd
    }
    return null
  }

  private fun skipWhitespace(s: String, start: Int): Int {
    var i = start
    while (i < s.length && s[i].isWhitespace()) i++
    return i
  }

  private fun scanStringEnd(s: String, openQuoteIdx: Int): Int {
    var i = openQuoteIdx + 1
    while (i < s.length) {
      val c = s[i]
      if (c == '\\') {
        i += 2
        continue
      }
      if (c == '"') return i
      i++
    }
    return -1
  }

  private fun scanValueEnd(s: String, start: Int): Int {
    val c = s[start]
    return when (c) {
      '"' -> {
        val end = scanStringEnd(s, start)
        if (end < 0) -1 else end + 1
      }
      '{', '[' -> {
        val open = c
        val close = if (c == '{') '}' else ']'
        var depth = 0
        var i = start
        while (i < s.length) {
          when (s[i]) {
            '"' -> {
              val strEnd = scanStringEnd(s, i)
              if (strEnd < 0) return -1
              i = strEnd + 1
              continue
            }
            open -> depth++
            close -> {
              depth--
              if (depth == 0) return i + 1
            }
          }
          i++
        }
        -1
      }
      else -> {
        var i = start
        while (i < s.length && s[i] != ',' && s[i] != '}' && !s[i].isWhitespace()) {
          i++
        }
        i
      }
    }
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
