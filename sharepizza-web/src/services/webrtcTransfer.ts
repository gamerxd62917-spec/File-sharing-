import {
  constantTimeEqualStrings,
  decryptChunk,
  decryptJson,
  derivePasswordProofB64,
  deriveSessionAesKey,
  encryptChunk,
  encryptJson,
  exportPublicKeyB64,
  generateEcdhKeyPair,
  generateSalt,
  sha256Blob,
  toBase64Url,
  fromBase64Url
} from '../security/crypto';

export interface FileManifestEntry {
  name: string;
  relativePath: string;
  size: number;
  type: string;
}

export interface SessionOptions {
  passwordEnabled: boolean;
  password: string;
  expiryMinutes: number;
  oneTimeDownload: boolean;
  maxReceivers: number;
  requireApproval: boolean;
  chunkSizeKb: number;
}

export interface PendingPeerApproval {
  peerId: string;
  deviceName: string;
  resolve: (approved: boolean) => void;
}

export interface ReceivedFileResult {
  name: string;
  size: number;
  type: string;
  sha256: string;
  verified: boolean;
  blobUrl: string;
}

export type TransferConnectionType = 'Direct P2P' | 'Relayed (TURN)' | 'Connecting';

export type TransferPhase =
  | 'idle'
  | 'connecting'
  | 'awaiting_consent'
  | 'awaiting_approval'
  | 'transferring'
  | 'paused'
  | 'verifying'
  | 'completed'
  | 'failed'
  | 'cancelled'
  | 'declined';

export interface TransferSnapshot {
  roomId: string;
  direction: 'send' | 'receive';
  senderDevice: string;
  receiverDevice: string;
  connectionType: TransferConnectionType;
  phase: TransferPhase;
  totalFiles: number;
  currentFileIndex: number;
  currentFileName: string;
  transferredBytes: number;
  totalBytes: number;
  speedBps: number;
  etaSeconds: number;
  chunksProcessed: number;
  verifiedHashes: Record<string, string>;
  receivedFiles: ReceivedFileResult[];
  errorMessage?: string;
  startedAt: number;
  finishedAt: number;
}

export interface InspectedSession {
  roomId: string;
  senderDevice: string;
  files: FileManifestEntry[];
  passwordRequired: boolean;
  expiresAt: number;
  connectionType: TransferConnectionType;
}

const DEFAULT_ICE_SERVERS: RTCIceServer[] = [
  { urls: ['stun:stun.l.google.com:19302', 'stun:stun1.l.google.com:19302'] },
  ...(import.meta.env.VITE_TURN_URL
    ? [
        {
          urls: import.meta.env.VITE_TURN_URL,
          username: import.meta.env.VITE_TURN_USERNAME || undefined
        }
      ]
    : [])
];

function resolveSignalingUrl(): string {
  if (import.meta.env.VITE_SIGNALING_URL) return import.meta.env.VITE_SIGNALING_URL;
  const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${proto}//${window.location.host}/ws`;
}

export function detectDeviceLabel(): string {
  const ua = navigator.userAgent;
  if (/Android/i.test(ua)) return 'Android Browser';
  if (/iPhone|iPad/i.test(ua)) return 'iOS Safari';
  if (/Windows/i.test(ua)) return 'Windows PC';
  if (/Mac OS X/i.test(ua)) return 'macOS Browser';
  if (/Linux/i.test(ua)) return 'Linux Desktop';
  return 'Web Device';
}

async function detectConnectionType(pc: RTCPeerConnection): Promise<TransferConnectionType> {
  try {
    const stats = await pc.getStats();
    let activePair: Record<string, unknown> | undefined;
    const candidates = new Map<string, Record<string, unknown>>();
    stats.forEach((report) => {
      if (report.type === 'candidate-pair' && report.state === 'succeeded' && report.nominated) {
        activePair = report as unknown as Record<string, unknown>;
      }
      if (report.type === 'local-candidate' || report.type === 'remote-candidate') {
        candidates.set(report.id, report as unknown as Record<string, unknown>);
      }
    });
    if (activePair) {
      const local = candidates.get(String(activePair.localCandidateId));
      const remote = candidates.get(String(activePair.remoteCandidateId));
      if (local?.candidateType === 'relay' || remote?.candidateType === 'relay') {
        return 'Relayed (TURN)';
      }
      return 'Direct P2P';
    }
  } catch {
    // Fallback
  }
  return 'Direct P2P';
}

