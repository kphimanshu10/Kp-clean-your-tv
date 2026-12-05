import React, { memo, useEffect, useRef } from 'react';
import { DEFAULT_WALLPAPER_ASSET_URL } from '../data/wallpapers';

interface DynamicWallpaperProps {
  renderMode: string;
  customImageUrl?: string;
}

/**
 * Cleans baked-in mockup UI overlays (clock text on left sky, top-right icons on right sky,
 * and bottom dock area) from the reference wallpaper on an HTML5 canvas so that the live
 * clock, interactive top-right buttons, and interactive bottom dock render crisply without
 * double-text ghosting.
 */
function paintCleanWallpaperCanvas(canvas: HTMLCanvasElement, img: HTMLImageElement) {
  const w = img.naturalWidth || 1672;
  const h = img.naturalHeight || 941;
  canvas.width = w;
  canvas.height = h;

  const ctx = canvas.getContext('2d');
  if (!ctx) return;

  ctx.drawImage(img, 0, 0, w, h);

  try {
    const imgData = ctx.getImageData(0, 0, w, h);
    const data = imgData.data;

    const getPixel = (x: number, y: number): [number, number, number] => {
      const cx = Math.max(0, Math.min(w - 1, Math.round(x)));
      const cy = Math.max(0, Math.min(h - 1, Math.round(y)));
      const i = (cy * w + cx) * 4;
      return [data[i], data[i + 1], data[i + 2]];
    };

    const setPixel = (x: number, y: number, r: number, g: number, b: number) => {
      const i = (y * w + x) * 4;
      data[i] = r;
      data[i + 1] = g;
      data[i + 2] = b;
      data[i + 3] = 255;
    };

    // Helper: Bilinear perimeter sky interpolation for sky regions (Clock & Top-Right Icons)
    const cleanSkyRect = (x0Pct: number, x1Pct: number, y0Pct: number, y1Pct: number) => {
      const x0 = Math.floor(x0Pct * w);
      const x1 = Math.ceil(x1Pct * w);
      const y0 = Math.floor(y0Pct * h);
      const y1 = Math.ceil(y1Pct * h);

      const topEdge: [number, number, number][] = [];
      const bottomEdge: [number, number, number][] = [];
      for (let x = x0; x <= x1; x++) {
        topEdge[x - x0] = getPixel(x, y0);
        bottomEdge[x - x0] = getPixel(x, y1);
      }

      const leftEdge: [number, number, number][] = [];
      const rightEdge: [number, number, number][] = [];
      for (let y = y0; y <= y1; y++) {
        leftEdge[y - y0] = getPixel(x0, y);
        rightEdge[y - y0] = getPixel(x1, y);
      }

      const cTL = getPixel(x0, y0);
      const cTR = getPixel(x1, y0);
      const cBL = getPixel(x0, y1);
      const cBR = getPixel(x1, y1);

      const spanX = Math.max(1, x1 - x0);
      const spanY = Math.max(1, y1 - y0);

      for (let y = y0; y <= y1; y++) {
        const v = (y - y0) / spanY;
        const lCol = leftEdge[y - y0];
        const rCol = rightEdge[y - y0];

        for (let x = x0; x <= x1; x++) {
          const u = (x - x0) / spanX;
          const tCol = topEdge[x - x0];
          const bCol = bottomEdge[x - x0];

          // Coons patch bilinear blend of the 4 clean sky boundaries
          const r = Math.round(
            (1 - v) * tCol[0] +
              v * bCol[0] +
              (1 - u) * lCol[0] +
              u * rCol[0] -
              ((1 - u) * (1 - v) * cTL[0] +
                u * (1 - v) * cTR[0] +
                (1 - u) * v * cBL[0] +
                u * v * cBR[0])
          );
          const g = Math.round(
            (1 - v) * tCol[1] +
              v * bCol[1] +
              (1 - u) * lCol[1] +
              u * rCol[1] -
              ((1 - u) * (1 - v) * cTL[1] +
                u * (1 - v) * cTR[1] +
                (1 - u) * v * cBL[1] +
                u * v * cBR[1])
          );
          const b = Math.round(
            (1 - v) * tCol[2] +
              v * bCol[2] +
              (1 - u) * lCol[2] +
              u * rCol[2] -
              ((1 - u) * (1 - v) * cTL[2] +
                u * (1 - v) * cTR[2] +
                (1 - u) * v * cBL[2] +
                u * v * cBR[2])
          );

          setPixel(
            x,
            y,
            Math.max(0, Math.min(255, r)),
            Math.max(0, Math.min(255, g)),
            Math.max(0, Math.min(255, b))
          );
        }
      }
    };

    // 1. Clean baked-in clock & date text on left sky (x: 5.0%..42.4%, y: 19.6%..47.4%)
    cleanSkyRect(0.05, 0.424, 0.196, 0.474);

    // 2. Clean baked-in top-right Wi-Fi | Settings icons (x: 84.3%..98.3%, y: 3.1%..10.8%)
    cleanSkyRect(0.843, 0.983, 0.031, 0.108);

    // 3. Soften baked-in bottom dock and left Home golden glow spill so dynamic focus moves cleanly
    const dockX0 = Math.floor(0.018 * w);
    const dockX1 = Math.ceil(0.975 * w);
    const dockY0 = Math.floor(0.745 * h);
    const dockY1 = Math.ceil(0.978 * h);
    const dockSpanY = Math.max(1, dockY1 - dockY0);

    for (let x = dockX0; x <= dockX1; x++) {
      // Sample natural rock/foliage colors above and below the dock bar
      const topSample = getPixel(x, dockY0 - 2);
      const botSample = getPixel(x, Math.min(h - 1, dockY1 + 2));
      for (let y = dockY0; y <= dockY1; y++) {
        const v = (y - dockY0) / dockSpanY;
        const r = Math.round((1 - v) * topSample[0] + v * botSample[0]);
        const g = Math.round((1 - v) * topSample[1] + v * botSample[1]);
        const b = Math.round((1 - v) * topSample[2] + v * botSample[2]);
        setPixel(x, y, r, g, b);
      }
    }

    ctx.putImageData(imgData, 0, 0);
  } catch {
    // Fallback if canvas pixel manipulation is restricted
  }
}

