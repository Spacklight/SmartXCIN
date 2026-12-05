package com.smartx.cinema.services

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.smartx.cinema.network.NetworkDiscoveryManager
import com.smartx.cinema.player.HostWebPlayerController
import com.smartx.cinema.player.RecentVideosRepository
import com.smartx.cinema.security.SessionSecurityManager
import com.smartx.cinema.server.LocalCinemaServer
import com.smartx.cinema.streaming.WebRtcStreamManager
import com.smartx.cinema.synchronization.SyncCoordinator
import com.smartx.cinema.synchronization.WebRtcSignalingCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CinemaHostManager(private val appContext: Context) {

  val securityManager = SessionSecurityManager()
  val networkDiscoveryManager = NetworkDiscoveryManager(appContext)
  val syncCoordinator = SyncCoordinator()
  val signalingCoordinator = WebRtcSignalingCoordinator()
  val localServer =
    LocalCinemaServer(
      securityManager = securityManager,
      syncCoordinator = syncCoordinator,
      port = NetworkDiscoveryManager.DEFAULT_PORT,
      signalingCoordinator = signalingCoordinator,
    )
  val playerController = HostWebPlayerController()
  val recentVideosRepository = RecentVideosRepository(appContext)

  private val _stageActivityVisible = MutableStateFlow(false)
  val stageActivityVisible: StateFlow<Boolean> = _stageActivityVisible.asStateFlow()

  fun setStageActivityVisible(visible: Boolean) {
    _stageActivityVisible.value = visible
  }

  val webRtcStreamManager: WebRtcStreamManager by lazy {
    WebRtcStreamManager(
      appContext = appContext,
      signalingCoordinator = signalingCoordinator,
      syncCoordinator = syncCoordinator,
      onProjectionStopped = { downgradeProjectionForeground() },
    )
  }

  fun startHostServer() {
    val intent =
      Intent(appContext, CinemaHostService::class.java).apply {
        action = CinemaHostService.ACTION_START_SERVER
      }
    ContextCompat.startForegroundService(appContext, intent)
    // Also ensure immediate startup if service lifecycle is asynchronous
    networkDiscoveryManager.startMonitoring(NetworkDiscoveryManager.DEFAULT_PORT)
    localServer.start()
  }

  fun startLiveStream(projectionPermissionData: Intent) {
    startHostServer()
    val intent =
      Intent(appContext, CinemaHostService::class.java).apply {
        action = CinemaHostService.ACTION_START_PROJECTION
        putExtra(CinemaHostService.EXTRA_PROJECTION_DATA, projectionPermissionData)
      }
    ContextCompat.startForegroundService(appContext, intent)
  }

  internal fun onProjectionForegroundReady(projectionPermissionData: Intent) {
    webRtcStreamManager.startStreaming(projectionPermissionData)
  }

  fun stopLiveStream(reason: String = "Host stopped live streaming.") {
    webRtcStreamManager.stopStreaming(reason)
    downgradeProjectionForeground()
  }

  fun reconnectLiveStream() {
    webRtcStreamManager.reconnectPeer()
  }

  private fun downgradeProjectionForeground() {
    if (localServer.serverStatus.value is com.smartx.cinema.server.ServerStatus.Running) {
      val intent =
        Intent(appContext, CinemaHostService::class.java).apply {
          action = CinemaHostService.ACTION_STOP_PROJECTION
        }
      runCatching { appContext.startService(intent) }
    }
  }

  fun stopHostServer() {
    webRtcStreamManager.stopStreaming("Host stopped server.")
    localServer.stop()
    networkDiscoveryManager.stopMonitoring()
    val intent = Intent(appContext, CinemaHostService::class.java)
    appContext.stopService(intent)
  }
}