/**
 * Sender-side WebRTC P2P Host managing multiple receivers, ECDH/AES-256-GCM encryption,
 * backpressure-aware chunk streaming, pause/resume/cancel, and sender approval gates.
 */
export class SharePizzaSenderHost {
  private ws: WebSocket | null = null;
  private peers = new Map<string, RTCPeerConnection>();
  private paused = false;
  private cancelled = false;
  private completedDownloads = 0;
  private passwordSalt = generateSalt(16);

  constructor(
    private roomId: string,
    private fragmentSecret: Uint8Array,
    private files: File[],
    private options: SessionOptions,
    private onApprovalRequest: (req: PendingPeerApproval) => void,
    private onTransferUpdate: (snap: TransferSnapshot) => void,
    private onPeerCountChange: (active: number, completed: number) => void
  ) {}

  start(): Promise<void> {
    return new Promise((resolve, reject) => {
      const ws = new WebSocket(resolveSignalingUrl());
      this.ws = ws;
      ws.onopen = () => {
        ws.send(
          JSON.stringify({
            type: 'create-room',
            roomId: this.roomId,
            expiryMinutes: this.options.expiryMinutes,
            maxReceivers: this.options.oneTimeDownload ? 1 : this.options.maxReceivers
          })
        );
        resolve();
      };
      ws.onerror = () => reject(new Error('Signaling server unreachable. Start Node signaling server or check WSS URL.'));
      ws.onmessage = (ev) => {
        const msg = JSON.parse(String(ev.data));
        void this.handleSignal(msg);
      };
    });
  }

  pause() {
    this.paused = true;
  }

  resume() {
    this.paused = false;
  }

  cancel() {
    this.cancelled = true;
    this.paused = false;
  }

  stop() {
    this.cancelled = true;
    this.peers.forEach((pc) => pc.close());
    this.peers.clear();
    this.ws?.close();
    this.ws = null;
  }

  private async handleSignal(msg: Record<string, unknown>) {
    const peerId = String(msg.peerId || '');
    if (msg.type === 'peer-joined' && peerId) {
      if (this.options.oneTimeDownload && this.completedDownloads >= 1) {
        this.ws?.send(JSON.stringify({ type: 'room-error', targetPeerId: peerId, message: 'One-time download already completed.' }));
        return;
      }
      await this.setupPeerConnection(peerId);
    } else if (msg.type === 'answer' && peerId) {
      const pc = this.peers.get(peerId);
      if (pc && msg.sdp) {
        await pc.setRemoteDescription(new RTCSessionDescription(msg.sdp as RTCSessionDescriptionInit));
      }
    } else if (msg.type === 'ice-candidate' && peerId && msg.candidate) {
      const pc = this.peers.get(peerId);
      if (pc) {
        await pc.addIceCandidate(new RTCIceCandidate(msg.candidate as RTCIceCandidateInit));
      }
    }
  }

