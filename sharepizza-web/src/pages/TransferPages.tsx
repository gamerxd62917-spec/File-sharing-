import React from 'react';
import {
  CheckCircle2,
  Download,
  Pause,
  Play,
  RefreshCw,
  ShieldCheck,
  Smartphone,
  XCircle
} from 'lucide-react';
import { TransferSnapshot } from '../services/webrtcTransfer';
import { formatBytes, formatEta, formatSpeed, sanitizeFilename } from '../utils/format';

export const ActiveTransferPage: React.FC<{
  transfer: TransferSnapshot | null;
  onPause: () => void;
  onResume: () => void;
  onCancel: () => void;
  onRetry: () => void;
  onNavigate: (path: string) => void;
}> = ({ transfer, onPause, onResume, onCancel, onRetry, onNavigate }) => {
  if (!transfer || transfer.phase === 'idle') {
    return (
      <div className="glass-card mx-auto max-w-2xl p-8 text-center">
        <h2 className="font-display text-2xl font-bold">No Active Transfer</h2>
        <p className="mt-2 text-sm text-slate-400">
          Start sharing files or join a SharePizza room to monitor live encrypted WebRTC telemetry.
        </p>
        <button onClick={() => onNavigate('/')} className="btn-gradient mt-6">
          Return Home
        </button>
      </div>
    );
  }

  const pct =
    transfer.totalBytes > 0
      ? Math.min(100, Math.round((transfer.transferredBytes / transfer.totalBytes) * 100))
      : transfer.phase === 'completed'
        ? 100
        : 0;

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <div className="glass-card p-6">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <span className="rounded-full bg-[#38BDF8]/15 px-3 py-1 font-mono text-xs font-semibold text-[#38BDF8]">
            {transfer.phase.toUpperCase()}
          </span>
          <span className="rounded-full bg-emerald-500/15 px-3 py-1 font-mono text-xs font-semibold text-emerald-400">
            {transfer.connectionType}
          </span>
        </div>

        <div className="mt-4 grid gap-3 sm:grid-cols-2">
          <div className="rounded-2xl bg-[#8B5CF6]/10 p-4">
            <div className="flex items-center gap-2 text-xs text-[#A78BFA]">
              <Smartphone className="h-4 w-4" /> Sender Device
            </div>
            <div className="mt-1 font-semibold">{transfer.senderDevice}</div>
          </div>
          <div className="rounded-2xl bg-[#38BDF8]/10 p-4">
            <div className="flex items-center gap-2 text-xs text-[#38BDF8]">
              <Smartphone className="h-4 w-4" /> Receiver Device
            </div>
            <div className="mt-1 font-semibold">{transfer.receiverDevice}</div>
          </div>
        </div>

        <div className="mt-6 flex items-end justify-between gap-4">
          <div className="min-w-0">
            <div className="truncate font-semibold">
              {transfer.currentFileName || 'Waiting for peer handshake...'}
            </div>
            <div className="text-xs text-slate-400">
              File {Math.min(transfer.currentFileIndex + 1, Math.max(1, transfer.totalFiles))} of{' '}
              {transfer.totalFiles} • {formatBytes(transfer.transferredBytes)} / {formatBytes(transfer.totalBytes)}
            </div>
          </div>
          <div className="font-mono text-3xl font-bold text-[#38BDF8]">{pct}%</div>
        </div>

        <div className="mt-3 h-3 w-full overflow-hidden rounded-full bg-white/10">
          <div
            className="h-full rounded-full bg-gradient-to-r from-[#8B5CF6] via-[#38BDF8] to-[#FB923C] transition-all duration-200"
            style={{ width: `${Math.max(2, pct)}%` }}
          />
        </div>

        <div className="mt-5 grid grid-cols-3 gap-3 text-center">
          <div className="rounded-2xl bg-white/5 p-3">
            <div className="font-mono text-lg font-bold text-[#38BDF8]">{formatSpeed(transfer.speedBps)}</div>
            <div className="text-xs text-slate-400">Speed</div>
          </div>
          <div className="rounded-2xl bg-white/5 p-3">
            <div className="font-mono text-lg font-bold text-[#FB923C]">{formatEta(transfer.etaSeconds)}</div>
            <div className="text-xs text-slate-400">Remaining</div>
          </div>
          <div className="rounded-2xl bg-white/5 p-3">
            <div className="font-mono text-lg font-bold text-[#A78BFA]">{transfer.chunksProcessed}</div>
            <div className="text-xs text-slate-400">Encrypted Chunks</div>
          </div>
        </div>

        {transfer.errorMessage && (
          <div className="mt-4 rounded-xl bg-rose-500/15 p-3 text-sm text-rose-400">{transfer.errorMessage}</div>
        )}

        <div className="mt-6 flex flex-wrap gap-3">
          {transfer.direction === 'send' && transfer.phase === 'transferring' && (
            <button
              onClick={onPause}
              className="flex flex-1 items-center justify-center gap-2 rounded-2xl bg-amber-400 px-4 py-3 font-semibold text-black"
            >
              <Pause className="h-4 w-4" /> Pause
            </button>
          )}
          {transfer.direction === 'send' && transfer.phase === 'paused' && (
            <button
              onClick={onResume}
              className="flex flex-1 items-center justify-center gap-2 rounded-2xl bg-emerald-500 px-4 py-3 font-semibold text-white"
            >
              <Play className="h-4 w-4" /> Resume
            </button>
          )}
          {(transfer.phase === 'transferring' || transfer.phase === 'paused' || transfer.phase === 'awaiting_approval') && (
            <button
              onClick={onCancel}
              className="flex flex-1 items-center justify-center gap-2 rounded-2xl border border-rose-500/60 px-4 py-3 font-semibold text-rose-400"
            >
              <XCircle className="h-4 w-4" /> Cancel
            </button>
          )}
          {(transfer.phase === 'failed' || transfer.phase === 'cancelled' || transfer.phase === 'declined') && (
            <button onClick={onRetry} className="btn-gradient flex-1">
              <RefreshCw className="h-4 w-4" /> Retry Transfer
            </button>
          )}
          {transfer.phase === 'completed' && (
            <button onClick={() => onNavigate('/completed')} className="btn-gradient flex-1">
              <CheckCircle2 className="h-4 w-4" /> View Verified Files
            </button>
          )}
        </div>
      </div>
    </div>
  );
};

