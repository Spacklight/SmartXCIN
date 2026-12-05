# SmartX Cinema

**SmartX Cinema** is a local wireless live video & audio streaming and synchronized playback Android application. One Android device acts as the **Host**—playing YouTube or Facebook videos inside an isolated fullscreen stage, capturing live playback via Android `MediaProjection` and `AudioPlaybackCapture` (Android 10+), and streaming real-time audio and video over **WebRTC** through a local embedded Ktor HTTP & WebSocket server—while one **Viewer** device watches from any standard web browser over the same local Wi-Fi network or the Host's Android Hotspot without installing any app or opening Facebook/YouTube URLs independently.

---

## Features

- **100% Local Wireless Architecture**: Powered by an embedded Ktor CIO HTTP & WebSocket server (`port 5556`) and LAN-only WebRTC (`iceServers: []`)—no Cloudflare Tunnel, ngrok, external STUN/TURN, or public hosting required.
- **Live WebRTC Audio & Video Streaming**:
  - Host captures the isolated `CinemaStageActivity` presentation via Android `MediaProjection` (`ScreenCapturerAndroid`) and streams hardware-encoded video (`DefaultVideoEncoderFactory` with adaptive bitrate scaling) and internal playback audio via Android 10+ `AudioPlaybackCaptureConfiguration` (`ExternalAudioProcessingFactory`).
  - Graceful audio fallback: if `RECORD_AUDIO` is denied, the device runs Android 8.0–9.x (API 26–28), or the source blocks playback audio capture, streaming automatically continues in **Video Only** mode with clear status indicators.
  - Isolated Host stage (`CinemaStageActivity`) keeps pairing PINs, QR codes, IP addresses, and navigation chrome hidden from screen capture with auto-hiding playback/stop controls.
- **Automatic Network & mDNS Discovery**: Detects live local IPv4 addresses across Wi-Fi and Android Portable Hotspot interfaces, listens for connectivity changes, and registers an NSD mDNS service (`cinema.local`)—displaying `http://cinema.local:5556` only when `.local` resolution is verified.
- **Single-Viewer Security & Pairing**:
  - Cryptographically random (`SecureRandom`) single-use QR token (configurable 2 / 5 / 10 minute expiry) and 6-digit Security PIN.
  - Per-IP rate limiting (5 invalid attempts trigger a 60-second cooldown).
  - Enforces a single active Viewer connection (`409 Conflict` for additional devices) and validates every `/ws/sync` WebSocket connection with a one-time ticket.
  - Supports Host-initiated **Disconnect Viewer**, credential regeneration, and bidirectional WebRTC signaling (`WEBRTC_OFFER`, `WEBRTC_ANSWER`, `ICE_CANDIDATE`, `STREAM_STARTED/PAUSED/RESUMED/STOPPED/ERROR`, `STREAM_RECONNECT_REQUEST`).
- **Responsive Browser WebRTC Viewer (`/` & `/manifest.webmanifest`)**:
  - Works in mobile Chrome, Edge, Samsung Internet, and desktop browsers with zero client installation and no independent Facebook/YouTube embed dependency.
  - Renders incoming WebRTC media inside a fullscreen `<video id="webrtc-video">` stage with audio unmute gesture unlock, stream state overlays, and one-tap **Reconnect**.
  - Displays a post-authentication full-screen confirmation dialog (*"Would you like to watch this video in full-screen mode?"*) with landscape orientation lock where supported.
- **YouTube & Facebook Host Playback**:
  - **YouTube**: Embedded YouTube Browser (`m.youtube.com` WebView with one-tap video detection), YouTube URL input (`watch?v=`, `youtu.be/`, `shorts/`, `live/`), and official YouTube IFrame Player API playback inside the Host stage.
  - **Facebook**: Three-level Host playback compatibility (Level 1 Official Meta Embedded Video Player -> Level 2 Direct Facebook Page WebView with cookie session support -> Level 3 External Browser Fallback).
- **Foreground Media & Projection Service**: `CinemaHostService` (`foregroundServiceType="mediaPlayback|mediaProjection"`) upgrades dynamically prior to `MediaProjection` acquisition, holds Wi-Fi & wake locks, and maintains a persistent notification with **Stop Live Stream** and **Stop Server** actions.
- **Dark Cinema Interface**: Material 3 dark UI (`#090909` primary, `#181818` surface, `#242424` cards, `#6366F1` accent) with adaptive phone (`NavigationBar`) and tablet (`NavigationRail`) layouts.

---

## Architecture

