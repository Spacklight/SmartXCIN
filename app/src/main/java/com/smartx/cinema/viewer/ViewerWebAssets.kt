package com.smartx.cinema.viewer

object ViewerWebAssets {

  val webManifestJson: String =
    """
    {
      "name": "SmartX Cinema Viewer",
      "short_name": "SmartX Cinema",
      "description": "Local wireless cinema viewer",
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

    #yt-player-host, #fb-player-host {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
      display: none;
      background: #090909;
    }

    #yt-player-host.active, #fb-player-host.active { display: flex; align-items: center; justify-content: center; }

    #yt-player-host iframe, #fb-player-host iframe {
      width: 100% !important;
      height: 100% !important;
      border: 0 !important;
      background: #090909 !important;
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
      background: #090909;
      z-index: 4;
    }

    #waiting-overlay.hidden { display: none; }

    #tap-play-overlay {
      position: absolute;
      inset: 0;
      display: none;
      align-items: center;
      justify-content: center;
      background: rgba(9, 9, 9, 0.55);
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
      align-items: center;
      gap: 10px;
      padding: 8px 14px;
      background: rgba(24, 24, 24, 0.85);
      backdrop-filter: blur(10px);
      border: 1px solid rgba(255, 255, 255, 0.12);
      border-radius: 999px;
      z-index: 10;
      transition: opacity 0.25s ease;
    }

    #hud.hidden { opacity: 0.28; }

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
      background: rgba(24, 24, 24, 0.9);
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
          <div class="brand-sub">Private Wireless Screening</div>
        </div>
      </div>

      <div class="status-pill" id="host-status-pill">
        <span class="dot" id="host-dot"></span>
        <span id="host-status-text">Checking host availability…</span>
      </div>

      <h1>Ready for synchronized cinema playback</h1>
      <p class="lead">
        Connect directly to the Host device over your local Wi-Fi or Hotspot. No app installation required.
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

  <!-- Screen 3: Video Cinema Stage -->
  <section id="screen-player" class="screen">
    <div id="stage">
      <div id="fb-root"></div>
      <div id="yt-player-host"><div id="yt-iframe-target"></div></div>
      <div id="fb-player-host"></div>

      <div id="compat-banner"></div>

      <div id="tap-play-overlay">
        <button id="tap-play-btn" type="button">Tap to Start &amp; Unmute Video</button>
      </div>

      <div id="waiting-overlay">
        <div class="brand-mark" style="margin-bottom:16px;" aria-hidden="true">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="white">
            <path d="M8 5v14l11-7z"/>
          </svg>
        </div>
        <h1 id="waiting-title" style="font-size:22px;">Connected to SmartX Cinema</h1>
        <p id="waiting-subtitle" class="lead" style="max-width:380px; margin-bottom:16px;">
          Waiting for the Host to load a YouTube or Facebook video…
        </p>
        <a id="waiting-external-link"
           class="btn btn-primary"
           href="#"
           target="_blank"
           rel="noopener noreferrer"
           style="display:none; max-width:280px; text-decoration:none;">
          Open Video in Browser
        </a>
      </div>

      <div id="hud">
        <span class="dot" id="ws-dot"></span>
        <span id="ws-label" style="font-size:12px; color:#A1A1AA;">Synced</span>
        <button id="btn-toggle-mute" class="hud-btn" type="button">Tap to Unmute</button>
        <button id="btn-toggle-fs" class="hud-btn" type="button">Full Screen</button>
      </div>
    </div>
  </section>

  <!-- Post-Auth Fullscreen Confirmation Modal -->
  <div id="fullscreen-modal" class="modal-backdrop" role="dialog" aria-modal="true">
    <div class="card">
      <h1 style="font-size:21px;">Would you like to watch this video in full-screen mode?</h1>
      <p class="lead" style="margin-bottom:20px;">
        Full-screen mode hides browser distractions and locks landscape orientation where your browser supports it.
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
      const waitingExternalLink = document.getElementById('waiting-external-link');
      const tapPlayOverlay = document.getElementById('tap-play-overlay');
      const tapPlayBtn = document.getElementById('tap-play-btn');
      const ytHost = document.getElementById('yt-player-host');
      const fbHost = document.getElementById('fb-player-host');
      const compatBanner = document.getElementById('compat-banner');
      const hud = document.getElementById('hud');
      const wsDot = document.getElementById('ws-dot');
      const wsLabel = document.getElementById('ws-label');
      const btnMute = document.getElementById('btn-toggle-mute');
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

      let ytApiReady = false;
      let ytApiLoading = false;
      let ytPlayer = null;
      let ytPlayerReady = false;
      let fbSdkInitialized = false;
      let fbSdkLoading = false;
      let fbPlayer = null;
      let fbApiReady = false;
      let currentPlatform = null;
      let currentVideoId = '';
      let currentOriginalUrl = '';
      let pendingSyncState = null;
      let viewerMuted = true;
      let lastSeekAtMs = 0;
      let autoplayVerifyTimer = null;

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
            hostStatusText.textContent = data.currentVideoTitle
              ? 'Host ready • ' + data.currentVideoTitle
              : 'Host online • Ready for pairing';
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

      document.getElementById('btn-fs-yes').addEventListener('click', async () => {
        fullscreenModal.classList.remove('active');
        await enterCinemaFullscreen();
        scheduleHudHide();
      });

      document.getElementById('btn-fs-no').addEventListener('click', () => {
        fullscreenModal.classList.remove('active');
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
        updateMuteUi();
        const vol = pendingSyncState ? pendingSyncState.volume : 100;
        const hostMuted = pendingSyncState ? pendingSyncState.muted : false;
        if (currentPlatform === 'YOUTUBE') {
          applyVolumeToYouTube(vol, hostMuted);
          if (!viewerMuted && pendingSyncState && pendingSyncState.isPlaying && ytPlayer && ytPlayerReady) {
            try { ytPlayer.playVideo(); } catch (_) {}
          }
        } else if (currentPlatform === 'FACEBOOK') {
          applyVolumeToFacebook(vol, hostMuted);
          if (!viewerMuted && pendingSyncState && pendingSyncState.isPlaying && fbPlayer && fbApiReady) {
            try { fbPlayer.play && fbPlayer.play(); } catch (_) {}
          }
        }
        scheduleHudHide();
      });

      tapPlayBtn.addEventListener('click', () => {
        tapPlayOverlay.classList.remove('visible');
        viewerMuted = false;
        updateMuteUi();
        if (currentPlatform === 'YOUTUBE' && ytPlayer && ytPlayerReady) {
          try {
            ytPlayer.unMute();
            ytPlayer.setVolume(pendingSyncState ? pendingSyncState.volume : 100);
            if (pendingSyncState && typeof pendingSyncState.positionSec === 'number') {
              ytPlayer.seekTo(pendingSyncState.positionSec, true);
              lastSeekAtMs = Date.now();
            }
            ytPlayer.playVideo();
          } catch (_) {}
        } else if (currentPlatform === 'FACEBOOK' && fbPlayer && fbApiReady) {
          try {
            if (fbPlayer.unmute) fbPlayer.unmute();
            if (fbPlayer.setVolume) fbPlayer.setVolume((pendingSyncState ? pendingSyncState.volume : 100) / 100.0);
            if (pendingSyncState && typeof pendingSyncState.positionSec === 'number' && fbPlayer.seek) {
              fbPlayer.seek(pendingSyncState.positionSec);
              lastSeekAtMs = Date.now();
            }
            if (fbPlayer.play) fbPlayer.play();
          } catch (_) {}
        }
      });

      function updateMuteUi() {
        btnMute.textContent = viewerMuted ? 'Tap to Unmute' : 'Sound On';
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
          wsDot.classList.remove('busy');
          wsLabel.textContent = 'Synced';
        };

        ws.onmessage = (event) => {
          try {
            const msg = JSON.parse(event.data);
            handleSyncMessage(msg);
          } catch (_) {}
        };

        ws.onclose = (ev) => {
          wsDot.classList.add('busy');
          if (ev.code === 4001 || ev.code === 4003) {
            returnToWelcome('Session ended or disconnected by Host.');
            return;
          }
          wsLabel.textContent = 'Reconnecting…';
          scheduleReconnect();
        };

        ws.onerror = () => {
          wsDot.classList.add('busy');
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
        if (autoplayVerifyTimer) clearTimeout(autoplayVerifyTimer);
        if (ws) { try { ws.close(); } catch (_) {} ws = null; }
        destroyPlayers();
        fullscreenModal.classList.remove('active');
        showScreen('welcome');
        if (reason) showError(welcomeError, reason);
        pollSessionStatus();
      }

      function destroyPlayers() {
        currentPlatform = null;
        currentVideoId = '';
        currentOriginalUrl = '';
        fbPlayer = null;
        fbApiReady = false;
        ytHost.classList.remove('active');
        fbHost.classList.remove('active');
        fbHost.innerHTML = '';
        tapPlayOverlay.classList.remove('visible');
        compatBanner.classList.remove('visible');
        waitingExternalLink.style.display = 'none';
        waitingOverlay.classList.remove('hidden');
        waitingTitle.textContent = 'Connected to SmartX Cinema';
        waitingSubtitle.textContent = 'Waiting for the Host to load a video…';
        if (ytPlayer && ytPlayerReady && typeof ytPlayer.stopVideo === 'function') {
          try { ytPlayer.stopVideo(); } catch (_) {}
        }
      }

      function handleSyncMessage(msg) {
        if (!msg || !msg.type) return;

        if (msg.type === 'SESSION_ENDED') {
          returnToWelcome('The Host ended the screening session.');
          return;
        }

        if (msg.warning) {
          compatBanner.textContent = msg.warning;
          compatBanner.classList.add('visible');
        } else {
          compatBanner.classList.remove('visible');
        }

        if (msg.type === 'VIDEO_LOADED' || msg.type === 'VIDEO_CHANGED') {
          pendingSyncState = msg;
          loadVideoPlatform(msg);
          return;
        }

        pendingSyncState = Object.assign({}, pendingSyncState || {}, msg);

        if (currentPlatform === 'YOUTUBE' && ytPlayer && ytPlayerReady) {
          applyYouTubeSync(msg);
        } else if (currentPlatform === 'FACEBOOK' && fbPlayer && fbApiReady) {
          applyFacebookSync(msg);
        }
      }

      function showWaitingExternalFallback(title, subtitle, url) {
        fbHost.classList.remove('active');
        fbHost.innerHTML = '';
        fbPlayer = null;
        fbApiReady = false;
        waitingOverlay.classList.remove('hidden');
        waitingTitle.textContent = title;
        waitingSubtitle.textContent = subtitle;
        if (url) {
          waitingExternalLink.href = url;
          waitingExternalLink.style.display = 'inline-flex';
        } else {
          waitingExternalLink.style.display = 'none';
        }
      }

      function loadVideoPlatform(msg) {
        if (!msg.platform || (!msg.videoId && !msg.embedUrl && !msg.originalUrl)) return;
        currentPlatform = msg.platform;
        tapPlayOverlay.classList.remove('visible');
        waitingExternalLink.style.display = 'none';

        if (msg.platform === 'YOUTUBE') {
          fbHost.classList.remove('active');
          fbHost.innerHTML = '';
          fbPlayer = null;
          fbApiReady = false;
          ytHost.classList.add('active');
          waitingOverlay.classList.add('hidden');
          ensureYouTubeIframeApi(() => {
            if (ytPlayer && ytPlayerReady && currentVideoId === msg.videoId) {
              applyYouTubeSync(msg);
            } else {
              currentVideoId = msg.videoId;
              mountOrCueYouTube(msg);
            }
          });
        } else if (msg.platform === 'FACEBOOK') {
          ytHost.classList.remove('active');
          if (ytPlayer && ytPlayerReady && typeof ytPlayer.stopVideo === 'function') {
            try { ytPlayer.stopVideo(); } catch (_) {}
          }
          currentVideoId = msg.videoId;
          currentOriginalUrl = msg.originalUrl || '';
          mountFacebookPlayer(msg);
        }
      }

      function mountFacebookPlayer(msg) {
        const externalUrl = msg.originalUrl || msg.resolvedUrl || '';
        const mode = msg.playbackMode || 'FACEBOOK_EMBED';

        if (mode === 'FACEBOOK_DIRECT_WEBVIEW') {
          showWaitingExternalFallback(
            'Playing on Host WebView',
            'Facebook disabled embedded playback for this video, so the Host switched to Direct Facebook Page Playback. Browsers cannot frame regular Facebook pages, and remote sync controls are unavailable in this mode.',
            externalUrl
          );
          return;
        }

        if (mode === 'FACEBOOK_EXTERNAL_FALLBACK') {
          showWaitingExternalFallback(
            'Facebook Playback Unavailable Inside App',
            'This Facebook video could not play inside SmartX Cinema. You can open it directly in your browser (without synchronized controls).',
            externalUrl
          );
          return;
        }

        const targetUrl = msg.resolvedUrl || msg.originalUrl || '';
        fbPlayer = null;
        fbApiReady = false;
        fbHost.classList.add('active');
        fbHost.innerHTML = '';
        waitingOverlay.classList.add('hidden');

        const xfbmlWrap = document.createElement('div');
        xfbmlWrap.style.width = '100%';
        xfbmlWrap.style.height = '100%';
        xfbmlWrap.style.display = 'flex';
        xfbmlWrap.style.alignItems = 'center';
        xfbmlWrap.style.justifyContent = 'center';
        xfbmlWrap.style.background = '#090909';

        const fbDiv = document.createElement('div');
        fbDiv.className = 'fb-video';
        fbDiv.setAttribute('data-href', targetUrl);
        fbDiv.setAttribute('data-width', 'auto');
        fbDiv.setAttribute('data-allowfullscreen', 'true');
        fbDiv.setAttribute('data-autoplay', 'false');
        fbDiv.setAttribute('data-show-text', 'false');
        xfbmlWrap.appendChild(fbDiv);
        fbHost.appendChild(xfbmlWrap);

        const parseXfbml = () => {
          if (!window.FB) return;
          if (!fbSdkInitialized) {
            fbSdkInitialized = true;
            window.FB.init({ xfbml: false, version: 'v21.0' });
            window.FB.Event.subscribe('xfbml.ready', (ev) => {
              if (!ev || ev.type !== 'video' || !ev.instance || currentPlatform !== 'FACEBOOK') return;
              fbPlayer = ev.instance;
              fbApiReady = true;
              const iframe = fbHost.querySelector('iframe');
              if (iframe) iframe.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
              const target = pendingSyncState || msg;
              applyVolumeToFacebook(target.volume, target.muted);
              if (target.positionSec > 1 && fbPlayer.seek) {
                try { fbPlayer.seek(target.positionSec); lastSeekAtMs = Date.now(); } catch (_) {}
              }
              if (target.isPlaying && fbPlayer.play) {
                try { fbPlayer.play(); } catch (_) {}
              }
              fbPlayer.subscribe && fbPlayer.subscribe('error', () => {
                showWaitingExternalFallback(
                  'Facebook Embed Unavailable',
                  'Facebook reported an embed playback error on this device.',
                  externalUrl
                );
              });
            });
          }
          window.FB.XFBML.parse(xfbmlWrap);
        };

        if (window.FB && window.FB.XFBML && targetUrl) {
          parseXfbml();
        } else if (targetUrl) {
          window.fbAsyncInit = function () { parseXfbml(); };
          if (!fbSdkLoading && !document.getElementById('fb-sdk-script')) {
            fbSdkLoading = true;
            const js = document.createElement('script');
            js.id = 'fb-sdk-script';
            js.async = true;
            js.defer = true;
            js.crossOrigin = 'anonymous';
            js.src = 'https://connect.facebook.net/en_US/sdk.js';
            js.onerror = () => {
              fbSdkLoading = false;
              showWaitingExternalFallback(
                'Facebook SDK Unavailable',
                'Could not reach connect.facebook.net from this Viewer browser.',
                externalUrl
              );
            };
            document.head.appendChild(js);
          }
        }

        setTimeout(() => {
          if (currentPlatform === 'FACEBOOK' && (pendingSyncState?.playbackMode || 'FACEBOOK_EMBED') === 'FACEBOOK_EMBED' && !fbApiReady) {
            showWaitingExternalFallback(
              'Waiting for Host Fallback',
              'Facebook blocked official embed playback for this video. Waiting for Host or open directly in your browser.',
              externalUrl
            );
          }
        }, 7000);
      }

      function applyVolumeToFacebook(hostVol, hostMuted) {
        if (!fbPlayer || !fbApiReady) return;
        try {
          if (viewerMuted || hostMuted) {
            fbPlayer.mute && fbPlayer.mute();
          } else {
            fbPlayer.unmute && fbPlayer.unmute();
            if (typeof hostVol === 'number' && fbPlayer.setVolume) {
              fbPlayer.setVolume(Math.max(0, Math.min(1, hostVol / 100.0)));
            }
          }
        } catch (_) {}
      }

      function applyFacebookSync(msg) {
        if (!fbPlayer || !fbApiReady) return;
        try {
          switch (msg.type) {
            case 'PLAY':
              if (typeof msg.positionSec === 'number' && fbPlayer.getCurrentPosition && fbPlayer.seek) {
                const cur = fbPlayer.getCurrentPosition() || 0;
                if (Math.abs(cur - msg.positionSec) > 3.0) {
                  fbPlayer.seek(msg.positionSec);
                  lastSeekAtMs = Date.now();
                }
              }
              fbPlayer.play && fbPlayer.play();
              break;
            case 'PAUSE':
              fbPlayer.pause && fbPlayer.pause();
              break;
            case 'SEEK':
              if (typeof msg.positionSec === 'number' && fbPlayer.seek) {
                fbPlayer.seek(msg.positionSec);
                lastSeekAtMs = Date.now();
              }
              break;
            case 'VOLUME_CHANGED':
              applyVolumeToFacebook(msg.volume, msg.muted);
              break;
            case 'PLAYBACK_POSITION':
              if (Date.now() - lastSeekAtMs > 5000 && typeof msg.positionSec === 'number' && fbPlayer.getCurrentPosition && fbPlayer.seek) {
                const cur = fbPlayer.getCurrentPosition() || 0;
                if (Math.abs(cur - msg.positionSec) > 4.0) {
                  fbPlayer.seek(msg.positionSec);
                  lastSeekAtMs = Date.now();
                }
              }
              break;
          }
        } catch (_) {}
      }

      function ensureYouTubeIframeApi(onReady) {
        if (ytApiReady && window.YT && window.YT.Player) {
          onReady();
          return;
        }
        if (!ytApiLoading) {
          ytApiLoading = true;
          window.onYouTubeIframeAPIReady = () => {
            ytApiReady = true;
            if (pendingSyncState && pendingSyncState.platform === 'YOUTUBE') {
              currentVideoId = pendingSyncState.videoId;
              mountOrCueYouTube(pendingSyncState);
            }
          };
          const tag = document.createElement('script');
          tag.src = 'https://www.youtube.com/iframe_api';
          tag.onerror = () => {
            waitingOverlay.classList.remove('hidden');
            waitingTitle.textContent = 'YouTube Player Unavailable';
            waitingSubtitle.textContent = 'Viewer device cannot reach youtube.com to load the YouTube IFrame API.';
          };
          document.head.appendChild(tag);
        }
      }

      function verifyAutoplayStarted() {
        if (autoplayVerifyTimer) clearTimeout(autoplayVerifyTimer);
        autoplayVerifyTimer = setTimeout(() => {
          if (!ytPlayer || !ytPlayerReady || !pendingSyncState || !pendingSyncState.isPlaying) return;
          try {
            const st = ytPlayer.getPlayerState();
            if (st !== 1 && st !== 3) {
              tapPlayOverlay.classList.add('visible');
            }
          } catch (_) {}
        }, 1800);
      }

      function mountOrCueYouTube(msg) {
        if (ytPlayer && ytPlayerReady && typeof ytPlayer.loadVideoById === 'function') {
          if (msg.isPlaying) {
            ytPlayer.loadVideoById({ videoId: msg.videoId, startSeconds: msg.positionSec || 0 });
            lastSeekAtMs = Date.now();
            applyVolumeToYouTube(msg.volume, msg.muted);
            ytPlayer.playVideo();
            verifyAutoplayStarted();
          } else if (typeof ytPlayer.cueVideoById === 'function') {
            ytPlayer.cueVideoById({ videoId: msg.videoId, startSeconds: msg.positionSec || 0 });
            lastSeekAtMs = Date.now();
            applyVolumeToYouTube(msg.volume, msg.muted);
          } else {
            ytPlayer.loadVideoById({ videoId: msg.videoId, startSeconds: msg.positionSec || 0 });
            lastSeekAtMs = Date.now();
            applyVolumeToYouTube(msg.volume, msg.muted);
            setTimeout(() => { try { ytPlayer.pauseVideo(); } catch (_) {} }, 350);
          }
          return;
        }

        ytPlayerReady = false;
        ytPlayer = new YT.Player('yt-iframe-target', {
          videoId: msg.videoId,
          playerVars: {
            autoplay: msg.isPlaying ? 1 : 0,
            mute: viewerMuted ? 1 : 0,
            start: Math.max(0, Math.floor(msg.positionSec || 0)),
            controls: 0,
            rel: 0,
            modestbranding: 1,
            playsinline: 1,
            fs: 0,
            disablekb: 1,
            enablejsapi: 1
          },
          events: {
            onReady: (ev) => {
              ytPlayerReady = true;
              try {
                const iframe = ev.target.getIframe && ev.target.getIframe();
                if (iframe) iframe.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
              } catch (_) {}
              const target = pendingSyncState || msg;
              applyVolumeToYouTube(target.volume, target.muted);
              if (target.positionSec > 1) {
                ytPlayer.seekTo(target.positionSec, true);
                lastSeekAtMs = Date.now();
              }
              if (target.isPlaying) {
                ytPlayer.playVideo();
                verifyAutoplayStarted();
              } else {
                ytPlayer.pauseVideo();
              }
            },
            onStateChange: (ev) => {
              if (ev.data === 1) {
                tapPlayOverlay.classList.remove('visible');
              }
            },
            onError: (ev) => {
              waitingOverlay.classList.remove('hidden');
              waitingTitle.textContent = 'Playback Restricted';
              const code = ev && ev.data;
              if (code === 101 || code === 150 || code === 152 || code === 153) {
                waitingSubtitle.textContent = 'Embedding is disabled or restricted for this YouTube video (Error ' + code + ').';
              } else if (code === 100) {
                waitingSubtitle.textContent = 'This video is private, removed, or unavailable.';
              } else {
                waitingSubtitle.textContent = 'YouTube player error (' + code + ').';
              }
            }
          }
        });
      }

      function applyVolumeToYouTube(hostVol, hostMuted) {
        if (!ytPlayer || !ytPlayerReady || typeof ytPlayer.mute !== 'function') return;
        try {
          if (viewerMuted || hostMuted) {
            ytPlayer.mute();
          } else {
            ytPlayer.unMute();
            if (typeof hostVol === 'number') ytPlayer.setVolume(hostVol);
          }
        } catch (_) {}
      }

      function applyYouTubeSync(msg) {
        if (!ytPlayer || !ytPlayerReady || typeof ytPlayer.getPlayerState !== 'function') return;
        try {
          const state = ytPlayer.getPlayerState();
          switch (msg.type) {
            case 'VIDEO_LOADED':
            case 'VIDEO_CHANGED':
              if (msg.isPlaying) {
                ytPlayer.playVideo();
                verifyAutoplayStarted();
              }
              break;
            case 'PLAY':
              if (typeof msg.positionSec === 'number' && ytPlayer.getCurrentTime) {
                const cur = ytPlayer.getCurrentTime() || 0;
                if (Math.abs(cur - msg.positionSec) > 3.0) {
                  ytPlayer.seekTo(msg.positionSec, true);
                  lastSeekAtMs = Date.now();
                }
              }
              ytPlayer.playVideo();
              verifyAutoplayStarted();
              break;
            case 'PAUSE':
              tapPlayOverlay.classList.remove('visible');
              ytPlayer.pauseVideo();
              if (typeof msg.positionSec === 'number' && ytPlayer.getCurrentTime) {
                const cur = ytPlayer.getCurrentTime() || 0;
                if (Math.abs(cur - msg.positionSec) > 2.5) {
                  ytPlayer.seekTo(msg.positionSec, true);
                  lastSeekAtMs = Date.now();
                }
              }
              break;
            case 'SEEK':
              if (typeof msg.positionSec === 'number') {
                ytPlayer.seekTo(msg.positionSec, true);
                lastSeekAtMs = Date.now();
              }
              break;
            case 'VOLUME_CHANGED':
              applyVolumeToYouTube(msg.volume, msg.muted);
              break;
            case 'PLAYBACK_POSITION':
              if (state !== 3 && Date.now() - lastSeekAtMs > 5000 && typeof msg.positionSec === 'number' && ytPlayer.getCurrentTime) {
                const cur = ytPlayer.getCurrentTime() || 0;
                if (Math.abs(cur - msg.positionSec) > 4.0) {
                  ytPlayer.seekTo(msg.positionSec, true);
                  lastSeekAtMs = Date.now();
                }
              }
              if (msg.isPlaying && state !== 1 && state !== 3) {
                ytPlayer.playVideo();
                verifyAutoplayStarted();
              } else if (!msg.isPlaying && state === 1) {
                ytPlayer.pauseVideo();
              }
              break;
          }
        } catch (_) {}
      }
    })();
  </script>
</body>
</html>
    """.trimIndent()
}