export const TransferCompletedPage: React.FC<{
  transfer: TransferSnapshot | null;
  onNavigate: (path: string) => void;
}> = ({ transfer, onNavigate }) => {
  const durationSec = transfer ? Math.max(1, Math.round((transfer.finishedAt - transfer.startedAt) / 1000)) : 1;

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <div className="glass-card border-emerald-500/40 p-8 text-center">
        <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-full bg-emerald-500/20 text-emerald-400">
          <CheckCircle2 className="h-10 w-10" />
        </div>
        <h2 className="mt-4 font-display text-2xl font-bold">Transfer Verified &amp; Complete</h2>
        <div className="mt-2 inline-flex items-center gap-2 rounded-full bg-emerald-500/15 px-3 py-1 font-mono text-xs text-emerald-400">
          <ShieldCheck className="h-4 w-4" /> AES-256-GCM + ECDH-P256 + SHA-256 Verified
        </div>

        {transfer && (
          <div className="mt-6 grid grid-cols-3 gap-3">
            <div className="rounded-2xl bg-white/5 p-3">
              <div className="font-mono text-lg font-bold text-[#38BDF8]">{formatBytes(transfer.totalBytes)}</div>
              <div className="text-xs text-slate-400">Volume</div>
            </div>
            <div className="rounded-2xl bg-white/5 p-3">
              <div className="font-mono text-lg font-bold text-[#A78BFA]">{transfer.totalFiles}</div>
              <div className="text-xs text-slate-400">Files</div>
            </div>
            <div className="rounded-2xl bg-white/5 p-3">
              <div className="font-mono text-lg font-bold text-[#FB923C]">{durationSec}s</div>
              <div className="text-xs text-slate-400">Duration</div>
            </div>
          </div>
        )}
      </div>

      {transfer && transfer.receivedFiles.length > 0 && (
        <div className="glass-card space-y-3 p-6">
          <h3 className="font-display text-lg font-semibold">Download Verified Files</h3>
          {transfer.receivedFiles.map((file) => (
            <div
              key={file.blobUrl}
              className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-white/10 bg-white/5 p-4"
            >
              <div className="min-w-0 flex-1">
                <div className="truncate font-semibold">{sanitizeFilename(file.name)}</div>
                <div className="font-mono text-xs text-emerald-400">
                  {formatBytes(file.size)} • SHA-256: {file.sha256.slice(0, 24)}...
                </div>
              </div>
              <a
                href={file.blobUrl}
                download={sanitizeFilename(file.name)}
                className="btn-gradient px-4 py-2 text-sm"
              >
                <Download className="h-4 w-4" /> Download
              </a>
            </div>
          ))}
        </div>
      )}

      <div className="flex flex-wrap gap-3">
        <button onClick={() => onNavigate('/send')} className="btn-gradient flex-1">
          Share More Files
        </button>
        <button
          onClick={() => onNavigate('/')}
          className="flex-1 rounded-2xl border border-white/15 px-6 py-3 font-semibold hover:bg-white/5"
        >
          Back to Home
        </button>
      </div>
    </div>
  );
};
