import React, { useState } from 'react';
import { AlertTriangle, ChevronDown, ChevronUp, Info, Lock, Shield, Trash2 } from 'lucide-react';
import { COPY, Lang } from '../utils/i18n';
import { formatBytes } from '../utils/format';

export interface HistoryItem {
  id: string;
  roomId: string;
  direction: 'send' | 'receive';
  summary: string;
  totalBytes: number;
  status: string;
  timestamp: number;
}

export const PrivacyPage: React.FC<{ lang: Lang }> = ({ lang }) => {
  const t = COPY[lang];
  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <div className="glass-card p-6 sm:p-8">
        <div className="flex items-center gap-2 text-[#8B5CF6]">
          <Shield className="h-6 w-6" />
          <h1 className="font-display text-2xl font-bold">Privacy &amp; Cryptographic Security</h1>
        </div>
        <ul className="mt-5 space-y-3 text-sm text-slate-300">
          <li className="rounded-2xl bg-white/5 p-4">
            <strong className="text-white">End-to-End AES-256-GCM + ECDH P-256:</strong> Files are encrypted in chunks
            inside your browser with unique 96-bit nonces and authenticated AAD before transmission.
          </li>
          <li className="rounded-2xl bg-white/5 p-4">
            <strong className="text-white">Out-of-Band #fragment Secret:</strong> The 256-bit room secret is stored
            exclusively after <code>#</code> in the link fragment, so HTTP servers and server logs never see it.
          </li>
          <li className="rounded-2xl bg-white/5 p-4">
            <strong className="text-white">Zero Accounts &amp; Zero Permanent Storage:</strong> Signaling holds only
            temporary room IDs and expires automatically when the sender disconnects or timer ends.
          </li>
        </ul>
      </div>

      <div className="glass-card border-[#FB923C]/40 p-6">
        <div className="flex items-center gap-2 font-display text-lg font-semibold text-[#FB923C]">
          <Lock className="h-5 w-5" /> Relay Disclosure &amp; Browser Limits
        </div>
        <p className="mt-3 text-sm leading-relaxed text-slate-300">{t.turnDisclosure}</p>
        <p className="mt-3 text-sm leading-relaxed text-slate-400">{t.limitations}</p>
      </div>
    </div>
  );
};

export const FaqPage: React.FC = () => {
  const [openIdx, setOpenIdx] = useState<number | null>(0);
  const items = [
    [
      'How does global Peer-to-Peer file transfer work?',
      'SharePizza uses WebRTC DataChannels coordinated via a lightweight WSS signaling server. Once peers exchange SDP/ICE candidates via STUN/TURN, encrypted file chunks stream directly between devices.'
    ],
    [
      'Can the signaling server decrypt my files?',
      'No. The server never receives the URL #fragment key and never sees decrypted bytes. Even if a TURN relay carries encrypted packets across strict firewalls, all payloads remain AES-256-GCM encrypted.'
    ],
    [
      'Are there file type restrictions?',
      'No. Images, videos, audio, PDFs, Office docs, archives (ZIP/RAR/7Z), code files, APKs, folders, and arbitrary binaries are all supported.'
    ],
    [
      'What happens if I close my browser tab while sending?',
      'Because files stream directly from your device without cloud storage, closing the sender tab immediately terminates the room and wipes ephemeral keys from memory.'
    ]
  ];

  return (
    <div className="mx-auto max-w-3xl space-y-3">
      <h1 className="mb-4 font-display text-2xl font-bold">Frequently Asked Questions</h1>
      {items.map(([q, a], idx) => (
        <div key={q} className="glass-card overflow-hidden">
          <button
            onClick={() => setOpenIdx(openIdx === idx ? null : idx)}
            className="flex w-full items-center justify-between p-5 text-left font-semibold"
          >
            <span>{q}</span>
            {openIdx === idx ? (
              <ChevronUp className="h-5 w-5 text-[#8B5CF6]" />
            ) : (
              <ChevronDown className="h-5 w-5 text-slate-400" />
            )}
          </button>
          {openIdx === idx && <div className="px-5 pb-5 text-sm text-slate-300">{a}</div>}
        </div>
      ))}
    </div>
  );
};

export const AboutPage: React.FC = () => (
  <div className="glass-card mx-auto max-w-3xl space-y-4 p-8">
    <div className="flex items-center gap-2 text-[#38BDF8]">
      <Info className="h-6 w-6" />
      <h1 className="font-display text-2xl font-bold">About SharePizza</h1>
    </div>
    <p className="text-sm leading-relaxed text-slate-300">
      Inspired by FilePizza, SharePizza is a modern, privacy-first peer-to-peer file sharing platform engineered for
      instant cross-device transfers across Android, iOS, Windows, macOS, and Linux browsers without requiring user
      accounts or cloud uploads.
    </p>
    <div className="grid gap-3 pt-2 sm:grid-cols-2">
      <div className="rounded-2xl bg-white/5 p-4 text-xs text-slate-300">
        <div className="mb-1 font-mono font-semibold text-[#8B5CF6]">TRANSPORT STACK</div>
        WebRTC DataChannels • WSS Signaling • STUN/TURN • Backpressure Chunk Streaming
      </div>
      <div className="rounded-2xl bg-white/5 p-4 text-xs text-slate-300">
        <div className="mb-1 font-mono font-semibold text-[#38BDF8]">SECURITY STACK</div>
        Web Crypto API • ECDH P-256 • HKDF-SHA256 • AES-256-GCM • PBKDF2 • SHA-256
      </div>
    </div>
  </div>
);

export const HistorySection: React.FC<{
  history: HistoryItem[];
  onClear: () => void;
}> = ({ history, onClear }) => (
  <div className="glass-card p-6">
    <div className="mb-4 flex items-center justify-between">
      <h3 className="font-display text-lg font-semibold">Local Transfer History</h3>
      {history.length > 0 && (
        <button
          onClick={onClear}
          className="inline-flex items-center gap-1 rounded-xl px-3 py-1.5 text-xs text-rose-400 hover:bg-rose-500/10"
        >
          <Trash2 className="h-3.5 w-3.5" /> Clear
        </button>
      )}
    </div>
    {history.length === 0 ? (
      <p className="text-sm text-slate-400">No transfers recorded in this browser yet.</p>
    ) : (
      <div className="space-y-2">
        {history.map((item) => (
          <div key={item.id} className="flex items-center justify-between rounded-2xl bg-white/5 px-4 py-3 text-sm">
            <div className="min-w-0">
              <div className="truncate font-medium">{item.summary}</div>
              <div className="font-mono text-xs text-slate-400">
                {item.direction.toUpperCase()} • {item.roomId} • {formatBytes(item.totalBytes)}
              </div>
            </div>
            <span className="rounded-full bg-emerald-500/15 px-2.5 py-1 font-mono text-xs text-emerald-400">
              {item.status}
            </span>
          </div>
        ))}
      </div>
    )}
  </div>
);

export const NotFoundPage: React.FC<{ reason?: string; onHome: () => void }> = ({ reason, onHome }) => (
  <div className="glass-card mx-auto max-w-lg border-rose-500/40 p-8 text-center">
    <AlertTriangle className="mx-auto h-12 w-12 text-rose-400" />
    <h1 className="mt-4 font-display text-2xl font-bold">404 — Page or Session Not Found</h1>
    <p className="mt-2 text-sm text-slate-400">
      {reason || 'This SharePizza link may be malformed, missing its #k encryption fragment, or expired.'}
    </p>
    <button onClick={onHome} className="btn-gradient mt-6">
      Back to Homepage
    </button>
  </div>
);
