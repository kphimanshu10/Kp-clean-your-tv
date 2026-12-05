/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import React, { useState, useEffect, useCallback } from 'react';
import { Header } from './components/Header';
import { BottomDock } from './components/BottomDock';
import { AppDrawerModal } from './components/Modals/AppDrawerModal';
import { SetopboxModal } from './components/Modals/SetopboxModal';
import { SettingsModal } from './components/Modals/SettingsModal';
import { WifiModal } from './components/Modals/WifiModal';
import { WallpaperModal } from './components/Modals/WallpaperModal';
import { DynamicWallpaper } from './components/DynamicWallpaper';
import { INITIAL_APPS } from './data/mockData';
import { WALLPAPER_PRESETS } from './data/wallpapers';
import {
  AndroidInstalledApp,
  AppShortcut,
  LauncherSettings,
  DeviceDiagnostics,
} from './types/launcher';
import { soundFx } from './utils/audio';
import { detectDeviceEnvironment } from './utils/hardwareDetection';

const BASE_TV_WIDTH = 1280;
const BASE_TV_HEIGHT = 720;

interface HomeNavState {
  zone: 'dock' | 'header';
  dockIndex: number;   // 0: Home, 1..N: dockApps, N+1: More, N+2: Add App
  headerIndex: number; // 0: Wi-Fi, 1: Settings
}