```text
app/src/main/java/
├── com/example/
│   ├── MainActivity.kt                  # Edge-to-edge NavHost, MediaProjection/Audio permission flow, NavigationBar/Rail
│   └── ui/theme/                        # Dark Cinema palette, bundled Google Fonts (Outfit, Plus Jakarta Sans, JetBrains Mono)
└── com/smartx/cinema/
    ├── SmartXCinemaApp.kt               # Application singleton owning CinemaHostManager
    ├── network/
    │   └── NetworkDiscoveryManager.kt   # IPv4 interface enumeration, Hotspot/Wi-Fi detection, NsdManager mDNS verification
    ├── player/
    │   ├── CinemaStageActivity.kt       # Isolated fullscreen Host capture stage hiding pairing/app controls
    │   ├── HostPlayerHtmlTemplates.kt   # Host YouTube IFrame API & Meta Embedded Video Player templates
    │   ├── HostPlayerWebView.kt         # Host WebView player & JS bridge with position/play/mute continuity
    │   ├── RecentVideosRepository.kt    # DataStore Preferences history for recently loaded links
    │   └── VideoUrlParser.kt            # Strict URL validation & official embed URL builder
    ├── security/
    │   ├── QrCodeGenerator.kt           # ZXing QR Bitmap generation & server-side QR image decoding
    │   └── SessionSecurityManager.kt    # SecureRandom PIN/QR tokens, rate limiting, single-viewer lock, WebSocket tickets
    ├── server/
    │   └── LocalCinemaServer.kt         # Ktor CIO HTTP & bidirectional WebSocket server (/ , /api/*, /ws/sync)
    ├── services/
    │   ├── CinemaHostManager.kt         # Coordinator bridging server, network, security, sync, signaling, and WebRTC
    │   └── CinemaHostService.kt         # mediaPlayback|mediaProjection ForegroundService with notification actions
    ├── streaming/
    │   ├── PlaybackAudioCaptureController.kt # Android 10+ AudioPlaybackCapture -> WebRTC PCM ExternalAudioProcessing
    │   └── WebRtcStreamManager.kt       # EglBase, PeerConnectionFactory, ScreenCapturerAndroid, PeerConnection, adaptive bitrate
    ├── synchronization/
    │   ├── CinemaJson.kt                # O(n) single-pass JSON builder & parser handling large multiline SDPs
    │   ├── PlaybackModels.kt            # SyncEventType, SyncMessage JSON protocol, HostPlaybackState
    │   ├── SyncCoordinator.kt           # Host-authoritative playback state machine & heartbeat
    │   ├── WebRtcSignalingModels.kt     # LiveStreamStatus, AudioCaptureMode, Outbound/Inbound WebRTC signal models
    │   └── WebRtcSignalingCoordinator.kt# Bidirectional WebRTC signaling state & event coordinator
    ├── ui/
    │   ├── CinemaComponents.kt          # Reusable cards, badges, clipboard & time formatters
    │   ├── CinemaViewModel.kt           # StateFlow UI state, permission requests, stream & credential controls
    │   ├── ConnectionsScreen.kt         # Local IPs, verified mDNS, QR code + timer, PIN, active viewer controls
    │   ├── DashboardScreen.kt           # Hero status, live stream status, Start/Stop Server, Hotspot setup guide
    │   ├── LiveStreamControlsCard.kt    # Live WebRTC stream controls, bitrate/audio badges & protected-content notice
    │   ├── PlayerScreen.kt              # Video stage, WebRTC live controls, scrub slider, transport/volume controls
    │   └── SourcesScreen.kt             # YouTube Browser WebView, YouTube URL, Facebook URL, recent history
    └── viewer/
        └── ViewerWebAssets.kt           # Self-contained dark HTML5/JS WebRTC Cinema Viewer app & PWA manifest
```

---

## Requirements

- **Host Device**: Android 8.0 (API 26) or higher, Wi-Fi or Portable Hotspot enabled.
- **Viewer Device**: Any smartphone, tablet, or computer with a modern web browser (e.g., Chrome, Edge, Safari) connected to the Host's Hotspot or same Wi-Fi network.
- **Internet on Devices**: Required *only* to stream YouTube/Facebook video media from those platforms' CDNs; the SmartX Cinema control plane, Viewer UI, QR/PIN auth, and WebSocket sync run 100% locally.
- **Build Toolchain**: JDK 17, Android Gradle Plugin 9.1.1, Android SDK 36.

---

## Development Setup & Build Instructions

1. Clone the repository:
   ```bash
   git clone <your-repo-url>
   cd SmartX-Cinema
   ```
2. Run unit & Robolectric tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
3. Run Android Lint:
   ```bash
   ./gradlew :app:lintDebug
   ```
