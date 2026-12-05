import React, { useState, useRef, useEffect, useCallback } from 'react';
import { X, Search, Pin, PinOff, Play, RefreshCw, Plus, Tv } from 'lucide-react';
import { AppShortcut } from '../../types/launcher';
import { renderDefaultAppIcon } from '../BottomDock';

interface AppDrawerModalProps {
  allApps: AppShortcut[];
  initialMode?: 'browse' | 'add';
  onClose: () => void;
  onLaunchApp: (app: AppShortcut) => void;
  onToggleDockPin: (appId: string) => void;
  onAddCustomApp?: (app: AppShortcut) => void;
  onRefreshInstalledApps?: () => void;
  onOpenTvSource?: () => void;
}

export function ensureElementVisibleInContainer(
  container: HTMLElement | null,
  targetElement: HTMLElement | null
): boolean {
  if (!container || !targetElement || !container.contains(targetElement)) {
    return false;
  }

  const cardElement =
    (targetElement.closest('[data-app-card="true"]') as HTMLElement | null) ||
    targetElement;

  const containerRect = container.getBoundingClientRect();
  const cardRect = cardElement.getBoundingClientRect();

  const containerHeight = container.clientHeight || containerRect.height;
  const containerWidth = container.clientWidth || containerRect.width;

  const padY = 20;
  const padX = 16;

  const relativeTop = cardRect.top - containerRect.top;
  const relativeBottom = cardRect.bottom - containerRect.top;
  const relativeLeft = cardRect.left - containerRect.left;
  const relativeRight = cardRect.right - containerRect.left;

  const isPartiallyHiddenTop = relativeTop < padY;
  const isPartiallyHiddenBottom = relativeBottom > containerHeight - padY;
  const isPartiallyHiddenLeft = relativeLeft < padX;
  const isPartiallyHiddenRight = relativeRight > containerWidth - padX;

  if (
    !isPartiallyHiddenTop &&
    !isPartiallyHiddenBottom &&
    !isPartiallyHiddenLeft &&
    !isPartiallyHiddenRight
  ) {
    return false;
  }

  let nextScrollTop = container.scrollTop;
  let nextScrollLeft = container.scrollLeft;

  if (isPartiallyHiddenTop) {
    nextScrollTop = container.scrollTop + (relativeTop - padY);
  } else if (isPartiallyHiddenBottom) {
    nextScrollTop = container.scrollTop + (relativeBottom - (containerHeight - padY));
  }

  if (isPartiallyHiddenLeft) {
    nextScrollLeft = container.scrollLeft + (relativeLeft - padX);
  } else if (isPartiallyHiddenRight) {
    nextScrollLeft = container.scrollLeft + (relativeRight - (containerWidth - padX));
  }

  const maxScrollTop = Math.max(0, container.scrollHeight - containerHeight);
  const maxScrollLeft = Math.max(0, container.scrollWidth - containerWidth);

  const clampedTop = Math.max(0, Math.min(maxScrollTop, nextScrollTop));
  const clampedLeft = Math.max(0, Math.min(maxScrollLeft, nextScrollLeft));

  if (typeof container.scrollTo === 'function') {
    container.scrollTo({
      top: clampedTop,
      left: clampedLeft,
      behavior: 'smooth',
    });
  } else {
    container.scrollTop = clampedTop;
    container.scrollLeft = clampedLeft;
  }

  return true;
}

