import React from 'react';
import { AppShortcut } from '../types/launcher';
import { Plus, Tv, Globe, Folder, PlayCircle, Music } from 'lucide-react';

interface BottomDockProps {
  dockApps: AppShortcut[];
  focusedIndex: number;
  isFocusedZone: boolean;
  onSelectHome: () => void;
  onLaunchApp: (app: AppShortcut) => void;
  onOpenMoreApps: () => void;
  onOpenAddApp: () => void;
}

const renderBuiltInFallbackIcon = (app: AppShortcut, size: 'dock' | 'drawer') => {
  const isDock = size === 'dock';

  switch (app.iconType) {
    case 'youtube':
      return (
        <div
          className={`${
            isDock ? 'w-[78px] h-[54px] rounded-[16px]' : 'w-12 h-12 rounded-2xl'
          } bg-[#FF0000] flex items-center justify-center shadow-[0_4px_14px_rgba(255,0,0,0.45)] shrink-0`}
        >
          <svg
            viewBox="0 0 24 24"
            className={`${isDock ? 'w-7 h-7' : 'w-5 h-5'} fill-white ml-0.5`}
          >
            <path d="M8 5v14l11-7z" />
          </svg>
        </div>
      );

    case 'netmirror':
    case 'netflix':
      return (
        <div
          className={`${
            isDock ? 'w-[92px] h-[62px] rounded-[16px]' : 'w-12 h-12 rounded-2xl'
          } bg-[#08080a] border border-white/10 flex items-center justify-center shadow-[0_6px_16px_rgba(0,0,0,0.75)] shrink-0`}
        >
          <svg
            viewBox="0 0 24 36"
            className={`${isDock ? 'w-7 h-10' : 'w-5 h-7'}`}
            fill="none"
            xmlns="http://www.w3.org/2000/svg"
          >
            <path d="M3 2H8.5V34H3V2Z" fill="#B1060F" />
            <path d="M15.5 2H21V34H15.5V2Z" fill="#B1060F" />
            <path d="M3 2H8.8L21 34H15.2L3 2Z" fill="#E50914" />
          </svg>
        </div>
      );

    case 'hotstar':
      return (
        <div
          className={`${
            isDock ? 'w-[88px] h-[66px] rounded-[16px]' : 'w-12 h-12 rounded-2xl'
          } bg-gradient-to-b from-[#071342] via-[#0b1b5e] to-[#050d33] border border-blue-400/25 flex flex-col items-center justify-center px-1.5 shadow-[0_6px_16px_rgba(4,10,38,0.8)] shrink-0 relative overflow-hidden`}
        >
          {/* Shooting star arc */}
          <svg
            viewBox="0 0 100 32"
            className={`${isDock ? 'w-16 h-5' : 'w-10 h-3.5'} -mb-0.5`}
            fill="none"
          >
            <path
              d="M18 26 Q 52 2 84 22"
              stroke="url(#hotstarArc)"
              strokeWidth="3.5"
              strokeLinecap="round"
            />
            <defs>
              <linearGradient id="hotstarArc" x1="0" y1="0" x2="1" y2="0">
                <stop offset="0%" stopColor="#38bdf8" stopOpacity="0.2" />
                <stop offset="60%" stopColor="#60a5fa" stopOpacity="0.9" />
                <stop offset="100%" stopColor="#facc15" />
              </linearGradient>
            </defs>
          </svg>
          <span
            className={`${
              isDock ? 'text-[12px]' : 'text-[8px]'
            } font-extrabold text-white tracking-tight leading-none`}
          >
            Disney+
          </span>
          <span
            className={`${
              isDock ? 'text-[13px]' : 'text-[9px]'
            } font-black text-white tracking-tight leading-none mt-0.5`}
          >
            hotstar
          </span>
        </div>
      );

    case 'prime':
      return (
        <div
          className={`${
            isDock ? 'w-[82px] h-[66px] rounded-[16px]' : 'w-12 h-12 rounded-2xl'
          } bg-[#00A8E1] flex flex-col items-center justify-center px-1.5 shadow-[0_4px_14px_rgba(0,168,225,0.5)] shrink-0`}
        >
          <span
            className={`${
              isDock ? 'text-[14px]' : 'text-[9px]'
            } font-black text-white leading-none tracking-tight`}
          >
            prime
          </span>
          <span
            className={`${
              isDock ? 'text-[14px]' : 'text-[9px]'
            } font-black text-white leading-none tracking-tight mt-0.5`}
          >
            video
          </span>
          <svg
            viewBox="0 0 64 16"
            className={`${isDock ? 'w-12 h-3' : 'w-8 h-2'} mt-0.5`}
            fill="none"
          >
            <path
              d="M6 3 Q 32 15 56 4"
              stroke="#ffffff"
              strokeWidth="3.2"
              strokeLinecap="round"
            />
            <path
              d="M51 2 L58 4 L54 10"
              stroke="#ffffff"
              strokeWidth="3"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          </svg>
        </div>
      );

    case 'airtel':
      return (
        <div
          className={`${
            isDock ? 'w-[76px] h-[62px] rounded-[16px]' : 'w-12 h-12 rounded-2xl'
          } bg-[#E11D48] flex items-center justify-center shadow-[0_4px_12px_rgba(225,29,72,0.55)] shrink-0`}
        >
          <span className="text-lg font-black text-white">airtel</span>
        </div>
      );

    case 'spotify':
      return (
        <div
          className={`${
            isDock ? 'w-[76px] h-[62px] rounded-[16px]' : 'w-12 h-12 rounded-2xl'
          } bg-[#1DB954] flex items-center justify-center shadow-md shrink-0`}
        >
          <Music className="w-6 h-6 text-black stroke-[2.5]" />
        </div>
      );

    case 'vlc':
    case 'mxplayer':
      return (
        <div
          className={`${
            isDock ? 'w-[76px] h-[62px] rounded-[16px]' : 'w-12 h-12 rounded-2xl'
          } flex items-center justify-center shadow-md shrink-0`}
          style={{ backgroundColor: app.accentColor || '#f97316' }}
        >
          <PlayCircle className="w-6 h-6 text-white stroke-[2.2]" />
        </div>
      );

    case 'browser':
      return (
        <div
          className={`${
            isDock ? 'w-[76px] h-[62px] rounded-[16px]' : 'w-12 h-12 rounded-2xl'
          } bg-indigo-600 flex items-center justify-center shadow-md shrink-0`}
        >
          <Globe className="w-6 h-6 text-white" />
        </div>
      );

    case 'files':
      return (
        <div
          className={`${
            isDock ? 'w-[76px] h-[62px] rounded-[16px]' : 'w-12 h-12 rounded-2xl'
          } bg-emerald-600 flex items-center justify-center shadow-md shrink-0`}
        >
          <Folder className="w-6 h-6 text-white" />
        </div>
      );

    default: {
      const initial = (app.name || 'A').trim().charAt(0).toUpperCase();
      return (
        <div
          className={`${
            isDock ? 'w-[76px] h-[62px] rounded-[16px]' : 'w-12 h-12 rounded-2xl'
          } flex items-center justify-center text-white font-black shadow-md shrink-0 border border-white/30`}
          style={{ backgroundColor: app.accentColor || '#0284c7' }}
        >
          {initial ? (
            <span className="text-xl font-black text-white drop-shadow">{initial}</span>
          ) : (
            <Tv className="w-6 h-6 text-white" />
          )}
        </div>
      );
    }
  }
};

