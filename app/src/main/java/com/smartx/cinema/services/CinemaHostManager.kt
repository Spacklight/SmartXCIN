package com.smartx.cinema.services

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.smartx.cinema.network.NetworkDiscoveryManager
import com.smartx.cinema.player.HostWebPlayerController
import com.smartx.cinema.player.RecentVideosRepository
import com.smartx.cinema.security.SessionSecurityManager
import com.smartx.cinema.server.LocalCinemaServer
import com.smartx.cinema.synchronization.SyncCoordinator

class CinemaHostManager(private val appContext: Context) {

  val securityManager = SessionSecurityManager()
  val networkDiscoveryManager = NetworkDiscoveryManager(appContext)
  val syncCoordinator = SyncCoordinator()
  val localServer = LocalCinemaServer(securityManager, syncCoordinator, NetworkDiscoveryManager.DEFAULT_PORT)
  val playerController = HostWebPlayerController()
  val recentVideosRepository = RecentVideosRepository(appContext)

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

  fun stopHostServer() {
    localServer.stop()
    networkDiscoveryManager.stopMonitoring()
    val intent = Intent(appContext, CinemaHostService::class.java)
    appContext.stopService(intent)
  }
}
