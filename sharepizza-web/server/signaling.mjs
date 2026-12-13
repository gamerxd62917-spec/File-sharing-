import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import cors from 'cors';
import express from 'express';
import { WebSocketServer } from 'ws';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.PORT || 8787);
const ALLOWED_ORIGIN = process.env.ALLOWED_ORIGIN || 'http://localhost:5173';
const ROOM_REGEX = /^PZ-[A-Z2-9]{4}-[A-Z2-9]{4}$/;
const MAX_MESSAGE_BYTES = 64 * 1024; // Signaling messages only (SDP / ICE), never file bytes

const app = express();
app.disable('x-powered-by');
app.use(cors({ origin: ALLOWED_ORIGIN }));

app.get('/api/health', (_req, res) => {
  res.json({
    status: 'ok',
    activeRooms: rooms.size,
    zeroKnowledge: true
  });
});

// Serve built SPA in production
const distDir = path.resolve(__dirname, '../dist');
if (fs.existsSync(distDir)) {
  app.use(express.static(distDir));
  app.get('*', (_req, res) => {
    res.sendFile(path.join(distDir, 'index.html'));
  });
}

const server = http.createServer(app);
const wss = new WebSocketServer({ server, path: '/ws', maxPayload: MAX_MESSAGE_BYTES });

/**
 * In-memory temporary room registry:
 * Holds ONLY ephemeral WebSocket handles, room IDs, and expiration timestamps.
 * Never receives or logs URL #fragment encryption secrets or file contents.
 */
const rooms = new Map();

function safeSend(ws, data) {
  if (ws && ws.readyState === 1) {
    ws.send(JSON.stringify(data));
  }
}

wss.on('connection', (ws) => {
  const peerId = crypto.randomUUID();
  let joinedRoomId = null;
  let role = null;

  ws.on('message', (raw) => {
    let msg;
    try {
      msg = JSON.parse(raw.toString('utf8'));
    } catch {
      return;
    }

    if (msg.type === 'create-room') {
      const roomId = String(msg.roomId || '').toUpperCase();
      if (!ROOM_REGEX.test(roomId)) {
        safeSend(ws, { type: 'room-error', message: 'Invalid room ID format.' });
        return;
      }
      const expiryMins = Math.min(1440, Math.max(1, Number(msg.expiryMinutes || 60)));
      const maxReceivers = Math.min(10, Math.max(1, Number(msg.maxReceivers || 5)));

      rooms.set(roomId, {
        sender: ws,
        receivers: new Map(),
        expiresAt: Date.now() + expiryMins * 60_000,
        maxReceivers
      });
      joinedRoomId = roomId;
      role = 'sender';
      return;
    }

    if (msg.type === 'join-room') {
      const roomId = String(msg.roomId || '').toUpperCase();
      const room = rooms.get(roomId);
      if (!room) {
        safeSend(ws, { type: 'room-error', message: 'Session not found or sender has closed the tab.' });
        return;
      }
      if (Date.now() > room.expiresAt) {
        rooms.delete(roomId);
        safeSend(ws, { type: 'room-error', message: 'This sharing session has expired.' });
        return;
      }
      if (room.receivers.size >= room.maxReceivers) {
        safeSend(ws, { type: 'room-error', message: `Max receivers (${room.maxReceivers}) reached.` });
        return;
      }

      room.receivers.set(peerId, ws);
      joinedRoomId = roomId;
      role = 'receiver';
      safeSend(room.sender, { type: 'peer-joined', peerId });
      return;
    }

    const room = joinedRoomId ? rooms.get(joinedRoomId) : null;
    if (!room) return;

    if (role === 'sender' && msg.targetPeerId) {
      const target = room.receivers.get(String(msg.targetPeerId));
      if (msg.type === 'offer' || msg.type === 'ice-candidate' || msg.type === 'room-error') {
        safeSend(target, msg);
      }
    } else if (role === 'receiver') {
      if (msg.type === 'answer' || msg.type === 'ice-candidate') {
        safeSend(room.sender, { ...msg, peerId });
      }
    }
  });

  ws.on('close', () => {
    if (!joinedRoomId) return;
    const room = rooms.get(joinedRoomId);
    if (!room) return;
    if (role === 'sender') {
      room.receivers.forEach((rWs) =>
        safeSend(rWs, { type: 'room-error', message: 'Sender disconnected.' })
      );
      rooms.delete(joinedRoomId);
    } else {
      room.receivers.delete(peerId);
    }
  });
});

// Automatic cleanup of expired sessions every 30s
setInterval(() => {
  const now = Date.now();
  for (const [roomId, room] of rooms.entries()) {
    if (now > room.expiresAt) {
      room.receivers.forEach((rWs) =>
        safeSend(rWs, { type: 'room-error', message: 'Session expired.' })
      );
      rooms.delete(roomId);
    }
  }
}, 30_000);

server.listen(PORT, () => {
  console.log(`SharePizza zero-knowledge signaling server running on port ${PORT}`);
});
