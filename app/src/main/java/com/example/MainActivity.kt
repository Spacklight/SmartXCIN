package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.theme.CinemaAccent
import com.example.ui.theme.CinemaBgPrimary
import com.example.ui.theme.CinemaBgSecondary
import com.example.ui.theme.CinemaCard
import com.example.ui.theme.CinemaTextPrimary
import com.example.ui.theme.CinemaTextSecondary
import com.example.ui.theme.SmartXCinemaTheme
import com.smartx.cinema.player.CinemaStageActivity
import com.smartx.cinema.ui.CinemaViewModel
import com.smartx.cinema.ui.ConnectionsScreen
import com.smartx.cinema.ui.DashboardScreen
import com.smartx.cinema.ui.PlayerScreen
import com.smartx.cinema.ui.SourcesScreen

object CinemaRoutes {
  const val ROUTE_DASHBOARD = "dashboard"
  const val ROUTE_SOURCES = "sources"
  const val ROUTE_PLAYER = "player"
  const val ROUTE_CONNECTIONS = "connections"
}

private data class CinemaNavDestination(
  val route: String,
  val label: String,
  val icon: ImageVector,
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      SmartXCinemaTheme {
        SmartXCinemaRoot(
          onFullscreenChanged = { fullscreen -> updateSystemBars(fullscreen) }
        )
      }
    }
  }

  private fun updateSystemBars(fullscreen: Boolean) {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior =
      WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (fullscreen) {
      controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
      controller.show(WindowInsetsCompat.Type.systemBars())
    }
  }
}

