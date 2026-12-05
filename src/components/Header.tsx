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

  const isSourceFocused = focusedZone === 'header' && headerIndex === 0;
  const isWifiFocused = focusedZone === 'header' && headerIndex === 1;
  const isSettingsFocused = focusedZone === 'header' && headerIndex === 2;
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
      {/* Top-Right Direct Device Controls: Source | Wi-Fi / Network | Direct Device Settings */}
      <div className="absolute top-6 right-9 flex items-center space-x-4">
        {onSelectSource && (
          <>
            <button
              type="button"
              onClick={onSelectSource}
              aria-label={`Select TV Input Source (${activeSourceLabel})`}
              title="Select TV Input Source"
              className={`px-3.5 py-2 rounded-2xl transition-all duration-200 cursor-pointer flex items-center space-x-2.5 ${
                isSourceFocused
                  ? 'bg-black/65 ring-3 ring-amber-400 shadow-[0_0_24px_rgba(250,204,21,0.9)] scale-105'
                  : 'bg-black/30 hover:bg-black/50 border border-white/25 hover:scale-105'
              }`}
            >
              <Tv className="w-7 h-7 text-purple-300 stroke-[2.5] drop-shadow-[0_2px_6px_rgba(0,0,0,0.4)]" />
              <div className="flex flex-col items-start leading-tight">
                <span className="text-xs font-extrabold tracking-wide text-white">Source</span>
                <span className="text-[10px] font-semibold text-purple-200">
                  {activeSourceLabel}
                </span>
              </div>
            </button>

            <div className="h-9 w-[2px] bg-white/85 rounded-full shadow-[0_1px_4px_rgba(0,0,0,0.25)]" />
          </>
        )}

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

      {/* Left Hero Clock & Date (Matching Reference Image Layout) */}
      <div className="absolute left-[72px] top-[142px] inline-flex flex-col items-start">
        <div className="flex items-baseline">
          <span
            className="text-[108px] font-bold tracking-tight text-white leading-none tabular-nums"
            style={{
              textShadow: '0 4px 18px rgba(13, 62, 138, 0.45)',
            }}
          >
            {timeStr}
          </span>
          {periodStr && (
            <span
              className="text-[40px] font-bold text-white leading-none ml-3 tracking-wide"
              style={{
                textShadow: '0 3px 12px rgba(13, 62, 138, 0.45)',
              }}
            >
              {periodStr}
            </span>
          )}
        </div>

        {/* Crisp Horizontal Divider Line */}
        <div className="w-full h-[1.5px] bg-white/75 mt-3.5 mb-3.5 rounded-full shadow-[0_1px_4px_rgba(13,62,138,0.3)]" />

        {/* Formatted Date */}
        {showDate && (
          <span
            className="text-[34px] font-semibold text-white tracking-tight leading-none"
            style={{
              textShadow: '0 2px 12px rgba(13, 62, 138, 0.45)',
            }}
          >
            {dateStr}
          </span>
        )}
      </div>
    </div>
  );
};