  private async setupPeerConnection(peerId: string) {
    const pc = new RTCPeerConnection({ iceServers: DEFAULT_ICE_SERVERS });
    this.peers.set(peerId, pc);
    this.onPeerCountChange(this.peers.size, this.completedDownloads);

    pc.onicecandidate = (ev) => {
      if (ev.candidate) {
        this.ws?.send(
          JSON.stringify({
            type: 'ice-candidate',
            roomId: this.roomId,
            targetPeerId: peerId,
            candidate: ev.candidate
          })
        );
      }
    };

    pc.onconnectionstatechange = () => {
      if (pc.connectionState === 'closed' || pc.connectionState === 'failed' || pc.connectionState === 'disconnected') {
        this.peers.delete(peerId);
        this.onPeerCountChange(this.peers.size, this.completedDownloads);
      }
    };

    const channel = pc.createDataChannel('sharepizza-e2e', { ordered: true });
    channel.binaryType = 'arraybuffer';
    channel.bufferedAmountLowThreshold = 256 * 1024;

    let aesKey: CryptoKey | null = null;
    let receiverDevice = 'Receiver';
    const senderDevice = detectDeviceLabel();
    const senderKeyPair = await generateEcdhKeyPair();

    channel.onmessage = async (ev) => {
      if (typeof ev.data !== 'string') return;
      const msg = JSON.parse(ev.data);

      if (msg.type === 'hello') {
        receiverDevice = String(msg.deviceName || 'Peer');
        aesKey = await deriveSessionAesKey(
          senderKeyPair.privateKey,
          String(msg.ecdhPubKeyB64),
          this.fragmentSecret,
          this.roomId
        );

        const manifest: FileManifestEntry[] = this.files.map((f) => ({
          name: f.name,
          relativePath: (f as File & { webkitRelativePath?: string }).webkitRelativePath || f.name,
          size: f.size,
          type: f.type || 'application/octet-stream'
        }));
        const encryptedManifest = await encryptJson(
          aesKey,
          {
            roomId: this.roomId,
            expiresAt: Date.now() + this.options.expiryMinutes * 60_000,
            files: manifest
          },
          `MANIFEST|${this.roomId}`
        );

        channel.send(
          JSON.stringify({
            type: 'handshake-reply',
            senderDevice,
            ecdhPubKeyB64: await exportPublicKeyB64(senderKeyPair.publicKey),
            passwordRequired: this.options.passwordEnabled && this.options.password.length > 0,
            passwordSaltB64: toBase64Url(this.passwordSalt),
            encryptedManifest
          })
        );
      } else if (msg.type === 'accept' && aesKey) {
        const acceptData = await decryptJson<{ passwordProofB64: string }>(
          aesKey,
          String(msg.payload),
          `ACCEPT|${this.roomId}`
        );

        if (this.options.passwordEnabled && this.options.password.length > 0) {
          const expected = await derivePasswordProofB64(this.options.password, this.passwordSalt, this.roomId);
          if (!constantTimeEqualStrings(expected, acceptData.passwordProofB64 || '')) {
            const deny = await encryptJson(aesKey, { approved: false, reason: 'Incorrect session password.' }, `APPROVAL|${this.roomId}`);
            channel.send(JSON.stringify({ type: 'approval', payload: deny }));
            return;
          }
        }

        if (this.options.requireApproval) {
          const approved = await new Promise<boolean>((resolve) => {
            this.onApprovalRequest({ peerId, deviceName: receiverDevice, resolve });
          });
          if (!approved) {
            const deny = await encryptJson(aesKey, { approved: false, reason: 'Sender declined transfer request.' }, `APPROVAL|${this.roomId}`);
            channel.send(JSON.stringify({ type: 'approval', payload: deny }));
            return;
          }
        }

        const ok = await encryptJson(aesKey, { approved: true }, `APPROVAL|${this.roomId}`);
        channel.send(JSON.stringify({ type: 'approval', payload: ok }));

        const connType = await detectConnectionType(pc);
        await this.streamFilesEncrypted(channel, aesKey, senderDevice, receiverDevice, connType);
      } else if (msg.type === 'decline') {
        pc.close();
      }
    };

    const offer = await pc.createOffer();
    await pc.setLocalDescription(offer);
    this.ws?.send(
      JSON.stringify({
        type: 'offer',
        roomId: this.roomId,
        targetPeerId: peerId,
        sdp: offer
      })
    );
  }

