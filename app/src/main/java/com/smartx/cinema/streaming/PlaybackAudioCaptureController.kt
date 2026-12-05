package com.smartx.cinema.streaming

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Process
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.smartx.cinema.player.CinemaDebugLog
import com.smartx.cinema.synchronization.AudioCaptureMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.math.min
import org.webrtc.ExternalAudioProcessingFactory

/**
 * Captures internal playback audio on Android 10+ (API 29+) using [AudioPlaybackCaptureConfiguration]
 * from the active [MediaProjection] session and feeds 10ms linear PCM buffers into WebRTC's
 * [ExternalAudioProcessingFactory.AudioProcessing] capture pipeline.
 *
 * Never attempts to capture microphone audio when streaming playback media; if permission is denied,
 * the Android version is below 10, or a media source prohibits capture (`ALLOW_CAPTURE_BY_NONE`),
 * it fails safely into video-only streaming mode.
 */
class PlaybackAudioCaptureController(
  private val context: Context,
  private val onModeChanged: (AudioCaptureMode, String?) -> Unit,
) : ExternalAudioProcessingFactory.AudioProcessing {

  companion object {
    private const val RING_BUFFER_CAPACITY_BYTES = 192_000 // ~1 second at 48kHz stereo 16-bit
  }

  private val mediaProjectionRef = AtomicReference<MediaProjection?>(null)
  private val running = AtomicBoolean(false)
  private val muted = AtomicBoolean(false)
  private val paused = AtomicBoolean(false)

  private val ringLock = Object()
  private val ringBuffer = ByteArray(RING_BUFFER_CAPACITY_BYTES)
  private var readPos = 0
  private var writePos = 0
  private var availableBytes = 0

  private var audioRecord: AudioRecord? = null
  private var readerThread: Thread? = null

  @Volatile private var configuredSampleRate = 48_000
  @Volatile private var configuredChannels = 2

  fun attachMediaProjection(projection: MediaProjection?) {
    mediaProjectionRef.set(projection)
    if (projection != null) {
      startCaptureIfReady()
    } else {
      stopCapture()
    }
  }

  fun setMutedOrPaused(isMuted: Boolean, isPaused: Boolean) {
    muted.set(isMuted)
    paused.set(isPaused)
    if (isMuted || isPaused) {
      clearRingBuffer()
    }
  }

  override fun initialize(sampleRateHz: Int, numChannels: Int) {
    configuredSampleRate = sampleRateHz.coerceAtLeast(16_000)
    configuredChannels = numChannels.coerceIn(1, 2)
    CinemaDebugLog.d(
      "WebRTC audio processor initialize(rate=$configuredSampleRate, channels=$configuredChannels)"
    )
    if (mediaProjectionRef.get() != null) {
      startCaptureIfReady()
    }
  }

  override fun reset(newRate: Int) {
    if (newRate > 0 && newRate != configuredSampleRate) {
      configuredSampleRate = newRate
      CinemaDebugLog.d("WebRTC audio processor reset(rate=$newRate)")
      if (mediaProjectionRef.get() != null) {
        stopCapture()
        startCaptureIfReady()
      }
    }
  }

  override fun process(numBands: Int, numFrames: Int, buffer: ByteBuffer) {
    val capacity = buffer.capacity()
    if (capacity <= 0) return
    buffer.order(ByteOrder.LITTLE_ENDIAN)
    buffer.clear()

    if (!running.get() || muted.get() || paused.get()) {
      zeroFill(buffer, capacity)
      return
    }

    val temp = ByteArray(capacity)
    val copied = readFromRing(temp, capacity)
    if (copied < capacity) {
      java.util.Arrays.fill(temp, copied, capacity, 0.toByte())
    }
    buffer.put(temp, 0, capacity)
    buffer.rewind()
  }

  fun stopCapture() {
    running.set(false)
    val thread = readerThread
    readerThread = null
    if (thread != null && thread !== Thread.currentThread()) {
      runCatching { thread.join(350L) }
    }
    val record = audioRecord
    audioRecord = null
    if (record != null) {
      runCatching {
        if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
          record.stop()
        }
      }
      runCatching { record.release() }
    }
    clearRingBuffer()
  }

  private fun startCaptureIfReady() {
    if (running.get()) return
    val projection = mediaProjectionRef.get() ?: return

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      onModeChanged(
        AudioCaptureMode.VIDEO_ONLY_API_UNSUPPORTED,
        "Internal playback audio capture requires Android 10+. Streaming video only.",
      )
      return
    }

    val hasRecordPermission =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (!hasRecordPermission) {
      onModeChanged(
        AudioCaptureMode.VIDEO_ONLY_PERMISSION_DENIED,
        "Audio capture permission not granted. Streaming video only.",
      )
      return
    }

    startApi29PlaybackCapture(projection)
  }

  @RequiresApi(Build.VERSION_CODES.Q)
  @SuppressLint("MissingPermission")
  private fun startApi29PlaybackCapture(projection: MediaProjection) {
    try {
      val sampleRate = configuredSampleRate
      val channelMask =
        if (configuredChannels == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
      val minBuf =
        AudioRecord.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
      if (minBuf <= 0) {
        onModeChanged(
          AudioCaptureMode.VIDEO_ONLY_BLOCKED_BY_SOURCE,
          "Audio hardware did not report a valid playback capture buffer. Streaming video only.",
        )
        return
      }

      val config =
        AudioPlaybackCaptureConfiguration.Builder(projection)
          .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
          .addMatchingUsage(AudioAttributes.USAGE_GAME)
          .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
          .build()

      val bufferBytes = maxOf(minBuf * 2, (sampleRate / 100) * configuredChannels * 2 * 4)
      val record =
        AudioRecord.Builder()
          .setAudioPlaybackCaptureConfig(config)
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(channelMask)
              .build()
          )
          .setBufferSizeInBytes(bufferBytes)
          .build()

      if (record.state != AudioRecord.STATE_INITIALIZED) {
        runCatching { record.release() }
        onModeChanged(
          AudioCaptureMode.VIDEO_ONLY_BLOCKED_BY_SOURCE,
          "Audio playback capture could not be initialized on this device. Streaming video only.",
        )
        return
      }

      record.startRecording()
      if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
        runCatching { record.release() }
        onModeChanged(
          AudioCaptureMode.VIDEO_ONLY_BLOCKED_BY_SOURCE,
          "Playback audio capture is blocked by the media source or OS policy. Streaming video only.",
        )
        return
      }

      clearRingBuffer()
      audioRecord = record
      running.set(true)
      onModeChanged(AudioCaptureMode.INTERNAL_PLAYBACK, null)

      val chunkSize = ((sampleRate / 100) * configuredChannels * 2).coerceAtLeast(320)
      readerThread =
        thread(name = "SmartXPlaybackAudioReader", start = true) {
          Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
          val readBuf = ByteArray(chunkSize)
          while (running.get()) {
            val read = runCatching { record.read(readBuf, 0, readBuf.size) }.getOrDefault(-1)
            if (read > 0) {
              if (!muted.get() && !paused.get()) {
                writeToRing(readBuf, read)
              }
            } else if (read < 0) {
              CinemaDebugLog.w("PlaybackAudioCapture AudioRecord.read returned $read")
              break
            }
          }
        }
    } catch (e: SecurityException) {
      CinemaDebugLog.w("Playback audio capture denied by SecurityException: ${e.message}")
      onModeChanged(
        AudioCaptureMode.VIDEO_ONLY_PERMISSION_DENIED,
        "Audio permission or projection rejected playback capture. Streaming video only.",
      )
    } catch (e: UnsupportedOperationException) {
      CinemaDebugLog.w("Playback audio capture unsupported: ${e.message}")
      onModeChanged(
        AudioCaptureMode.VIDEO_ONLY_BLOCKED_BY_SOURCE,
        "Device or source does not permit internal audio capture. Streaming video only.",
      )
    } catch (e: Exception) {
      CinemaDebugLog.w("Playback audio capture failed: ${e.message}")
      onModeChanged(
        AudioCaptureMode.VIDEO_ONLY_BLOCKED_BY_SOURCE,
        "Internal audio capture unavailable (${e.message}). Streaming video only.",
      )
    }
  }

  private fun writeToRing(src: ByteArray, length: Int) {
    synchronized(ringLock) {
      if (length >= RING_BUFFER_CAPACITY_BYTES) {
        val offset = length - RING_BUFFER_CAPACITY_BYTES
        System.arraycopy(src, offset, ringBuffer, 0, RING_BUFFER_CAPACITY_BYTES)
        readPos = 0
        writePos = 0
        availableBytes = RING_BUFFER_CAPACITY_BYTES
        return
      }
      val freeSpace = RING_BUFFER_CAPACITY_BYTES - availableBytes
      if (length > freeSpace) {
        val drop = length - freeSpace
        readPos = (readPos + drop) % RING_BUFFER_CAPACITY_BYTES
        availableBytes -= drop
      }
      val firstPart = min(length, RING_BUFFER_CAPACITY_BYTES - writePos)
      System.arraycopy(src, 0, ringBuffer, writePos, firstPart)
      if (firstPart < length) {
        System.arraycopy(src, firstPart, ringBuffer, 0, length - firstPart)
      }
      writePos = (writePos + length) % RING_BUFFER_CAPACITY_BYTES
      availableBytes += length
    }
  }

  private fun readFromRing(dst: ByteArray, requested: Int): Int {
    synchronized(ringLock) {
      val toRead = min(requested, availableBytes)
      if (toRead <= 0) return 0
      val firstPart = min(toRead, RING_BUFFER_CAPACITY_BYTES - readPos)
      System.arraycopy(ringBuffer, readPos, dst, 0, firstPart)
      if (firstPart < toRead) {
        System.arraycopy(ringBuffer, 0, dst, firstPart, toRead - firstPart)
      }
      readPos = (readPos + toRead) % RING_BUFFER_CAPACITY_BYTES
      availableBytes -= toRead
      return toRead
    }
  }

  private fun clearRingBuffer() {
    synchronized(ringLock) {
      readPos = 0
      writePos = 0
      availableBytes = 0
    }
  }

  private fun zeroFill(buffer: ByteBuffer, count: Int) {
    for (i in 0 until count) {
      buffer.put(0.toByte())
    }
    buffer.rewind()
  }
}
