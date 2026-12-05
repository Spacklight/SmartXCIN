# SmartX Cinema

**SmartX Cinema** is a local wireless video-sharing and synchronized playback Android application. One Android device acts as the **Host**—running a local embedded HTTP & WebSocket server, playing YouTube or Facebook videos, and generating temporary security credentials—while one **Viewer** device joins from any standard web browser over the same local Wi-Fi network or the Host's Android Hotspot without installing any app.

---

## Features

- **100% Local Wireless Architecture**: Powered by an embedded Ktor CIO HTTP & WebSocket server (`port 5556`)—no Cloudflare Tunnel, ngrok, or external hosting required.
- **Automatic Network & mDNS Discovery**: Detects live local IPv4 addresses across Wi-Fi and Android Portable Hotspot interfaces, listens for connectivity changes, and registers an NSD mDNS service (`cinema.local`)—displaying `http://cinema.local:5556` only when `.local` resolution is verified.
- **Single-Viewer Security & Pairing**:
  - Cryptographically random (`SecureRandom`) single-use QR token (configurable 2 / 5 / 10 minute expiry) and 6-digit Security PIN.
  - Per-IP rate limiting (5 invalid attempts trigger a 60-second cooldown).
  - Enforces a single active Viewer connection (`409 Conflict` for additional devices) and validates every WebSocket connection with a one-time ticket.
  - Supports Host-initiated **Disconnect Viewer** and credential regeneration.
- **Responsive Browser Viewer (`/` & `/manifest.webmanifest`)**:
  - Works in mobile Chrome, Edge, Samsung Internet, and desktop browsers with zero client installation.
  - Supports optional standalone PWA installation where supported by the browser.
  - Displays a post-authentication full-screen confirmation dialog (*"Would you like to watch this video in full-screen mode?"*) with landscape orientation lock where supported.
- **YouTube & Facebook Playback**:
  - **YouTube**: Embedded YouTube Browser (`m.youtube.com` WebView with one-tap video detection), YouTube URL input (`watch?v=`, `youtu.be/`, `shorts/`, `live/`), official YouTube IFrame Player API playback, real-time Play/Pause/Seek/Volume/Position heartbeat sync, and graceful error reporting (embedding disabled, private, age/region restricted).
  - **Facebook**: Validated Facebook video/watch/reel URLs rendered via Facebook's official Video Plugin embed with clear compatibility notices.
- **Background Foreground Service**: `CinemaHostService` (`foregroundServiceType="mediaPlayback"`) acquires Wi-Fi & wake locks and maintains a persistent notification with a quick **Stop Server** action.
- **Dark Cinema Interface**: Material 3 dark UI (`#090909` primary, `#181818` surface, `#242424` cards, `#6366F1` accent) with adaptive phone (`NavigationBar`) and tablet (`NavigationRail`) layouts.

---

## Architecture

