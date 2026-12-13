/**
 * SharePizza Web Cryptography Layer (Web Crypto API)
 * - Ephemeral ECDH P-256 key agreement
 * - HKDF-SHA256 session key derivation combining ECDH secret + URL #fragment secret
 * - AES-256-GCM authenticated chunk encryption with unique 96-bit nonces & AAD
 * - PBKDF2-HMAC-SHA256 (100k iterations) password proof verification
 * - SHA-256 file integrity verification
 */

const ROOM_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
const ROOM_REGEX = /^PZ-[A-Z2-9]{4}-[A-Z2-9]{4}$/;
const textEncoder = new TextEncoder();
const textDecoder = new TextDecoder();

export function generateRoomId(): string {
  const random = new Uint8Array(8);
  crypto.getRandomValues(random);
  const chars = Array.from(random, (b) => ROOM_ALPHABET[b % ROOM_ALPHABET.length]);
  return `PZ-${chars.slice(0, 4).join('')}-${chars.slice(4, 8).join('')}`;
}

export function generateFragmentSecret(): Uint8Array {
  const bytes = new Uint8Array(32); // 256-bit secret
  crypto.getRandomValues(bytes);
  return bytes;
}

export function generateSalt(len = 16): Uint8Array {
  const bytes = new Uint8Array(len);
  crypto.getRandomValues(bytes);
  return bytes;
}

export function toBase64Url(bytes: Uint8Array): string {
  let binary = '';
  for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/g, '');
}

export function fromBase64Url(str: string): Uint8Array {
  const normalized = str.trim().replace(/-/g, '+').replace(/_/g, '/');
  const pad = normalized.length % 4 === 0 ? '' : '='.repeat(4 - (normalized.length % 4));
  const binary = atob(normalized + pad);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) out[i] = binary.charCodeAt(i);
  return out;
}

