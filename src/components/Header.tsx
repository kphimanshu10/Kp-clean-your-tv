import React, { useState, useEffect } from 'react';
import {
  Wifi,
  WifiOff,
  WifiLow,
  Network,
  Tv,
  Settings as SettingsIcon,
} from 'lucide-react';
import { formatTvClock, formatTvDate } from '../utils/launcherLogic';

export type TvNetworkIconState = 'wifi-connected' | 'wifi-weak' | 'ethernet-connected' | 'no-network';

interface HeaderProps {
  clockFormat: '12h' | '24h';
  showDate: boolean;
  dateFormat?: 'short' | 'full' | 'numeric';
  focusedZone: string;
  headerIndex: number;
  activeSourceLabel?: string;
  onSelectSource?: () => void;
  onSelectWifi: () => void;
  onSelectSettings: () => void;
}

export const Header: React.FC<HeaderProps> = ({
  clockFormat,
  showDate,
  dateFormat = 'short',
  focusedZone,
  headerIndex,
  activeSourceLabel = 'HDMI 1',
  onSelectSource,
  onSelectWifi,
  onSelectSettings,
}) => {
  const [currentTime, setCurrentTime] = useState<Date>(new Date());
  const [networkState, setNetworkState] = useState<TvNetworkIconState>('wifi-connected');
  const [networkLabel, setNetworkLabel] = useState<string>('Connected');

  // Poll browser & native Android bridge for real-time network connection state
  useEffect(() => {
    const syncNetworkState = () => {
      try {
        if (typeof window !== 'undefined' && window.AndroidTvBridge?.getWifiStatus) {
          const raw = window.AndroidTvBridge.getWifiStatus();
          const parsed = JSON.parse(raw) as {
            connected?: boolean;
            ssid?: string;
            rssiDbm?: number;
            transport?: string;
          };
          if (!parsed.connected) {
            setNetworkState('no-network');
            setNetworkLabel('No Network');
            return;
          }
          const ssidOrSummary = (parsed.ssid || '').toLowerCase();
          if (parsed.transport === 'ethernet' || ssidOrSummary.includes('ethernet') || ssidOrSummary.includes('lan')) {
            setNetworkState('ethernet-connected');
            setNetworkLabel('LAN Connected');
            return;
          }
          if (typeof parsed.rssiDbm === 'number' && parsed.rssiDbm < -72) {
            setNetworkState('wifi-weak');
            setNetworkLabel('Weak Signal');
            return;
          }
          setNetworkState('wifi-connected');
          setNetworkLabel(
            parsed.ssid && !parsed.ssid.toLowerCase().includes('connected')
              ? parsed.ssid
              : 'Connected'
          );
          return;
        }
      } catch {
        // fallback to navigator.onLine
      }

      if (typeof navigator !== 'undefined' && navigator.onLine === false) {
        setNetworkState('no-network');
        setNetworkLabel('No Network');
      } else {
        setNetworkState('wifi-connected');
        setNetworkLabel('Connected');
      }
    };

    syncNetworkState();
    const timer = setInterval(() => {
      setCurrentTime(new Date());
      syncNetworkState();
    }, 2000);

    window.addEventListener('online', syncNetworkState);
    window.addEventListener('offline', syncNetworkState);
    return () => {
      clearInterval(timer);
      window.removeEventListener('online', syncNetworkState);
      window.removeEventListener('offline', syncNetworkState);
    };
  }, []);

  const { timeStr, periodStr } = formatTvClock(currentTime, clockFormat);
  const dateStr =
    dateFormat === 'full'
      ? currentTime.toLocaleDateString('en-US', {
          weekday: 'long',
          month: 'short',
          day: 'numeric',
          year: 'numeric',
        })
      : dateFormat === 'numeric'
      ? currentTime.toLocaleDateString('en-GB')
      : formatTvDate(currentTime);

  const isWifiFocused = focusedZone === 'header' && headerIndex === 0;
  const isSettingsFocused = focusedZone === 'header' && headerIndex === 1;
  const isConnected = networkState !== 'no-network';

  const renderNetworkIcon = () => {
    switch (networkState) {
      case 'no-network':
        return (
          <WifiOff className="w-8 h-8 text-rose-400 stroke-[2.6] drop-shadow-[0_2px_6px_rgba(0,0,0,0.5)]" />
        );
      case 'wifi-weak':
        return (
          <WifiLow className="w-8 h-8 text-amber-300 stroke-[2.6] drop-shadow-[0_2px_6px_rgba(0,0,0,0.5)]" />
        );
      case 'ethernet-connected':
        return (
          <Network className="w-8 h-8 text-cyan-300 stroke-[2.5] drop-shadow-[0_2px_6px_rgba(0,0,0,0.5)]" />
        );
      case 'wifi-connected':
      default:
        return (
          <Wifi className="w-8 h-8 text-white stroke-[2.6] drop-shadow-[0_2px_6px_rgba(0,0,0,0.4)]" />
        );
    }
  };

  return (
    <div className="relative w-full flex-1 select-none z-20">
      {/* Top-Right Direct Device Controls: Wi-Fi / Network | Direct Device Settings */}
      <div className="absolute top-6 right-9 flex items-center space-x-4">
        <button
          type="button"
          onClick={onSelectWifi}
          aria-label={`Device Network Settings (${networkLabel})`}
          title="Open Direct Device Network / Wi-Fi Settings"
          className={`px-3.5 py-2 rounded-2xl transition-all duration-200 cursor-pointer flex items-center space-x-2.5 ${
            isWifiFocused
              ? 'bg-black/65 ring-3 ring-amber-400 shadow-[0_0_24px_rgba(250,204,21,0.9)] scale-105'
              : 'bg-black/30 hover:bg-black/50 border border-white/25 hover:scale-105'
          }`}
        >
          <div className="relative flex items-center justify-center">
            {renderNetworkIcon()}
            <span
              className={`absolute -top-0.5 -right-1 w-2.5 h-2.5 rounded-full border border-slate-950 ${
                networkState === 'no-network'
                  ? 'bg-rose-500'
                  : networkState === 'wifi-weak'
                  ? 'bg-amber-400'
                  : 'bg-emerald-400'
              }`}
            />
          </div>
          <div className="flex flex-col items-start leading-tight">
            <span
              className={`text-xs font-extrabold tracking-wide ${
                isConnected ? 'text-white' : 'text-rose-300'
              }`}
            >
              {networkLabel}
            </span>
            <span className="text-[10px] font-semibold text-white/75">
              {isConnected ? 'Network Settings' : 'Tap to Connect'}
            </span>
          </div>
        </button>

        <div className="h-9 w-[2px] bg-white/85 rounded-full shadow-[0_1px_4px_rgba(0,0,0,0.25)]" />

        <button
          type="button"
          onClick={onSelectSettings}
          aria-label="Open Direct Device Settings"
          title="Open Direct Device Settings"
          className={`p-2.5 rounded-2xl transition-all duration-200 cursor-pointer flex items-center justify-center ${
            isSettingsFocused
              ? 'bg-black/65 ring-3 ring-amber-400 shadow-[0_0_24px_rgba(250,204,21,0.9)] scale-110'
              : 'bg-black/30 hover:bg-black/50 border border-white/25 hover:scale-105'
          }`}
        >
          <SettingsIcon className="w-8 h-8 text-white stroke-[2.4] drop-shadow-[0_2px_6px_rgba(0,0,0,0.4)]" />
        </button>
      </div>

      {/* Left Hero Clock & Date — Water Glassy Appearance */}
      <div
        className="absolute left-[64px] top-[128px] inline-flex flex-col items-start px-7 pt-4 pb-5 rounded-[30px] overflow-hidden backdrop-blur-xl"
        style={{
          background:
            'linear-gradient(165deg, rgba(224, 242, 254, 0.34) 0%, rgba(56, 189, 248, 0.16) 44%, rgba(8, 47, 73, 0.24) 76%, rgba(125, 211, 252, 0.32) 100%)',
          border: '1.5px solid rgba(224, 242, 254, 0.62)',
          boxShadow:
            '0 18px 40px -10px rgba(3, 22, 46, 0.65), 0 4px 16px rgba(56, 189, 248, 0.25), inset 0 2px 3px rgba(255, 255, 255, 0.85), inset 0 -3px 10px rgba(56, 189, 248, 0.45), inset 0 0 22px rgba(186, 230, 253, 0.22)',
        }}
      >
        {/* Top Water-Droplet Meniscus Specular Reflection Sheen */}
        <div
          className="pointer-events-none absolute inset-x-2 top-1 h-[46%] rounded-t-[24px]"
          style={{
            background:
              'linear-gradient(180deg, rgba(255, 255, 255, 0.52) 0%, rgba(186, 230, 253, 0.16) 58%, rgba(186, 230, 253, 0) 100%)',
          }}
        />

        <div className="relative z-10 flex items-baseline">
          <span
            className="text-[104px] font-extrabold tracking-tight leading-none tabular-nums"
            style={{
              backgroundImage:
                'linear-gradient(180deg, #ffffff 0%, #e0f2fe 38%, #7dd3fc 68%, #f0f9ff 100%)',
              WebkitBackgroundClip: 'text',
              WebkitTextFillColor: 'transparent',
              WebkitTextStroke: '1.2px rgba(255, 255, 255, 0.68)',
              filter:
                'drop-shadow(0 2px 2px rgba(255, 255, 255, 0.45)) drop-shadow(0 6px 16px rgba(6, 38, 74, 0.78))',
            }}
          >
            {timeStr}
          </span>
          {periodStr && (
            <span
              className="text-[38px] font-extrabold leading-none ml-3 tracking-wide"
              style={{
                backgroundImage:
                  'linear-gradient(180deg, #ffffff 0%, #bae6fd 52%, #7dd3fc 100%)',
                WebkitBackgroundClip: 'text',
                WebkitTextFillColor: 'transparent',
                WebkitTextStroke: '0.8px rgba(255, 255, 255, 0.62)',
                filter:
                  'drop-shadow(0 1px 1px rgba(255, 255, 255, 0.4)) drop-shadow(0 4px 12px rgba(6, 38, 74, 0.78))',
              }}
            >
              {periodStr}
            </span>
          )}
        </div>

        {/* Refractive Water-Glass Horizontal Divider Line */}
        <div
          className="relative z-10 w-full h-[2px] mt-3.5 mb-3.5 rounded-full"
          style={{
            background:
              'linear-gradient(90deg, rgba(186, 230, 253, 0.32) 0%, rgba(255, 255, 255, 0.95) 45%, rgba(125, 211, 252, 0.88) 75%, rgba(186, 230, 253, 0.32) 100%)',
            boxShadow: '0 1px 6px rgba(56, 189, 248, 0.55)',
          }}
        />

        {/* Formatted Date in Crystal Water-Glass Tint */}
        {showDate && (
          <span
            className="relative z-10 text-[32px] font-bold tracking-tight leading-none text-[#eefaff]"
            style={{
              textShadow:
                '0 1px 2px rgba(255, 255, 255, 0.55), 0 4px 14px rgba(6, 38, 74, 0.85)',
            }}
          >
            {dateStr}
          </span>
        )}
      </div>
    </div>
  );
};
