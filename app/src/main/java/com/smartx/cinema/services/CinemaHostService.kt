package com.smartx.cinema.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.smartx.cinema.SmartXCinemaApp
import com.smartx.cinema.network.NetworkDiscoveryManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class CinemaHostService : Service() {

  companion object {
    const val ACTION_START_SERVER = "com.smartx.cinema.action.START_SERVER"
    const val ACTION_STOP_SERVER = "com.smartx.cinema.action.STOP_SERVER"
    private const val CHANNEL_ID = "smartx_cinema_host"
    private const val NOTIFICATION_ID = 5556
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private var observerJob: Job? = null
  private var wakeLock: PowerManager.WakeLock? = null
  private var wifiLock: WifiManager.WifiLock? = null

  private val hostManager: CinemaHostManager
    get() = (application as SmartXCinemaApp).hostManager

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
    acquireLocks()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP_SERVER) {
      hostManager.stopHostServer()
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }

    val notification = buildNotification("Starting local cinema server…")
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }

    hostManager.networkDiscoveryManager.startMonitoring(NetworkDiscoveryManager.DEFAULT_PORT)
    hostManager.localServer.start()
    observeStatusUpdates()
    return START_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    observerJob?.cancel()
    scope.cancel()
    releaseLocks()
    super.onDestroy()
  }

  private fun observeStatusUpdates() {
    observerJob?.cancel()
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    observerJob =
      scope.launch {
        combine(
          hostManager.networkDiscoveryManager.networkStatus,
          hostManager.securityManager.state,
          hostManager.syncCoordinator.playbackState,
        ) { net, sec, play ->
          val urlText = net.primaryUrl ?: "No local Wi-Fi/Hotspot IP"
          val viewerText = if (sec.activeViewer != null) "1 Viewer connected" else "Waiting for Viewer"
          val videoText = play.currentVideo?.title?.take(28)
          if (videoText != null) "$urlText • $viewerText • $videoText" else "$urlText • $viewerText"
        }.collect { summary ->
          nm.notify(NOTIFICATION_ID, buildNotification(summary))
        }
      }
  }

  private fun buildNotification(contentText: String): Notification {
    val openIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val stopIntent =
      PendingIntent.getService(
        this,
        1,
        Intent(this, CinemaHostService::class.java).apply { action = ACTION_STOP_SERVER },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setContentTitle(getString(R.string.notification_title))
      .setContentText(contentText)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setOngoing(true)
      .setContentIntent(openIntent)
      .addAction(0, getString(R.string.stop_server), stopIntent)
      .build()
  }

  private fun createNotificationChannel() {
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        getString(R.string.notification_channel_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = getString(R.string.notification_channel_desc)
      }
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(channel)
  }

  private fun acquireLocks() {
    try {
      val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
      wakeLock =
        pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SmartXCinema::HostWakeLock").apply {
          acquire(6 * 60 * 60 * 1000L)
        }
      val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
      val mode =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        else @Suppress("DEPRECATION") WifiManager.WIFI_MODE_FULL_HIGH_PERF
      wifiLock =
        wm.createWifiLock(mode, "SmartXCinema::HostWifiLock").apply {
          setReferenceCounted(false)
          acquire()
        }
    } catch (_: Exception) {}
  }

  private fun releaseLocks() {
    try {
      if (wakeLock?.isHeld == true) wakeLock?.release()
      if (wifiLock?.isHeld == true) wifiLock?.release()
    } catch (_: Exception) {}
    wakeLock = null
    wifiLock = null
  }
}
