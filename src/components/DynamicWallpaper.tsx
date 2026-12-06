import React, { memo } from 'react';
import { DEFAULT_WALLPAPER_ASSET_URL } from '../data/wallpapers';

interface DynamicWallpaperProps {
  renderMode: string;
  customImageUrl?: string;
}

export const DynamicWallpaper: React.FC<DynamicWallpaperProps> = memo(
  ({ renderMode, customImageUrl }) => {
    return (
      <div
        className="absolute inset-0 z-0 pointer-events-none overflow-hidden transition-opacity duration-700 select-none"
        style={{ transform: 'translateZ(0)' }}
      >
        {/* 1. Default Hanuman Wallpaper (Matching Attached Image) */}
        {renderMode === 'default-mountain' && (
          <div className="relative w-full h-full bg-[#120b07]">
            <img
              src={DEFAULT_WALLPAPER_ASSET_URL}
              alt="Smart TV Wallpaper"
              referrerPolicy="no-referrer"
              className="absolute inset-0 w-full h-full object-cover"
              loading="eager"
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
