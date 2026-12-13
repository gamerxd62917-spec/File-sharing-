# SharePizza Web — Secure Global Peer-to-Peer File Sharing Platform

Full-stack React + TypeScript + Vite + Tailwind CSS + Framer Motion frontend paired with a zero-knowledge Node.js + Express + WebSocket signaling server, WebRTC DataChannels, and Web Crypto API (ECDH P-256 + HKDF-SHA256 + AES-256-GCM + PBKDF2 + SHA-256).

## Local Development Setup

```bash
cd sharepizza-web
cp .env.example .env
npm install
npm run dev
```

- Frontend: `http://localhost:5173`
- Signaling Server: `ws://localhost:8787/ws` (health check at `http://localhost:8787/api/health`)

## Production Build & Deployment

1. **Signaling Server (VPS / Railway / Fly.io / Render)**:
   - Set `PORT`, `ALLOWED_ORIGIN=https://your-domain.com`, and deploy behind HTTPS/WSS (Caddy or Nginx TLS termination).
2. **Frontend (Vercel / Cloudflare Pages)**:
   - Build command: `npm run build`, Output directory: `dist`
   - Environment variable: `VITE_SIGNALING_URL=wss://signal.your-domain.com/ws`
3. **STUN / TURN (Coturn)**:
   - Public Google STUN (`stun:stun.l.google.com:19302`) is configured by default.
   - For symmetric NAT / strict corporate firewalls, deploy Coturn with TLS (`turns:turn.your-domain.com:5349`) and configure `VITE_TURN_URL` + short-lived HMAC credentials.

## Security Architecture

- **Fragment-only keys**: The 256-bit room secret stays strictly in `#k=...` and is never transmitted to the signaling server or HTTP logs.
- **Authenticated chunk encryption**: Every chunk uses `AES-256-GCM` with a unique 96-bit random nonce and AAD bound to `roomId|fileIndex|chunkIndex`.
- **Integrity verification**: SHA-256 checksums are verified on every file before enabling download.
- **Explicit receiver consent**: Files are never downloaded automatically before receiver review.