  private async streamFilesEncrypted(
    channel: RTCDataChannel,
    aesKey: CryptoKey,
    senderDevice: string,
    receiverDevice: string,
    connectionType: TransferConnectionType
  ) {
    this.paused = false;
    this.cancelled = false;
    const totalBytes = this.files.reduce((acc, f) => acc + f.size, 0);
    const chunkBytes = Math.max(16 * 1024, Math.min(256 * 1024, this.options.chunkSizeKb * 1024));
    const startedAt = Date.now();
    let transferred = 0;
    let chunksProcessed = 0;
    const verifiedHashes: Record<string, string> = {};
    let lastSample = startedAt;
    let bytesAtSample = 0;

    for (let fileIndex = 0; fileIndex < this.files.length; fileIndex++) {
      const file = this.files[fileIndex];
      const fileHash = await sha256Blob(file);
      verifiedHashes[file.name] = fileHash;

      let offset = 0;
      let chunkIndex = 0;

      while (offset < file.size) {
        if (this.cancelled) {
          channel.send(JSON.stringify({ type: 'error', message: 'Transfer cancelled by sender.' }));
          this.onTransferUpdate({
            roomId: this.roomId,
            direction: 'send',
            senderDevice,
            receiverDevice,
            connectionType,
            phase: 'cancelled',
            totalFiles: this.files.length,
            currentFileIndex: fileIndex,
            currentFileName: file.name,
            transferredBytes: transferred,
            totalBytes,
            speedBps: 0,
            etaSeconds: 0,
            chunksProcessed,
            verifiedHashes,
            receivedFiles: [],
            startedAt,
            finishedAt: Date.now()
          });
          return;
        }

        while (this.paused && !this.cancelled) {
          this.onTransferUpdate({
            roomId: this.roomId,
            direction: 'send',
            senderDevice,
            receiverDevice,
            connectionType,
            phase: 'paused',
            totalFiles: this.files.length,
            currentFileIndex: fileIndex,
            currentFileName: file.name,
            transferredBytes: transferred,
            totalBytes,
            speedBps: 0,
            etaSeconds: 0,
            chunksProcessed,
            verifiedHashes,
            receivedFiles: [],
            startedAt,
            finishedAt: 0
          });
          await new Promise((r) => setTimeout(r, 150));
        }

        // Backpressure control so browser memory never explodes on large files
        if (channel.bufferedAmount > 1024 * 1024) {
          await new Promise<void>((resolve) => {
            const onLow = () => {
              channel.removeEventListener('bufferedamountlow', onLow);
              resolve();
            };
            channel.addEventListener('bufferedamountlow', onLow);
          });
        }

        const slice = file.slice(offset, offset + chunkBytes);
        const plain = new Uint8Array(await slice.arrayBuffer());
        const aad = `${this.roomId}|${fileIndex}|${chunkIndex}`;
        const encrypted = await encryptChunk(aesKey, plain, aad);

        // Binary packet: [4B fileIndex][4B chunkIndex][encryptedBytes]
        const packet = new Uint8Array(8 + encrypted.length);
        const dv = new DataView(packet.buffer);
        dv.setUint32(0, fileIndex);
        dv.setUint32(4, chunkIndex);
        packet.set(encrypted, 8);
        channel.send(packet);

        offset += plain.length;
        transferred += plain.length;
        chunkIndex++;
        chunksProcessed++;

        const now = Date.now();
        if (now - lastSample >= 200 || offset >= file.size) {
          const dt = Math.max(1, now - lastSample);
          const speedBps = Math.round(((transferred - bytesAtSample) * 1000) / dt);
          const etaSeconds = speedBps > 0 ? Math.ceil((totalBytes - transferred) / speedBps) : 0;
          lastSample = now;
          bytesAtSample = transferred;

          this.onTransferUpdate({
            roomId: this.roomId,
            direction: 'send',
            senderDevice,
            receiverDevice,
            connectionType,
            phase: 'transferring',
            totalFiles: this.files.length,
            currentFileIndex: fileIndex,
            currentFileName: file.name,
            transferredBytes: transferred,
            totalBytes,
            speedBps,
            etaSeconds,
            chunksProcessed,
            verifiedHashes,
            receivedFiles: [],
            startedAt,
            finishedAt: 0
          });
        }
      }

      const doneEnc = await encryptJson(
        aesKey,
        { fileIndex, name: file.name, sha256: fileHash, size: file.size },
        `FILEDONE|${this.roomId}|${fileIndex}`
      );
      channel.send(JSON.stringify({ type: 'file-done', payload: doneEnc }));
    }

    channel.send(JSON.stringify({ type: 'transfer-done' }));
    this.completedDownloads++;
    this.onPeerCountChange(this.peers.size, this.completedDownloads);

    this.onTransferUpdate({
      roomId: this.roomId,
      direction: 'send',
      senderDevice,
      receiverDevice,
      connectionType,
      phase: 'completed',
      totalFiles: this.files.length,
      currentFileIndex: this.files.length - 1,
      currentFileName: this.files[this.files.length - 1]?.name || '',
      transferredBytes: totalBytes,
      totalBytes,
      speedBps: 0,
      etaSeconds: 0,
      chunksProcessed,
      verifiedHashes,
      receivedFiles: [],
      startedAt,
      finishedAt: Date.now()
    });

    if (this.options.oneTimeDownload) {
      setTimeout(() => this.stop(), 600);
    }
  }
}

