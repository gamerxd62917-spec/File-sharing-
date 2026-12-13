import React, { useEffect, useRef, useState } from 'react';
import { motion } from 'framer-motion';
import QRCode from 'qrcode';
import {
  Check,
  Copy,
  Download,
  File as FileIcon,
  FolderOpen,
  Globe,
  Lock,
  Moon,
  QrCode,
  ScanLine,
  Send,
  Share2,
  Shield,
  Sun,
  Trash2,
  UploadCloud,
  X
} from 'lucide-react';
import {
  buildShareLink,
  generateFragmentSecret,
  generateRoomId,
  parseShareLink
} from './security/crypto';
import {
  InspectedSession,
  PendingPeerApproval,
  SessionOptions,
  SharePizzaReceiverClient,
  SharePizzaSenderHost,
  TransferSnapshot
} from './services/webrtcTransfer';
import { QrScannerModal } from './components/QrScannerModal';
import { ActiveTransferPage, TransferCompletedPage } from './pages/TransferPages';
import {
  AboutPage,
  FaqPage,
  HistoryItem,
  HistorySection,
  NotFoundPage,
  PrivacyPage
} from './pages/InfoPages';
import { COPY, Lang } from './utils/i18n';
import { formatBytes } from './utils/format';

const HISTORY_KEY = 'sharepizza_local_history_v1';

