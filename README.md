# SharePizza — Secure Global Peer-to-Peer File Sharing Platform

**Share Anything. Anywhere. Securely.**  
Fast, private, end-to-end encrypted peer-to-peer file transfers with zero mandatory accounts and zero permanent cloud storage.

This repository includes:
- **Native Android App (`app/`)** — Built with Kotlin, Jetpack Compose, Material 3, CameraX + ZXing QR codes, Room local history, DataStore preferences, and a real streaming AES-256-GCM P2P engine.
- **Pre-Built Debug APK (`apk/SharePizza.apk`)** — Ready-to-install Android build generated via Gradle.
- **Full-Stack Web Platform (`sharepizza-web/`)** — Built with React, TypeScript, Vite, Tailwind CSS, Framer Motion, WebRTC DataChannels, Web Crypto API, PWA offline shell, and a zero-knowledge Node.js + Express + WebSocket signaling server.

---

## Key Features

- **Universal File & Folder Transfers**: Images, videos, audio, documents, archives, code files, APKs, binary files, multiple files, and entire folders — without artificial extension blocks.
- **End-to-End Encryption (Zero-Knowledge)**:
  - Ephemeral **ECDH P-256** (`secp256r1`) key agreement per peer session.
  - **HKDF-SHA256** key derivation combining the ECDH shared secret with a 256-bit random key stored strictly in the URL `#fragment` (`#k=...`), never transmitted to servers or logged.
  - **AES-256-GCM** authenticated chunk encryption with unique 96-bit random nonces and per-chunk Associated Authenticated Data (`roomId|fileIndex|chunkIndex`).
  - Streaming **SHA-256** integrity verification on every transferred file.
- **Session Security & Controls**:
  - Optional password protection verified via **PBKDF2-HMAC-SHA256** (100,000 iterations) without sending plaintext passwords.
  - Configurable session expiration (`15m`, `1h`, `6h`, `24h`), one-time download mode, max concurrent receivers, and real-time sender approval before streaming begins.
  - Explicit receiver consent — files never auto-download before the receiver reviews the file list.
- **QR Code Pairing & Live Scanner**:
  - Instant QR code generation for every active session with save-to-device and native share sheet support.
  - Built-in live camera QR scanner plus gallery image QR decoding.
- **Transfer Dashboard**:
  - Real-time progress, speed, ETA, chunk telemetry, connection type indicator (`Direct P2P` vs `Relayed`), pause, resume, cancel, and retry controls.
- **Modern Adaptive UI**:
  - Cyber-obsidian dark theme (`#101014`) by default with electric purple, electric blue, and orange accents, plus optional light theme.
  - Instant **English & Hindi (EN / हिन्दी)** language toggle.
  - Adaptive mobile/tablet layout (Bottom Navigation Bar on phones, Navigation Rail on wide screens).

---

## Project Structure

```text
.
├── app/                                # Native Android application (Kotlin + Jetpack Compose)
│   ├── build.gradle.kts
│   └── src/
│       ├── main/java/com/example/
│       │   ├── MainActivity.kt         # Adaptive NavHost, deep links, share target intents
│       │   ├── crypto/CryptoEngine.kt  # ECDH P-256, HKDF-SHA256, AES-256-GCM, PBKDF2, SHA-256
│       │   ├── p2p/                    # P2P streaming engine, STUN client, WSS signaling, QR & SAF helpers
│       │   ├── data/                   # Room local transfer history & DataStore user preferences
│       │   ├── i18n/AppStrings.kt      # English & Hindi localization
│       │   ├── viewmodel/              # MVVM state management
│       │   └── ui/                     # Theme, glassmorphism components, navigation & all screens
│       └── test/java/com/example/      # Unit tests for crypto, password proof, and path sanitization
├── apk/
│   └── SharePizza.apk                  # Exported debug APK
└── sharepizza-web/                     # Full-stack Web App + Node.js Signaling Server
    ├── server/signaling.mjs            # Zero-knowledge Express + ws signaling server
    ├── src/
    │   ├── security/crypto.ts          # Web Crypto API (ECDH, HKDF, AES-256-GCM, PBKDF2, SHA-256)
    │   ├── services/webrtcTransfer.ts  # WebRTC DataChannel chunked streaming & backpressure
    │   ├── components/                 # Live camera & image QR scanner modal
    │   ├── pages/                      # Transfer dashboard, Privacy, FAQ, About, History, 404
    │   └── App.tsx                     # Complete responsive SPA
    ├── public/                         # PWA manifest & offline service worker shell
    ├── .env.example
    └── README.md
```

---

## Getting Started

### 1. Android App

**Requirements:** Android Studio Ladybug+ (or JDK 17 + Android SDK 36)

```bash
# Run unit tests (crypto, password verification, filename sanitization)
./gradlew :app:testDebugUnitTest --tests "com.example.CryptoAndProtocolUnitTest"

# Build debug APK (standard output: app/build/outputs/apk/debug/app-debug.apk)
./gradlew :app:assembleDebug

# Build & copy APK into apk/SharePizza.apk
./gradlew :app:exportApkToFolder
```

- **Zero broad storage permissions**: Uses Android Storage Access Framework (`OpenMultipleDocuments`, `OpenDocumentTree`) and `PickVisualMedia` (Photo Picker), requesting only `CAMERA` at runtime when opening the live QR scanner.
- **Deep links**: Supports `sharepizza://s/<ROOM-ID>#k=...` and `https://sharepizza.app/s/<ROOM-ID>#k=...`, plus direct Android Share Sheet targets (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`).

### 2. Web Platform (`sharepizza-web/`)

**Requirements:** Node.js 20+

```bash
cd sharepizza-web
cp .env.example .env
npm install
npm run dev
```

- Web App: `http://localhost:5173`
- WebSocket Signaling Server: `ws://localhost:8787/ws`

#### Production Deployment (Web)
1. **Signaling Server**: Deploy `sharepizza-web/server/signaling.mjs` on a VPS, Fly.io, Railway, or Render behind HTTPS/WSS (`PORT`, `ALLOWED_ORIGIN=https://your-domain.com`).
2. **Frontend**: Deploy `sharepizza-web/` to Vercel or Cloudflare Pages (`npm run build`, output `dist`, env `VITE_SIGNALING_URL=wss://signal.your-domain.com/ws`).
3. **STUN / TURN**: Public STUN (`stun:stun.l.google.com:19302`) is enabled by default. For strict symmetric NAT/firewalls, configure a TLS-enabled Coturn server via `VITE_TURN_URL` and short-lived credentials.

---

## Privacy, Relays & Practical Limitations

- **No Accounts or Cloud Storage**: Files stream directly from sender to receiver and are never saved on any server. Local history stores transfer metadata only and can be cleared in one tap.
- **TURN Relay Transparency**: When direct P2P cannot traverse restrictive NATs or corporate firewalls, encrypted ciphertext may transit a configured TURN relay. Decryption keys stay strictly in your URL `#fragment` and never reach any server.
- **Not an Anonymity Network**: SharePizza provides strong end-to-end confidentiality, not anonymity — direct peers and relay servers can observe network IP addresses.
- **Device & Browser Notes**: Very large multi-GB transfers perform best when keeping the app or browser tab active in the foreground on a stable network.
