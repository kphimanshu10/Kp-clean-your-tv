import React, { useState, useEffect } from 'react';
import { Wifi, Settings as SettingsIcon } from 'lucide-react';
import { formatTvClock, formatTvDate } from '../utils/launcherLogic';

interface HeaderProps {
  clockFormat: '12h' | '24h';
  showDate: boolean;
  dateFormat?: 'short' | 'full' | 'numeric';
  focusedZone: string;
  headerIndex: number;
  onSelectWifi: () => void;
  onSelectSettings: () => void;
}

export const Header: React.FC<HeaderProps> = ({
  clockFormat,
  showDate,
  dateFormat = 'short',
  focusedZone,
  headerIndex,
  onSelectWifi,
  onSelectSettings,
}) => {
  const [currentTime, setCurrentTime] = useState<Date>(new Date());

  useEffect(() => {
    const timer = setInterval(() => {
      setCurrentTime(new Date());
    }, 1000);
    return () => clearInterval(timer);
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

  return (
    <div className="relative w-full flex-1 select-none z-20">
      {/* Top-Right Minimal Controls: Wi-Fi | Settings */}
      <div className="absolute top-6 right-9 flex items-center space-x-4">
        <button
          type="button"
          onClick={onSelectWifi}
          aria-label="Wi-Fi Connection"
          className={`p-2 rounded-2xl transition-all duration-200 cursor-pointer flex items-center justify-center ${
            isWifiFocused
              ? 'bg-black/45 ring-3 ring-amber-400 shadow-[0_0_24px_rgba(250,204,21,0.9)] scale-110'
              : 'hover:bg-white/15 hover:scale-105'
          }`}
        >
          <Wifi className="w-9 h-9 text-white stroke-[2.6] drop-shadow-[0_2px_6px_rgba(0,0,0,0.3)]" />
        </button>

        <div className="h-9 w-[2px] bg-white/85 rounded-full shadow-[0_1px_4px_rgba(0,0,0,0.25)]" />

        <button
          type="button"
          onClick={onSelectSettings}
          aria-label="Settings"
          className={`p-2 rounded-2xl transition-all duration-200 cursor-pointer flex items-center justify-center ${
            isSettingsFocused
              ? 'bg-black/45 ring-3 ring-amber-400 shadow-[0_0_24px_rgba(250,204,21,0.9)] scale-110'
              : 'hover:bg-white/15 hover:scale-105'
          }`}
        >
          <SettingsIcon className="w-9 h-9 text-white stroke-[2.4] drop-shadow-[0_2px_6px_rgba(0,0,0,0.3)]" />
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
