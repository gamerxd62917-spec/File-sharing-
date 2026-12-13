export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  const kb = bytes / 1024;
  if (kb < 1024) return `${kb.toFixed(1)} KB`;
  const mb = kb / 1024;
  if (mb < 1024) return `${mb.toFixed(2)} MB`;
  return `${(mb / 1024).toFixed(2)} GB`;
}

export function formatSpeed(bps: number): string {
  if (bps <= 0) return '0 KB/s';
  return `${formatBytes(bps)}/s`;
}

export function formatEta(seconds: number): string {
  if (seconds <= 0) return '< 1s';
  const m = Math.floor(seconds / 60);
  const s = seconds % 60;
  return m > 0 ? `${m}m ${s}s` : `${s}s`;
}

export function sanitizeFilename(name: string): string {
  const leaf = name.split('/').pop()?.split('\\').pop() || 'shared_file';
  return leaf.replace(/\.\./g, '_').replace(/[<>:"/\\|?*\x00-\x1F]/g, '_').slice(0, 140) || 'shared_file';
}
