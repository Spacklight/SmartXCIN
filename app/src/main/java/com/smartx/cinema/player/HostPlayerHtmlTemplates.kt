package com.smartx.cinema.player

import com.smartx.cinema.synchronization.CinemaJson

internal const val HOST_APP_ORIGIN = "https://com.aistudio.smartxcinema.xkqvmw"

internal fun buildYouTubeHostHtml(
  videoId: String,
  initialPositionSec: Double = 0.0,
  autoPlay: Boolean = false,
  initialVolume: Int = 100,
  initialMuted: Boolean = false,
): String {
  val safeId = CinemaJson.quote(videoId)
  val safeOrigin = CinemaJson.quote(HOST_APP_ORIGIN)
  val safeStart = initialPositionSec.coerceAtLeast(0.0)
  val safeVol = initialVolume.coerceIn(0, 100)
  return """
    <!DOCTYPE html>
    <html>
    <head>
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
      <meta name="referrer" content="strict-origin-when-cross-origin" />
      <style>
        html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #090909; overflow: hidden; }
        #player { width: 100%; height: 100%; }
      </style>
    </head>
    <body>
      <div id="player"></div>
      <script>
        var player = null;
        var progressTimer = null;
        var initialSeekSec = $safeStart;
        var shouldAutoPlay = $autoPlay;
        var initialVol = $safeVol;
        var initialMuted = $initialMuted;

        function startProgressTimer() {
          if (progressTimer) clearInterval(progressTimer);
          progressTimer = setInterval(function() {
            if (player && typeof player.getCurrentTime === 'function') {
              var t = player.getCurrentTime() || 0;
              var d = player.getDuration() || 0;
              SmartXBridge.onProgress(t, d);
            }
          }, 1000);
        }

        window.smartxPlay = function() { if (player && player.playVideo) player.playVideo(); };
        window.smartxPause = function() { if (player && player.pauseVideo) player.pauseVideo(); };
        window.smartxSeek = function(sec) { if (player && player.seekTo) player.seekTo(sec, true); };
        window.smartxSetVolume = function(vol, muted) {
          if (!player) return;
          if (muted) { player.mute(); } else { player.unMute(); player.setVolume(vol); }
        };

        var tag = document.createElement('script');
        tag.src = 'https://www.youtube.com/iframe_api';
        tag.onerror = function() { SmartXBridge.onError(5); };
        document.head.appendChild(tag);

        function onYouTubeIframeAPIReady() {
          player = new YT.Player('player', {
            videoId: $safeId,
            playerVars: {
              autoplay: shouldAutoPlay ? 1 : 0,
              controls: 1,
              rel: 0,
              modestbranding: 1,
              playsinline: 1,
              enablejsapi: 1,
              origin: $safeOrigin
            },
            events: {
              onReady: function(ev) {
                var iframe = ev.target.getIframe ? ev.target.getIframe() : null;
                if (iframe) iframe.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
                if (initialMuted) {
                  ev.target.mute && ev.target.mute();
                } else {
                  ev.target.unMute && ev.target.unMute();
                  ev.target.setVolume && ev.target.setVolume(initialVol);
                }
                if (initialSeekSec > 1.0 && ev.target.seekTo) {
                  ev.target.seekTo(initialSeekSec, true);
                }
                if (shouldAutoPlay && ev.target.playVideo) {
                  ev.target.playVideo();
                }
                var d = ev.target.getDuration() || 0;
                var data = ev.target.getVideoData ? ev.target.getVideoData() : null;
                if (data && data.title) SmartXBridge.onTitle(data.title);
                SmartXBridge.onReady(d);
                startProgressTimer();
              },
              onStateChange: function(ev) {
                var t = ev.target.getCurrentTime ? ev.target.getCurrentTime() : 0;
                var d = ev.target.getDuration ? ev.target.getDuration() : 0;
                var data = ev.target.getVideoData ? ev.target.getVideoData() : null;
                if (data && data.title) SmartXBridge.onTitle(data.title);
                SmartXBridge.onStateChange(ev.data, t, d);
              },
              onError: function(ev) {
                SmartXBridge.onError(ev.data || 150);
              }
            }
          });
        }
      </script>
    </body>
    </html>
  """.trimIndent()
}