export function toHex(bytes: Uint8Array): string {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

export async function generateEcdhKeyPair(): Promise<CryptoKeyPair> {
  return crypto.subtle.generateKey(
    { name: 'ECDH', namedCurve: 'P-256' },
    true,
    ['deriveBits']
  );
}

export async function exportPublicKeyB64(publicKey: CryptoKey): Promise<string> {
  const spki = await crypto.subtle.exportKey('spki', publicKey);
  return toBase64Url(new Uint8Array(spki));
}

export async function deriveSessionAesKey(
  localPrivateKey: CryptoKey,
  remotePublicKeyB64: string,
  fragmentSecret: Uint8Array,
  roomId: string
): Promise<CryptoKey> {
  const remoteKey = await crypto.subtle.importKey(
    'spki',
    fromBase64Url(remotePublicKeyB64),
    { name: 'ECDH', namedCurve: 'P-256' },
    false,
    []
  );

  const sharedBits = new Uint8Array(
    await crypto.subtle.deriveBits({ name: 'ECDH', public: remoteKey }, localPrivateKey, 256)
  );

  const ikm = new Uint8Array(sharedBits.length + fragmentSecret.length);
  ikm.set(sharedBits, 0);
  ikm.set(fragmentSecret, sharedBits.length);

  const hkdfKey = await crypto.subtle.importKey('raw', ikm, 'HKDF', false, ['deriveKey']);
  const salt = new Uint8Array(
    await crypto.subtle.digest('SHA-256', textEncoder.encode(`SharePizza-Salt-${roomId}`))
  );

  return crypto.subtle.deriveKey(
    {
      name: 'HKDF',
      hash: 'SHA-256',
      salt,
      info: textEncoder.encode(`SharePizza-AES256GCM-v1|${roomId}`)
    },
    hkdfKey,
    { name: 'AES-GCM', length: 256 },
    false,
    ['encrypt', 'decrypt']
  );
}

export async function derivePasswordProofB64(
  password: string,
  salt: Uint8Array,
  roomId: string
): Promise<string> {
  const baseKey = await crypto.subtle.importKey(
    'raw',
    textEncoder.encode(password),
    'PBKDF2',
    false,
    ['deriveBits']
  );
  const derived = await crypto.subtle.deriveBits(
    {
      name: 'PBKDF2',
      salt,
      iterations: 100_000,
      hash: 'SHA-256'
    },
    baseKey,
    256
  );
  const hmacKey = await crypto.subtle.importKey(
    'raw',
    derived,
    { name: 'HMAC', hash: 'SHA-256' },
    false,
    ['sign']
  );
  const sig = await crypto.subtle.sign('HMAC', hmacKey, textEncoder.encode(`SharePizza-PassProof|${roomId}`));
  return toBase64Url(new Uint8Array(sig));
}

export function constantTimeEqualStrings(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

export async function encryptChunk(
  aesKey: CryptoKey,
  plaintext: Uint8Array,
  aadLabel: string
): Promise<Uint8Array> {
  const nonce = new Uint8Array(12);
  crypto.getRandomValues(nonce);
  const cipherBuffer = await crypto.subtle.encrypt(
    {
      name: 'AES-GCM',
      iv: nonce,
      additionalData: textEncoder.encode(aadLabel),
      tagLength: 128
    },
    aesKey,
    plaintext
  );
  const cipherBytes = new Uint8Array(cipherBuffer);
  const packed = new Uint8Array(nonce.length + cipherBytes.length);
  packed.set(nonce, 0);
  packed.set(cipherBytes, nonce.length);
  return packed;
}

export async function decryptChunk(
  aesKey: CryptoKey,
  packed: Uint8Array,
  aadLabel: string
): Promise<Uint8Array> {
  if (packed.length <= 28) throw new Error('Encrypted payload is too short.');
  const nonce = packed.slice(0, 12);
  const ciphertext = packed.slice(12);
  const plainBuffer = await crypto.subtle.decrypt(
    {
      name: 'AES-GCM',
      iv: nonce,
      additionalData: textEncoder.encode(aadLabel),
      tagLength: 128
    },
    aesKey,
    ciphertext
  );
  return new Uint8Array(plainBuffer);
}

export async function sha256Blob(blob: Blob): Promise<string> {
  const buf = await blob.arrayBuffer();
  const digest = await crypto.subtle.digest('SHA-256', buf);
  return toHex(new Uint8Array(digest));
}

export async function encryptJson<T>(aesKey: CryptoKey, obj: T, aadLabel: string): Promise<string> {
  const bytes = textEncoder.encode(JSON.stringify(obj));
  const encrypted = await encryptChunk(aesKey, bytes, aadLabel);
  return toBase64Url(encrypted);
}

export async function decryptJson<T>(aesKey: CryptoKey, b64: string, aadLabel: string): Promise<T> {
  const decrypted = await decryptChunk(aesKey, fromBase64Url(b64), aadLabel);
  return JSON.parse(textDecoder.decode(decrypted)) as T;
}

/**
 * Builds a share URL keeping the 256-bit key strictly in `#k=...` (never transmitted to server).
 */
export function buildShareLink(roomId: string, fragmentSecret: Uint8Array): string {
  const origin = window.location.origin;
  return `${origin}/s/${roomId}#k=${toBase64Url(fragmentSecret)}`;
}

export interface ParsedWebShareLink {
  roomId: string;
  fragmentSecret: Uint8Array;
  rawUrl: string;
}

export function parseShareLink(input: string): ParsedWebShareLink | { error: string } {
  try {
    const trimmed = input.trim();
    const url = new URL(trimmed.startsWith('http') ? trimmed : `${window.location.origin}${trimmed}`);
    const match = url.pathname.match(/^\/s\/(PZ-[A-Z2-9]{4}-[A-Z2-9]{4})$/i);
    if (!match) return { error: 'Invalid SharePizza link route or Room ID.' };
    const roomId = match[1].toUpperCase();
    if (!ROOM_REGEX.test(roomId)) return { error: `Invalid Room ID: ${roomId}` };

    const hash = url.hash.replace(/^#/, '');
    const params = new URLSearchParams(hash);
    const keyParam = params.get('k');
    if (!keyParam) return { error: 'Missing end-to-end encryption #k fragment.' };

    const secret = fromBase64Url(keyParam);
    if (secret.length !== 32) return { error: 'Invalid AES-256 fragment key length.' };

    return { roomId, fragmentSecret: secret, rawUrl: trimmed };
  } catch {
    return { error: 'Malformed SharePizza link.' };
  }
}