/**
 * Receiver-side WebRTC P2P Client: inspects encrypted manifest first,
 * requires explicit user acceptance before decrypting & assembling files,
 * and verifies SHA-256 hash on every file.
 */
export class SharePizzaReceiverClient {
  private ws: WebSocket | null = null;
  private pc: RTCPeerConnection | null = null;
  private channel: RTCDataChannel | null = null;
  private aesKey: CryptoKey | null = null;
  private passwordSalt = new Uint8Array(0);
  private inspected: InspectedSession | null = null;
  private fileBuffers = new Map<number, Uint8Array[]>();
  private verifiedHashes: Record<string, string> = {};
  private receivedFiles: ReceivedFileResult[] = [];
  private transferredBytes = 0;
  private chunksProcessed = 0;
  private startedAt = 0;
  private lastSample = 0;
  private bytesAtSample = 0;
  private receiverDevice = detectDeviceLabel();

  constructor(
    private roomId: string,
    private fragmentSecret: Uint8Array,
    private onInspected: (session: InspectedSession) => void,
    private onTransferUpdate: (snap: TransferSnapshot) => void,
    private onError: (message: string) => void
  ) {}

  connect() {
    const ws = new WebSocket(resolveSignalingUrl());
    this.ws = ws;
    ws.onopen = () => {
      ws.send(JSON.stringify({ type: 'join-room', roomId: this.roomId }));
    };
    ws.onerror = () => this.onError('Unable to reach SharePizza signaling server.');
    ws.onmessage = async (ev) => {
      const msg = JSON.parse(String(ev.data));
      if (msg.type === 'room-error') {
        this.onError(String(msg.message || 'Room unavailable or expired.'));
        return;
      }
      if (msg.type === 'offer' && msg.sdp) {
        await this.handleOffer(msg.sdp as RTCSessionDescriptionInit);
      } else if (msg.type === 'ice-candidate' && msg.candidate && this.pc) {
        await this.pc.addIceCandidate(new RTCIceCandidate(msg.candidate as RTCIceCandidateInit));
      }
    };
  }

  async acceptTransfer(password: string) {
    if (!this.channel || !this.aesKey || !this.inspected) return;
    this.startedAt = Date.now();
    this.lastSample = this.startedAt;
    this.bytesAtSample = 0;
    this.transferredBytes = 0;
    this.chunksProcessed = 0;
    this.fileBuffers.clear();
    this.receivedFiles = [];
    this.verifiedHashes = {};

    const proofB64 = this.inspected.passwordRequired
      ? await derivePasswordProofB64(password, this.passwordSalt, this.roomId)
      : '';
    const encAccept = await encryptJson(this.aesKey, { passwordProofB64: proofB64 }, `ACCEPT|${this.roomId}`);
    this.channel.send(JSON.stringify({ type: 'accept', payload: encAccept }));

    this.emitSnapshot('awaiting_approval', 0, this.inspected.files[0]?.name || '', 0, 0);
  }

