# kiraDrop Multi-Device KMP Companion Guide

This repository builds the standalone **Android APK** (`com.emptysol.kiradrop`, `arm64-v8a`) so Gradle builds stay fast, reliable, and compatible with single-platform Android CI.

To add **Windows, macOS, Linux, or iOS** companion apps that interoperate natively with kiraDrop Android (without modifying the Android module), create a sibling Kotlin Multiplatform (KMP) workspace using the wire contracts below.

## 1. Shared Protocol Compatibility

All kiraDrop peers remain **LocalSend v2** compatible while advertising two optional fields:

| Field | Location | Purpose |
| :--- | :--- | :--- |
| `meshPubKey` | UDP announcement, `/api/localsend/v2/info`, `/register` | Base64 (no-wrap) X.509-encoded **EC P-256** public key for per-peer E2E mesh rooms |
| `latencyMs` | Client-side only (computed during `/info` probe) | Displayed on Send peer cards and the Mesh Topology Map |

## 2. Mesh Wire Packet Format

Mesh packets travel over UDP multicast (`224.0.0.167:<port>`) and `POST /api/kiradrop/v1/mesh`:

```json
{
  "msgId": "uuid-v4",
  "senderAlias": "Pixel 9",
  "senderFingerprint": "<sha256-hex>",
  "targetFingerprint": "<sha256-hex-or-empty-for-broadcast>",
  "kind": "CHAT | CLIPBOARD",
  "text": "<plaintext-if-broadcast-or-empty-when-encrypted>",
  "ciphertext": "<base64-aes-256-gcm>",
  "iv": "<base64-12-byte-nonce>",
  "senderPubKey": "<base64-x509-ec-p256>",
  "hopCount": 0,
  "maxHops": 3,
  "timestampMs": 1735000000000
}
```

### Encryption (ECDH P-256 + AES-256-GCM)
1. Generate a persistent **NIST P-256 (`secp256r1`)** keypair on each device.
2. Perform **ECDH** key agreement with the peer's X.509 public key (`meshPubKey`).
3. Derive a 256-bit AES key via `SHA-256(sharedSecret || "kiradrop-mesh-e2e-v1")`.
4. Encrypt UTF-8 plaintext with **`AES/GCM/NoPadding`** using a fresh random **12-byte IV** and **128-bit auth tag**.
5. Relay nodes increment `hopCount` and forward packets whose `hopCount < maxHops` without inspecting `ciphertext`.

## 3. Bluetooth LE Discovery Beacon

For Wi-Fi wake/discovery hints (zero location permission required on Android 12+ via `neverForLocation`):
- **Service UUID:** `0000FD5A-4B69-7261-4472-6F704D657368`
- **Service Data:** First 4 bytes of the device's SHA-256 fingerprint.
- Clients seeing a matching beacon trigger a fast LAN multicast/subnet rescan.

## 4. Recommended KMP Project Layout

```text
kiradrop-kmp/
├── shared/
│   └── src/commonMain/kotlin/com/emptysol/kiradrop/protocol/
│       ├── LocalSendJsonCodec.kt   # Ported from Android core/protocol
│       ├── MeshPacket.kt           # Serializable chat/clipboard envelope
│       └── PairingLinkParser.kt    # kiradrop://pair?... deep-link parser
├── desktopApp/                     # Compose Multiplatform (JVM: Windows/macOS/Linux)
│   └── ...                         # Reuse Java KeyAgreement/Cipher + Ktor server
└── iosApp/                         # SwiftUI wrapper + CryptoKit P-256 ECDH
```

## 5. Browser Fallback (Zero Install)

Any desktop, tablet, or iOS device without a native companion app can already connect over the built-in **Web Drop** portal (**Receive → Receive via link**) for drag-and-drop uploads, photo previews, batch ZIP downloads, and TLS/HTTP mode switching.