const AppIconView: React.FC<{ app: AppShortcut; size: 'dock' | 'drawer' }> = ({ app, size }) => {
  const iconBoxClass =
    size === 'dock' ? 'w-[78px] h-[62px] rounded-[16px]' : 'w-12 h-12 rounded-2xl';
  const isNativeWebView =
    typeof window !== 'undefined' && Boolean(window.AndroidTvBridge?.isNativeAndroid?.());
  const nativeStreamUrl =
    isNativeWebView && app.packageName
      ? `https://kptv.local/app-icon/${encodeURIComponent(app.packageName)}.png`
      : '';

  const primarySrc = app.customIcon || nativeStreamUrl;
  const [activeSrc, setActiveSrc] = React.useState<string>(primarySrc || '');
  const [imgFailed, setImgFailed] = React.useState<boolean>(!primarySrc);

  React.useEffect(() => {
    const nextSrc = app.customIcon || nativeStreamUrl;
    setActiveSrc(nextSrc || '');
    setImgFailed(!nextSrc);
  }, [app.customIcon, nativeStreamUrl]);

  if (!imgFailed && activeSrc) {
    return (
      <img
        src={activeSrc}
        alt={app.name}
        referrerPolicy="no-referrer"
        onError={() => {
          if (nativeStreamUrl && activeSrc !== nativeStreamUrl) {
            setActiveSrc(nativeStreamUrl);
          } else {
            setImgFailed(true);
          }
        }}
        className={`${iconBoxClass} object-contain bg-slate-900/95 p-1 shadow-md shrink-0 border border-white/25`}
      />
    );
  }

  return renderBuiltInFallbackIcon(app, size);
};