  declineTransfer() {
    try {
      this.channel?.send(JSON.stringify({ type: 'decline' }));
    } catch {
      // Ignore
    }
    this.close();
  }

  close() {
    this.channel?.close();
    this.pc?.close();
    this.ws?.close();
    this.channel = null;
    this.pc = null;
    this.ws = null;
  }

  private async handleOffer(offer: RTCSessionDescriptionInit) {
    const pc = new RTCPeerConnection({ iceServers: DEFAULT_ICE_SERVERS });
    this.pc = pc;
    const localKeyPair = await generateEcdhKeyPair();

    pc.onicecandidate = (ev) => {
      if (ev.candidate) {
        this.ws?.send(
          JSON.stringify({
            type: 'ice-candidate',
            roomId: this.roomId,
            candidate: ev.candidate
          })
        );
      }
    };

    pc.ondatachannel = (ev) => {
      const channel = ev.channel;
      channel.binaryType = 'arraybuffer';
      this.channel = channel;

      channel.onopen = async () => {
        channel.send(
          JSON.stringify({
            type: 'hello',
            deviceName: this.receiverDevice,
            ecdhPubKeyB64: await exportPublicKeyB64(localKeyPair.publicKey)
          })
        );
      };

      channel.onmessage = async (msgEv) => {
        try {
          if (typeof msgEv.data === 'string') {
            await this.handleControlMessage(JSON.parse(msgEv.data), localKeyPair.privateKey, pc);
          } else if (msgEv.data instanceof ArrayBuffer) {
            await this.handleEncryptedChunk(msgEv.data);
          }
        } catch (err) {
          this.onError(err instanceof Error ? err.message : 'Decryption or protocol error.');
        }
      };
    };

    await pc.setRemoteDescription(new RTCSessionDescription(offer));
    const answer = await pc.createAnswer();
    await pc.setLocalDescription(answer);
    this.ws?.send(JSON.stringify({ type: 'answer', roomId: this.roomId, sdp: answer }));
  }

  private async handleControlMessage(
    msg: Record<string, unknown>,
    localPrivateKey: CryptoKey,
    pc: RTCPeerConnection
  ) {
    if (msg.type === 'handshake-reply') {
      this.aesKey = await deriveSessionAesKey(
        localPrivateKey,
        String(msg.ecdhPubKeyB64),
        this.fragmentSecret,
        this.roomId
      );
      this.passwordSalt = fromBase64Url(String(msg.passwordSaltB64 || ''));
      const manifest = await decryptJson<{ roomId: string; expiresAt: number; files: FileManifestEntry[] }>(
        this.aesKey,
        String(msg.encryptedManifest),
        `MANIFEST|${this.roomId}`
      );
      const connectionType = await detectConnectionType(pc);
      this.inspected = {
        roomId: manifest.roomId,
        senderDevice: String(msg.senderDevice || 'Sender'),
        files: manifest.files,
        passwordRequired: Boolean(msg.passwordRequired),
        expiresAt: manifest.expiresAt,
        connectionType
      };
      this.onInspected(this.inspected);
    } else if (msg.type === 'approval' && this.aesKey) {
      const result = await decryptJson<{ approved: boolean; reason?: string }>(
        this.aesKey,
        String(msg.payload),
        `APPROVAL|${this.roomId}`
      );
      if (!result.approved) {
        this.emitSnapshot('declined', 0, '', 0, 0, result.reason || 'Transfer declined.');
        return;
      }
      this.emitSnapshot('transferring', 0, this.inspected?.files[0]?.name || '', 0, 0);
    } else if (msg.type === 'file-done' && this.aesKey && this.inspected) {
      const done = await decryptJson<{ fileIndex: number; name: string; sha256: string; size: number }>(
        this.aesKey,
        String(msg.payload),
        `FILEDONE|${this.roomId}|${this.receivedFiles.length}`
      );
      this.emitSnapshot('verifying', done.fileIndex, done.name, 0, 0);
      const parts = this.fileBuffers.get(done.fileIndex) || [];
      const descriptor = this.inspected.files[done.fileIndex];
      const blob = new Blob(parts, { type: descriptor?.type || 'application/octet-stream' });
      this.fileBuffers.delete(done.fileIndex);

      const computedHash = await sha256Blob(blob);
      if (computedHash !== done.sha256) {
        throw new Error(`SHA-256 integrity mismatch on ${done.name}!`);
      }

      this.verifiedHashes[done.name] = computedHash;
      this.receivedFiles.push({
        name: done.name,
        size: blob.size,
        type: blob.type,
        sha256: computedHash,
        verified: true,
        blobUrl: URL.createObjectURL(blob)
      });
    } else if (msg.type === 'transfer-done') {
      this.emitSnapshot('completed', Math.max(0, this.receivedFiles.length - 1), '', 0, 0);
    } else if (msg.type === 'error') {
      this.emitSnapshot('failed', 0, '', 0, 0, String(msg.message || 'Transfer interrupted.'));
    }
  }

