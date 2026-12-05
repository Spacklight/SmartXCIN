package com.smartx.cinema.viewer

object ViewerWebAssets {

  val webManifestJson: String =
    """
    {
      "name": "SmartX Cinema Viewer",
      "short_name": "SmartX Cinema",
      "description": "Local wireless WebRTC cinema viewer",
      "start_url": "/",
      "display": "standalone",
      "orientation": "landscape",
      "background_color": "#090909",
      "theme_color": "#090909"
    }
    """.trimIndent()

  val viewerHtml: String =
    """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no, viewport-fit=cover" />
  <meta name="referrer" content="strict-origin-when-cross-origin" />
  <meta name="theme-color" content="#090909" />
  <meta name="apple-mobile-web-app-capable" content="yes" />
  <meta name="apple-mobile-web-app-status-bar-style" content="black-translucent" />
  <link rel="manifest" href="/manifest.webmanifest" />
  <title>SmartX Cinema — Viewer</title>
  <style>
    :root {
      --bg-primary: #090909;
      --bg-secondary: #181818;
      --bg-card: #242424;
      --text-primary: #FFFFFF;
      --text-secondary: #A1A1AA;
      --accent: #6366F1;
      --accent-hover: #818CF8;
      --success: #22C55E;
      --warning: #F59E0B;
      --error: #EF4444;
      --border: rgba(255, 255, 255, 0.08);
    }

    * { box-sizing: border-box; margin: 0; padding: 0; -webkit-tap-highlight-color: transparent; }

    html, body {
      width: 100%;
      height: 100%;
      background: var(--bg-primary);
      color: var(--text-primary);
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Inter, sans-serif;
      overflow: hidden;
    }

    .screen {
      position: fixed;
      inset: 0;
      display: none;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      padding: 24px;
      background: radial-gradient(circle at 50% 15%, rgba(99, 102, 241, 0.16), transparent 55%), var(--bg-primary);
      overflow-y: auto;
    }

    .screen.active { display: flex; }

    .card {
      width: 100%;
      max-width: 440px;
      background: var(--bg-secondary);
      border: 1px solid var(--border);
      border-radius: 24px;
      padding: 28px 24px;
      box-shadow: 0 24px 64px rgba(0, 0, 0, 0.65);
    }

    .brand {
      display: flex;
      align-items: center;
      gap: 12px;
      margin-bottom: 18px;
    }

    .brand-mark {
      width: 44px;
      height: 44px;
      border-radius: 14px;
      background: linear-gradient(135deg, #6366F1, #4338CA);
      display: grid;
      place-items: center;
      flex-shrink: 0;
      box-shadow: 0 8px 24px rgba(99, 102, 241, 0.35);
    }

    .brand-title {
      font-size: 22px;
      font-weight: 700;
      letter-spacing: -0.02em;
    }

    .brand-sub {
      font-size: 13px;
      color: var(--text-secondary);
    }

    .status-pill {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      padding: 6px 12px;
      border-radius: 999px;
      background: var(--bg-card);
      border: 1px solid var(--border);
      font-size: 12px;
      color: var(--text-secondary);
      margin-bottom: 20px;
    }

    .dot {
      width: 8px;
      height: 8px;
      border-radius: 50%;
      background: var(--success);
      box-shadow: 0 0 10px var(--success);
    }

    .dot.warn { background: var(--warning); box-shadow: 0 0 10px var(--warning); }
    .dot.busy { background: var(--error); box-shadow: 0 0 10px var(--error); }

    h1 {
      font-size: 26px;
      font-weight: 700;
      line-height: 1.2;
      margin-bottom: 10px;
      letter-spacing: -0.02em;
    }

    p.lead {
      font-size: 15px;
      line-height: 1.5;
      color: var(--text-secondary);
      margin-bottom: 24px;
    }

    .btn {
      width: 100%;
      min-height: 50px;
      border: none;
      border-radius: 14px;
      font-size: 15px;
      font-weight: 600;
      cursor: pointer;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 8px;
      transition: transform 0.12s ease, background 0.15s ease, opacity 0.15s ease;
    }

    .btn:active { transform: scale(0.98); }
    .btn:disabled { opacity: 0.5; cursor: not-allowed; }

    .btn-primary {
      background: var(--accent);
      color: #FFFFFF;
      box-shadow: 0 10px 26px rgba(99, 102, 241, 0.35);
    }

    .btn-secondary {
      background: var(--bg-card);
      color: var(--text-primary);
      border: 1px solid var(--border);
    }

    .tabs {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 6px;
      padding: 4px;
      background: var(--bg-primary);
      border-radius: 14px;
      margin-bottom: 20px;
      border: 1px solid var(--border);
    }

    .tab {
      min-height: 42px;
      border: none;
      border-radius: 10px;
      background: transparent;
      color: var(--text-secondary);
      font-size: 14px;
      font-weight: 600;
      cursor: pointer;
    }

    .tab.active {
      background: var(--bg-card);
      color: var(--text-primary);
    }

    .input-pin {
      width: 100%;
      background: var(--bg-primary);
      border: 1px solid var(--border);
      border-radius: 14px;
      padding: 16px;
      color: var(--text-primary);
      font-size: 28px;
      font-weight: 700;
      letter-spacing: 0.35em;
      text-align: center;
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      margin-bottom: 14px;
      outline: none;
    }

    .input-pin:focus { border-color: var(--accent); }

    .input-text {
      width: 100%;
      background: var(--bg-primary);
      border: 1px solid var(--border);
      border-radius: 12px;
      padding: 12px 14px;
      color: var(--text-primary);
      font-size: 14px;
      margin-bottom: 12px;
      outline: none;
    }

    .error-box {
      display: none;
      padding: 12px 14px;
      border-radius: 12px;
      background: rgba(239, 68, 68, 0.14);
      border: 1px solid rgba(239, 68, 68, 0.35);
      color: #FCA5A5;
      font-size: 13px;
      line-height: 1.4;
      margin-bottom: 16px;
    }

    .error-box.visible { display: block; }

    .info-box {
      padding: 12px 14px;
      border-radius: 12px;
      background: rgba(99, 102, 241, 0.12);
      border: 1px solid rgba(99, 102, 241, 0.3);
      color: #C7D2FE;
      font-size: 13px;
      line-height: 1.45;
      margin-bottom: 14px;
    }

    #qr-video-wrap {
      display: none;
      position: relative;
      width: 100%;
      aspect-ratio: 1 / 1;
      border-radius: 16px;
      overflow: hidden;
      background: #000;
      margin-bottom: 12px;
      border: 1px solid var(--border);
    }

    #qr-video-wrap.active { display: block; }
    #qr-video { width: 100%; height: 100%; object-fit: cover; }

    .stack { display: flex; flex-direction: column; gap: 10px; }

    /* Cinema Stage */
    #screen-player {
      padding: 0;
      background: #090909;
      justify-content: center;
      align-items: center;
    }

    #stage {
      position: relative;
      width: 100vw;
      height: 100dvh;
      background: #090909;
      display: flex;
      align-items: center;
      justify-content: center;
      overflow: hidden;
    }

    #webrtc-player-host {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      display: none;
      align-items: center;
      justify-content: center;
      background: #000000;
    }

    #webrtc-player-host.active { display: flex; }

    #webrtc-video {
      width: 100%;
      height: 100%;
      max-width: 100vw;
      max-height: 100dvh;
      object-fit: contain;
      background: #000000;
    }

    #waiting-overlay {
      position: absolute;
      inset: 0;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      text-align: center;
      padding: 28px;
      background: radial-gradient(circle at 50% 25%, rgba(99, 102, 241, 0.14), transparent 60%), #090909;
      z-index: 4;
    }

    #waiting-overlay.hidden { display: none; }

    #tap-play-overlay {
      position: absolute;
      inset: 0;
      display: none;
      align-items: center;
      justify-content: center;
      background: rgba(9, 9, 9, 0.52);
      z-index: 8;
    }

    #tap-play-overlay.visible { display: flex; }

    #tap-play-btn {
      padding: 14px 24px;
      border-radius: 999px;
      border: 1px solid rgba(255, 255, 255, 0.25);
      background: var(--accent);
      color: #FFFFFF;
      font-size: 16px;
      font-weight: 700;
      cursor: pointer;
      box-shadow: 0 14px 34px rgba(99, 102, 241, 0.45);
    }

    #hud {
      position: absolute;
      bottom: max(16px, env(safe-area-inset-bottom));
      left: 50%;
      transform: translateX(-50%);
      display: flex;
      flex-wrap: wrap;
      justify-content: center;
      align-items: center;
      gap: 8px;
      max-width: 94vw;
      padding: 8px 14px;
      background: rgba(24, 24, 24, 0.86);
      backdrop-filter: blur(10px);
      border: 1px solid rgba(255, 255, 255, 0.12);
      border-radius: 999px;
      z-index: 10;
      transition: opacity 0.25s ease;
    }

    #hud.hidden { opacity: 0.22; }

    .hud-btn {
      min-height: 36px;
      padding: 0 12px;
      border-radius: 999px;
      border: 1px solid rgba(255, 255, 255, 0.12);
      background: rgba(255, 255, 255, 0.08);
      color: #FFFFFF;
      font-size: 13px;
      font-weight: 600;
      cursor: pointer;
    }

    #compat-banner {
      position: absolute;
      top: max(12px, env(safe-area-inset-top));
      left: 50%;
      transform: translateX(-50%);
      max-width: 92vw;
      padding: 8px 14px;
      border-radius: 12px;
      background: rgba(24, 24, 24, 0.92);
      border: 1px solid rgba(99, 102, 241, 0.4);
      color: #E0E7FF;
      font-size: 12px;
      z-index: 9;
      display: none;
    }

    #compat-banner.visible { display: block; }

    .modal-backdrop {
      position: fixed;
      inset: 0;
      background: rgba(0, 0, 0, 0.82);
      backdrop-filter: blur(8px);
      display: none;
      align-items: center;
      justify-content: center;
      padding: 24px;
      z-index: 30;
    }

    .modal-backdrop.active { display: flex; }

    .hint-small {
      margin-top: 14px;
      font-size: 12px;
      color: var(--text-secondary);
      text-align: center;
      line-height: 1.4;
    }
  </style>
</head>
<body>

  <!-- Screen 1: Welcome -->
  <section id="screen-welcome" class="screen active">
    <div class="card">
      <div class="brand">
        <div class="brand-mark" aria-hidden="true">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="white">
            <path d="M8 5v14l11-7z"/>
          </svg>
        </div>
        <div>
          <div class="brand-title">SmartX Cinema</div>
          <div class="brand-sub">Live Wireless WebRTC Cinema</div>
        </div>
      </div>

      <div class="status-pill" id="host-status-pill">
        <span class="dot" id="host-dot"></span>
        <span id="host-status-text">Checking host availability…</span>
      </div>

      <h1>Watch live directly from the Host</h1>
      <p class="lead">
        Connect directly to the Host device over your local Wi-Fi or Hotspot. Live video and audio stream directly from Host via WebRTC with zero app install required.
      </p>

      <div id="welcome-error" class="error-box"></div>

      <div class="stack">
        <button id="btn-connect-watch" class="btn btn-primary" type="button">
          CONNECT / WATCH
        </button>
        <button id="btn-install-pwa" class="btn btn-secondary" type="button" style="display:none;">
          Install Viewer Web App
        </button>
      </div>

      <p class="hint-small">
        Only one Viewer may connect at a time. Session credentials expire immediately after use.
      </p>
    </div>
  </section>

  <!-- Screen 2: Authentication -->
  <section id="screen-auth" class="screen">
    <div class="card">
      <div class="brand">
        <div class="brand-mark" aria-hidden="true">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="white">
            <path d="M12 1a5 5 0 0 0-5 5v3H6a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-9a2 2 0 0 0-2-2h-1V6a5 5 0 0 0-5-5zm-3 5a3 3 0 1 1 6 0v3H9V6z"/>
          </svg>
        </div>
        <div>
          <div class="brand-title">Authenticate Viewer</div>
          <div class="brand-sub">Scan Host QR or enter Security PIN</div>
        </div>
      </div>

      <div class="tabs" role="tablist">
        <button id="tab-pin" class="tab active" type="button">Security PIN</button>
        <button id="tab-qr" class="tab" type="button">QR Code</button>
      </div>

      <div id="auth-error" class="error-box"></div>

      <!-- PIN Panel -->
      <div id="panel-pin">
        <p class="lead" style="margin-bottom:14px;">Enter the 6-digit PIN displayed on the Host's Connection Management screen.</p>
        <input id="pin-input" class="input-pin" type="tel" inputmode="numeric" maxlength="6" placeholder="••••••" autocomplete="one-time-code" />
        <button id="btn-submit-pin" class="btn btn-primary" type="button">Verify &amp; Join</button>
      </div>

      <!-- QR Panel -->
      <div id="panel-qr" style="display:none;">
        <div id="qr-video-wrap">
          <video id="qr-video" playsinline muted></video>
        </div>
        <div id="qr-http-note" class="info-box" style="display:none;">
          Live camera preview in browsers requires HTTPS. Use <strong>Take QR Photo</strong> below (works over local Wi-Fi/Hotspot) or paste the scanned token.
        </div>
        <div class="stack">
          <button id="btn-start-camera" class="btn btn-primary" type="button">Scan QR with Live Camera</button>
          <label class="btn btn-secondary" for="qr-file-input" style="cursor:pointer;">
            Take QR Photo / Upload Image
          </label>
          <input id="qr-file-input" type="file" accept="image/*" capture="environment" style="display:none;" />
          <input id="qr-token-input" class="input-text" type="text" placeholder="Or paste scanned QR token / payload" />
          <button id="btn-submit-qr-token" class="btn btn-secondary" type="button">Authenticate Token</button>
        </div>
      </div>

      <button id="btn-auth-back" class="btn btn-secondary" type="button" style="margin-top:14px;">Back</button>
    </div>
  </section>

  <!-- Screen 3: WebRTC Cinema Stage -->
  <section id="screen-player" class="screen">
    <div id="stage">
      <div id="webrtc-player-host">
        <video id="webrtc-video" autoplay playsinline muted></video>
      </div>

      <div id="compat-banner"></div>

      <div id="tap-play-overlay">
        <button id="tap-play-btn" type="button">Tap to Start &amp; Unmute Stream</button>
      </div>

      <div id="waiting-overlay">
        <div class="brand-mark" style="margin-bottom:16px;" aria-hidden="true">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="white">
            <path d="M8 5v14l11-7z"/>
          </svg>
        </div>
        <h1 id="waiting-title" style="font-size:22px;">Connected to SmartX Cinema</h1>
        <p id="waiting-subtitle" class="lead" style="max-width:400px; margin-bottom:20px;">
          Waiting for the Host to start Live WebRTC Streaming…
        </p>
        <button id="btn-waiting-reconnect" class="btn btn-primary" type="button" style="display:none; max-width:240px;">
          Reconnect Stream
        </button>
      </div>

      <div id="hud">
        <span class="dot" id="ws-dot"></span>
        <span id="ws-label" style="font-size:12px; color:#A1A1AA;">Connected</span>
        <button id="btn-toggle-mute" class="hud-btn" type="button">Tap to Unmute</button>
        <button id="btn-hud-reconnect" class="hud-btn" type="button" style="display:none;">Reconnect</button>
        <button id="btn-toggle-fs" class="hud-btn" type="button">Full Screen</button>
      </div>
    </div>
  </section>

  <!-- Post-Auth Fullscreen Confirmation Modal -->
  <div id="fullscreen-modal" class="modal-backdrop" role="dialog" aria-modal="true">
    <div class="card">
      <h1 style="font-size:21px;">Would you like to watch this live stream in full-screen mode?</h1>
      <p class="lead" style="margin-bottom:20px;">
        Full-screen mode hides browser distractions and unlocks sound playback for the live WebRTC cinema feed.
      </p>
      <div class="stack">
        <button id="btn-fs-yes" class="btn btn-primary" type="button">Yes, Watch Full Screen</button>
        <button id="btn-fs-no" class="btn btn-secondary" type="button">Not Now</button>
      </div>
    </div>
  </div>

  <script>
    (function () {
      const screens = {
        welcome: document.getElementById('screen-welcome'),
        auth: document.getElementById('screen-auth'),
        player: document.getElementById('screen-player')
      };

      const hostDot = document.getElementById('host-dot');
      const hostStatusText = document.getElementById('host-status-text');
      const welcomeError = document.getElementById('welcome-error');
      const authError = document.getElementById('auth-error');
      const pinInput = document.getElementById('pin-input');
      const qrTokenInput = document.getElementById('qr-token-input');
      const qrFileInput = document.getElementById('qr-file-input');
      const qrVideoWrap = document.getElementById('qr-video-wrap');
      const qrVideo = document.getElementById('qr-video');
      const qrHttpNote = document.getElementById('qr-http-note');
      const btnStartCamera = document.getElementById('btn-start-camera');
      const fullscreenModal = document.getElementById('fullscreen-modal');
      const waitingOverlay = document.getElementById('waiting-overlay');
      const waitingTitle = document.getElementById('waiting-title');
      const waitingSubtitle = document.getElementById('waiting-subtitle');
      const btnWaitingReconnect = document.getElementById('btn-waiting-reconnect');
      const tapPlayOverlay = document.getElementById('tap-play-overlay');
      const tapPlayBtn = document.getElementById('tap-play-btn');
      const webrtcHost = document.getElementById('webrtc-player-host');
      const webrtcVideo = document.getElementById('webrtc-video');
      const compatBanner = document.getElementById('compat-banner');
      const hud = document.getElementById('hud');
      const wsDot = document.getElementById('ws-dot');
      const wsLabel = document.getElementById('ws-label');
      const btnMute = document.getElementById('btn-toggle-mute');
      const btnHudReconnect = document.getElementById('btn-hud-reconnect');
      const btnFs = document.getElementById('btn-toggle-fs');
      const btnInstallPwa = document.getElementById('btn-install-pwa');

      let wsTicket = null;
      let ws = null;
      let reconnectTimer = null;
      let reconnectAttempt = 0;
      let hudHideTimer = null;
      let cameraStream = null;
      let scanLoopActive = false;
      let deferredInstallPrompt = null;

      let pc = null;
      let currentStreamId = '';
      let inboundMediaStream = null;
      let pendingRemoteIce = [];
      let hasRemoteDescription = false;
      let viewerMuted = true;
      let streamPausedByHost = false;
      let currentVideoTitle = '';

      window.addEventListener('beforeinstallprompt', (e) => {
        e.preventDefault();
        deferredInstallPrompt = e;
        btnInstallPwa.style.display = 'inline-flex';
      });

      btnInstallPwa.addEventListener('click', async () => {
        if (!deferredInstallPrompt) return;
        deferredInstallPrompt.prompt();
        await deferredInstallPrompt.userChoice;
        deferredInstallPrompt = null;
        btnInstallPwa.style.display = 'none';
      });

      function showScreen(name) {
        Object.values(screens).forEach((el) => el.classList.remove('active'));
        screens[name].classList.add('active');
        if (name !== 'auth') stopCameraScanner();
      }

      function showError(box, msg) {
        box.textContent = msg;
        box.classList.add('visible');
      }

      function clearErrors() {
        welcomeError.classList.remove('visible');
        authError.classList.remove('visible');
      }

      async function pollSessionStatus() {
        try {
          const res = await fetch('/api/session', { cache: 'no-store' });
          if (!res.ok) throw new Error('Host unreachable');
          const data = await res.json();
          if (data.viewerConnected) {
            hostDot.classList.add('busy');
            hostStatusText.textContent = 'Another viewer is currently connected';
          } else {
            hostDot.classList.remove('busy');
            if (data.streamActive) {
              hostStatusText.textContent = data.currentVideoTitle
                ? 'Live stream ready • ' + data.currentVideoTitle
                : 'Host live stream active • Ready to join';
            } else {
              hostStatusText.textContent = data.currentVideoTitle
                ? 'Host ready • ' + data.currentVideoTitle
                : 'Host online • Ready for pairing';
            }
          }
        } catch (err) {
          hostDot.classList.add('busy');
          hostStatusText.textContent = 'Waiting for Host server…';
        }
      }

      pollSessionStatus();
      setInterval(() => {
        if (screens.welcome.classList.contains('active')) pollSessionStatus();
      }, 4000);

      document.getElementById('btn-connect-watch').addEventListener('click', () => {
        clearErrors();
        showScreen('auth');
        pinInput.focus();
      });

      document.getElementById('btn-auth-back').addEventListener('click', () => {
        clearErrors();
        showScreen('welcome');
      });

      const tabPin = document.getElementById('tab-pin');
      const tabQr = document.getElementById('tab-qr');
      const panelPin = document.getElementById('panel-pin');
      const panelQr = document.getElementById('panel-qr');

      tabPin.addEventListener('click', () => {
        clearErrors();
        stopCameraScanner();
        tabPin.classList.add('active');
        tabQr.classList.remove('active');
        panelPin.style.display = 'block';
        panelQr.style.display = 'none';
      });

      tabQr.addEventListener('click', () => {
        clearErrors();
        tabQr.classList.add('active');
        tabPin.classList.remove('active');
        panelPin.style.display = 'none';
        panelQr.style.display = 'block';
        const supportsLiveScanner = window.isSecureContext && navigator.mediaDevices && ('BarcodeDetector' in window);
        qrHttpNote.style.display = supportsLiveScanner ? 'none' : 'block';
        btnStartCamera.style.display = supportsLiveScanner ? 'inline-flex' : 'none';
      });

      async function handleAuthResponse(res) {
        const payload = await res.json().catch(() => ({}));
        if (res.ok && payload.wsTicket) {
          wsTicket = payload.wsTicket;
          clearErrors();
          showScreen('player');
          fullscreenModal.classList.add('active');
          connectWebSocket();
          return;
        }
        const msg = payload.error || 'Authentication failed. Check your PIN or QR token.';
        showError(authError, msg);
      }

      document.getElementById('btn-submit-pin').addEventListener('click', async () => {
        clearErrors();
        const pin = (pinInput.value || '').trim();
        if (!/^\d{6}$/.test(pin)) {
          showError(authError, 'Please enter a valid 6-digit numeric PIN.');
          return;
        }
        try {
          const res = await fetch('/api/auth/pin', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ pin })
          });
          await handleAuthResponse(res);
        } catch (err) {
          showError(authError, 'Unable to reach Host server. Verify Wi-Fi or Hotspot connection.');
        }
      });

      pinInput.addEventListener('keydown', (e) => {
        if (e.key === 'Enter') document.getElementById('btn-submit-pin').click();
      });

      document.getElementById('btn-submit-qr-token').addEventListener('click', async () => {
        clearErrors();
        const token = (qrTokenInput.value || '').trim();
        if (!token) {
          showError(authError, 'Paste the scanned QR token or payload first.');
          return;
        }
        await authenticateQrToken(token);
      });

      async function authenticateQrToken(rawPayload) {
        try {
          const res = await fetch('/api/auth/qr', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ qrPayload: rawPayload })
          });
          await handleAuthResponse(res);
        } catch (err) {
          showError(authError, 'Network error while verifying QR token.');
        }
      }

      qrFileInput.addEventListener('change', async (e) => {
        clearErrors();
        const file = e.target.files && e.target.files[0];
        if (!file) return;
        try {
          const buf = await file.arrayBuffer();
          const res = await fetch('/api/auth/qr-image', {
            method: 'POST',
            headers: { 'Content-Type': file.type || 'application/octet-stream' },
            body: buf
          });
          await handleAuthResponse(res);
        } catch (err) {
          showError(authError, 'Could not upload or decode QR image. Try PIN authentication instead.');
        } finally {
          qrFileInput.value = '';
        }
      });

      btnStartCamera.addEventListener('click', async () => {
        clearErrors();
        try {
          cameraStream = await navigator.mediaDevices.getUserMedia({
            video: { facingMode: 'environment' }
          });
          qrVideo.srcObject = cameraStream;
          await qrVideo.play();
          qrVideoWrap.classList.add('active');
          scanLoopActive = true;
          const detector = new BarcodeDetector({ formats: ['qr_code'] });
          const scanFrame = async () => {
            if (!scanLoopActive) return;
            try {
              const codes = await detector.detect(qrVideo);
              if (codes && codes.length > 0 && codes[0].rawValue) {
                stopCameraScanner();
                await authenticateQrToken(codes[0].rawValue);
                return;
              }
            } catch (_) {}
            requestAnimationFrame(scanFrame);
          };
          requestAnimationFrame(scanFrame);
        } catch (err) {
          showError(authError, 'Camera permission unavailable. Use "Take QR Photo" or Security PIN.');
        }
      });

      function stopCameraScanner() {
        scanLoopActive = false;
        qrVideoWrap.classList.remove('active');
        if (cameraStream) {
          cameraStream.getTracks().forEach((t) => t.stop());
          cameraStream = null;
        }
      }

      async function enterCinemaFullscreen() {
        const el = document.documentElement;
        try {
          if (el.requestFullscreen) {
            await el.requestFullscreen();
          } else if (el.webkitRequestFullscreen) {
            el.webkitRequestFullscreen();
          }
        } catch (_) {}
        try {
          if (screen.orientation && screen.orientation.lock) {
            await screen.orientation.lock('landscape');
          }
        } catch (_) {}
      }

      function unlockAudioWithGesture() {
        viewerMuted = false;
        updateMuteUi();
        webrtcVideo.muted = false;
        if (webrtcVideo.srcObject) {
          webrtcVideo.play().catch(() => {
            tapPlayOverlay.classList.add('visible');
          });
        }
        tapPlayOverlay.classList.remove('visible');
      }

      document.getElementById('btn-fs-yes').addEventListener('click', async () => {
        fullscreenModal.classList.remove('active');
        unlockAudioWithGesture();
        await enterCinemaFullscreen();
        scheduleHudHide();
      });

      document.getElementById('btn-fs-no').addEventListener('click', () => {
        fullscreenModal.classList.remove('active');
        unlockAudioWithGesture();
        scheduleHudHide();
      });

      btnFs.addEventListener('click', async () => {
        if (document.fullscreenElement) {
          try { await document.exitFullscreen(); } catch (_) {}
        } else {
          await enterCinemaFullscreen();
        }
        scheduleHudHide();
      });

      btnMute.addEventListener('click', () => {
        viewerMuted = !viewerMuted;
        webrtcVideo.muted = viewerMuted;
        updateMuteUi();
        if (!viewerMuted && webrtcVideo.srcObject) {
          webrtcVideo.play().catch(() => {});
        }
        scheduleHudHide();
      });

      tapPlayBtn.addEventListener('click', () => {
        unlockAudioWithGesture();
      });

      function requestStreamReconnect(reason) {
        if (ws && ws.readyState === WebSocket.OPEN) {
          ws.send(JSON.stringify({
            type: 'STREAM_RECONNECT_REQUEST',
            streamId: currentStreamId || '',
            reason: reason || 'Viewer requested reconnect'
          }));
          setHudStatus('warn', 'Reconnecting…');
        } else {
          connectWebSocket();
        }
      }

      btnWaitingReconnect.addEventListener('click', () => requestStreamReconnect('Viewer manual reconnect'));
      btnHudReconnect.addEventListener('click', () => requestStreamReconnect('Viewer HUD reconnect'));

      function updateMuteUi() {
        btnMute.textContent = viewerMuted ? 'Tap to Unmute' : 'Sound On';
      }

      function setHudStatus(level, label) {
        wsDot.classList.remove('busy', 'warn');
        if (level === 'busy') wsDot.classList.add('busy');
        else if (level === 'warn') wsDot.classList.add('warn');
        wsLabel.textContent = label;
      }

      function showBanner(msg) {
        if (msg) {
          compatBanner.textContent = msg;
          compatBanner.classList.add('visible');
        } else {
          compatBanner.classList.remove('visible');
        }
      }

      function scheduleHudHide() {
        hud.classList.remove('hidden');
        if (hudHideTimer) clearTimeout(hudHideTimer);
        hudHideTimer = setTimeout(() => {
          hud.classList.add('hidden');
        }, 3500);
      }

      document.getElementById('stage').addEventListener('click', () => {
        scheduleHudHide();
      });

      function connectWebSocket() {
        if (!wsTicket) return;
        const proto = location.protocol === 'https:' ? 'wss:' : 'ws:';
        const url = proto + '//' + location.host + '/ws/sync?ticket=' + encodeURIComponent(wsTicket);
        ws = new WebSocket(url);

        ws.onopen = () => {
          reconnectAttempt = 0;
          setHudStatus('ok', 'Connected');
        };

        ws.onmessage = (event) => {
          try {
            const msg = JSON.parse(event.data);
            handleSignalOrSyncMessage(msg);
          } catch (_) {}
        };

        ws.onclose = (ev) => {
          setHudStatus('busy', 'Disconnected');
          if (ev.code === 4001 || ev.code === 4003) {
            returnToWelcome('Session ended or disconnected by Host.');
            return;
          }
          setHudStatus('warn', 'Reconnecting…');
          scheduleReconnect();
        };

        ws.onerror = () => {
          setHudStatus('busy', 'Link Error');
        };
      }

      function scheduleReconnect() {
        if (!wsTicket) return;
        if (reconnectTimer) clearTimeout(reconnectTimer);
        const delay = Math.min(8000, 1000 * Math.pow(1.5, reconnectAttempt++));
        reconnectTimer = setTimeout(() => {
          if (wsTicket) connectWebSocket();
        }, delay);
      }

      function returnToWelcome(reason) {
        wsTicket = null;
        if (reconnectTimer) clearTimeout(reconnectTimer);
        if (ws) { try { ws.close(); } catch (_) {} ws = null; }
        closeWebRtcPeer();
        fullscreenModal.classList.remove('active');
        showScreen('welcome');
        if (reason) showError(welcomeError, reason);
        pollSessionStatus();
      }

      function closeWebRtcPeer() {
        hasRemoteDescription = false;
        pendingRemoteIce = [];
        inboundMediaStream = null;
        if (pc) {
          try { pc.ontrack = null; pc.onicecandidate = null; pc.oniceconnectionstatechange = null; pc.close(); } catch (_) {}
          pc = null;
        }
        try {
          webrtcVideo.pause();
          webrtcVideo.srcObject = null;
        } catch (_) {}
        webrtcHost.classList.remove('active');
        tapPlayOverlay.classList.remove('visible');
        btnHudReconnect.style.display = 'none';
      }

      async function handleWebRtcOffer(msg) {
        if (!msg.sdp) return;
        closeWebRtcPeer();
        currentStreamId = msg.streamId || '';
        currentVideoTitle = msg.videoTitle || currentVideoTitle || 'Live Stream';
        streamPausedByHost = false;

        if (typeof RTCPeerConnection === 'undefined') {
          showWaitingState(
            'WebRTC Unsupported Browser',
            'This browser does not support RTCPeerConnection. Please open SmartX Cinema in Chrome, Edge, or Safari.',
            false
          );
          return;
        }

        setHudStatus('warn', 'Connecting Stream…');
        showWaitingState(
          'Connecting Live Stream…',
          'Establishing direct peer-to-peer WebRTC media connection with Host for ' + currentVideoTitle + '…',
          false
        );

        pc = new RTCPeerConnection({ iceServers: [] });
        inboundMediaStream = new MediaStream();

        pc.ontrack = (ev) => {
          if (ev.streams && ev.streams[0]) {
            inboundMediaStream = ev.streams[0];
          } else if (ev.track) {
            inboundMediaStream.addTrack(ev.track);
          }
          webrtcVideo.srcObject = inboundMediaStream;
          webrtcVideo.muted = viewerMuted;
          webrtcHost.classList.add('active');
          waitingOverlay.classList.add('hidden');
          btnWaitingReconnect.style.display = 'none';

          webrtcVideo.play().catch(() => {
            // Fallback: play muted first so video renders, then show tap-to-unmute overlay
            viewerMuted = true;
            webrtcVideo.muted = true;
            updateMuteUi();
            webrtcVideo.play().catch(() => {});
            tapPlayOverlay.classList.add('visible');
          });
        };

        pc.onicecandidate = (ev) => {
          if (ev.candidate && ws && ws.readyState === WebSocket.OPEN) {
            ws.send(JSON.stringify({
              type: 'ICE_CANDIDATE',
              streamId: currentStreamId,
              candidate: ev.candidate.candidate,
              sdpMid: ev.candidate.sdpMid || '0',
              sdpMLineIndex: typeof ev.candidate.sdpMLineIndex === 'number' ? ev.candidate.sdpMLineIndex : 0
            }));
          }
        };

        pc.oniceconnectionstatechange = () => {
          if (!pc) return;
          const st = pc.iceConnectionState;
          if (st === 'connected' || st === 'completed') {
            setHudStatus('ok', streamPausedByHost ? 'Paused by Host' : 'Live WebRTC');
            btnHudReconnect.style.display = 'none';
            if (msg.audioEnabled === false) {
              showBanner('Live video streaming active (Host audio unavailable — streaming video only).');
            } else if (!streamPausedByHost) {
              showBanner('');
            }
          } else if (st === 'disconnected') {
            setHudStatus('warn', 'Reconnecting…');
            btnHudReconnect.style.display = 'inline-flex';
            showBanner('Connection unstable — attempting WebRTC recovery…');
          } else if (st === 'failed' || st === 'closed') {
            setHudStatus('busy', 'Stream Interrupted');
            btnHudReconnect.style.display = 'inline-flex';
            showWaitingState(
              'Stream Connection Interrupted',
              'The local Wi-Fi WebRTC link dropped. Tap Reconnect Stream to resume.',
              true
            );
          }
        };

        try {
          await pc.setRemoteDescription({ type: 'offer', sdp: msg.sdp });
          hasRemoteDescription = true;
          while (pendingRemoteIce.length > 0) {
            const cand = pendingRemoteIce.shift();
            try { await pc.addIceCandidate(cand); } catch (_) {}
          }
          const answer = await pc.createAnswer();
          await pc.setLocalDescription(answer);
          if (ws && ws.readyState === WebSocket.OPEN) {
            ws.send(JSON.stringify({
              type: 'WEBRTC_ANSWER',
              streamId: currentStreamId,
              sdp: answer.sdp
            }));
          }
        } catch (err) {
          setHudStatus('busy', 'Negotiation Failed');
          showWaitingState(
            'Unable to Start WebRTC Stream',
            'WebRTC negotiation failed (' + (err && err.message ? err.message : 'SDP error') + ').',
            true
          );
        }
      }

      async function handleRemoteIce(msg) {
        if (!msg.candidate) return;
        const candObj = {
          candidate: msg.candidate,
          sdpMid: msg.sdpMid || '0',
          sdpMLineIndex: typeof msg.sdpMLineIndex === 'number' ? msg.sdpMLineIndex : 0
        };
        if (!pc || !hasRemoteDescription) {
          pendingRemoteIce.push(candObj);
          return;
        }
        try {
          await pc.addIceCandidate(candObj);
        } catch (_) {}
      }

      function showWaitingState(title, subtitle, showReconnect) {
        waitingOverlay.classList.remove('hidden');
        waitingTitle.textContent = title;
        waitingSubtitle.textContent = subtitle;
        btnWaitingReconnect.style.display = showReconnect ? 'inline-flex' : 'none';
      }

      function handleSignalOrSyncMessage(msg) {
        if (!msg || !msg.type) return;

        switch (msg.type) {
          case 'SESSION_ENDED':
          case 'HOST_DISCONNECTED':
            returnToWelcome(msg.message || 'The Host ended the screening session.');
            return;

          case 'WEBRTC_OFFER':
            handleWebRtcOffer(msg);
            return;

          case 'ICE_CANDIDATE':
            handleRemoteIce(msg);
            return;

          case 'STREAM_STARTED':
            if (msg.videoTitle) currentVideoTitle = msg.videoTitle;
            if (msg.audioEnabled === false) {
              showBanner(msg.message || 'Streaming video only (Host audio capture unavailable).');
            } else if (msg.message) {
              showBanner(msg.message);
            }
            return;

          case 'STREAM_PAUSED':
            streamPausedByHost = true;
            setHudStatus('warn', 'Paused by Host');
            showBanner('Playback paused by Host.');
            return;

          case 'STREAM_RESUMED':
            streamPausedByHost = false;
            setHudStatus('ok', 'Live WebRTC');
            showBanner('');
            return;

          case 'STREAM_STOPPED':
            closeWebRtcPeer();
            showBanner('');
            setHudStatus('ok', 'Connected');
            showWaitingState(
              'Live Stream Ended',
              msg.message || 'Host stopped live streaming. Waiting for Host to start the next video stream…',
              false
            );
            return;

          case 'STREAM_ERROR':
            closeWebRtcPeer();
            setHudStatus('busy', 'Stream Error');
            showWaitingState(
              msg.protectedContent ? 'Protected Media Cannot Be Streamed' : 'Live Stream Unavailable',
              msg.message || 'The Host reported a streaming error.',
              !msg.protectedContent
            );
            return;

          case 'VIDEO_LOADED':
          case 'VIDEO_CHANGED':
            if (msg.title) currentVideoTitle = msg.title;
            if (!pc) {
              showWaitingState(
                'Ready on Host: ' + (currentVideoTitle || 'Video Selected'),
                'Waiting for Host to start Live WebRTC Stream…',
                false
              );
            }
            return;

          case 'PAUSE':
            if (pc) {
              streamPausedByHost = true;
              setHudStatus('warn', 'Paused by Host');
              showBanner('Playback paused by Host.');
            }
            return;

          case 'PLAY':
            if (pc) {
              streamPausedByHost = false;
              setHudStatus('ok', 'Live WebRTC');
              showBanner('');
            }
            return;

          case 'VOLUME_CHANGED':
            if (pc && typeof msg.volume === 'number' && !viewerMuted) {
              webrtcVideo.volume = Math.max(0, Math.min(1, msg.volume / 100.0));
              webrtcVideo.muted = Boolean(msg.muted);
            }
            return;
        }
      }
    })();
  </script>
</body>
</html>
    """.trimIndent()
}