export const DynamicWallpaper: React.FC<DynamicWallpaperProps> = memo(
  ({ renderMode, customImageUrl }) => {
    const canvasRef = useRef<HTMLCanvasElement | null>(null);

    useEffect(() => {
      if (renderMode !== 'default-mountain') return;
      const img = new Image();
      img.crossOrigin = 'anonymous';
      img.onload = () => {
        if (canvasRef.current) {
          paintCleanWallpaperCanvas(canvasRef.current, img);
        }
      };
      img.src = DEFAULT_WALLPAPER_ASSET_URL;
    }, [renderMode]);

    return (
      <div
        className="absolute inset-0 z-0 pointer-events-none overflow-hidden transition-opacity duration-700 select-none"
        style={{ transform: 'translateZ(0)' }}
      >
        {/* 1. Default Hanuman Mountain Sunrise Wallpaper (Matching Attached Image) */}
        {renderMode === 'default-mountain' && (
          <div className="relative w-full h-full bg-[#1b65c6]">
            <img
              src={DEFAULT_WALLPAPER_ASSET_URL}
              alt="Smart TV Wallpaper"
              referrerPolicy="no-referrer"
              className="absolute inset-0 w-full h-full object-cover"
              loading="eager"
            />
            <canvas
              ref={canvasRef}
              className="absolute inset-0 w-full h-full object-cover"
            />
          </div>
        )}

        {/* 2. Alpine Sunset Scene */}
        {renderMode === 'alpine-sunset' && (
          <div className="relative w-full h-full bg-[#030712]">
            <svg
              className="absolute inset-0 w-full h-full object-cover"
              viewBox="0 0 1920 1080"
              preserveAspectRatio="xMidYMid slice"
              xmlns="http://www.w3.org/2000/svg"
            >
              <defs>
                <linearGradient id="skyGrad" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="#050a1c" />
                  <stop offset="40%" stopColor="#0d1b40" />
                  <stop offset="65%" stopColor="#2e144a" />
                  <stop offset="80%" stopColor="#581c87" />
                  <stop offset="92%" stopColor="#7e22ce" />
                  <stop offset="100%" stopColor="#9333ea" />
                </linearGradient>
                <linearGradient id="lakeWater" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="#0b1329" />
                  <stop offset="35%" stopColor="#141c38" />
                  <stop offset="70%" stopColor="#070c1d" />
                  <stop offset="100%" stopColor="#02040a" />
                </linearGradient>
                <linearGradient id="mountainFar" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="#4c1d95" stopOpacity="0.75" />
                  <stop offset="100%" stopColor="#1e1b4b" stopOpacity="0.95" />
                </linearGradient>
                <linearGradient id="mountainMid" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="#1e293b" />
                  <stop offset="100%" stopColor="#0f172a" />
                </linearGradient>
              </defs>
              <rect width="1920" height="1080" fill="url(#skyGrad)" />
              <polygon
                points="-50,750 300,580 550,660 850,540 1150,620 1450,510 1750,630 2000,550 2000,820 -50,820"
                fill="url(#mountainFar)"
              />
              <polygon
                points="-50,820 200,680 480,760 780,640 1080,720 1380,630 1680,740 2000,660 2000,880 -50,880"
                fill="url(#mountainMid)"
              />
              <rect x="0" y="850" width="1920" height="230" fill="url(#lakeWater)" />
            </svg>
          </div>
        )}

        {/* 3. Aurora Borealis Fjord Night */}
        {renderMode === 'aurora-borealis' && (
          <div className="relative w-full h-full bg-[#021814]">
            <svg
              className="absolute inset-0 w-full h-full object-cover"
              viewBox="0 0 1920 1080"
              preserveAspectRatio="xMidYMid slice"
              xmlns="http://www.w3.org/2000/svg"
            >
              <defs>
                <linearGradient id="auroraSky" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="#021410" />
                  <stop offset="35%" stopColor="#042820" />
                  <stop offset="70%" stopColor="#064e3b" />
                  <stop offset="100%" stopColor="#022c22" />
                </linearGradient>
                <linearGradient id="auroraGreenWave" x1="0" y1="0" x2="1" y2="0">
                  <stop offset="0%" stopColor="#10b981" stopOpacity="0.2" />
                  <stop offset="30%" stopColor="#34d399" stopOpacity="0.75" />
                  <stop offset="70%" stopColor="#2dd4bf" stopOpacity="0.8" />
                  <stop offset="100%" stopColor="#06b6d4" stopOpacity="0.3" />
                </linearGradient>
              </defs>
              <rect width="1920" height="1080" fill="url(#auroraSky)" />
              <path
                d="M -100 200 C 400 50, 800 350, 1400 120 S 1900 250, 2100 100"
                stroke="url(#auroraGreenWave)"
                strokeWidth="90"
                fill="none"
                filter="blur(25px)"
              />
              <polygon
                points="-100,800 250,600 500,700 800,530 1100,670 1400,520 1700,650 2020,560 2020,1080 -100,1080"
                fill="#062e24"
              />
            </svg>
          </div>
        )}

        {/* 4. Cyber Synthwave Grid */}
        {renderMode === 'cyber-dusk' && (
          <div className="relative w-full h-full bg-[#0a051b]">
            <div className="absolute inset-0 bg-gradient-to-b from-[#050114] via-[#2e0854] to-[#581c87]" />
          </div>
        )}

        {/* 5. Galactic Deep Space Nebula */}
        {renderMode === 'deep-cosmos' && (
          <div className="relative w-full h-full bg-[#020617]">
            <div className="absolute inset-0 bg-radial-[at_50%_30%] from-indigo-900/60 via-slate-950 to-[#020617]" />
          </div>
        )}

        {/* 6. Golden Lake Dusk */}
        {renderMode === 'golden-lake' && (
          <div className="relative w-full h-full bg-[#1c0b02]">
            <div className="absolute inset-0 bg-gradient-to-b from-[#2a0e03] via-[#7c2d12] to-[#0c0401]" />
          </div>
        )}

        {/* 7. OLED Pure Minimalist Dark */}
        {renderMode === 'oled-pure' && (
          <div className="relative w-full h-full bg-[#030712]">
            <div className="absolute top-0 left-0 w-96 h-96 bg-blue-950/30 rounded-full blur-3xl" />
            <div className="absolute bottom-0 right-0 w-96 h-96 bg-purple-950/25 rounded-full blur-3xl" />
          </div>
        )}

        {/* 8. Custom Image (User uploaded file or remote URL) */}
        {renderMode === 'custom-image' && customImageUrl && (
          <div className="relative w-full h-full">
            <img
              src={customImageUrl}
              alt="Custom TV Wallpaper"
              referrerPolicy="no-referrer"
              className="w-full h-full object-cover"
              loading="eager"
            />
          </div>
        )}
      </div>
    );
  }
);

DynamicWallpaper.displayName = 'DynamicWallpaper';