export default function App() {
  const [route, setRoute] = useState<string>(() => window.location.pathname || '/');
  const [dark, setDark] = useState(true);
  const [lang, setLang] = useState<Lang>('en');
  const [files, setFiles] = useState<File[]>([]);
  const [options, setOptions] = useState<SessionOptions>({
    passwordEnabled: false,
    password: '',
    expiryMinutes: 60,
    oneTimeDownload: false,
    maxReceivers: 5,
    requireApproval: true,
    chunkSizeKb: 64
  });

  const [activeRoom, setActiveRoom] = useState<{
    roomId: string;
    shareUrl: string;
    qrDataUrl: string;
    activePeers: number;
    completedDownloads: number;
  } | null>(null);
  const [pendingApprovals, setPendingApprovals] = useState<PendingPeerApproval[]>([]);
  const [receiveLinkInput, setReceiveLinkInput] = useState('');
  const [receivePassword, setReceivePassword] = useState('');
  const [inspected, setInspected] = useState<InspectedSession | null>(null);
  const [receiveError, setReceiveError] = useState<string | null>(null);
  const [notFoundReason, setNotFoundReason] = useState<string | undefined>();
  const [transfer, setTransfer] = useState<TransferSnapshot | null>(null);
  const [scannerOpen, setScannerOpen] = useState(false);
  const [copied, setCopied] = useState(false);
  const [history, setHistory] = useState<HistoryItem[]>(() => {
    try {
      return JSON.parse(localStorage.getItem(HISTORY_KEY) || '[]');
    } catch {
      return [];
    }
  });

  const senderRef = useRef<SharePizzaSenderHost | null>(null);
  const receiverRef = useRef<SharePizzaReceiverClient | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const folderInputRef = useRef<HTMLInputElement | null>(null);

  const t = COPY[lang];

  useEffect(() => {
    document.documentElement.classList.toggle('dark', dark);
  }, [dark]);

  const navigate = (path: string) => {
    window.history.pushState({}, '', path);
    setRoute(path);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  useEffect(() => {
    const onPop = () => setRoute(window.location.pathname || '/');
    window.addEventListener('popstate', onPop);
    return () => window.removeEventListener('popstate', onPop);
  }, []);

  // Auto-parse `/s/ROOM-ID#k=...` links when receiver visits directly
  useEffect(() => {
    if (route.startsWith('/s/')) {
      const fullUrl = window.location.href;
      setReceiveLinkInput(fullUrl);
      connectToLink(fullUrl);
    }
  }, [route]);

  const recordHistory = (snap: TransferSnapshot) => {
    if (snap.phase !== 'completed') return;
    setHistory((prev) => {
      const next: HistoryItem[] = [
        {
          id: `${snap.roomId}-${Date.now()}`,
          roomId: snap.roomId,
          direction: snap.direction,
          summary: `${snap.totalFiles} file(s)`,
          totalBytes: snap.totalBytes,
          status: 'VERIFIED',
          timestamp: Date.now()
        },
        ...prev
      ].slice(0, 30);
      localStorage.setItem(HISTORY_KEY, JSON.stringify(next));
      return next;
    });
  };

  const addFiles = (incoming: FileList | File[]) => {
    const list = Array.from(incoming);
    if (!list.length) return;
    setFiles((prev) => [...prev, ...list]);
  };

  const startHosting = async () => {
    if (!files.length) return;
    senderRef.current?.stop();
    const roomId = generateRoomId();
    const secret = generateFragmentSecret();
    const shareUrl = buildShareLink(roomId, secret);
    const qrDataUrl = await QRCode.toDataURL(shareUrl, {
      width: 320,
      margin: 2,
      color: { dark: '#101014', light: '#FFFFFF' }
    });

    const host = new SharePizzaSenderHost(
      roomId,
      secret,
      files,
      options,
      (req) => setPendingApprovals((prev) => [...prev, req]),
      (snap) => {
        setTransfer(snap);
        if (snap.phase === 'completed') {
          recordHistory(snap);
          navigate('/completed');
        } else if (snap.phase === 'transferring' && route !== '/transfer') {
          navigate('/transfer');
        }
      },
      (activePeers, completedDownloads) => {
        setActiveRoom((cur) => (cur ? { ...cur, activePeers, completedDownloads } : null));
      }
    );

    try {
      await host.start();
      senderRef.current = host;
      setActiveRoom({ roomId, shareUrl, qrDataUrl, activePeers: 0, completedDownloads: 0 });
      navigate('/qr');
    } catch (err) {
      alert(err instanceof Error ? err.message : 'Unable to start SharePizza session.');
    }
  };

  const connectToLink = (urlStr: string) => {
    setReceiveError(null);
    setInspected(null);
    const parsed = parseShareLink(urlStr);
    if ('error' in parsed) {
      setNotFoundReason(parsed.error);
      setReceiveError(parsed.error);
      if (route.startsWith('/s/')) navigate('/404');
      return;
    }

    receiverRef.current?.close();
    const client = new SharePizzaReceiverClient(
      parsed.roomId,
      parsed.fragmentSecret,
      (session) => setInspected(session),
      (snap) => {
        setTransfer(snap);
        if (snap.phase === 'completed') {
          recordHistory(snap);
          navigate('/completed');
        }
      },
      (msg) => setReceiveError(msg)
    );
    receiverRef.current = client;
    client.connect();
  };

  const totalSize = files.reduce((a, f) => a + f.size, 0);

  return (
    <div className="min-h-screen font-sans">
      {/* Navigation Bar */}
      <header className="sticky top-0 z-40 border-b border-white/10 bg-[#101014]/80 backdrop-blur-xl">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-4 py-3.5">
          <button onClick={() => navigate('/')} className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-[#8B5CF6] via-[#38BDF8] to-[#FB923C] font-display text-lg font-bold text-white">
              SP
            </div>
            <span className="font-display text-xl font-bold tracking-tight">SharePizza</span>
          </button>

          <nav className="hidden items-center gap-1 md:flex">
            {[
              ['/', t.navHome],
              ['/send', t.navSend],
              ['/receive', t.navReceive],
              ['/privacy', t.navPrivacy],
              ['/faq', t.navFaq],
              ['/about', t.navAbout]
            ].map(([path, label]) => (
              <button
                key={path}
                onClick={() => navigate(path)}
                className={`rounded-xl px-3.5 py-2 text-sm font-medium transition ${
                  route === path ? 'bg-[#8B5CF6]/20 text-[#A78BFA]' : 'text-slate-300 hover:bg-white/5'
                }`}
              >
                {label}
              </button>
            ))}
          </nav>

          <div className="flex items-center gap-2">
            <button
              onClick={() => setLang(lang === 'en' ? 'hi' : 'en')}
              className="inline-flex items-center gap-1.5 rounded-full border border-white/15 px-3 py-1.5 text-xs font-semibold hover:bg-white/10"
            >
              <Globe className="h-3.5 w-3.5 text-[#38BDF8]" />
              {lang === 'en' ? 'EN' : 'हिं'}
            </button>
            <button
              onClick={() => setDark(!dark)}
              className="rounded-full border border-white/15 p-2 hover:bg-white/10"
              aria-label="Toggle theme"
            >
              {dark ? <Sun className="h-4 w-4 text-[#FB923C]" /> : <Moon className="h-4 w-4 text-[#8B5CF6]" />}
            </button>
          </div>
        </div>
      </header>

      {/* Hidden File & Folder Inputs */}
      <input
        ref={fileInputRef}
        type="file"
        multiple
        className="hidden"
        onChange={(e) => {
          if (e.target.files) {
            addFiles(e.target.files);
            navigate('/send');
          }
        }}
      />
      <input
        ref={folderInputRef}
        type="file"
        multiple
        // @ts-expect-error webkitdirectory is supported in Chromium/Firefox/Safari
        webkitdirectory="true"
        className="hidden"
        onChange={(e) => {
          if (e.target.files) {
            addFiles(e.target.files);
            navigate('/send');
          }
        }}
      />

      <main className="mx-auto max-w-6xl px-4 py-8">
        {/* 1. HOMEPAGE */}
        {route === '/' && (
          <motion.div
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            className="space-y-8"
          >
            <section className="glass-card relative overflow-hidden p-8 sm:p-12">
              <div className="mb-4 flex flex-wrap gap-2">
                <span className="inline-flex items-center gap-1.5 rounded-full bg-[#38BDF8]/15 px-3 py-1 font-mono text-xs text-[#38BDF8]">
                  <Lock className="h-3.5 w-3.5" /> AES-256-GCM + ECDH P-256
                </span>
                <span className="rounded-full bg-[#FB923C]/15 px-3 py-1 font-mono text-xs text-[#FB923C]">
                  No Account Required
                </span>
              </div>
              <h1 className="max-w-3xl font-display text-4xl font-bold tracking-tight sm:text-5xl">
                {t.heroTitle}
              </h1>
              <p className="mt-4 max-w-2xl text-base text-slate-300 sm:text-lg">{t.heroSubtitle}</p>

              {/* Drag and Drop Area */}
              <div
                onDragOver={(e) => e.preventDefault()}
                onDrop={(e) => {
                  e.preventDefault();
                  if (e.dataTransfer.files?.length) {
                    addFiles(e.dataTransfer.files);
                    navigate('/send');
                  }
                }}
                onClick={() => fileInputRef.current?.click()}
                className="mt-8 cursor-pointer rounded-3xl border-2 border-dashed border-[#8B5CF6]/50 bg-gradient-to-br from-[#8B5CF6]/10 via-[#38BDF8]/5 to-[#FB923C]/10 p-8 text-center transition hover:border-[#38BDF8]"
              >
                <UploadCloud className="mx-auto h-12 w-12 text-[#8B5CF6]" />
                <p className="mt-3 font-display text-lg font-semibold">{t.dropHint}</p>
                <p className="mt-1 text-xs text-slate-400">{t.dropSub}</p>
              </div>

              <div className="mt-6 flex flex-wrap gap-3">
                <button onClick={() => fileInputRef.current?.click()} className="btn-gradient">
                  <Send className="h-4 w-4" /> {t.selectFiles}
                </button>
                <button
                  onClick={() => folderInputRef.current?.click()}
                  className="inline-flex items-center gap-2 rounded-2xl border border-white/15 px-5 py-3.5 font-semibold hover:bg-white/5"
                >
                  <FolderOpen className="h-4 w-4 text-[#38BDF8]" /> {t.selectFolder}
                </button>
                <button
                  onClick={() => navigate('/receive')}
                  className="inline-flex items-center gap-2 rounded-2xl border border-[#38BDF8]/40 px-5 py-3.5 font-semibold text-[#38BDF8] hover:bg-[#38BDF8]/10"
                >
                  <Download className="h-4 w-4" /> {t.receiveFiles}
                </button>
                <button
                  onClick={() => setScannerOpen(true)}
                  className="inline-flex items-center gap-2 rounded-2xl border border-white/15 px-5 py-3.5 font-semibold hover:bg-white/5"
                >
                  <ScanLine className="h-4 w-4 text-[#FB923C]" /> {t.scanQr}
                </button>
              </div>
            </section>

            {/* Stats Row */}
            <section className="grid gap-4 sm:grid-cols-3">
              <div className="glass-card p-5">
                <div className="font-mono text-2xl font-bold text-[#8B5CF6]">{activeRoom ? 1 : 0}</div>
                <div className="text-xs text-slate-400">Active Share Room</div>
              </div>
              <div className="glass-card p-5">
                <div className="font-mono text-2xl font-bold text-[#38BDF8]">
                  {formatBytes(history.reduce((a, h) => a + h.totalBytes, 0))}
                </div>
                <div className="text-xs text-slate-400">Encrypted Volume (Local)</div>
              </div>
              <div className="glass-card p-5">
                <div className="font-mono text-2xl font-bold text-emerald-400">{history.length}</div>
                <div className="text-xs text-slate-400">SHA-256 Verified Transfers</div>
              </div>
            </section>

            <HistorySection
              history={history}
              onClear={() => {
                setHistory([]);
                localStorage.removeItem(HISTORY_KEY);
              }}
            />

            <PrivacyPage lang={lang} />
          </motion.div>
        )}

        {/* 2. SEND FILES PAGE */}
        {route === '/send' && (
          <div className="mx-auto max-w-3xl space-y-5">
            <div className="glass-card p-6">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <h1 className="font-display text-2xl font-bold">Send Encrypted Files</h1>
                <div className="flex gap-2">
                  <button
                    onClick={() => fileInputRef.current?.click()}
                    className="rounded-xl bg-[#8B5CF6]/20 px-4 py-2 text-sm font-semibold text-[#A78BFA]"
                  >
                    + {t.selectFiles}
                  </button>
                  <button
                    onClick={() => folderInputRef.current?.click()}
                    className="rounded-xl bg-[#38BDF8]/20 px-4 py-2 text-sm font-semibold text-[#38BDF8]"
                  >
                    + {t.selectFolder}
                  </button>
                </div>
              </div>

              <div className="mt-4 space-y-2">
                {files.length === 0 ? (
                  <p className="rounded-2xl bg-white/5 p-6 text-center text-sm text-slate-400">
                    No files selected yet. Add files or an entire folder to start.
                  </p>
                ) : (
                  files.map((file, idx) => (
                    <div
                      key={`${file.name}-${idx}`}
                      className="flex items-center justify-between gap-3 rounded-2xl bg-white/5 px-4 py-3"
                    >
                      <div className="flex min-w-0 items-center gap-3">
                        <FileIcon className="h-5 w-5 shrink-0 text-[#38BDF8]" />
                        <div className="min-w-0">
                          <div className="truncate text-sm font-medium">{file.name}</div>
                          <div className="font-mono text-xs text-slate-400">{formatBytes(file.size)}</div>
                        </div>
                      </div>
                      <button
                        onClick={() => setFiles((prev) => prev.filter((_, i) => i !== idx))}
                        className="rounded-lg p-2 text-rose-400 hover:bg-rose-500/10"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  ))
                )}
              </div>

              {files.length > 0 && (
                <div className="mt-4 flex justify-between rounded-xl bg-white/5 px-4 py-2.5 text-sm">
                  <span>{files.length} file(s)</span>
                  <span className="font-mono font-semibold text-[#38BDF8]">{formatBytes(totalSize)}</span>
                </div>
              )}
            </div>

            {/* Security Controls */}
            <div className="glass-card space-y-4 p-6">
              <div className="flex items-center gap-2 font-display text-lg font-semibold">
                <Shield className="h-5 w-5 text-[#8B5CF6]" /> Session Security &amp; Controls
              </div>

              <label className="flex items-center justify-between text-sm">
                <span>Password Protection (PBKDF2-SHA256)</span>
                <input
                  type="checkbox"
                  checked={options.passwordEnabled}
                  onChange={(e) => setOptions({ ...options, passwordEnabled: e.target.checked })}
                />
              </label>
              {options.passwordEnabled && (
                <input
                  type="password"
                  placeholder="Enter transfer passphrase"
                  value={options.password}
                  onChange={(e) => setOptions({ ...options, password: e.target.value })}
                  className="w-full rounded-xl border border-white/15 bg-black/30 px-4 py-2.5 text-sm"
                />
              )}

              <label className="flex items-center justify-between text-sm">
                <span>Require Sender Approval Before Transfer</span>
                <input
                  type="checkbox"
                  checked={options.requireApproval}
                  onChange={(e) => setOptions({ ...options, requireApproval: e.target.checked })}
                />
              </label>

              <label className="flex items-center justify-between text-sm">
                <span>One-Time Download</span>
                <input
                  type="checkbox"
                  checked={options.oneTimeDownload}
                  onChange={(e) => setOptions({ ...options, oneTimeDownload: e.target.checked })}
                />
              </label>

              <div className="grid gap-3 sm:grid-cols-3">
                <div>
                  <label className="text-xs text-slate-400">Expiration (mins)</label>
                  <select
                    value={options.expiryMinutes}
                    onChange={(e) => setOptions({ ...options, expiryMinutes: Number(e.target.value) })}
                    className="mt-1 w-full rounded-xl border border-white/15 bg-black/30 px-3 py-2 text-sm"
                  >
                    <option value={15}>15 min</option>
                    <option value={60}>1 hour</option>
                    <option value={360}>6 hours</option>
                    <option value={1440}>24 hours</option>
                  </select>
                </div>
                <div>
                  <label className="text-xs text-slate-400">Max Receivers</label>
                  <input
                    type="number"
                    min={1}
                    max={10}
                    disabled={options.oneTimeDownload}
                    value={options.oneTimeDownload ? 1 : options.maxReceivers}
                    onChange={(e) => setOptions({ ...options, maxReceivers: Number(e.target.value) })}
                    className="mt-1 w-full rounded-xl border border-white/15 bg-black/30 px-3 py-2 text-sm"
                  />
                </div>
                <div>
                  <label className="text-xs text-slate-400">Chunk Size</label>
                  <select
                    value={options.chunkSizeKb}
                    onChange={(e) => setOptions({ ...options, chunkSizeKb: Number(e.target.value) })}
                    className="mt-1 w-full rounded-xl border border-white/15 bg-black/30 px-3 py-2 text-sm"
                  >
                    <option value={32}>32 KB</option>
                    <option value={64}>64 KB</option>
                    <option value={128}>128 KB</option>
                    <option value={256}>256 KB</option>
                  </select>
                </div>
              </div>

              <button disabled={!files.length} onClick={startHosting} className="btn-gradient w-full">
                <QrCode className="h-5 w-5" /> {t.startShare}
              </button>
            </div>
          </div>
        )}

        {/* 3. QR CODE SHARING PAGE */}
        {route === '/qr' && (
          <div className="mx-auto max-w-2xl space-y-5">
            {pendingApprovals.map((req) => (
              <div key={req.peerId} className="glass-card border-[#FB923C]/60 p-5">
                <div className="font-semibold text-[#FB923C]">
                  Incoming receiver request from {req.deviceName}
                </div>
                <div className="mt-3 flex gap-3">
                  <button
                    onClick={() => {
                      req.resolve(true);
                      setPendingApprovals((p) => p.filter((x) => x.peerId !== req.peerId));
                    }}
                    className="flex-1 rounded-xl bg-emerald-500 py-2.5 text-sm font-semibold text-white"
                  >
                    Approve Transfer
                  </button>
                  <button
                    onClick={() => {
                      req.resolve(false);
                      setPendingApprovals((p) => p.filter((x) => x.peerId !== req.peerId));
                    }}
                    className="flex-1 rounded-xl border border-rose-500/60 py-2.5 text-sm font-semibold text-rose-400"
                  >
                    Decline
                  </button>
                </div>
              </div>
            ))}

            {activeRoom ? (
              <div className="glass-card p-6 text-center">
                <div className="font-mono text-2xl font-bold text-[#8B5CF6]">{activeRoom.roomId}</div>
                <p className="mt-1 text-xs text-slate-400">
                  Keep this tab open while receivers download • {activeRoom.activePeers} active /{' '}
                  {activeRoom.completedDownloads} completed
                </p>

                <img
                  src={activeRoom.qrDataUrl}
                  alt="SharePizza Session QR"
                  className="mx-auto mt-5 h-60 w-60 rounded-2xl border-2 border-[#8B5CF6]/50 bg-white p-2"
                />

                <div className="mt-4 truncate rounded-xl bg-black/30 px-4 py-2.5 font-mono text-xs text-slate-300">
                  {activeRoom.shareUrl}
                </div>

                <div className="mt-4 grid gap-3 sm:grid-cols-3">
                  <button
                    onClick={async () => {
                      await navigator.clipboard.writeText(activeRoom.shareUrl);
                      setCopied(true);
                      setTimeout(() => setCopied(false), 2000);
                    }}
                    className="inline-flex items-center justify-center gap-2 rounded-xl bg-[#8B5CF6]/20 py-3 text-sm font-semibold text-[#A78BFA]"
                  >
                    {copied ? <Check className="h-4 w-4" /> : <Copy className="h-4 w-4" />}
                    {copied ? 'Copied!' : 'Copy Link'}
                  </button>
                  <button
                    onClick={() => {
                      if (navigator.share) {
                        void navigator.share({ title: 'SharePizza Transfer', url: activeRoom.shareUrl });
                      }
                    }}
                    className="inline-flex items-center justify-center gap-2 rounded-xl bg-[#38BDF8]/20 py-3 text-sm font-semibold text-[#38BDF8]"
                  >
                    <Share2 className="h-4 w-4" /> Share
                  </button>
                  <a
                    href={activeRoom.qrDataUrl}
                    download={`SharePizza-${activeRoom.roomId}.png`}
                    className="inline-flex items-center justify-center gap-2 rounded-xl border border-white/15 py-3 text-sm font-semibold hover:bg-white/5"
                  >
                    <Download className="h-4 w-4 text-[#FB923C]" /> Save QR
                  </a>
                </div>

                <button
                  onClick={() => {
                    senderRef.current?.stop();
                    setActiveRoom(null);
                    navigate('/');
                  }}
                  className="mt-5 inline-flex w-full items-center justify-center gap-2 rounded-xl border border-rose-500/50 py-3 text-sm font-semibold text-rose-400"
                >
                  <X className="h-4 w-4" /> End Sharing Session
                </button>
              </div>
            ) : (
              <NotFoundPage reason="No active sharing session in this tab." onHome={() => navigate('/send')} />
            )}
          </div>
        )}

        {/* 4. RECEIVE FILES PAGE */}
        {(route === '/receive' || route.startsWith('/s/')) && (
          <div className="mx-auto max-w-3xl space-y-5">
            <div className="glass-card p-6">
              <h1 className="font-display text-2xl font-bold">{t.receiveFiles}</h1>
              <div className="mt-4 flex flex-col gap-3 sm:flex-row">
                <input
                  value={receiveLinkInput}
                  onChange={(e) => setReceiveLinkInput(e.target.value)}
                  placeholder="Paste https://.../s/PZ-XXXX-XXXX#k=..."
                  className="flex-1 rounded-xl border border-white/15 bg-black/30 px-4 py-3 text-sm"
                />
                <button onClick={() => connectToLink(receiveLinkInput)} className="btn-gradient">
                  Inspect Link
                </button>
                <button
                  onClick={() => setScannerOpen(true)}
                  className="inline-flex items-center justify-center gap-2 rounded-2xl border border-white/15 px-4 py-3 text-sm font-semibold hover:bg-white/5"
                >
                  <ScanLine className="h-4 w-4 text-[#38BDF8]" /> QR
                </button>
              </div>
              {receiveError && (
                <div className="mt-3 rounded-xl bg-rose-500/15 p-3 text-sm text-rose-400">{receiveError}</div>
              )}
            </div>

            {inspected && (
              <div className="glass-card border-emerald-500/40 space-y-4 p-6">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <div className="text-xs text-slate-400">Sender Device</div>
                    <div className="font-display text-lg font-bold">{inspected.senderDevice}</div>
                  </div>
                  <span className="rounded-full bg-emerald-500/15 px-3 py-1 font-mono text-xs text-emerald-400">
                    {inspected.connectionType} • AES-256-GCM
                  </span>
                </div>

                <p className="text-xs text-[#FB923C]">{t.consentNote}</p>

                <div className="space-y-2">
                  {inspected.files.map((f, i) => (
                    <div key={i} className="flex items-center justify-between rounded-xl bg-white/5 px-4 py-3 text-sm">
                      <span className="truncate font-medium">{f.name}</span>
                      <span className="font-mono text-xs text-slate-400">{formatBytes(f.size)}</span>
                    </div>
                  ))}
                </div>

                {inspected.passwordRequired && (
                  <input
                    type="password"
                    placeholder="Enter session password"
                    value={receivePassword}
                    onChange={(e) => setReceivePassword(e.target.value)}
                    className="w-full rounded-xl border border-white/15 bg-black/30 px-4 py-2.5 text-sm"
                  />
                )}

                <div className="flex gap-3">
                  <button
                    onClick={async () => {
                      await receiverRef.current?.acceptTransfer(receivePassword);
                      navigate('/transfer');
                    }}
                    className="btn-gradient flex-1"
                  >
                    <Download className="h-4 w-4" /> {t.acceptTransfer}
                  </button>
                  <button
                    onClick={() => {
                      receiverRef.current?.declineTransfer();
                      setInspected(null);
                    }}
                    className="rounded-2xl border border-rose-500/50 px-6 py-3 font-semibold text-rose-400"
                  >
                    {t.decline}
                  </button>
                </div>
              </div>
            )}
          </div>
        )}

        {/* 5. ACTIVE TRANSFER */}
        {route === '/transfer' && (
          <ActiveTransferPage
            transfer={transfer}
            onPause={() => senderRef.current?.pause()}
            onResume={() => senderRef.current?.resume()}
            onCancel={() => {
              senderRef.current?.cancel();
              receiverRef.current?.close();
            }}
            onRetry={() => connectToLink(receiveLinkInput)}
            onNavigate={navigate}
          />
        )}

        {/* 6. TRANSFER COMPLETED */}
        {route === '/completed' && <TransferCompletedPage transfer={transfer} onNavigate={navigate} />}

        {/* 7. PRIVACY & SECURITY */}
        {route === '/privacy' && <PrivacyPage lang={lang} />}

        {/* 8. FAQ */}
        {route === '/faq' && <FaqPage />}

        {/* 9. ABOUT US */}
        {route === '/about' && <AboutPage />}

        {/* 10. 404 PAGE */}
        {![
          '/',
          '/send',
          '/qr',
          '/receive',
          '/transfer',
          '/completed',
          '/privacy',
          '/faq',
          '/about'
        ].includes(route) &&
          !route.startsWith('/s/') && (
            <NotFoundPage reason={notFoundReason} onHome={() => navigate('/')} />
          )}
      </main>

      <footer className="mt-16 border-t border-white/10 py-8 text-center text-xs text-slate-400">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-center gap-4 px-4">
          <span>SharePizza • End-to-End Encrypted P2P File Transfers</span>
          <button onClick={() => navigate('/privacy')} className="hover:text-white">
            Privacy &amp; Security
          </button>
          <button onClick={() => navigate('/faq')} className="hover:text-white">
            FAQ
          </button>
          <button onClick={() => navigate('/about')} className="hover:text-white">
            About Us
          </button>
        </div>
      </footer>

      {scannerOpen && (
        <QrScannerModal
          onDetected={(val) => {
            setScannerOpen(false);
            setReceiveLinkInput(val);
            navigate('/receive');
            connectToLink(val);
          }}
          onClose={() => setScannerOpen(false)}
        />
      )}
    </div>
  );
}
