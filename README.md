<div align="center">

# kiraDrop

**Fast, private, 100% offline local file sharing for Android.**

Rebuilt from the ground up in **Kotlin & Jetpack Compose** with **LocalSend v2** protocol compatibility, real **TLS 1.2/1.3** socket encryption, resumable chunked transfers, and a built-in **Web Drop** browser portal.

![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024%E2%80%9337)-1E1913?style=flat-square&logo=android&logoColor=E5C687)
![ABI](https://img.shields.io/badge/ABI-arm64--v8a-1E1913?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-1E1913?style=flat-square&logo=kotlin&logoColor=E5C687)
![Privacy](https://img.shields.io/badge/Cloud%20%2F%20Analytics-Zero-1E1913?style=flat-square)
![Protocol](https://img.shields.io/badge/Protocol-LocalSend%20v2-1E1913?style=flat-square)

Created by **[@Shubhjn4357](https://github.com/Shubhjn4357)** · Package: `com.emptysol.kiradrop`

</div>

---

## Features

### Design & Experience
- **Warm Espresso & Champagne Gold Material 3 UI** with Dark, Light, System, and Dynamic Color support.
- **Floating Spring Bottom Navigation Bar** with translucent capsule styling, sliding active pill, animated bounce icons, and live badge counts across **Receive**, **Send**, and **Settings**.
- **Crystal-Drop Launch Animation & Adaptive Icon** featuring counter-rotating dual orbital signal arcs and expanding pulse waves.
- **Optional Sound & Haptic Feedback** toggles in Settings, plus animation preferences.

### Discovery & Connectivity
- **Multi-method LAN Discovery:** UDP multicast, Android mDNS/NSD, manual IP entry, and a concurrent **`/24` subnet quick-scan** for AP-isolated routers and mobile hotspots.
- **Direct / Hotspot QR Pairing:** Share files phone-to-phone without a router using a Hotspot settings shortcut and `kiradrop://pair?...` QR code pairing.
- **LocalSend v2 Compatible:** Works alongside LocalSend v2 peers on the same Wi-Fi network or hotspot.
- **Web Drop Browser Portal:** Share or receive from iOS, Windows, macOS, Linux, or any device with a browser — featuring automatic dark/light theme, drag-and-drop uploads, photo thumbnails, and live XHR progress with MB/s speed.

### Security & Transfer Engine
- **Real TLS 1.2/1.3 Socket Encryption:** Pure-Kotlin self-signed **X.509 v3 EC P-256** (`SHA256withECDSA`) identity certificate persisted locally, paired with SHA-256 fingerprint pinning on peer HTTPS connections.
- **Browser TLS Prompt Notice:** One-tap **Use HTTP** fallback inside **Receive via link** for mobile browsers that warn on self-signed certificates.
- **Resumable Chunked Transfers:** Large files (> 4 MB) stream in **2 MB resumable chunks** with automatic retry and fallback to standard single-POST for legacy LocalSend v2 peers.
- **Background Foreground Service:** Play-Policy-compliant `dataSync` foreground service keeps large transfers alive when switching apps or locking the screen, with live progress plus **Pause/Resume** and **Cancel** notification actions.
- **SHA-256 Verification & PIN Protection:** Optional transfer PIN and checksum creation/verification when sending or receiving.

### Offline Mesh Chat & Multi-Device Swarm
  - **Multi-Hop LAN Mesh Chat Tab:** Broadcast to every nearby **kiraDrop** device or filter to one peer with up to **3-hop automatic relay** over UDP multicast + HTTP/TLS gossip.
  - **Synced Chat Actions:** Delete-for-everyone, emoji reactions, message editing (with `edited` tag), live typing indicators, and delivery/read ticks (`Schedule` / `Done` / `DoneAll`).
  - **Richer Chat UX:** Multi-select bulk star/delete, in-chat search, swipe-to-reply, pinned message banner (tap to jump or unpin), save-to-Encrypted-Vault from the long-press menu, and `.txt`/`.json` transcript export.
  - **Per-Peer E2E Encrypted Mesh Rooms:** Direct messages encrypt with **ECDH (NIST P-256) + SHA-256 + AES-256-GCM** (unique 12-byte IV per message) while relay nodes forward opaque ciphertext only.
  - **Per-Peer Mute & Custom Chimes:** Mute noisy devices or assign a dedicated synthesized receive chime (`Crystal`, `Pulse`, `Soft Bell`, `Retro Ping`, `Silent`) per peer fingerprint.
  - **Store-and-Forward Offline Queue:** Messages sent to temporarily unreachable peers persist in Room (`pending_mesh_queue`) and flush automatically when the peer reconnects.
  - **Live Mesh Topology Map:** Interactive Canvas node graph displaying connected peers, E2E readiness, measured RTT latency (`ms`), BLE beacon count, and queued offline messages.
  - **Simultaneous Swarm Broadcast:** Switch **Send Mode → Multiple** to select several devices and push files in parallel with adaptive throttling (`Semaphore(3)`).
  - **Shared LAN Clipboard Sync:** Toggle in Settings and tap **Sync Clipboard** in Mesh Chat to broadcast your clipboard instantly across nearby devices.
  - **Bluetooth LE Discovery Beacon:** Optional Play-Policy-compliant BLE advertising/scanning (`neverForLocation`) triggers instant LAN rescans when another kiraDrop phone comes into range.
  - **Voice Walkie-Talkie Notes, Offline Dictation & Inline Image Previews:** Record up to 15-second AAC voice clips, dictate messages locally on-device (`SpeechRecognizer` with `EXTRA_PREFER_OFFLINE`), or attach compressed JPEG previews via zero-permission Photo Picker right inside Mesh Chat.
  - **QR-Verified Safety Numbers:** Compare a symmetric 60-digit Safety Number and QR visual for any E2E peer, persisted in Favourites once verified.
  - **Disappearing Messages:** Cycle `Off / 1 hour / 24 hours / Burn` in Mesh Chat; expired messages and their media files auto-purge locally and burn-after-read messages delete on tap.
  - **Encrypted Local Vault & Auto-Backup:** AES-256-GCM encrypted file vault backed by Android Keystore with an optional salted SHA-256 PIN lock, plus one-tap or **Daily / Weekly** WorkManager-scheduled backups of encrypted `.enc` blobs to a trusted LAN companion (**Settings → Encrypted Vault**).
  - **Automatic Wi-Fi Direct Group Negotiation:** Start/stop routerless P2P groups directly inside **Receive via link** and share the live `192.168.49.1` QR pairing link.

### Productivity & Android Integration
- **In-App Offline QR Scanner & Real QR Generator:** Scan Wi-Fi Direct, Hotspot, and Web Portal QR codes directly inside kiraDrop using **CameraX + ZXing** (100% offline, with torch toggle and runtime-only camera prompt). Generated pairing QR codes use standards-compliant ISO/IEC 18004 matrices scannable by any camera app.
- **Direct Browser-to-Browser Drop (LAN WebRTC):** Swap files straight between two browsers on the same Wi-Fi via `RTCDataChannel` inside the Web Companion — using either zero-server Offer/Answer codes or the optional in-memory `/api/kiradrop/signal` LAN room relay.
- **Automatic Folder-to-ZIP:** Pick any folder via Storage Access Framework and send it automatically packaged as a `.zip` archive.
- **Web Portal Batch ZIP:** Browser users can grab all queued files in a single `kiraDrop_bundle.zip` download, with safe HTML escaping.
- **Live Speed Sparkline & Timed Visibility:** Active transfer cards display a real-time throughput sparkline graph, and a one-tap **Visible for 10 min** timer auto-pauses Receive mode for privacy.
- **Custom Download Folder & Temp Cleanup:** Pick any persistable SAF folder (including SD cards) in Settings, with automatic & manual temp ZIP cleanup and fallback to `Downloads/kiraDrop/{Photos, Videos, Audio, Docs, APKs, Archives}`.
- **Home-Screen Widget & Direct Share Shortcuts:** Control Receive mode right from your home screen and pin top Favourite devices inside Android's system share sheet.
- **Deep-Link QR Pairing:** Camera-scanned `kiradrop://pair?...` links and pasted pairing URLs connect directly inside **kiraDrop**.
- **Per-Device Auto-Accept & Custom Chimes:** Toggle auto-accept per Favourite by certificate fingerprint, pick between 5 synthesized receive chimes (`Crystal`, `Pulse`, `Soft Bell`, `Retro Ping`, `Silent`), and switch languages (`English`, `हिन्दी`, `Español`, `Français`, `Deutsch`).
- **History Export / Import:** Back up and restore local transfer logs as portable JSON files.
- **Share Target, Quick Share Handoff & Quick Settings Tile:** Accepts single (`SEND`) and multiple (`SEND_MULTIPLE`) shares, hands queued files off via the system share sheet, and toggles Receive mode from the notification shade.
- **1-Tap Clipboard Push:** Send your current clipboard text directly to any discovered peer.

---

## Privacy & Permissions

**kiraDrop is 100% offline.** There is **no cloud backend, no Firebase, no AI integration, no accounts, no ads, and no telemetry/analytics.** All files, certificates, mesh messages, settings, and transfer history stay strictly on your device and local Wi-Fi network.

| Permission | Purpose |
| :--- | :--- |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` | Local LAN peer discovery, multi-hop mesh chat, and peer-to-peer HTTP/HTTPS transfers |
| `ACCESS_LOCAL_NETWORK` *(Android 17+ / API 37)* | Requested inline before local Wi-Fi scanning or socket binding — prevents unsolicited OS popups on launch |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Keep large local transfers active in the background with live progress controls |
| `POST_NOTIFICATIONS` *(optional, Android 13+)* | Show transfer status with Pause/Resume and Cancel actions |
| `CAMERA` *(optional, runtime)* | Scan pairing QR codes locally via CameraX + ZXing only when **Scan QR** is tapped |
| `BLUETOOTH_SCAN` (`neverForLocation`), `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT` *(optional, Android 12+)* | Optional BLE discovery beacon to trigger fast LAN reconnects — no location permission required |
| `RECORD_AUDIO` *(optional, runtime)* | Record compact push-to-talk voice notes and offline dictation inside Mesh Chat |
| `NEARBY_WIFI_DEVICES` (`neverForLocation`, Android 13+) / `ACCESS_FINE_LOCATION` (`maxSdkVersion="32"`) | Optional Wi-Fi Direct group negotiation for routerless phone-to-phone transfers |
| `VIBRATE` *(optional)* | Tactile feedback on interactions, mesh messages, and completed transfers |

Zero broad storage (`READ_MEDIA_*` / `READ_EXTERNAL_STORAGE`) or `QUERY_ALL_PACKAGES` permissions are requested. Files and folders use Android's zero-permission Photo Picker and Storage Access Framework (SAF).

---

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose, Material Design 3, Navigation Compose
- **Architecture:** MVVM with `ViewModel` + `StateFlow` / `collectAsStateWithLifecycle`
- **Networking & Security:** OkHttp, custom `SSLServerSocket` / `ServerSocket`, pure-Kotlin X.509 EC P-256 certificate generator (`SHA256withECDSA`), UDP multicast + Android NSD, multi-hop mesh gossip relay
- **Persistence:** Room v7 (transfer history, trusted favourites, synced mesh chat messages with edit/pin/read/reaction/star fields, `pending_mesh_queue`, and per-peer `peer_preferences`) and DataStore Preferences (app & Vault backup settings)
- **Media, QR & Background:** Coil, CameraX + ZXing Core (offline QR scan & generation), `SpeechRecognizer` (on-device dictation), WorkManager (scheduled Vault backups), `DocumentsContract` + `ZipOutputStream`
- **Testing:** JUnit 4, Robolectric, Jetpack Compose UI Test

### Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt              # Edge-to-edge host, share & deep-link intake, floating 4-tab bar
├── core/
│   ├── feedback/                # Per-peer & global synthesized chimes + haptic feedback
│   ├── files/                   # FolderZipHelper, HistoryCodec, FileUtils (SAF, smart sorting, cleanup)
│   ├── media/                   # VoiceNoteManager & OfflineSpeechTranscriber
│   ├── model/                   # Transfer, peer, mesh, language, chime, backup, and settings models
│   ├── network/                 # DiscoveryEngine, BleMeshBeacon, MeshChatEngine, FluxDropServer (+ WebRTC signal), TransferClient, WebDropHtml
│   ├── protocol/                # LocalSend v2 protocol & PairingLinkParser
│   ├── security/                # TlsCertificateFactory (EC P-256 TLS), MeshCrypto, EncryptedVaultManager, VaultBackupWorker
│   └── service/                 # TransferController, TransferForegroundService, QuickTile, Widget, Shortcuts
├── data/
│   ├── FluxDatabase.kt          # Room v7 DB (history, favourites, mesh messages, offline queue, peer prefs)
│   └── SettingsRepository.kt    # DataStore preferences & Vault auto-backup config
└── ui/
    ├── components/              # FloatingSpringBottomBar, FluxDropEmblem, MeshTopologyMap, QrScannerDialog, PairingMatrixCode, SpeedSparkline
    ├── screens/                 # LaunchOnboarding, Receive, Send, MeshChat, MeshChatComponents, ReceiveViaLink, History, Vault, Settings
    ├── theme/                   # Material 3 colors, typography, and shapes
    └── viewmodel/               # FluxDropViewModel
cross-platform/web-pwa/          # Zero-build static PWA (Portal launcher + LAN WebRTC P2P + Vercel/Cloudflare/Netlify configs)
docs/
└── KMP_COMPANION_GUIDE.md       # Wire spec for building Windows/macOS/Linux/iOS KMP companions
```

---

## Build & Test

### Requirements
- **JDK 21**
- **Gradle 9.3.1** (included via wrapper)
- **Android SDK 37** (`minSdk 24`, `targetSdk 37`, `arm64-v8a` ABI)

### Local Commands

```bash
# Run unit and Robolectric tests
./gradlew :app:testDebugUnitTest \
  --tests com.example.ExampleUnitTest \
  --tests com.example.ExampleRobolectricTest

# Build debug APK
./gradlew :app:assembleDebug
```

---

## GitHub Actions Signed Release CI

The workflow at `.github/workflows/build.yml` automatically runs tests, builds a signed **`arm64-v8a`** release APK, verifies the signature with `apksigner` and ABI contents, uploads the workflow artifact, and publishes a GitHub Release (`kiradrop-arm64-v8a-<tag>.apk` + `.sha256`).

Configure these **repository secrets** under **Settings → Secrets and variables → Actions**:

| Secret Name | Description |
| :--- | :--- |
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded upload keystore (`base64 -w 0 my-upload-key.jks`) containing alias `upload` |
| `RELEASE_STORE_PASSWORD` | Password for the upload keystore |
| `RELEASE_KEY_PASSWORD` | Password for key alias `upload` (matches store password for PKCS12 keystores) |

> **Never commit** your keystore file, base64 string, or passwords to the repository.

Triggers on pushes to `main`, `v*` tags, or manual `workflow_dispatch` (with an optional custom `release_tag`).

---

## Deploy the Web Companion (Vercel / Cloudflare Pages / Netlify)

`cross-platform/web-pwa/` is a zero-build static PWA matching kiraDrop's warm-espresso and champagne-gold theme. It includes saved device history, HTTPS/HTTP toggle with self-signed TLS notice, offline service worker caching, and **Browser P2P (LAN WebRTC)** file dropping (`webrtc-drop.js`). Config files (`vercel.json`, `netlify.toml`, `wrangler.toml`, `_headers`) and `DEPLOY.md` are ready to use:

### 1. Vercel
- **Dashboard:** Import this GitHub repo → set **Root Directory** to `cross-platform/web-pwa` → Framework Preset **Other** → **Deploy**.
- **CLI:**
  ```bash
  cd cross-platform/web-pwa
  npx vercel --prod
  ```

### 2. Cloudflare Pages
- **Dashboard:** Workers & Pages → **Create** → **Pages** → Connect GitHub repo → leave build command empty → set **Build output directory** to `cross-platform/web-pwa` → **Save and Deploy**.
- **CLI:**
  ```bash
  cd cross-platform/web-pwa
  npx wrangler pages deploy . --project-name=kiradrop-web
  ```

### 3. Netlify
- **Dashboard:** Add new site → Import from Git → set **Base directory** to `cross-platform/web-pwa` and **Publish directory** to `.` → **Deploy**.
- **CLI:**
  ```bash
  cd cross-platform/web-pwa
  npx netlify deploy --prod --dir=.
  ```

### Quick-link format
Bookmark or share pre-filled launch URLs:
```text
https://your-domain.example/?host=192.168.1.42&port=53317
https://your-domain.example/?host=192.168.1.42&port=53317&tls=1
```

> **LAN / HTTPS note:** Hosted pages run over `https://`. Clicking **Open Device Portal** navigates directly to your phone's local portal (`http://` or `https://`), and files stay 100% on your local Wi-Fi — never passing through Vercel, Cloudflare, or Netlify. Browsers block background `fetch()` calls from `https://` to plain `http://` LAN IPs (mixed content), so for Browser P2P room signaling either enable HTTPS/TLS on the phone or use the zero-server **Manual Offer / Answer** copy-paste codes.

---

## Honest Limitations

- **No proprietary AirDrop / Quick Share radio access:** Third-party Android apps cannot directly emulate Apple AirDrop or Google Quick Share proprietary wireless protocols. Use **kiraDrop**'s built-in **Web Drop** portal, **Hotspot / Wi-Fi Direct QR pairing**, or the 1-tap **Quick Share** system share-sheet handoff instead.
- **Android app + companion shells:** The full native app ships as an Android APK (`com.emptysol.kiradrop`). iOS, Windows, macOS, and Linux devices connect via the **Web Companion PWA**, **Browser P2P (WebRTC)**, or a LocalSend v2 client.
- **On-device speech recognition packs:** Offline voice dictation relies on your device having an offline speech model installed for the active language (Android System Intelligence / Google Speech Services).

---

## GitHub Actions Multi-Platform Companion CI

A second workflow at `.github/workflows/build-other-platforms.yml` builds, tests, and packages the standalone pure-Kotlin/JVM desktop companion (`cross-platform/`) plus the static Web Drop PWA across a runner matrix:

- **Linux (`ubuntu-latest`)** → `kiradrop-Linux-x64-<tag>.tar.gz` (or portable `.jar`)
- **Windows (`windows-latest`)** → `kiradrop-Windows-x64-<tag>.zip` (or portable `.jar`)
- **macOS (`macos-latest`)** → `kiradrop-macOS-arm64-<tag>.tar.gz` (or portable `.jar`)
- **Web PWA (`ubuntu-latest`)** → `kiradrop-web-pwa-<tag>.tar.gz`

Triggers automatically on changes under `cross-platform/**`, `v*` tags, or manual `workflow_dispatch`.

---

## Roadmap

- Full Compose Desktop GUI shell layered on top of `cross-platform/`
- Native iOS SwiftUI companion app sharing the exact ECDH P-256 + LocalSend v2 wire format
- **WebRTC remote relay** option when devices are on separate networks

---

## Credits

- **Author:** [@Shubhjn4357](https://github.com/Shubhjn4357)
- **Protocol compatibility:** [LocalSend v2](https://github.com/localsend/localsend)