export default function App() {
  // Responsive 16:9 TV Viewport Scaling State
  const [viewport, setViewport] = useState<{ width: number; height: number }>(() => ({
    width: typeof window !== 'undefined' ? window.innerWidth || BASE_TV_WIDTH : BASE_TV_WIDTH,
    height: typeof window !== 'undefined' ? window.innerHeight || BASE_TV_HEIGHT : BASE_TV_HEIGHT,
  }));

  useEffect(() => {
    const updateViewport = () => {
      setViewport({
        width: window.innerWidth || BASE_TV_WIDTH,
        height: window.innerHeight || BASE_TV_HEIGHT,
      });
    };
    updateViewport();
    window.addEventListener('resize', updateViewport);
    window.addEventListener('orientationchange', updateViewport);
    return () => {
      window.removeEventListener('resize', updateViewport);
      window.removeEventListener('orientationchange', updateViewport);
    };
  }, []);

  // Navigation State: starts focused on 'Home' (dockIndex: 0) in the bottom dock matching the reference image
  const [navState, setNavState] = useState<HomeNavState>({
    zone: 'dock',
    dockIndex: 0,
    headerIndex: 0,
  });

  // Brief non-intrusive TV status toast
  const [tvToast, setTvToast] = useState<string | null>(null);
  const showTvToast = useCallback((msg: string) => {
    setTvToast(msg);
  }, []);

  useEffect(() => {
    if (!tvToast) return;
    const t = setTimeout(() => setTvToast(null), 3000);
    return () => clearTimeout(t);
  }, [tvToast]);

  // App Data & Persistence (kptv_apps_v5 uses the new reference dock order: YouTube, Net Mirror TV, Hotstar, Prime Video)
  const [apps, setApps] = useState<AppShortcut[]>(() => {
    try {
      const saved = localStorage.getItem('kptv_apps_v5');
      if (saved) {
        const parsed = JSON.parse(saved) as AppShortcut[];
        if (Array.isArray(parsed) && parsed.length >= 4) {
          return parsed;
        }
      }
      return INITIAL_APPS;
    } catch {
      return INITIAL_APPS;
    }
  });

  // Sync Real Installed Android Apps when running on the TV APK (Strictly ONLY installed apps)
  const syncInstalledAndroidApps = useCallback(() => {
    try {
      if (typeof window !== 'undefined' && window.AndroidTvBridge?.getInstalledApps) {
        const rawJson = window.AndroidTvBridge.getInstalledApps();
        const nativeApps = JSON.parse(rawJson) as AndroidInstalledApp[];
        if (Array.isArray(nativeApps)) {
          setApps(() => {
            const matchedPackages = new Set<string>();
            const defaultDockItems = INITIAL_APPS.filter(a => a.inDock).sort(
              (a, b) => a.dockOrder - b.dockOrder
            );

            // Only include default dock items that are actually installed on the device
            const installedDockMatches: AppShortcut[] = [];
            for (const dockItem of defaultDockItems) {
              const match = nativeApps.find(
                na =>
                  na.packageName.toLowerCase() === dockItem.packageName.toLowerCase() ||
                  (dockItem.id === 'youtube' && na.packageName.toLowerCase().includes('youtube')) ||
                  (dockItem.id === 'hotstar' && na.packageName.toLowerCase().includes('hotstar')) ||
                  (dockItem.id === 'netmirror' &&
                    na.packageName.toLowerCase().includes('netmirror')) ||
                  (dockItem.id === 'prime' &&
                    (na.packageName.toLowerCase().includes('amazonvideo') ||
                      na.packageName.toLowerCase().includes('prime')))
              );
              if (match && !matchedPackages.has(match.packageName.toLowerCase())) {
                matchedPackages.add(match.packageName.toLowerCase());
                installedDockMatches.push({
                  ...dockItem,
                  name: match.label || dockItem.name,
                  packageName: match.packageName,
                  customIcon: match.iconDataUrl || dockItem.customIcon,
                  isInstalled: true,
                  inDock: true,
                  dockOrder: installedDockMatches.length,
                });
              }
            }

            const remainingInstalledApps: AppShortcut[] = nativeApps
              .filter(na => !matchedPackages.has(na.packageName.toLowerCase()))
              .map((na, idx) => {
                const autoPinToFillDock = installedDockMatches.length + idx < 4;
                return {
                  id: `android-${na.packageName}`,
                  name: na.label || na.packageName,
                  packageName: na.packageName,
                  activityName: na.activityName,
                  iconType: 'custom' as const,
                  customIcon:
                    na.iconDataUrl ||
                    `https://kptv.local/app-icon/${encodeURIComponent(na.packageName)}.png`,
                  category: 'utility' as const,
                  inDock: autoPinToFillDock,
                  dockOrder: autoPinToFillDock ? installedDockMatches.length + idx : 100 + idx,
                  isPreinstalled: true,
                  isTrusted: true,
                  isInstalled: true,
                  accentColor: '#0284c7',
                };
              });

            return [...installedDockMatches, ...remainingInstalledApps];
          });
        }
      }
    } catch {
      // ignore bridge parse errors
    }
  }, []);

  useEffect(() => {
    syncInstalledAndroidApps();
  }, [syncInstalledAndroidApps]);

  // Launcher Settings (kptv_settings_v5 defaults to the Hanuman mountain sunrise wallpaper)
  const [settings, setSettings] = useState<LauncherSettings>(() => {
    const defaults: LauncherSettings = {
      clockFormat: '12h',
      showDate: true,
      dateFormat: 'short',
      wallpaperPreset: 'reference-mountain',
      customWallpaperUrl: '',
      soundEffects: true,
      dpadSensitivity: 'normal',
      defaultSetopboxPort: 'hdmi1',
      simulateCloudTvOs: false,
      safeRecoveryConfirmed: true,
      weatherLocation: 'New Delhi',
      temperatureUnit: 'C',
      themeMode: 'dark-cinematic',
      accentColor: 'amber',
      showWeatherWidget: false,
      showCricketWidget: false,
      showQuickStatusBar: false,
    };
    try {
      const saved = localStorage.getItem('kptv_settings_v5');
      return saved ? { ...defaults, ...JSON.parse(saved) } : defaults;
    } catch {
      return defaults;
    }
  });

  // Device Diagnostics
  const [diagnostics] = useState<DeviceDiagnostics>(() => detectDeviceEnvironment());

  // Active Modals
  const [activeModal, setActiveModal] = useState<
    'none' | 'apps' | 'add-app' | 'source' | 'settings' | 'wifi' | 'wallpaper'
  >('none');

  // Sync Audio Settings
  useEffect(() => {
    soundFx.setEnabled(settings.soundEffects);
    try {
      localStorage.setItem('kptv_settings_v5', JSON.stringify(settings));
    } catch {
      // ignore
    }
  }, [settings]);

  // Sync Apps Persistence (preserve data: icon URLs for pinned dock apps so they render 100% offline without internet)
  useEffect(() => {
    try {
      const compactApps = apps.map(a => ({
        ...a,
        customIcon:
          a.customIcon && a.customIcon.startsWith('data:') && !a.inDock
            ? undefined
            : a.customIcon,
      }));
      localStorage.setItem('kptv_apps_v5', JSON.stringify(compactApps));
    } catch {
      // ignore
    }
  }, [apps]);

  const MAX_DOCK_APPS = 8;
  const installedAppsOnly = apps.filter(a => a.isInstalled !== false);
  const dockApps = installedAppsOnly
    .filter(a => a.inDock)
    .sort((a, b) => a.dockOrder - b.dockOrder)
    .slice(0, MAX_DOCK_APPS);
  // Total dock slots: dockApps.length + 1 (More) + 1 (Add App) — No Home button in dock
  const totalDockButtons = dockApps.length + 2;

  // Determine active wallpaper render mode
  const activePreset = WALLPAPER_PRESETS.find(p => p.id === settings.wallpaperPreset);
  const activeRenderMode = activePreset
    ? activePreset.renderMode
    : settings.wallpaperPreset === 'custom' || settings.wallpaperPreset === 'custom-image'
    ? 'custom-image'
    : 'default-mountain';

  // Direct Application Launch via Native Android Bridge
  const triggerAppLaunch = useCallback(
    (app: AppShortcut) => {
      soundFx.playSelect();
      setApps(prev =>
        prev.map(item =>
          item.id === app.id ? { ...item, lastOpenedAt: Date.now() } : item
        )
      );

      if (
        typeof window !== 'undefined' &&
        window.AndroidTvBridge &&
        typeof window.AndroidTvBridge.launchApp === 'function'
      ) {
        const launched = window.AndroidTvBridge.launchApp(app.packageName);
        if (launched) return;
        showTvToast(`${app.name} is not installed on this TV.`);
        return;
      }
      showTvToast(`Opening ${app.name}...`);
    },
    [showTvToast]
  );

  // Reorder Dock Apps Left / Right
  const handleReorderDockApp = useCallback((appId: string, direction: 'left' | 'right') => {
    soundFx.playFocus();
    setApps(prev => {
      const currentDock = prev
        .filter(a => a.inDock)
        .sort((a, b) => a.dockOrder - b.dockOrder);
      const index = currentDock.findIndex(a => a.id === appId);
      if (index === -1) return prev;
      const swapIndex = direction === 'left' ? index - 1 : index + 1;
      if (swapIndex < 0 || swapIndex >= currentDock.length) return prev;

      const updatedOrder = [...currentDock];
      const temp = updatedOrder[index];
      updatedOrder[index] = updatedOrder[swapIndex];
      updatedOrder[swapIndex] = temp;

      const orderMap = new Map<string, number>();
      updatedOrder.forEach((item, idx) => orderMap.set(item.id, idx));

      return prev.map(item =>
        orderMap.has(item.id)
          ? { ...item, dockOrder: orderMap.get(item.id)! }
          : item
      );
    });
  }, []);

  // D-Pad Remote Direction Handler
  const handleDpadMove = useCallback(
    (direction: 'UP' | 'DOWN' | 'LEFT' | 'RIGHT') => {
      soundFx.playFocus();

      if (activeModal !== 'none') {
        const focusables = Array.from(
          document.querySelectorAll<HTMLElement>(
            '.fixed.inset-0 button:not([disabled]), .fixed.inset-0 input:not([disabled]), .fixed.inset-0 select:not([disabled]), .fixed.inset-0 a[href], .fixed.inset-0 [tabindex="0"]'
          )
        );
        if (focusables.length === 0) return;
        const currentIdx = focusables.indexOf(document.activeElement as HTMLElement);
        let nextIdx = 0;
        if (direction === 'RIGHT' || direction === 'DOWN') {
          nextIdx = currentIdx < 0 ? 0 : (currentIdx + 1) % focusables.length;
        } else {
          nextIdx = currentIdx <= 0 ? focusables.length - 1 : currentIdx - 1;
        }
        const targetEl = focusables[nextIdx];
        if (targetEl) {
          targetEl.focus({ preventScroll: true });
          if (activeModal !== 'apps' && activeModal !== 'add-app') {
            targetEl.scrollIntoView({
              behavior: 'smooth',
              block: 'nearest',
              inline: 'nearest',
            });
          }
        }
        return;
      }

      setNavState(prev => {
        const next = { ...prev };
        if (direction === 'UP') {
          next.zone = 'header';
        } else if (direction === 'DOWN') {
          next.zone = 'dock';
        } else if (direction === 'LEFT') {
          if (next.zone === 'dock') {
            next.dockIndex = Math.max(0, next.dockIndex - 1);
          } else {
            next.headerIndex = Math.max(0, next.headerIndex - 1);
          }
        } else if (direction === 'RIGHT') {
          if (next.zone === 'dock') {
            next.dockIndex = Math.min(totalDockButtons - 1, next.dockIndex + 1);
          } else {
            next.headerIndex = Math.min(1, next.headerIndex + 1);
          }
        }
        return next;
      });
    },
    [activeModal, totalDockButtons]
  );

  // OK / Enter Action Handler
  const handleRemoteEnter = useCallback(() => {
    soundFx.playSelect();

    if (activeModal !== 'none') {
      const activeEl = document.activeElement as HTMLElement | null;
      if (activeEl && activeEl !== document.body) {
        activeEl.click();
      }
      return;
    }

    if (navState.zone === 'dock') {
      if (navState.dockIndex < dockApps.length) {
        const targetApp = dockApps[navState.dockIndex];
        if (targetApp) triggerAppLaunch(targetApp);
      } else if (navState.dockIndex === dockApps.length) {
        syncInstalledAndroidApps();
        setActiveModal('apps');
      } else {
        syncInstalledAndroidApps();
        setActiveModal('add-app');
      }
    } else if (navState.zone === 'header') {
      if (navState.headerIndex === 0) {
        if (typeof window !== 'undefined' && window.AndroidTvBridge?.openWifiSettings) {
          const opened = window.AndroidTvBridge.openWifiSettings();
          if (opened) {
            showTvToast('Opening Direct Device Network Settings...');
            return;
          }
        }
        showTvToast('Opening Device Network Settings...');
        setActiveModal('wifi');
      } else {
        if (typeof window !== 'undefined' && window.AndroidTvBridge?.openSystemSettings) {
          const opened = window.AndroidTvBridge.openSystemSettings();
          if (opened) {
            showTvToast('Opening Direct Device Settings...');
            return;
          }
        }
        showTvToast('Opening Device Settings...');
        setActiveModal('settings');
      }
    }
  }, [navState, activeModal, dockApps, triggerAppLaunch, syncInstalledAndroidApps, showTvToast]);

  // Back Button Action Handler
  const handleRemoteBack = useCallback(() => {
    soundFx.playBack();
    if (activeModal !== 'none') {
      setActiveModal('none');
      return;
    }
    setNavState({ zone: 'dock', dockIndex: 0, headerIndex: 0 });
  }, [activeModal]);

  // Home Button Action Handler
  const handleRemoteHome = useCallback(() => {
    soundFx.playSelect();
    setActiveModal('none');
    setNavState({
      zone: 'dock',
      dockIndex: 0,
      headerIndex: 0,
    });
  }, []);

  // Keyboard Event Listeners for Physical Remote Control
  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null;
      const isInputFocused =
        target &&
        (target.tagName === 'INPUT' ||
          target.tagName === 'TEXTAREA' ||
          target.tagName === 'SELECT' ||
          target.isContentEditable);

      if (isInputFocused) {
        if (e.key === 'Escape') {
          e.preventDefault();
          handleRemoteBack();
        } else if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
          e.preventDefault();
          handleDpadMove(e.key === 'ArrowDown' ? 'DOWN' : 'UP');
        }
        return;
      }

      if (e.repeat && (e.key === 'Enter' || e.key === 'Escape' || e.key === 'Backspace')) {
        return;
      }

      switch (e.key) {
        case 'ArrowUp':
          e.preventDefault();
          handleDpadMove('UP');
          break;
        case 'ArrowDown':
          e.preventDefault();
          handleDpadMove('DOWN');
          break;
        case 'ArrowLeft':
          e.preventDefault();
          handleDpadMove('LEFT');
          break;
        case 'ArrowRight':
          e.preventDefault();
          handleDpadMove('RIGHT');
          break;
        case 'Enter':
          e.preventDefault();
          handleRemoteEnter();
          break;
        case 'Escape':
        case 'Backspace':
          e.preventDefault();
          handleRemoteBack();
          break;
        case 'Home':
          e.preventDefault();
          handleRemoteHome();
          break;
        case 'ContextMenu':
        case 'F1':
          e.preventDefault();
          setActiveModal('settings');
          break;
        default:
          break;
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [handleDpadMove, handleRemoteEnter, handleRemoteBack, handleRemoteHome]);

  // Toggle Pin/Unpin from Home Dock (Max 8 Apps)
  const handleToggleDockPin = (appId: string) => {
    soundFx.playSelect();
    const target = apps.find(a => a.id === appId);
    const currentPinnedCount = apps.filter(a => a.isInstalled !== false && a.inDock).length;
    if (target && !target.inDock && currentPinnedCount >= MAX_DOCK_APPS) {
      showTvToast(`Max ${MAX_DOCK_APPS} apps allowed in Bottom Dock. Unpin an app first.`);
      return;
    }
    setApps(prev =>
      prev.map(app => {
        if (app.id === appId) {
          const nextInDock = !app.inDock;
          const maxOrder = Math.max(0, ...prev.filter(a => a.inDock).map(a => a.dockOrder));
          return {
            ...app,
            inDock: nextInDock,
            dockOrder: nextInDock ? maxOrder + 1 : 99,
          };
        }
        return app;
      })
    );
  };

  // Add Custom App Shortcut
  const handleAddCustomApp = (newApp: AppShortcut) => {
    soundFx.playSelect();
    setApps(prev => {
      const currentPinnedCount = prev.filter(a => a.isInstalled !== false && a.inDock).length;
      const canPin = newApp.inDock && currentPinnedCount < MAX_DOCK_APPS;
      const maxOrder = Math.max(0, ...prev.filter(a => a.inDock).map(a => a.dockOrder));
      const prepared: AppShortcut = {
        ...newApp,
        inDock: canPin,
        dockOrder: canPin ? maxOrder + 1 : 99,
      };
      return [...prev, prepared];
    });
    showTvToast(`Added ${newApp.name} to launcher`);
  };

  // Compute proportional 16:9 landscape TV stage dimensions
  const scale =
    viewport.width < viewport.height
      ? viewport.width / BASE_TV_WIDTH
      : Math.min(viewport.width / BASE_TV_WIDTH, viewport.height / BASE_TV_HEIGHT);
  const stageWidth = Math.max(BASE_TV_WIDTH, Math.round(viewport.width / scale));
  const stageHeight = Math.max(BASE_TV_HEIGHT, Math.round(viewport.height / scale));

  return (
    <div className="relative w-screen h-screen overflow-hidden bg-[#0a2558] select-none">
      <div
        style={{
          width: `${stageWidth}px`,
          height: `${stageHeight}px`,
          transform: `scale(${scale})`,
          transformOrigin: 'top left',
        }}
        className="relative overflow-hidden flex flex-col justify-between bg-[#0a2558] select-none"
      >
        {/* High-Performance Hardware-Accelerated Dynamic Wallpaper */}
        <DynamicWallpaper
          renderMode={activeRenderMode}
          customImageUrl={settings.customWallpaperUrl}
        />

        {/* Non-Intrusive TV Status Toast */}
        {tvToast && (
          <div className="fixed top-6 left-1/2 -translate-x-1/2 z-50 px-5 py-2.5 rounded-2xl bg-slate-950/90 border border-amber-400/60 text-amber-200 text-xs font-extrabold shadow-[0_0_25px_rgba(250,204,21,0.45)]">
            {tvToast}
          </div>
        )}

        {/* Top-Right Icons (Wi-Fi | Settings) & Left Hero Clock + Date */}
        <Header
          clockFormat={settings.clockFormat}
          showDate={settings.showDate}
          dateFormat={settings.dateFormat}
          focusedZone={navState.zone}
          headerIndex={navState.headerIndex}
          onSelectWifi={() => {
            soundFx.playSelect();
            if (typeof window !== 'undefined' && window.AndroidTvBridge?.openWifiSettings) {
              const opened = window.AndroidTvBridge.openWifiSettings();
              if (opened) {
                showTvToast('Opening Direct Device Network Settings...');
                return;
              }
            }
            showTvToast('Opening Device Network Settings...');
            setActiveModal('wifi');
          }}
          onSelectSettings={() => {
            soundFx.playSelect();
            if (typeof window !== 'undefined' && window.AndroidTvBridge?.openSystemSettings) {
              const opened = window.AndroidTvBridge.openSystemSettings();
              if (opened) {
                showTvToast('Opening Direct Device Settings...');
                return;
              }
            }
            showTvToast('Opening Device Settings...');
            setActiveModal('settings');
          }}
        />

        {/* Unified Bottom Application Dock Bar (Only Installed Apps, More, Add App — No Home Button) */}
        <BottomDock
          dockApps={dockApps}
          focusedIndex={navState.dockIndex}
          isFocusedZone={navState.zone === 'dock'}
          onLaunchApp={app => {
            const idx = dockApps.findIndex(a => a.id === app.id);
            if (idx !== -1) {
              setNavState({ zone: 'dock', dockIndex: idx, headerIndex: 0 });
            }
            triggerAppLaunch(app);
          }}
          onOpenMoreApps={() => {
            soundFx.playSelect();
            setNavState({ zone: 'dock', dockIndex: dockApps.length, headerIndex: 0 });
            syncInstalledAndroidApps();
            setActiveModal('apps');
          }}
          onOpenAddApp={() => {
            soundFx.playSelect();
            setNavState({ zone: 'dock', dockIndex: dockApps.length + 1, headerIndex: 0 });
            syncInstalledAndroidApps();
            setActiveModal('add-app');
          }}
        />

        {/* Modals */}
        {(activeModal === 'apps' || activeModal === 'add-app') && (
          <AppDrawerModal
            allApps={installedAppsOnly}
            initialMode={activeModal === 'add-app' ? 'add' : 'browse'}
            onClose={() => setActiveModal('none')}
            onLaunchApp={app => {
              setActiveModal('none');
              triggerAppLaunch(app);
            }}
            onToggleDockPin={handleToggleDockPin}
            onAddCustomApp={handleAddCustomApp}
            onRefreshInstalledApps={syncInstalledAndroidApps}
          />
        )}

        {activeModal === 'source' && (
          <SetopboxModal
            defaultPort={settings.defaultSetopboxPort}
            onSaveDefaultPort={port => {
              setSettings(s => ({ ...s, defaultSetopboxPort: port }));
              showTvToast(`Switching TV Input Source to ${port.toUpperCase()}...`);
            }}
            onClose={() => setActiveModal('none')}
          />
        )}

        {activeModal === 'settings' && (
          <SettingsModal
            settings={settings}
            diagnostics={diagnostics}
            dockApps={dockApps}
            onReorderDockApp={handleReorderDockApp}
            onUpdateSettings={newS => setSettings(s => ({ ...s, ...newS }))}
            onOpenWallpaperStudio={() => setActiveModal('wallpaper')}
            onClose={() => setActiveModal('none')}
          />
        )}

        {activeModal === 'wallpaper' && (
          <WallpaperModal
            currentPresetId={settings.wallpaperPreset}
            customImageUrl={settings.customWallpaperUrl}
            onSelectPreset={presetId => setSettings(s => ({ ...s, wallpaperPreset: presetId }))}
            onSetCustomImage={dataUrl =>
              setSettings(s => ({
                ...s,
                wallpaperPreset: 'custom-image',
                customWallpaperUrl: dataUrl,
              }))
            }
            onResetToDefault={() =>
              setSettings(s => ({
                ...s,
                wallpaperPreset: 'reference-mountain',
                customWallpaperUrl: '',
              }))
            }
            onClose={() => setActiveModal('none')}
          />
        )}

        {activeModal === 'wifi' && <WifiModal onClose={() => setActiveModal('none')} />}
      </div>
    </div>
  );
}