```text
app/src/main/java/
├── com/example/
│   ├── MainActivity.kt                  # Edge-to-edge NavHost, adaptive NavigationBar/Rail, fullscreen bar control
│   └── ui/theme/                        # Dark Cinema palette, bundled Google Fonts (Outfit, Plus Jakarta Sans, JetBrains Mono)
└── com/smartx/cinema/
    ├── SmartXCinemaApp.kt               # Application singleton owning CinemaHostManager
    ├── network/
    │   └── NetworkDiscoveryManager.kt   # IPv4 interface enumeration, Hotspot/Wi-Fi detection, NsdManager mDNS verification
    ├── player/
    │   ├── HostPlayerWebView.kt         # Host YouTube IFrame API JS bridge & Facebook Video Plugin WebView
    │   ├── RecentVideosRepository.kt    # DataStore Preferences history for recently loaded links
    │   └── VideoUrlParser.kt            # Strict URL validation & official embed URL builder
    ├── security/
    │   ├── QrCodeGenerator.kt           # ZXing QR Bitmap generation & server-side QR image decoding
    │   └── SessionSecurityManager.kt    # SecureRandom PIN/QR tokens, rate limiting, single-viewer lock, WebSocket tickets
    ├── server/
    │   └── LocalCinemaServer.kt         # Ktor CIO HTTP & WebSocket server (/ , /api/health, /api/session, /api/auth/*, /ws/sync)
    ├── services/
    │   ├── CinemaHostManager.kt         # Coordinator bridging server, network, security, sync, and player
    │   └── CinemaHostService.kt         # mediaPlayback ForegroundService with WifiLock, WakeLock & live notification
    ├── synchronization/
    │   ├── PlaybackModels.kt            # SyncEventType, SyncMessage JSON protocol, HostPlaybackState
    │   └── SyncCoordinator.kt           # Host-authoritative state machine & 2s drift heartbeat
    ├── ui/
    │   ├── CinemaComponents.kt          # Reusable cards, badges, clipboard & time formatters
    │   ├── CinemaViewModel.kt           # StateFlow UI state, URL validation, player & credential controls
    │   ├── ConnectionsScreen.kt         # Local IPs, verified mDNS, QR code + timer, PIN, active viewer controls
    │   ├── DashboardScreen.kt           # Hero status, Start/Stop Server, quick shortcuts, Hotspot setup guide
    │   ├── PlayerScreen.kt              # Video stage, scrub slider, transport/volume controls, fullscreen mode
    │   └── SourcesScreen.kt             # YouTube Browser WebView, YouTube URL, Facebook URL, recent history
    └── viewer/
        └── ViewerWebAssets.kt           # Self-contained dark HTML5/JS Viewer web app & PWA manifest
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

### 4. Play & Synchronize Videos
1. On the Host, open the **Videos** tab:
   - Use **YouTube URL** (`youtube.com/watch?v=`, `youtu.be/`, `youtube.com/shorts/`),
   - Use **Browse YT** to browse `m.youtube.com` and tap **Cast** when a video is detected, or
   - Use **Facebook** to paste a public Facebook video or reel URL.
2. Control playback from the **Player** tab (Play, Pause, Seek +/-10s, Scrub Bar, Volume, Fullscreen).

---

## Testing Coverage & Physical-Device Verification

### Automated JVM & Robolectric Tests Included
- `VideoUrlParserTest`: Validates YouTube (`watch?v=`, `youtu.be/`, `shorts/`), all common Facebook URL formats (`watch/?v=`, `USERNAME/videos/ID`, `fb.watch/`, `reel/`, `share/v/`, `video.php?v=`), original URL preservation across redirects, unrelated domain rejection, framing header evaluation, login URL detection, and log token redaction.
- `SyncCoordinatorTest`: Verifies YouTube sync isolation and the Three-Level Facebook playback state machine (`OFFICIAL_EMBED` with Meta JS API sync -> `DIRECT_PAGE_WEBVIEW` -> `EXTERNAL_FALLBACK` -> retry recovery).
- `SessionSecurityManagerTest`: Verifies CSPRNG 6-digit PIN & QR generation, single-use credential consumption, single-viewer (`AlreadyOccupied`) enforcement, per-IP rate limiting, and QR TTL expiration.
- `LocalCinemaServerIntegrationTest`: Boots the live Ktor CIO server on a local socket and verifies `GET /`, `GET /api/health`, `POST /api/auth/pin` (`401` invalid, `200` valid ticket, `409` concurrent viewer conflict).
- `ExampleRobolectricTest`: Verifies `SmartX Cinema` app identity, ZXing QR bitmap encode/decode round-trip, and Jetpack Compose navigation + URL validation CUJs.

### Facebook Playback Compatibility Matrix (Chrome vs. SmartX Cinema)

| Scenario | Behavior in Google Chrome | Behavior in SmartX Cinema |
|---|---|---|
| Public embeddable Facebook video / Watch URL | Plays directly on Facebook | **Level 1**: Plays via Meta Embedded Video Player SDK with Play/Pause/Seek/Volume sync to Viewer |
| Public video / Reel / `fb.watch` / `share/v/` with embedding disabled (`X-Frame-Options`) | Plays directly on Facebook top-level page | **Level 1 → Level 2**: Detects blocked embed and automatically loads the original Facebook page inside Host WebView (shows honest Viewer notice + browser link) |
| Login-gated / private Facebook video | Prompts Facebook login in Chrome; plays if signed in | **Level 2**: Detects Facebook login page inside WebView so user can sign in via WebView cookies, or open externally in **Level 3** |
| Unavailable / deleted / network-interrupted link | Shows Facebook unavailable / offline page | **Level 2 → Level 3**: Catches network/HTTP errors cleanly and offers **Open in Chrome**, **Open in Another Browser**, or **Retry inside SmartX Cinema** |

### Requires Physical Android Hardware Testing
The following capabilities depend on real Android radio hardware, manufacturer OS behavior, and third-party browser/CDN execution, and should be verified on two physical devices:
- Android Portable Hotspot AP interface detection across specific OEMs.
- Multicast mDNS `.local` hostname resolution (`cinema.local`) across routers and Android browser versions.
- Real-time YouTube IFrame & Facebook Level 1/2/3 playback inside WebView/Chrome over live internet + LAN (public videos, Reels, `fb.watch`, login-gated posts, network drop recovery, and fullscreen).
- Browser Fullscreen API & `screen.orientation.lock('landscape')` behavior across mobile browsers.
- Long-running background server stability under OEM battery optimizations.

---

## Known Limitations & Security Notes

- **Plain LAN HTTP**: Local Wi-Fi/Hotspot connections use `http://` and `ws://` because browsers cannot trust self-signed certificates for arbitrary local IPs without manual certificate installation. Always protect your Wi-Fi or Hotspot with WPA2/WPA3.
- **Port 5556**: Non-root Android applications cannot bind privileged port `80`, so SmartX Cinema binds port `5556` (`http://<IP>:5556`).
- **Browser Autoplay & Audio Policy**: Mobile browsers frequently mute embedded iframes until a user gesture occurs inside the browser tab. The Viewer includes a **Tap to Unmute** pill and **Tap to Start & Unmute Video** overlay on the cinema stage.
- **Browser Camera over HTTP**: Most mobile browsers restrict live `getUserMedia` camera streaming to `https://` origins. SmartX Cinema works around this cleanly by offering **Take QR Photo / Upload Image** (`<input type="file" capture="environment">`) decoded by ZXing on the Host, plus 6-digit **PIN Authentication**.
- **Facebook Direct WebView Synchronization**: When Facebook disables official embedding (`X-Frame-Options: DENY` / creator restriction) and SmartX Cinema falls back to **Level 2 Direct Facebook Page Playback**, third-party browsers on the Viewer cannot frame regular Facebook pages or receive remote play/pause/seek telemetry, so SmartX Cinema displays an honest notice and an external browser link.
- **Platform Restrictions**: Videos requiring private group membership, DRM-protected content, or account login cannot bypass platform security; SmartX Cinema never scrapes or downloads protected Facebook media streams.