internal fun buildFacebookHostHtml(
  videoHref: String,
  initialPositionSec: Double = 0.0,
  autoPlay: Boolean = false,
  initialVolume: Int = 100,
  initialMuted: Boolean = false,
): String {
  val safeHref = CinemaJson.quote(videoHref)
  val safeStart = initialPositionSec.coerceAtLeast(0.0)
  val safeVol = initialVolume.coerceIn(0, 100)
  return """
    <!DOCTYPE html>
    <html>
    <head>
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
      <meta name="referrer" content="strict-origin-when-cross-origin" />
      <style>
        html, body {
          margin: 0; padding: 0; width: 100%; height: 100%;
          background: #090909; color: #FFFFFF;
          font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
          overflow: hidden; display: flex; align-items: center; justify-content: center;
        }
        #fb-wrap {
          width: 100%; height: 100%;
          display: flex; align-items: center; justify-content: center;
          background: #090909; overflow: hidden;
        }
        .fb-video, .fb-video > span, .fb-video iframe {
          width: 100% !important; max-width: 100% !important;
          max-height: 100% !important; border: 0 !important; background: #090909;
        }
        #fb-loading-pill {
          position: absolute; bottom: 12px; left: 50%; transform: translateX(-50%);
          padding: 6px 14px; border-radius: 999px;
          background: rgba(24, 24, 24, 0.9); border: 1px solid rgba(255,255,255,0.12);
          color: #A1A1AA; font-size: 12px; z-index: 5; pointer-events: none;
        }
        #fb-loading-pill.hidden { display: none; }
      </style>
    </head>
    <body>
      <div id="fb-root"></div>
      <div id="fb-wrap">
        <div id="fb-xfbml-target"
             class="fb-video"
             data-width="auto"
             data-allowfullscreen="true"
             data-autoplay="false"
             data-show-text="false"></div>
      </div>
      <div id="fb-loading-pill">Loading official Facebook player...</div>
      <script>
        var fbPlayer = null;
        var fbApiReady = false;
        var fbProgressTimer = null;
        var fallbackReported = false;
        var initialSeekSec = $safeStart;
        var shouldAutoPlay = $autoPlay;
        var initialVol = $safeVol;
        var initialMuted = $initialMuted;
        var target = document.getElementById('fb-xfbml-target');
        target.setAttribute('data-href', $safeHref);

        function reportFallback(reason) {
          if (fallbackReported) return;
          fallbackReported = true;
          if (fbProgressTimer) clearInterval(fbProgressTimer);
          SmartXBridge.onFacebookEmbedFailed(reason || 'This video cannot be embedded via official Facebook player.');
        }

        function startFbProgressTimer() {
          if (fbProgressTimer) clearInterval(fbProgressTimer);
          fbProgressTimer = setInterval(function() {
            if (fbPlayer && typeof fbPlayer.getCurrentPosition === 'function') {
              try {
                var pos = fbPlayer.getCurrentPosition() || 0;
                var dur = fbPlayer.getDuration ? (fbPlayer.getDuration() || 0) : 0;
                SmartXBridge.onProgress(pos, dur);
              } catch (_) {}
            }
          }, 1000);
        }

        window.smartxPlay = function() {
          if (fbPlayer && typeof fbPlayer.play === 'function') fbPlayer.play();
        };
        window.smartxPause = function() {
          if (fbPlayer && typeof fbPlayer.pause === 'function') fbPlayer.pause();
        };
        window.smartxSeek = function(sec) {
          if (fbPlayer && typeof fbPlayer.seek === 'function') fbPlayer.seek(sec);
        };
        window.smartxSetVolume = function(vol, muted) {
          if (!fbPlayer) return;
          try {
            if (muted) {
              if (fbPlayer.mute) fbPlayer.mute();
            } else {
              if (fbPlayer.unmute) fbPlayer.unmute();
              if (fbPlayer.setVolume) fbPlayer.setVolume(Math.max(0, Math.min(1, vol / 100.0)));
            }
          } catch (_) {}
        };

        window.fbAsyncInit = function() {
          if (!window.FB || window.__smartxFbInitDone) return;
          window.__smartxFbInitDone = true;
          try {
            FB.init({ xfbml: false, version: 'v21.0' });

            FB.Event.subscribe('xfbml.ready', function(msg) {
              if (!msg || msg.type !== 'video' || !msg.instance) return;
              fbPlayer = msg.instance;
              fbApiReady = true;
              var pill = document.getElementById('fb-loading-pill');
              if (pill) pill.classList.add('hidden');

              var dur = 0;
              try { dur = fbPlayer.getDuration ? (fbPlayer.getDuration() || 0) : 0; } catch (_) {}
              SmartXBridge.onFacebookApiReady(dur);
              try {
                window.smartxSetVolume(initialVol, initialMuted);
                if (initialSeekSec > 1.0 && fbPlayer.seek) fbPlayer.seek(initialSeekSec);
                if (shouldAutoPlay && fbPlayer.play) fbPlayer.play();
              } catch (_) {}
              startFbProgressTimer();

              fbPlayer.subscribe('startedPlaying', function() {
                var p = fbPlayer.getCurrentPosition ? (fbPlayer.getCurrentPosition() || 0) : 0;
                var d = fbPlayer.getDuration ? (fbPlayer.getDuration() || 0) : 0;
                SmartXBridge.onFacebookPlaybackEvent('PLAYING', p, d);
              });
              fbPlayer.subscribe('paused', function() {
                var p = fbPlayer.getCurrentPosition ? (fbPlayer.getCurrentPosition() || 0) : 0;
                var d = fbPlayer.getDuration ? (fbPlayer.getDuration() || 0) : 0;
                SmartXBridge.onFacebookPlaybackEvent('PAUSED', p, d);
              });
              fbPlayer.subscribe('finishedPlaying', function() {
                var d = fbPlayer.getDuration ? (fbPlayer.getDuration() || 0) : 0;
                SmartXBridge.onFacebookPlaybackEvent('ENDED', d, d);
              });
              fbPlayer.subscribe('startedBuffering', function() {
                var p = fbPlayer.getCurrentPosition ? (fbPlayer.getCurrentPosition() || 0) : 0;
                var d = fbPlayer.getDuration ? (fbPlayer.getDuration() || 0) : 0;
                SmartXBridge.onFacebookPlaybackEvent('BUFFERING', p, d);
              });
              fbPlayer.subscribe('finishedBuffering', function() {
                var p = fbPlayer.getCurrentPosition ? (fbPlayer.getCurrentPosition() || 0) : 0;
                var d = fbPlayer.getDuration ? (fbPlayer.getDuration() || 0) : 0;
                SmartXBridge.onProgress(p, d);
              });
              fbPlayer.subscribe('error', function(err) {
                console.warn('Facebook embedded player error event');
                reportFallback('Facebook embedded player reported a playback error.');
              });
            });

            FB.Event.subscribe('xfbml.render', function() {
              var iframe = document.querySelector('#fb-wrap iframe');
              if (iframe) {
                iframe.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
              }
            });

            FB.XFBML.parse(document.getElementById('fb-wrap'));
          } catch (e) {
            reportFallback('Official Facebook SDK initialization failed.');
          }
        };

        if (!document.getElementById('facebook-jssdk')) {
          var js = document.createElement('script');
          js.id = 'facebook-jssdk';
          js.async = true;
          js.defer = true;
          js.crossOrigin = 'anonymous';
          js.src = 'https://connect.facebook.net/en_US/sdk.js';
          js.onerror = function() {
            reportFallback('Unable to load Facebook JavaScript SDK.');
          };
          document.head.appendChild(js);
        }

        setTimeout(function() {
          if (!fbApiReady) {
            reportFallback('Official Facebook embedded player did not initialize for this video.');
          }
        }, 6500);
      </script>
    </body>
    </html>
  """.trimIndent()
}
