import React, { useState } from 'react';
import { X, Tv, CheckCircle2, ExternalLink } from 'lucide-react';

export type TvSourcePortId = 'hdmi1' | 'hdmi2' | 'hdmi3' | 'av' | 'atv' | 'dtv' | 'source_menu';

interface SetopboxModalProps {
  onClose: () => void;
  defaultPort: TvSourcePortId;
  onSaveDefaultPort: (port: TvSourcePortId) => void;
}

export const SetopboxModal: React.FC<SetopboxModalProps> = ({
  onClose,
  defaultPort,
  onSaveDefaultPort,
}) => {
  const [activePort, setActivePort] = useState<TvSourcePortId>(defaultPort);
  const [statusText, setStatusText] = useState<string | null>(null);

  const ports: Array<{
    id: TvSourcePortId;
    title: string;
    subtitle: string;
  }> = [
    { id: 'hdmi1', title: 'HDMI 1', subtitle: 'Set-Top Box / DTH / HDMI 1' },
    { id: 'hdmi2', title: 'HDMI 2', subtitle: 'HDMI 2 / ARC' },
    { id: 'hdmi3', title: 'HDMI 3', subtitle: 'HDMI 3 Port' },
    { id: 'av', title: 'AV / RCA Input', subtitle: 'Composite Video Input' },
    { id: 'atv', title: 'ATV / Cable TV', subtitle: 'Analog TV Tuner' },
    { id: 'dtv', title: 'DTV / Antenna', subtitle: 'Digital Terrestrial TV' },
    { id: 'source_menu', title: 'System TV Source Menu', subtitle: 'Open Native TV Input / Source Selector' },
  ];

  const triggerPortSwitch = (port: TvSourcePortId) => {
    setActivePort(port);
    onSaveDefaultPort(port);
    const label = ports.find(p => p.id === port)?.title || port.toUpperCase();

    if (
      typeof window !== 'undefined' &&
      window.AndroidTvBridge &&
      typeof window.AndroidTvBridge.switchHdmiInput === 'function'
    ) {
      const switched = window.AndroidTvBridge.switchHdmiInput(port);
      if (switched) {
        setStatusText(`Switched TV Source to ${label}`);
        onClose();
        return;
      }
    }

    setStatusText(`Selected ${label} as TV Input Source`);
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 backdrop-blur-xl p-6 select-none">
      <div className="relative w-full max-w-3xl rounded-3xl bg-slate-900/95 border-2 border-amber-400 shadow-[0_0_50px_rgba(250,204,21,0.3)] p-6 flex flex-col overflow-hidden">
        <div className="flex items-center justify-between pb-4 border-b border-white/10">
          <div className="flex items-center space-x-3">
            <div className="p-2 rounded-2xl bg-purple-600/30 text-purple-300 border border-purple-400/40">
              <Tv className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-lg font-extrabold text-white">Select TV Input Source</h2>
              <p className="text-xs text-slate-400">
                Choose a TV input source below and press OK on your remote to switch directly
              </p>
            </div>
          </div>

          <button
            onClick={onClose}
            aria-label="Close TV Source Modal"
            className="px-3.5 py-1.5 rounded-xl bg-red-600 hover:bg-red-500 text-white text-xs font-extrabold focus:ring-2 focus:ring-amber-400 transition-colors cursor-pointer flex items-center space-x-1"
          >
            <X className="w-4 h-4" />
            <span>Close</span>
          </button>
        </div>

        <div className="py-5 grid grid-cols-2 md:grid-cols-3 gap-3">
          {ports.map(port => (
            <button
              key={port.id}
              onClick={() => triggerPortSwitch(port.id)}
              className={`p-4 rounded-2xl border text-left transition-all duration-200 focus:outline-none focus:ring-2 focus:ring-amber-400 cursor-pointer ${
                activePort === port.id
                  ? 'bg-purple-900/50 border-purple-400 shadow-[0_0_20px_rgba(168,85,247,0.4)]'
                  : 'bg-slate-800/60 border-white/10 hover:bg-slate-800'
              }`}
            >
              <div className="flex items-center justify-between mb-1">
                <span className="text-sm font-extrabold text-white flex items-center space-x-1.5">
                  <Tv className="w-4 h-4 text-purple-300 shrink-0" />
                  <span>{port.title}</span>
                </span>
                {activePort === port.id && (
                  <span className="text-[10px] font-extrabold text-amber-400">★ Active</span>
                )}
              </div>
              <span className="text-xs text-slate-300 font-medium block">
                {port.subtitle}
              </span>
            </button>
          ))}
        </div>

        {statusText && (
          <div className="mb-4 px-3.5 py-2.5 rounded-xl bg-purple-950/60 border border-purple-400/40 text-purple-200 text-xs font-bold flex items-center space-x-2">
            <CheckCircle2 className="w-4 h-4 text-purple-400 shrink-0" />
            <span>{statusText}</span>
          </div>
        )}

        <div className="flex justify-end space-x-2.5">
          <button
            onClick={onClose}
            className="px-4 py-2 rounded-xl bg-slate-800 text-slate-300 hover:text-white text-xs font-bold transition-colors cursor-pointer"
          >
            Close
          </button>
          <button
            onClick={() => triggerPortSwitch(activePort)}
            className="px-5 py-2 rounded-xl bg-purple-700 hover:bg-purple-600 text-white text-xs font-bold shadow-[0_0_20px_rgba(126,34,206,0.5)] transition-all flex items-center space-x-1.5 cursor-pointer"
          >
            <ExternalLink className="w-3.5 h-3.5" />
            <span>Switch to {ports.find(p => p.id === activePort)?.title || activePort.toUpperCase()}</span>
          </button>
        </div>
      </div>
    </div>
  );
};