4. Build the universal Debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Output APK path:
   `app/build/outputs/apk/debug/app-debug.apk`

---

## GitHub Actions & Downloading the APK

This repository includes `.github/workflows/android-build.yml`, which runs automatically on every push or pull request to `main` and supports manual runs via **Actions → Android CI Build → Run workflow**.

### Downloading the Generated APK from GitHub Actions
1. Open your repository on GitHub and click the **Actions** tab.
2. Select the latest successful **Android CI Build** workflow run.
3. Scroll down to the **Artifacts** section at the bottom of the run summary.
4. Click **`smartx-cinema-debug-apk`** (or **`smartx-cinema-release-apk`** when release secrets are configured) to download the `.zip` archive containing `app-debug.apk`.
5. Extract the `.zip` file and transfer `app-debug.apk` to your Android device to install (enable *Install unknown apps* for your file manager/browser if prompted).

### Optional Signed Release APK Secrets
To enable signed release APK builds in CI without committing keystores or secrets, add these repository secrets in **Settings → Secrets and variables → Actions**:
- `ANDROID_KEYSTORE_BASE64`: Base64-encoded `.jks` keystore (`base64 -w 0 my-upload-key.jks`)
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Upload key password

---

## How to Use SmartX Cinema

### 1. Hotspot or Wi-Fi Setup (Host)
- **Option A (Portable Hotspot)**: Open **Home → Hotspot Settings** and enable your Android Portable Hotspot. Connect the Viewer device to that hotspot.
- **Option B (Shared Wi-Fi)**: Connect both the Host and Viewer devices to the same local Wi-Fi router (ensure AP/client isolation is disabled on the router).

### 2. Start the Local Server
1. Open **SmartX Cinema** on the Host and tap **Start Server** (grant Notification permission on Android 13+ so the foreground status notification remains visible).
2. Tap **Connections** to view the detected local address (e.g., `http://192.168.43.1:5556`) and, if verified on your network, `http://cinema.local:5556`.

### 3. Connect & Authenticate the Viewer
1. On the Viewer device, open a web browser and enter the Host's local URL shown on the **Connections** screen.
2. Press **CONNECT / WATCH**.
3. Authenticate using either method:
   - **Method A (QR Code)**: Tap **QR Code** in the browser. Use **Scan QR with Live Camera** (when available) or **Take QR Photo / Upload Image** (works reliably over local `http://` Wi-Fi/Hotspot via server-side ZXing decoding).
   - **Method B (Security PIN)**: Enter the 6-digit single-use PIN displayed on the Host's **Connections** screen.
4. When prompted *"Would you like to watch this video in full-screen mode?"*, choose **Yes, Watch Full Screen** (recommended) or **Not Now**.

### 4. Stream Live Audio & Video to the Viewer
1. On the Host, open the **Videos** tab:
   - Use **YouTube URL** (`youtube.com/watch?v=`, `youtu.be/`, `youtube.com/shorts/`),
   - Use **Browse YT** to browse `m.youtube.com` and tap **Cast** when a video is detected, or
   - Use **Facebook** to paste a public Facebook video or reel URL.
2. Open the **Player** tab and tap **Stream Live to Viewer**:
   - Grant Audio Playback Capture permission (Android 10+ `RECORD_AUDIO`) if prompted, or continue in **Video Only** mode if declined.
   - Accept Android's explicit **Screen / MediaProjection Capture** consent dialog.
   - SmartX Cinema opens the isolated fullscreen **Cinema Stage** (`CinemaStageActivity`) hiding PINs/QR/navigation controls, encodes live audio & video, and streams directly to the authenticated Viewer over WebRTC.
3. Tap **Stop Live Stream** inside the stage pill, notification, or **Player** card when finished.

---

## Testing Coverage & Physical-Device Verification

