package com.smartx.cinema

import com.smartx.cinema.player.VideoParseResult
import com.smartx.cinema.player.VideoUrlParser
import com.smartx.cinema.synchronization.FacebookPlaybackStage
import com.smartx.cinema.synchronization.PlayerStatus
import com.smartx.cinema.synchronization.SyncCoordinator
import com.smartx.cinema.synchronization.SyncEventType
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncCoordinatorTest {

  @Test
  fun `facebook playback starts in level 1 official embed and enables sync controls when api connects`() =
    runTest {
      val coordinator = SyncCoordinator()
      val fbMedia =
        (VideoUrlParser.parseFacebookUrl("https://www.facebook.com/watch/?v=10153231379946729")
            as VideoParseResult.Valid)
          .media

      val firstEvent =
        async(start = CoroutineStart.UNDISPATCHED) { coordinator.outboundEvents.first() }
      coordinator.loadVideo(fbMedia)
      val loaded = firstEvent.await()

      assertEquals(SyncEventType.VIDEO_LOADED, loaded.type)
      assertEquals("FACEBOOK_EMBED", loaded.playbackMode)
      assertEquals(FacebookPlaybackStage.OFFICIAL_EMBED, coordinator.playbackState.value.facebookStage)
      assertFalse(coordinator.playbackState.value.facebookApiConnected)

      coordinator.onFacebookApiReady(durationSec = 120.0)
      assertTrue(coordinator.playbackState.value.facebookApiConnected)
      assertEquals(PlayerStatus.READY, coordinator.playbackState.value.status)

      val playEvent =
        async(start = CoroutineStart.UNDISPATCHED) { coordinator.outboundEvents.first() }
      coordinator.onHostPlay(positionSec = 5.0)
      val emittedPlay = playEvent.await()
      assertEquals(SyncEventType.PLAY, emittedPlay.type)
      assertEquals(5.0, emittedPlay.positionSec, 0.01)
      assertEquals("FACEBOOK_EMBED", emittedPlay.playbackMode)
    }

  @Test
  fun `facebook falls back through direct webview to external fallback and recovers cleanly on retry`() =
    runTest {
      val coordinator = SyncCoordinator()
      val fbMedia =
        (VideoUrlParser.parseFacebookUrl("https://www.facebook.com/reel/9876543210")
            as VideoParseResult.Valid)
          .media

      coordinator.loadVideo(fbMedia)
      coordinator.onFacebookApiReady(60.0)

      val directEvent =
        async(start = CoroutineStart.UNDISPATCHED) { coordinator.outboundEvents.first() }
      coordinator.transitionFacebookStage(
        stage = FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW,
        notice = "This video cannot be embedded. Opening Direct Facebook Page Playback...",
      )
      val emittedDirect = directEvent.await()
      assertEquals("FACEBOOK_DIRECT_WEBVIEW", emittedDirect.playbackMode)
      assertEquals(
        FacebookPlaybackStage.DIRECT_PAGE_WEBVIEW,
        coordinator.playbackState.value.facebookStage,
      )
      assertFalse(coordinator.playbackState.value.facebookApiConnected)

      val fallbackEvent =
        async(start = CoroutineStart.UNDISPATCHED) { coordinator.outboundEvents.first() }
      coordinator.transitionFacebookStage(
        stage = FacebookPlaybackStage.EXTERNAL_FALLBACK,
        notice = "Browser fallback available.",
        errorMessage = "Network connection failed.",
      )
      val emittedFallback = fallbackEvent.await()
      assertEquals("FACEBOOK_EXTERNAL_FALLBACK", emittedFallback.playbackMode)
      assertEquals(PlayerStatus.ERROR, coordinator.playbackState.value.status)
      assertNotNull(coordinator.playbackState.value.errorMessage)

      val retryEvent =
        async(start = CoroutineStart.UNDISPATCHED) { coordinator.outboundEvents.first() }
      coordinator.retryFacebookPlayback()
      val emittedRetry = retryEvent.await()
      assertEquals("FACEBOOK_EMBED", emittedRetry.playbackMode)
      assertEquals(FacebookPlaybackStage.OFFICIAL_EMBED, coordinator.playbackState.value.facebookStage)
      assertEquals(null, coordinator.playbackState.value.errorMessage)
    }

  @Test
  fun `youtube playback emits YOUTUBE playback mode and snapshots accurately`() {
    val coordinator = SyncCoordinator()
    val ytMedia =
      (VideoUrlParser.parseYouTubeUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
          as VideoParseResult.Valid)
        .media

    coordinator.loadVideo(ytMedia)
    coordinator.onPlayerReady(212.0)
    coordinator.onHostPlay(42.0)

    val snapshot = coordinator.buildSnapshotMessage()
    assertNotNull(snapshot)
    assertEquals("YOUTUBE", snapshot!!.playbackMode)
    assertEquals(42.0, snapshot.positionSec, 0.01)
    assertTrue(snapshot.isPlaying)
  }
}