export const renderDefaultAppIcon = (app: AppShortcut, size: 'dock' | 'drawer' = 'dock') => {
  return <AppIconView app={app} size={size} />;
};

const GOLDEN_FOCUS_STYLE: React.CSSProperties = {
  background: 'linear-gradient(180deg, rgba(42, 32, 12, 0.92) 0%, rgba(15, 11, 4, 0.96) 100%)',
  border: '2.5px solid #facc15',
  boxShadow:
    '0 0 28px rgba(250, 204, 21, 0.95), 0 0 12px rgba(245, 158, 11, 0.8), inset 0 0 14px rgba(250, 204, 21, 0.25)',
};

export const BottomDock: React.FC<BottomDockProps> = ({
  dockApps,
  focusedIndex,
  isFocusedZone,
  onSelectHome,
  onLaunchApp,
  onOpenMoreApps,
  onOpenAddApp,
}) => {
  // Index 0 = Home
  // Index 1..dockApps.length = dockApps
  // Index dockApps.length + 1 = More
  // Index dockApps.length + 2 = Add App
  const isHomeFocused = !isFocusedZone || focusedIndex === 0;
  const moreIndex = dockApps.length + 1;
  const addAppIndex = dockApps.length + 2;
  const isMoreFocused = isFocusedZone && focusedIndex === moreIndex;
  const isAddAppFocused = isFocusedZone && focusedIndex === addAppIndex;

  return (
    <div className="w-full px-10 pb-[34px] z-20 select-none">
      <div
        className="w-full h-[124px] rounded-[26px] px-4 flex items-center justify-between"
        style={{
          background:
            'linear-gradient(180deg, rgba(58, 76, 102, 0.62) 0%, rgba(22, 32, 48, 0.78) 100%)',
          backdropFilter: 'blur(22px)',
          border: '1.5px solid rgba(255, 255, 255, 0.42)',
          boxShadow:
            '0 14px 36px rgba(0, 0, 0, 0.55), inset 0 1px 1px rgba(255, 255, 255, 0.45)',
        }}
      >
        {/* Left Section: Home + Pinned Streaming Apps */}
        <div className="flex-1 flex items-center justify-around pr-4">
          {/* 0: Home Button (Golden Glowing Card when active/focused) */}
          <button
            type="button"
            onClick={onSelectHome}
            aria-label="Home"
            className={`w-[138px] h-[108px] rounded-[20px] flex flex-col items-center justify-center transition-all duration-200 cursor-pointer shrink-0 ${
              isHomeFocused ? 'scale-[1.03] z-10' : 'hover:bg-white/10'
            }`}
            style={isHomeFocused ? GOLDEN_FOCUS_STYLE : undefined}
          >
            {/* Solid White House Icon */}
            <svg
              viewBox="0 0 24 24"
              className="w-11 h-11 fill-white drop-shadow-[0_2px_6px_rgba(0,0,0,0.5)]"
            >
              <path d="M12 3.2L2.5 11.2h2.7v8.6h5.1v-5.5h3.4v5.5h5.1v-8.6h2.7L12 3.2z" />
            </svg>
            <span
              className={`text-[18px] font-bold tracking-tight mt-1 leading-none ${
                isHomeFocused ? 'text-[#facc15]' : 'text-white'
              }`}
            >
              Home
            </span>
          </button>

          {/* Pinned Apps (YouTube, Net Mirror TV, Hotstar, Prime Video) */}
          {dockApps.map((app, idx) => {
            const itemIndex = idx + 1;
            const isAppFocused = isFocusedZone && focusedIndex === itemIndex;

            return (
              <button
                key={app.id}
                type="button"
                onClick={() => onLaunchApp(app)}
                aria-label={`Launch ${app.name}`}
                className={`min-w-[126px] h-[108px] px-3 rounded-[20px] flex flex-col items-center justify-center transition-all duration-200 cursor-pointer shrink-0 ${
                  isAppFocused ? 'scale-[1.04] z-10' : 'hover:scale-105'
                }`}
                style={isAppFocused ? GOLDEN_FOCUS_STYLE : undefined}
              >
                {renderDefaultAppIcon(app, 'dock')}
                <span
                  className={`text-[16px] font-bold tracking-tight mt-2 leading-none whitespace-nowrap ${
                    isAppFocused ? 'text-[#facc15]' : 'text-white'
                  }`}
                  style={{ textShadow: '0 2px 6px rgba(0,0,0,0.75)' }}
                >
                  {app.name}
                </span>
              </button>
            );
          })}
        </div>

        {/* Vertical White Divider 1 */}
        <div className="w-[2px] h-[82px] bg-white/80 rounded-full shrink-0" />

        {/* Middle Section: More Button */}
        <div className="px-6 flex items-center justify-center">
          <button
            type="button"
            onClick={onOpenMoreApps}
            aria-label="More Apps"
            className={`w-[120px] h-[108px] rounded-[20px] flex flex-col items-center justify-center transition-all duration-200 cursor-pointer shrink-0 ${
              isMoreFocused ? 'scale-[1.04] z-10' : 'hover:scale-105'
            }`}
            style={isMoreFocused ? GOLDEN_FOCUS_STYLE : undefined}
          >
            <div className="w-[74px] h-[64px] rounded-[18px] bg-[#556982]/85 border border-white/25 shadow-[0_4px_12px_rgba(0,0,0,0.45)] flex items-center justify-center">
              <div className="grid grid-cols-2 gap-2">
                <div className="w-3.5 h-3.5 rounded-[4px] bg-white shadow-sm" />
                <div className="w-3.5 h-3.5 rounded-[4px] bg-white shadow-sm" />
                <div className="w-3.5 h-3.5 rounded-[4px] bg-white shadow-sm" />
                <div className="w-3.5 h-3.5 rounded-[4px] bg-white shadow-sm" />
              </div>
            </div>
            <span
              className={`text-[16px] font-bold tracking-tight mt-2 leading-none ${
                isMoreFocused ? 'text-[#facc15]' : 'text-white'
              }`}
              style={{ textShadow: '0 2px 6px rgba(0,0,0,0.75)' }}
            >
              More
            </span>
          </button>
        </div>

        {/* Vertical White Divider 2 */}
        <div className="w-[2px] h-[82px] bg-white/80 rounded-full shrink-0" />

        {/* Right Section: Add App Button */}
        <div className="pl-6 pr-2 flex items-center justify-center">
          <button
            type="button"
            onClick={onOpenAddApp}
            aria-label="Add App"
            className={`w-[124px] h-[108px] rounded-[20px] flex flex-col items-center justify-center transition-all duration-200 cursor-pointer shrink-0 ${
              isAddAppFocused ? 'scale-[1.04] z-10' : 'hover:scale-105'
            }`}
            style={isAddAppFocused ? GOLDEN_FOCUS_STYLE : undefined}
          >
            <div className="w-[82px] h-[64px] rounded-[18px] bg-slate-900/60 border border-white/45 shadow-[inset_0_1px_2px_rgba(255,255,255,0.3),0_4px_12px_rgba(0,0,0,0.5)] flex items-center justify-center">
              <Plus className="w-8 h-8 text-white stroke-[3]" />
            </div>
            <span
              className={`text-[16px] font-bold tracking-tight mt-2 leading-none whitespace-nowrap ${
                isAddAppFocused ? 'text-[#facc15]' : 'text-white'
              }`}
              style={{ textShadow: '0 2px 6px rgba(0,0,0,0.75)' }}
            >
              Add App
            </span>
          </button>
        </div>
      </div>
    </div>
  );
};