export const AppDrawerModal: React.FC<AppDrawerModalProps> = ({
  allApps,
  initialMode = 'browse',
  onClose,
  onLaunchApp,
  onToggleDockPin,
  onAddCustomApp,
  onRefreshInstalledApps,
  onOpenTvSource,
}) => {
  const [searchQuery, setSearchQuery] = useState('');
  const [sortBy, setSortBy] = useState<'alpha' | 'default'>('default');
  const [showAddForm, setShowAddForm] = useState<boolean>(initialMode === 'add');
  const [customName, setCustomName] = useState('');
  const [customPackage, setCustomPackage] = useState('');
  const [pinOnCreate, setPinOnCreate] = useState(true);

  const modalRef = useRef<HTMLDivElement | null>(null);
  const gridContainerRef = useRef<HTMLDivElement | null>(null);

  const installedApps = allApps.filter(app => app.isInstalled !== false);

  let filtered = installedApps.filter(app =>
    app.name.toLowerCase().includes(searchQuery.toLowerCase())
  );

  if (sortBy === 'alpha') {
    filtered = [...filtered].sort((a, b) => a.name.localeCompare(b.name));
  }

  const focusItemWithSmoothScroll = useCallback((nextEl: HTMLElement | null) => {
    if (!nextEl) return;
    ensureElementVisibleInContainer(gridContainerRef.current, nextEl);
    nextEl.focus({ preventScroll: true });
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      const firstBtn = gridContainerRef.current?.querySelector<HTMLElement>(
        'button[data-app-primary-btn="true"]'
      );
      if (firstBtn) {
        focusItemWithSmoothScroll(firstBtn);
      }
    }, 30);
    return () => window.clearTimeout(timer);
  }, [focusItemWithSmoothScroll]);

  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (
        e.key !== 'ArrowUp' &&
        e.key !== 'ArrowDown' &&
        e.key !== 'ArrowLeft' &&
        e.key !== 'ArrowRight'
      ) {
        return;
      }

      const modalEl = modalRef.current;
      if (!modalEl) return;

      const activeEl = document.activeElement as HTMLElement | null;
      if (activeEl && activeEl.tagName === 'INPUT') {
        if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') {
          return;
        }
      }

      const focusables = Array.from(
        modalEl.querySelectorAll<HTMLElement>(
          'button:not([disabled]), input:not([disabled]), [tabindex="0"]'
        )
      ).filter(el => el.offsetParent !== null);

      if (focusables.length === 0) return;

      e.preventDefault();
      e.stopPropagation();

      const currentIndex = activeEl ? focusables.indexOf(activeEl) : -1;
      if (currentIndex === -1) {
        focusItemWithSmoothScroll(focusables[0]);
        return;
      }

      const currentRect = activeEl!.getBoundingClientRect();
      const currentCenterX = currentRect.left + currentRect.width / 2;
      const currentCenterY = currentRect.top + currentRect.height / 2;

      let nextCandidate: HTMLElement | null = null;
      let bestScore = Number.POSITIVE_INFINITY;

      if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
        const isDown = e.key === 'ArrowDown';
        for (const candidate of focusables) {
          if (candidate === activeEl) continue;
          const rect = candidate.getBoundingClientRect();
          const centerY = rect.top + rect.height / 2;
          const centerX = rect.left + rect.width / 2;
          const dy = centerY - currentCenterY;

          if (isDown && dy <= 16) continue;
          if (!isDown && dy >= -16) continue;

          const score = Math.abs(dy) * 2.5 + Math.abs(centerX - currentCenterX);
          if (score < bestScore) {
            bestScore = score;
            nextCandidate = candidate;
          }
        }
      } else {
        const isRight = e.key === 'ArrowRight';
        for (const candidate of focusables) {
          if (candidate === activeEl) continue;
          const rect = candidate.getBoundingClientRect();
          const centerY = rect.top + rect.height / 2;
          const centerX = rect.left + rect.width / 2;
          const dx = centerX - currentCenterX;
          const absDy = Math.abs(centerY - currentCenterY);

          if (absDy > 36) continue;
          if (isRight && dx <= 4) continue;
          if (!isRight && dx >= -4) continue;

          const score = Math.abs(dx) + absDy * 3;
          if (score < bestScore) {
            bestScore = score;
            nextCandidate = candidate;
          }
        }
      }

      if (!nextCandidate) {
        const fallbackIdx =
          e.key === 'ArrowDown' || e.key === 'ArrowRight'
            ? (currentIndex + 1) % focusables.length
            : (currentIndex - 1 + focusables.length) % focusables.length;
        nextCandidate = focusables[fallbackIdx];
      }

      focusItemWithSmoothScroll(nextCandidate);
    };

    window.addEventListener('keydown', handleKeyDown, true);
    return () => window.removeEventListener('keydown', handleKeyDown, true);
  }, [focusItemWithSmoothScroll]);

  const handleCreateCustomApp = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmedName = customName.trim();
    if (!trimmedName || !onAddCustomApp) return;

    const pkg =
      customPackage.trim() ||
      `com.kptv.custom.${trimmedName.toLowerCase().replace(/[^a-z0-9]/g, '')}`;

    const newApp: AppShortcut = {
      id: `custom-${Date.now()}`,
      name: trimmedName,
      packageName: pkg,
      iconType: 'custom',
      category: 'streaming',
      inDock: pinOnCreate,
      dockOrder: 99,
      isPreinstalled: false,
      isTrusted: true,
      isInstalled: true,
      accentColor: '#0284c7',
    };

    onAddCustomApp(newApp);
    setCustomName('');
    setCustomPackage('');
    setShowAddForm(false);
  };

  return (
    <div
      ref={modalRef}
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 backdrop-blur-2xl p-6 select-none"
    >
      <div className="relative w-full max-w-5xl h-[84vh] rounded-3xl bg-slate-900/95 border border-white/15 shadow-[0_0_50px_rgba(0,0,0,0.8)] p-6 flex flex-col overflow-hidden">
        {/* Top Header */}
        <div className="flex items-center justify-between pb-4 border-b border-white/10">
          <div className="flex items-center space-x-3">
            <h2 className="text-xl font-black text-white tracking-tight">
              {showAddForm ? 'Add App to Dock' : 'All Apps'}
            </h2>
            <span className="text-xs text-slate-400 font-semibold">
              · {filtered.length} apps
            </span>
          </div>

          <div className="flex items-center space-x-3 flex-1 max-w-xs mx-4">
            <div className="relative w-full">
              <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                placeholder="Search apps..."
                value={searchQuery}
                onChange={e => setSearchQuery(e.target.value)}
                className="w-full pl-9 pr-3 py-1.5 rounded-xl bg-slate-950 border border-slate-700 text-white placeholder-slate-500 text-xs focus:outline-none focus:border-amber-400"
              />
            </div>
          </div>

          <div className="flex items-center space-x-2">
            {onOpenTvSource && (
              <button
                type="button"
                onClick={onOpenTvSource}
                className="px-3 py-1.5 rounded-xl bg-purple-700 hover:bg-purple-600 focus:ring-2 focus:ring-amber-400 text-white text-xs font-extrabold flex items-center space-x-1.5 transition-colors cursor-pointer"
                title="Select TV Input Source"
              >
                <Tv className="w-3.5 h-3.5" />
                <span>Source</span>
              </button>
            )}

            <button
              type="button"
              onClick={() => setShowAddForm(prev => !prev)}
              className={`px-3 py-1.5 rounded-xl text-xs font-bold flex items-center space-x-1.5 transition-colors cursor-pointer ${
                showAddForm
                  ? 'bg-amber-500 text-slate-950'
                  : 'bg-slate-800 text-slate-200 hover:bg-slate-700'
              }`}
            >
              <Plus className="w-3.5 h-3.5" />
              <span>New Shortcut</span>
            </button>

            {onRefreshInstalledApps && (
              <button
                type="button"
                onClick={onRefreshInstalledApps}
                className="p-2 rounded-xl bg-slate-800 hover:bg-slate-700 focus:ring-2 focus:ring-amber-400 text-slate-200 transition-colors cursor-pointer"
                title="Refresh Installed Apps"
              >
                <RefreshCw className="w-4 h-4" />
              </button>
            )}

            <button
              type="button"
              onClick={() => setSortBy(sortBy === 'alpha' ? 'default' : 'alpha')}
              className={`px-3 py-1.5 rounded-xl text-xs font-bold focus:ring-2 focus:ring-amber-400 transition-colors cursor-pointer ${
                sortBy === 'alpha'
                  ? 'bg-blue-600 text-white'
                  : 'bg-slate-800 text-slate-300 hover:text-white'
              }`}
            >
              {sortBy === 'alpha' ? 'A–Z' : 'Default'}
            </button>

            <button
              type="button"
              onClick={onClose}
              aria-label="Close Apps"
              className="p-2 rounded-full bg-slate-800 text-slate-300 hover:text-white hover:bg-red-600 focus:ring-2 focus:ring-amber-400 transition-colors cursor-pointer"
            >
              <X className="w-5 h-5" />
            </button>
          </div>
        </div>

        {/* Optional Add Custom App Form */}
        {showAddForm && (
          <form
            onSubmit={handleCreateCustomApp}
            className="mt-4 p-4 rounded-2xl bg-slate-950/90 border border-amber-400/40 flex flex-wrap items-center gap-3"
          >
            <input
              type="text"
              required
              placeholder="App Name (e.g. JioCinema, Plex)"
              value={customName}
              onChange={e => setCustomName(e.target.value)}
              className="flex-1 min-w-[180px] px-3.5 py-2 rounded-xl bg-slate-900 border border-slate-700 text-white text-xs focus:outline-none focus:border-amber-400"
            />
            <input
              type="text"
              placeholder="Android Package Name (optional)"
              value={customPackage}
              onChange={e => setCustomPackage(e.target.value)}
              className="flex-1 min-w-[200px] px-3.5 py-2 rounded-xl bg-slate-900 border border-slate-700 text-white text-xs focus:outline-none focus:border-amber-400"
            />
            <button
              type="button"
              onClick={() => setPinOnCreate(!pinOnCreate)}
              className={`px-3 py-2 rounded-xl text-xs font-bold cursor-pointer ${
                pinOnCreate
                  ? 'bg-emerald-600/30 text-emerald-300 border border-emerald-500/40'
                  : 'bg-slate-800 text-slate-400'
              }`}
            >
              {pinOnCreate ? 'Pin to Dock: Yes' : 'Pin to Dock: No'}
            </button>
            <button
              type="submit"
              className="px-4 py-2 rounded-xl bg-amber-400 hover:bg-amber-300 text-slate-950 text-xs font-extrabold cursor-pointer"
            >
              Add App
            </button>
          </form>
        )}

        {/* Scrollable Apps Grid Container */}
        <div
          ref={gridContainerRef}
          onFocusCapture={e => {
            ensureElementVisibleInContainer(
              gridContainerRef.current,
              e.target as HTMLElement
            );
          }}
          className="flex-1 overflow-y-auto scroll-smooth pt-4 pb-4 px-1"
        >
          <div className="grid grid-cols-2 md:grid-cols-4 gap-3.5">
            {filtered.map((app, index) => (
              <div
                key={app.id}
                data-app-card="true"
                className="p-3.5 rounded-2xl bg-slate-950/85 border border-white/10 hover:border-amber-400/60 focus-within:border-amber-400 focus-within:bg-slate-900/95 focus-within:scale-[1.02] focus-within:shadow-[0_0_20px_rgba(250,204,21,0.3)] transition-all duration-200 ease-out flex flex-col justify-between"
              >
                <div className="flex items-center space-x-3 mb-3">
                  {renderDefaultAppIcon(app, 'drawer')}
                  <div className="min-w-0 flex-1">
                    <h3 className="text-sm font-bold text-white truncate">{app.name}</h3>
                    <span className="text-[11px] text-slate-400 block truncate">
                      {app.inDock ? 'Pinned in Dock' : 'Available'}
                    </span>
                  </div>
                </div>

                <div className="flex items-center space-x-2 pt-2 border-t border-white/5">
                  <button
                    type="button"
                    data-app-primary-btn={index === 0 ? 'true' : undefined}
                    onClick={() => onLaunchApp(app)}
                    className="flex-1 py-1.5 px-3 rounded-xl bg-blue-600 hover:bg-blue-500 focus:outline-none focus:ring-2 focus:ring-amber-300 text-white text-xs font-bold transition-colors flex items-center justify-center space-x-1.5 cursor-pointer"
                  >
                    <Play className="w-3 h-3 fill-current" />
                    <span>Open</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => onToggleDockPin(app.id)}
                    title={app.inDock ? 'Remove from Dock' : 'Add to Dock'}
                    className={`px-2.5 py-1.5 rounded-xl focus:outline-none focus:ring-2 focus:ring-amber-300 text-xs font-bold flex items-center space-x-1 transition-colors cursor-pointer ${
                      app.inDock
                        ? 'bg-amber-500/20 text-amber-300 border border-amber-400/40 hover:bg-red-950 hover:text-red-300'
                        : 'bg-slate-800 text-slate-300 hover:text-white hover:bg-slate-700'
                    }`}
                  >
                    {app.inDock ? (
                      <>
                        <PinOff className="w-3.5 h-3.5" />
                        <span>Unpin</span>
                      </>
                    ) : (
                      <>
                        <Pin className="w-3.5 h-3.5" />
                        <span>Add</span>
                      </>
                    )}
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
};