  private async handleEncryptedChunk(buffer: ArrayBuffer) {
    if (!this.aesKey || !this.inspected) return;
    const dv = new DataView(buffer);
    const fileIndex = dv.getUint32(0);
    const chunkIndex = dv.getUint32(4);
    const encrypted = new Uint8Array(buffer, 8);
    const plain = await decryptChunk(this.aesKey, encrypted, `${this.roomId}|${fileIndex}|${chunkIndex}`);

    const list = this.fileBuffers.get(fileIndex) || [];
    list.push(plain);
    this.fileBuffers.set(fileIndex, list);

    this.transferredBytes += plain.length;
    this.chunksProcessed++;

    const now = Date.now();
    if (now - this.lastSample >= 200) {
      const dt = Math.max(1, now - this.lastSample);
      const speedBps = Math.round(((this.transferredBytes - this.bytesAtSample) * 1000) / dt);
      const totalBytes = this.inspected.files.reduce((a, f) => a + f.size, 0);
      const eta = speedBps > 0 ? Math.ceil((totalBytes - this.transferredBytes) / speedBps) : 0;
      this.lastSample = now;
      this.bytesAtSample = this.transferredBytes;

      this.emitSnapshot('transferring', fileIndex, this.inspected.files[fileIndex]?.name || '', speedBps, eta);
    }
  }

  private emitSnapshot(
    phase: TransferPhase,
    fileIndex: number,
    fileName: string,
    speedBps: number,
    etaSeconds: number,
    errorMessage?: string
  ) {
    const totalBytes = this.inspected?.files.reduce((a, f) => a + f.size, 0) || 0;
    this.onTransferUpdate({
      roomId: this.roomId,
      direction: 'receive',
      senderDevice: this.inspected?.senderDevice || 'Sender',
      receiverDevice: this.receiverDevice,
      connectionType: this.inspected?.connectionType || 'Direct P2P',
      phase,
      totalFiles: this.inspected?.files.length || 0,
      currentFileIndex: fileIndex,
      currentFileName: fileName,
      transferredBytes: this.transferredBytes,
      totalBytes,
      speedBps,
      etaSeconds,
      chunksProcessed: this.chunksProcessed,
      verifiedHashes: { ...this.verifiedHashes },
      receivedFiles: [...this.receivedFiles],
      errorMessage,
      startedAt: this.startedAt,
      finishedAt: phase === 'completed' || phase === 'failed' ? Date.now() : 0
    });
  }
}