### Automated JVM & Robolectric Tests Included
- `VideoUrlParserTest`: Validates YouTube (`watch?v=`, `youtu.be/`, `shorts/`), all common Facebook URL formats (`watch/?v=`, `USERNAME/videos/ID`, `fb.watch/`, `reel/`, `share/v/`, `video.php?v=`), original URL preservation across redirects, unrelated domain rejection, framing header evaluation, login URL detection, and log token redaction.
- `SyncCoordinatorTest`: Verifies YouTube sync isolation and the Three-Level Facebook playback state machine (`OFFICIAL_EMBED` with Meta JS API sync -> `DIRECT_PAGE_WEBVIEW` -> `EXTERNAL_FALLBACK` -> retry recovery).
- `WebRtcSignalingTest`: Verifies O(n) `CinemaJson` handling of large (>4 KB) multiline SDPs, `WebRtcSignalingCoordinator` offer/ICE/lifecycle transitions (`STREAM_STARTED/PAUSED/RESUMED/STOPPED/ERROR`), protected-content flags, and inbound Viewer signal validation.
- `SessionSecurityManagerTest`: Verifies CSPRNG 6-digit PIN & QR generation, single-use credential consumption, single-viewer (`AlreadyOccupied`) enforcement, per-IP rate limiting, and QR TTL expiration.
- `LocalCinemaServerIntegrationTest`: Boots the live Ktor CIO server on a local socket and verifies WebRTC Viewer HTML serving (no independent Facebook/YouTube embed traps), `GET /api/health`, `POST /api/auth/pin`, and bidirectional `/ws/sync` signaling (`WEBRTC_OFFER`, `WEBRTC_ANSWER`, `ICE_CANDIDATE`, `STREAM_STARTED`, `STREAM_RECONNECT_REQUEST`, `VIEWER_DISCONNECTED`).
- `ExampleRobolectricTest`: Verifies `SmartX Cinema` app identity, ZXing QR bitmap encode/decode round-trip, and Jetpack Compose navigation + URL validation CUJs.

### Facebook Playback Compatibility Matrix (Host Playback & Viewer Streaming)

| Scenario | Behavior on Host (`CinemaStageActivity`) | Behavior on Viewer (WebRTC Player) |
|---|---|---|
| Public embeddable Facebook video / Watch URL | **Level 1**: Plays via Meta Embedded Video Player SDK | Receives real-time WebRTC video + audio directly from Host capture |
| Public video / Reel / `fb.watch` / `share/v/` with embedding disabled | **Level 1 → Level 2**: Automatically loads direct Facebook page in Host WebView | Continues receiving Host's live WebRTC video + audio stream without any Facebook embed error |
| Login-gated Facebook video | **Level 2**: Sign in inside Host WebView using persistent WebView cookies | Receives Host's live WebRTC playback once playing on Host |
| Protected / DRM video (`FLAG_SECURE` or restricted playback) | Host detects restricted/unavailable media where reported | Viewer shows a clear protected-content stream notice instead of black frames |

### Requires Physical Android Hardware Testing
The following capabilities depend on real Android radio hardware, manufacturer OS behavior, `MediaProjection` system dialogs, and live hardware codecs, and must be verified on two physical devices:
- Real two-device LAN WebRTC streaming (`MediaProjection` capture + hardware H.264/VP8 encoding + browser `<video>` decoding) over Wi-Fi and Android Portable Hotspot.
- Android 10+ internal audio capture via `AudioPlaybackCaptureConfiguration` (`INTERNAL_PLAYBACK`) and fallback on Android 8/9 or restricted sources.
- `CinemaStageActivity` fullscreen isolation and `MediaProjection.Callback.onStop()` cleanup across OEM OS skins.
- Multicast mDNS `.local` hostname resolution (`cinema.local`) across routers and Android browser versions.
- Browser Fullscreen API & `screen.orientation.lock('landscape')` behavior across mobile browsers.

---

## Known Limitations & Security Notes

- **Plain LAN HTTP & Local WebRTC**: Local Wi-Fi/Hotspot HTTP/WebSocket signaling runs over `http://` / `ws://` (`iceServers: []`) with DTLS-SRTP media encryption handled by WebRTC. Always protect your Wi-Fi or Hotspot with WPA2/WPA3.
- **Port 5556**: Non-root Android applications cannot bind privileged port `80`, so SmartX Cinema binds port `5556` (`http://<IP>:5556`).
- **Android Audio Capture Requirements**: Internal playback audio capture requires Android 10 (API 29+) and `RECORD_AUDIO` permission; Android 8.0–9.x devices and apps/media blocking `ALLOW_CAPTURE_BY_ALL` fall back cleanly to video-only streaming.
- **DRM / Protected Content**: DRM-protected streams and `FLAG_SECURE` surfaces cannot be captured by Android `MediaProjection` by OS security design; SmartX Cinema never attempts to bypass platform DRM and surfaces a clear protected-content notice.
- **Browser Autoplay & Audio Policy**: Mobile browsers may require a tap to unmute incoming WebRTC audio tracks; the Viewer includes an unmute prompt inside the fullscreen modal and stage overlay.
- **Browser Camera over HTTP**: Most mobile browsers restrict live `getUserMedia` camera streaming to `https://` origins. SmartX Cinema works around this cleanly by offering **Take QR Photo / Upload Image** (`<input type="file" capture="environment">`) decoded by ZXing on the Host, plus 6-digit **PIN Authentication**.