@Composable
fun SmartXCinemaRoot(
  viewModel: CinemaViewModel = viewModel(),
  onFullscreenChanged: (Boolean) -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val navController = rememberNavController()
  val context = LocalContext.current
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: CinemaRoutes.ROUTE_DASHBOARD

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      // Foreground service starts whether notification permission is granted or denied
      viewModel.startServer()
    }

  val startServerWithPermissionCheck: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (granted) {
        viewModel.startServer()
      } else {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    } else {
      viewModel.startServer()
    }
  }

  val mediaProjectionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val data = result.data
      if (result.resultCode == Activity.RESULT_OK && data != null) {
        viewModel.startLiveStream(data)
        CinemaStageActivity.launch(context)
      } else {
        viewModel.onMediaProjectionCancelled()
      }
    }

  val launchMediaProjectionPrompt: () -> Unit = {
    val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
  }

  val audioPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      // Launch MediaProjection dialog whether audio permission was granted or denied;
      // PlaybackAudioCaptureController falls back cleanly to video-only if denied.
      launchMediaProjectionPrompt()
    }

  val startLiveStreamWithPermissions: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val hasAudio =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
          PackageManager.PERMISSION_GRANTED
      if (hasAudio) {
        launchMediaProjectionPrompt()
      } else {
        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
      }
    } else {
      launchMediaProjectionPrompt()
    }
  }

  LaunchedEffect(uiState.isPlayerFullscreen, currentRoute) {
    onFullscreenChanged(uiState.isPlayerFullscreen && currentRoute == CinemaRoutes.ROUTE_PLAYER)
  }

  val destinations =
    listOf(
      CinemaNavDestination(CinemaRoutes.ROUTE_DASHBOARD, "Home", Icons.Filled.Home),
      CinemaNavDestination(CinemaRoutes.ROUTE_SOURCES, "Videos", Icons.Filled.VideoLibrary),
      CinemaNavDestination(CinemaRoutes.ROUTE_PLAYER, "Player", Icons.Filled.PlayCircle),
      CinemaNavDestination(CinemaRoutes.ROUTE_CONNECTIONS, "Connect", Icons.Filled.CastConnected),
    )

  fun navigateSingleTop(route: String) {
    if (route != CinemaRoutes.ROUTE_PLAYER && uiState.isPlayerFullscreen) {
      viewModel.setFullscreen(false)
    }
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  val hideChrome = uiState.isPlayerFullscreen && currentRoute == CinemaRoutes.ROUTE_PLAYER

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 600.dp

    Scaffold(
      containerColor = CinemaBgPrimary,
      contentWindowInsets = if (hideChrome) WindowInsets(0) else WindowInsets.safeDrawing,
      bottomBar = {
        if (!useNavRail && !hideChrome) {
          NavigationBar(
            containerColor = CinemaBgSecondary,
            windowInsets = WindowInsets.navigationBars,
          ) {
            destinations.forEach { dest ->
              NavigationBarItem(
                selected = currentRoute == dest.route,
                onClick = { navigateSingleTop(dest.route) },
                icon = { Icon(dest.icon, contentDescription = dest.label) },
                label = { Text(dest.label) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = CinemaTextPrimary,
                    selectedTextColor = CinemaTextPrimary,
                    indicatorColor = CinemaAccent,
                    unselectedIconColor = CinemaTextSecondary,
                    unselectedTextColor = CinemaTextSecondary,
                  ),
                modifier = Modifier.testTag("nav_${dest.route}"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useNavRail && !hideChrome) {
          NavigationRail(containerColor = CinemaBgSecondary) {
            destinations.forEach { dest ->
              NavigationRailItem(
                selected = currentRoute == dest.route,
                onClick = { navigateSingleTop(dest.route) },
                icon = { Icon(dest.icon, contentDescription = dest.label) },
                label = { Text(dest.label) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = CinemaTextPrimary,
                    selectedTextColor = CinemaTextPrimary,
                    indicatorColor = CinemaCard,
                    unselectedIconColor = CinemaTextSecondary,
                    unselectedTextColor = CinemaTextSecondary,
                  ),
                modifier = Modifier.testTag("rail_${dest.route}"),
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
          NavHost(
            navController = navController,
            startDestination = CinemaRoutes.ROUTE_DASHBOARD,
          ) {
            composable(CinemaRoutes.ROUTE_DASHBOARD) {
              DashboardScreen(
                uiState = uiState,
                onStartServer = startServerWithPermissionCheck,
                onStopServer = viewModel::stopServer,
                onOpenPlayer = { navigateSingleTop(CinemaRoutes.ROUTE_PLAYER) },
                onOpenConnections = { navigateSingleTop(CinemaRoutes.ROUTE_CONNECTIONS) },
                onOpenSources = { navigateSingleTop(CinemaRoutes.ROUTE_SOURCES) },
                onRefreshNetwork = viewModel::refreshNetwork,
                onDisconnectViewer = viewModel::disconnectViewer,
                onStartLiveStream = startLiveStreamWithPermissions,
                onStopLiveStream = viewModel::stopLiveStream,
                onOpenStage = { CinemaStageActivity.launch(context) },
              )
            }

            composable(CinemaRoutes.ROUTE_SOURCES) {
              SourcesScreen(
                uiState = uiState,
                onSelectTab = viewModel::selectSourceTab,
                onYoutubeUrlChanged = viewModel::updateYoutubeUrlInput,
                onFacebookUrlChanged = viewModel::updateFacebookUrlInput,
                onSubmitYoutubeUrl = {
                  viewModel.submitYoutubeUrl { navigateSingleTop(CinemaRoutes.ROUTE_PLAYER) }
                },
                onSubmitFacebookUrl = {
                  viewModel.submitFacebookUrl { navigateSingleTop(CinemaRoutes.ROUTE_PLAYER) }
                },
                onBrowserVisitedUrl = viewModel::onBrowserVisitedUrl,
                onLoadBrowserVideo = {
                  viewModel.loadBrowserDetectedVideo { navigateSingleTop(CinemaRoutes.ROUTE_PLAYER) }
                },
                onLoadRecentVideo = { entry ->
                  viewModel.loadRecentVideo(entry) { navigateSingleTop(CinemaRoutes.ROUTE_PLAYER) }
                },
              )
            }

            composable(CinemaRoutes.ROUTE_PLAYER) {
              PlayerScreen(
                uiState = uiState,
                playerController = viewModel.hostManager.playerController,
                syncCoordinator = viewModel.hostManager.syncCoordinator,
                onPlay = viewModel::playVideo,
                onPause = viewModel::pauseVideo,
                onSeekTo = viewModel::seekTo,
                onSeekRelative = viewModel::seekRelative,
                onVolumeChange = viewModel::setVolume,
                onToggleMute = viewModel::toggleMute,
                onSetFullscreen = viewModel::setFullscreen,
                onRetryFacebook = viewModel::retryFacebookPlayback,
                onSwitchDirectFacebook = viewModel::switchToDirectFacebookPlayback,
                onOpenSources = { navigateSingleTop(CinemaRoutes.ROUTE_SOURCES) },
                onStartLiveStream = startLiveStreamWithPermissions,
                onStopLiveStream = viewModel::stopLiveStream,
                onReconnectLiveStream = viewModel::reconnectLiveStream,
                onOpenStage = { CinemaStageActivity.launch(context) },
              )
            }

            composable(CinemaRoutes.ROUTE_CONNECTIONS) {
              ConnectionsScreen(
                uiState = uiState,
                onRegenerateCredentials = viewModel::regenerateCredentials,
                onSetQrTtlSeconds = viewModel::setQrTtlSeconds,
                onDisconnectViewer = viewModel::disconnectViewer,
                onRefreshNetwork = viewModel::refreshNetwork,
              )
            }
          }
        }
      }
    }
  }
}
