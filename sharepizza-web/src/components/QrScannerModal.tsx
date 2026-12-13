import React, { useEffect, useRef, useState } from 'react';
import jsQR from 'jsqr';
import { Camera, ImageUp, X } from 'lucide-react';

interface QrScannerModalProps {
  onDetected: (value: string) => void;
  onClose: () => void;
}

export const QrScannerModal: React.FC<QrScannerModalProps> = ({ onDetected, onClose }) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [cameraError, setCameraError] = useState<string | null>(null);

  useEffect(() => {
    let stream: MediaStream | null = null;
    let animId = 0;
    let active = true;

    async function startCamera() {
      try {
        stream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: 'environment' }
        });
        if (!active || !videoRef.current) return;
        videoRef.current.srcObject = stream;
        await videoRef.current.play();

        const tick = () => {
          if (!active || !videoRef.current || !canvasRef.current) return;
          const v = videoRef.current;
          if (v.readyState === v.HAVE_ENOUGH_DATA) {
            const c = canvasRef.current;
            c.width = v.videoWidth;
            c.height = v.videoHeight;
            const ctx = c.getContext('2d');
            if (ctx) {
              ctx.drawImage(v, 0, 0, c.width, c.height);
              const img = ctx.getImageData(0, 0, c.width, c.height);
              const code = jsQR(img.data, img.width, img.height);
              if (code?.data) {
                onDetected(code.data);
                return;
              }
            }
          }
          animId = requestAnimationFrame(tick);
        };
        animId = requestAnimationFrame(tick);
      } catch {
        setCameraError('Camera access denied or unavailable. You can upload a QR image below.');
      }
    }

    void startCamera();
    return () => {
      active = false;
      cancelAnimationFrame(animId);
      stream?.getTracks().forEach((t) => t.stop());
    };
  }, [onDetected]);

  const handleImageFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const bmp = await createImageBitmap(file);
    const canvas = document.createElement('canvas');
    canvas.width = bmp.width;
    canvas.height = bmp.height;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.drawImage(bmp, 0, 0);
    const img = ctx.getImageData(0, 0, canvas.width, canvas.height);
    const code = jsQR(img.data, img.width, img.height);
    if (code?.data) {
      onDetected(code.data);
    } else {
      setCameraError('No valid SharePizza QR code detected in that image.');
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-md">
      <div className="glass-card relative w-full max-w-md p-6">
        <button
          onClick={onClose}
          className="absolute right-4 top-4 rounded-full p-2 text-slate-400 hover:bg-white/10 hover:text-white"
          aria-label="Close scanner"
        >
          <X className="h-5 w-5" />
        </button>

        <div className="mb-4 flex items-center gap-2 font-display text-lg font-bold">
          <Camera className="h-5 w-5 text-[#38BDF8]" />
          Scan SharePizza QR Code
        </div>

        <div className="relative overflow-hidden rounded-2xl border border-[#38BDF8]/40 bg-black">
          <video ref={videoRef} playsInline muted className="aspect-square w-full object-cover" />
          <canvas ref={canvasRef} className="hidden" />
          <div className="pointer-events-none absolute inset-8 rounded-2xl border-2 border-[#38BDF8]/80" />
        </div>

        {cameraError && (
          <p className="mt-3 rounded-xl bg-rose-500/15 px-3 py-2 text-xs text-rose-400">{cameraError}</p>
        )}

        <label className="mt-4 flex cursor-pointer items-center justify-center gap-2 rounded-xl border border-white/15 px-4 py-3 text-sm font-medium hover:bg-white/5">
          <ImageUp className="h-4 w-4 text-[#FB923C]" />
          Decode QR from Image File
          <input type="file" accept="image/*" onChange={handleImageFile} className="hidden" />
        </label>
      </div>
    </div>
  );
};
