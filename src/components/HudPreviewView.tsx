import { useEffect, useRef, useState } from 'react';
import { Check, Move, RotateCcw, Undo2 } from 'lucide-react';
import type { FlipCandidate, HudSettings } from '../types/bazaar.ts';
import { formatCoins, formatCompactInt, formatPercent, formatTime } from '../lib/format.ts';

const HUD_STORAGE_KEY = 'bazaarflipper_hud_settings_v2';
const COUNT_OPTIONS = [1, 3, 5, 10] as const;
const SNAP_THRESHOLD_PX = 8;

const DEFAULT_HUD: HudSettings = {
  enabled: true,
  itemCount: 5,
  relativeX: 0.025,
  relativeY: 0.045,
  scale: 1.0,
  bgOpacityPercent: 85,
  showBackground: true,
  snapGuides: true,
  showPrices: true,
  showRoi: true,
};

function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value));
}

function loadHudSettings(): HudSettings {
  try {
    const raw = localStorage.getItem(HUD_STORAGE_KEY);
    if (!raw) return DEFAULT_HUD;
    const parsed = JSON.parse(raw);
    return {
      ...DEFAULT_HUD,
      ...parsed,
      relativeX: clamp(Number(parsed?.relativeX ?? DEFAULT_HUD.relativeX), 0, 1),
      relativeY: clamp(Number(parsed?.relativeY ?? DEFAULT_HUD.relativeY), 0, 1),
      scale: clamp(Number(parsed?.scale ?? DEFAULT_HUD.scale), 0.5, 2.0),
      bgOpacityPercent: clamp(
        Math.round(Number(parsed?.bgOpacityPercent ?? DEFAULT_HUD.bgOpacityPercent)),
        0,
        100
      ),
    };
  } catch {
    return DEFAULT_HUD;
  }
}

interface HudPreviewViewProps {
  flips: FlipCandidate[];
  lastUpdated: number;
  budget: number;
  taxPercent: number;
  isStale?: boolean;
}

export function HudPreviewView({
  flips,
  lastUpdated,
  budget,
  taxPercent,
  isStale = false,
}: HudPreviewViewProps) {
  const [saved, setSaved] = useState<HudSettings>(loadHudSettings);
  const [draft, setDraft] = useState<HudSettings>(loadHudSettings);
  const [saveNotice, setSaveNotice] = useState(false);

  const stageRef = useRef<HTMLDivElement | null>(null);
  const hudRef = useRef<HTMLDivElement | null>(null);
  const dragOffsetRef = useRef<{ dx: number; dy: number } | null>(null);

  const [stageSize, setStageSize] = useState({ width: 960, height: 380 });
  const [hudSize, setHudSize] = useState({ width: 290, height: 120 });
  const [dragging, setDragging] = useState(false);
  const [guideState, setGuideState] = useState({ centerX: false, centerY: false });

  const visibleFlips = flips.slice(0, draft.itemCount);
  const isDirty = JSON.stringify(draft) !== JSON.stringify(saved);

  useEffect(() => {
    const updateSizes = () => {
      if (stageRef.current) {
        const rect = stageRef.current.getBoundingClientRect();
        if (rect.width > 0 && rect.height > 0) {
          setStageSize({ width: rect.width, height: rect.height });
        }
      }
      if (hudRef.current) {
        const w = hudRef.current.offsetWidth * draft.scale;
        const h = hudRef.current.offsetHeight * draft.scale;
        if (w > 0 && h > 0) {
          setHudSize({ width: w, height: h });
        }
      }
    };
    updateSizes();
    window.addEventListener('resize', updateSizes);
    return () => window.removeEventListener('resize', updateSizes);
  }, [draft.scale, draft.itemCount, draft.showPrices, draft.showRoi, draft.enabled, flips.length]);

  const maxLeft = Math.max(0, stageSize.width - hudSize.width);
  const maxTop = Math.max(0, stageSize.height - hudSize.height);
  const pixelLeft = clamp(draft.relativeX * maxLeft, 0, maxLeft);
  const pixelTop = clamp(draft.relativeY * maxTop, 0, maxTop);

  function handlePointerDown(e: React.PointerEvent<HTMLDivElement>) {
    if (!stageRef.current || !hudRef.current) return;
    const stageRect = stageRef.current.getBoundingClientRect();
    const pointerX = e.clientX - stageRect.left;
    const pointerY = e.clientY - stageRect.top;
    dragOffsetRef.current = {
      dx: pointerX - pixelLeft,
      dy: pointerY - pixelTop,
    };
    setDragging(true);
    e.currentTarget.setPointerCapture(e.pointerId);
  }

  function handlePointerMove(e: React.PointerEvent<HTMLDivElement>) {
    if (!dragOffsetRef.current || !stageRef.current) return;
    const stageRect = stageRef.current.getBoundingClientRect();
    let nextLeft = e.clientX - stageRect.left - dragOffsetRef.current.dx;
    let nextTop = e.clientY - stageRect.top - dragOffsetRef.current.dy;

    const currentMaxLeft = Math.max(0, stageSize.width - hudSize.width);
    const currentMaxTop = Math.max(0, stageSize.height - hudSize.height);

    let snapCenterX = false;
    let snapCenterY = false;

    if (draft.snapGuides) {
      const targetCenterX = (stageSize.width - hudSize.width) / 2;
      const targetCenterY = (stageSize.height - hudSize.height) / 2;
      if (Math.abs(nextLeft - targetCenterX) <= SNAP_THRESHOLD_PX) {
        nextLeft = targetCenterX;
        snapCenterX = true;
      }
      if (Math.abs(nextTop - targetCenterY) <= SNAP_THRESHOLD_PX) {
        nextTop = targetCenterY;
        snapCenterY = true;
      }
      if (Math.abs(nextLeft - 12) <= SNAP_THRESHOLD_PX) nextLeft = 12;
      if (Math.abs(nextLeft - (currentMaxLeft - 12)) <= SNAP_THRESHOLD_PX) {
        nextLeft = currentMaxLeft - 12;
      }
      if (Math.abs(nextTop - 12) <= SNAP_THRESHOLD_PX) nextTop = 12;
      if (Math.abs(nextTop - (currentMaxTop - 12)) <= SNAP_THRESHOLD_PX) {
        nextTop = currentMaxTop - 12;
      }
    }

    setGuideState({ centerX: snapCenterX, centerY: snapCenterY });
    const clampedLeft = clamp(nextLeft, 0, currentMaxLeft);
    const clampedTop = clamp(nextTop, 0, currentMaxTop);

    setDraft((prev) => ({
      ...prev,
      relativeX: currentMaxLeft > 0 ? Number((clampedLeft / currentMaxLeft).toFixed(4)) : 0,
      relativeY: currentMaxTop > 0 ? Number((clampedTop / currentMaxTop).toFixed(4)) : 0,
    }));
  }

  function handlePointerUp() {
    dragOffsetRef.current = null;
    setDragging(false);
    setGuideState({ centerX: false, centerY: false });
  }

  function handleSave() {
    try {
      localStorage.setItem(HUD_STORAGE_KEY, JSON.stringify(draft));
    } catch {
      // Ignore storage errors
    }
    setSaved(draft);
    setSaveNotice(true);
    window.setTimeout(() => setSaveNotice(false), 1800);
  }

  function handleCancel() {
    setDraft(saved);
  }

  function handleResetPosition() {
    setDraft((prev) => ({
      ...prev,
      relativeX: DEFAULT_HUD.relativeX,
      relativeY: DEFAULT_HUD.relativeY,
    }));
  }

  const bgAlpha = draft.showBackground ? draft.bgOpacityPercent / 100 : 0;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl sm:text-[28px] font-semibold tracking-tight text-[#E6EDF3]">
            HUD Editor & Display Modes
          </h1>
          <p className="mt-1 text-sm text-[#8B949E]">
            Drag the HUD anywhere inside the viewport. Position uses relative coordinates (0–100%) so layout stays consistent across screen sizes and GUI scales.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={handleResetPosition}
            className="inline-flex items-center gap-1.5 rounded-md border border-[#303B4E] bg-[#1B2330] px-3 py-1.5 text-xs font-medium text-[#CBD5E1] hover:bg-[#242F40] transition-colors cursor-pointer whitespace-nowrap"
          >
            <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
            Reset Position
          </button>
          <button
            type="button"
            onClick={handleCancel}
            disabled={!isDirty}
            className="inline-flex items-center gap-1.5 rounded-md border border-[#303B4E] bg-[#1B2330] px-3 py-1.5 text-xs font-medium text-[#CBD5E1] hover:bg-[#242F40] disabled:opacity-45 transition-colors cursor-pointer whitespace-nowrap"
          >
            <Undo2 className="h-3.5 w-3.5" aria-hidden="true" />
            Cancel
          </button>
          <button
            type="button"
            onClick={handleSave}
            className="inline-flex items-center gap-1.5 rounded-md bg-[#E0A639] px-3.5 py-1.5 text-xs font-semibold text-[#0C1016] hover:bg-[#F0B84B] transition-colors cursor-pointer whitespace-nowrap"
          >
            <Check className="h-3.5 w-3.5" aria-hidden="true" />
            {saveNotice ? 'Saved' : 'Save Layout'}
          </button>
        </div>
      </div>

      {/* Appearance & Content Controls */}
      <div className="grid grid-cols-1 gap-5 rounded-lg border border-[#232C3B] bg-[#131922] p-5 lg:grid-cols-12">
        <div className="space-y-3 lg:col-span-5">
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setDraft((prev) => ({ ...prev, enabled: !prev.enabled }))}
              className={`rounded-md border px-3 py-1.5 text-xs font-medium transition-colors cursor-pointer whitespace-nowrap ${
                draft.enabled
                  ? 'border-[#4ADE80]/40 bg-[#14231A] text-[#4ADE80]'
                  : 'border-[#303B4E] bg-[#1B2330] text-[#94A3B8]'
              }`}
            >
              HUD: {draft.enabled ? 'ON' : 'OFF'}
            </button>

            <div className="flex items-center gap-1 rounded-md border border-[#232C3B] bg-[#0C1016] p-1">
              {COUNT_OPTIONS.map((n) => (
                <button
                  key={n}
                  type="button"
                  onClick={() => setDraft((prev) => ({ ...prev, itemCount: n }))}
                  className={`rounded px-2.5 py-1 font-mono text-xs transition-colors cursor-pointer whitespace-nowrap ${
                    draft.itemCount === n
                      ? 'bg-[#1D2736] text-[#E0A639]'
                      : 'text-[#8B949E] hover:text-[#E6EDF3]'
                  }`}
                >
                  Top {n}
                </button>
              ))}
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-4 pt-1 text-xs text-[#CBD5E1]">
            <label className="inline-flex items-center gap-2 cursor-pointer whitespace-nowrap">
              <input
                type="checkbox"
                checked={draft.showBackground}
                onChange={(e) =>
                  setDraft((prev) => ({ ...prev, showBackground: e.target.checked }))
                }
                className="accent-[#E0A639]"
              />
              Show Background
            </label>
            <label className="inline-flex items-center gap-2 cursor-pointer whitespace-nowrap">
              <input
                type="checkbox"
                checked={draft.snapGuides}
                onChange={(e) =>
                  setDraft((prev) => ({ ...prev, snapGuides: e.target.checked }))
                }
                className="accent-[#E0A639]"
              />
              Alignment Guides
            </label>
            <label className="inline-flex items-center gap-2 cursor-pointer whitespace-nowrap">
              <input
                type="checkbox"
                checked={draft.showPrices}
                onChange={(e) =>
                  setDraft((prev) => ({ ...prev, showPrices: e.target.checked }))
                }
                className="accent-[#E0A639]"
              />
              Show Prices
            </label>
            <label className="inline-flex items-center gap-2 cursor-pointer whitespace-nowrap">
              <input
                type="checkbox"
                checked={draft.showRoi}
                onChange={(e) => setDraft((prev) => ({ ...prev, showRoi: e.target.checked }))}
                className="accent-[#E0A639]"
              />
              Show ROI
            </label>
          </div>
        </div>

        <div className="space-y-2 lg:col-span-3">
          <div className="flex items-center justify-between text-xs">
            <label htmlFor="hud-scale-slider" className="text-[#94A3B8]">
              HUD Scale
            </label>
            <span className="font-mono tabular-nums text-[#E6EDF3]">
              {Math.round(draft.scale * 100)}%
            </span>
          </div>
          <input
            id="hud-scale-slider"
            type="range"
            min="0.5"
            max="2.0"
            step="0.05"
            value={draft.scale}
            onChange={(e) =>
              setDraft((prev) => ({ ...prev, scale: Number(e.target.value) }))
            }
            className="w-full accent-[#E0A639]"
          />
          <div className="flex justify-between font-mono text-[10px] text-[#64748B]">
            <span>50%</span>
            <span>100%</span>
            <span>200%</span>
          </div>
        </div>

        <div className="space-y-2 lg:col-span-4">
          <div className="flex items-center justify-between text-xs">
            <label htmlFor="hud-bg-opacity-slider" className="text-[#94A3B8]">
              Background Opacity (text stays opaque)
            </label>
            <span className="font-mono tabular-nums text-[#E6EDF3]">
              {draft.showBackground ? `${draft.bgOpacityPercent}%` : 'Hidden'}
            </span>
          </div>
          <input
            id="hud-bg-opacity-slider"
            type="range"
            min="0"
            max="100"
            step="1"
            disabled={!draft.showBackground}
            value={draft.bgOpacityPercent}
            onChange={(e) =>
              setDraft((prev) => ({
                ...prev,
                bgOpacityPercent: Number(e.target.value),
              }))
            }
            className="w-full accent-[#E0A639] disabled:opacity-40"
          />
          <div className="flex justify-between font-mono text-[10px] text-[#64748B]">
            <span>0% (Clear)</span>
            <span>Rel X: {(draft.relativeX * 100).toFixed(1)}%</span>
            <span>Rel Y: {(draft.relativeY * 100).toFixed(1)}%</span>
          </div>
        </div>
      </div>

      {/* Interactive Free-Form Drag Viewport */}
      <div
        ref={stageRef}
        className="relative h-[380px] w-full overflow-hidden rounded-lg border border-[#232C3B] bg-gradient-to-b from-[#172130] via-[#101722] to-[#0B0F16] select-none touch-none"
      >
        {/* Optional alignment guide lines */}
        {draft.snapGuides && (
          <>
            <div
              className={`pointer-events-none absolute inset-y-0 left-1/2 w-px -translate-x-1/2 transition-colors ${
                guideState.centerX
                  ? 'bg-[#E0A639]/80'
                  : dragging
                    ? 'bg-[#475569]/40'
                    : 'bg-[#475569]/15'
              }`}
              aria-hidden="true"
            />
            <div
              className={`pointer-events-none absolute inset-x-0 top-1/2 h-px -translate-y-1/2 transition-colors ${
                guideState.centerY
                  ? 'bg-[#E0A639]/80'
                  : dragging
                    ? 'bg-[#475569]/40'
                    : 'bg-[#475569]/15'
              }`}
              aria-hidden="true"
            />
          </>
        )}

        {/* Crosshair hint in center */}
        <div
          className="pointer-events-none absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 font-mono text-lg text-[#475569]/60 select-none"
          aria-hidden="true"
        >
          +
        </div>

        {/* Draggable Live HUD Box */}
        {draft.enabled ? (
          <div
            ref={hudRef}
            onPointerDown={handlePointerDown}
            onPointerMove={handlePointerMove}
            onPointerUp={handlePointerUp}
            onPointerCancel={handlePointerUp}
            style={{
              left: `${pixelLeft}px`,
              top: `${pixelTop}px`,
              transform: `scale(${draft.scale})`,
              transformOrigin: 'top left',
              backgroundColor: `rgba(13, 17, 23, ${bgAlpha})`,
              borderColor: dragging
                ? 'rgba(224, 166, 57, 0.85)'
                : draft.showBackground && draft.bgOpacityPercent > 0
                  ? 'rgba(35, 44, 59, 0.9)'
                  : 'rgba(148, 163, 184, 0.25)',
            }}
            className="absolute max-w-[92%] rounded border px-3 py-2 font-mono text-[11px] leading-[1.55] shadow-lg cursor-grab active:cursor-grabbing"
          >
            <div className="mb-1 flex items-center justify-between gap-4 font-semibold text-[#E0A639]">
              <span className="inline-flex items-center gap-1.5">
                <Move className="h-3 w-3 opacity-80" aria-hidden="true" />
                BazaarFlip Top {draft.itemCount}
              </span>
              <span className="text-[10px] font-normal text-[#94A3B8]">
                {lastUpdated ? formatTime(lastUpdated) : 'loading'}
                {isStale ? ' (Stale)' : ''}
              </span>
            </div>
            {visibleFlips.length === 0 ? (
              <div className="text-[#E6EDF3]">Loading Bazaar API...</div>
            ) : (
              <div className="space-y-0.5 tabular-nums">
                {visibleFlips.map((flip, idx) => (
                  <div key={flip.productId} className="whitespace-nowrap text-[#E6EDF3]">
                    <span className="text-[#94A3B8]">{idx + 1}.</span>{' '}
                    <span>
                      {flip.displayName.length > 18
                        ? `${flip.displayName.slice(0, 17)}…`
                        : flip.displayName}
                    </span>{' '}
                    <span className="text-[#4ADE80]">
                      +{formatCoins(flip.estimatedTotalProfit)}
                    </span>
                    {draft.showRoi && (
                      <span className="text-[#4ADE80]">
                        {' '}
                        ({formatPercent(flip.roiPercent, 1)})
                      </span>
                    )}
                    {draft.showPrices && (
                      <span className="text-[#CBD5E1]">
                        {' '}
                        {formatCoins(flip.targetBuyOrderPrice)}/
                        {formatCoins(flip.targetSellOfferPrice)}
                      </span>
                    )}
                  </div>
                ))}
              </div>
            )}
          </div>
        ) : (
          <div className="absolute inset-0 flex items-center justify-center text-xs text-[#64748B]">
            On-screen HUD is disabled — toggle HUD ON above or open the HUD Editor inside the mod.
          </div>
        )}

        <div className="pointer-events-none absolute bottom-2.5 right-3 font-mono text-[10px] text-[#64748B]">
          Drag HUD to position · stays within viewport bounds
        </div>
      </div>

      {/* Chat View Output Preview */}
      <div className="rounded-lg border border-[#232C3B] bg-[#131922] p-5">
        <div className="flex flex-wrap items-center justify-between gap-2 mb-3">
          <h2 className="font-display text-base font-semibold text-[#E6EDF3]">
            Chat View Output (/bazaarflip chat {draft.itemCount})
          </h2>
          <span className="font-mono text-xs text-[#8B949E]">
            In-game editor: Press B → Edit HUD Position
          </span>
        </div>
        <div className="rounded border border-[#232C3B] bg-[#0C1016] p-3.5 font-mono text-[12px] leading-[1.65] tabular-nums overflow-x-auto">
          <div className="font-semibold text-[#E0A639]">
            Top {visibleFlips.length || draft.itemCount} Bazaar Flips (Budget{' '}
            {formatCoins(budget)}, Tax {taxPercent}%):
          </div>
          {visibleFlips.length === 0 ? (
            <div className="text-[#8B949E]">
              [BazaarFlip] Still loading official Bazaar API data...
            </div>
          ) : (
            visibleFlips.map((f, i) => (
              <div key={f.productId} className="whitespace-nowrap">
                <span className="text-[#64748B]">{i + 1}. </span>
                <span className="text-[#E6EDF3]">{f.displayName}</span>
                <span className="text-[#4ADE80]">
                  {'  '}+{formatCoins(f.estimatedTotalProfit)} ({formatPercent(f.roiPercent, 1)})
                </span>
                <span className="text-[#64748B]">
                  {'  '}
                  {formatCoins(f.targetBuyOrderPrice)}/{formatCoins(f.targetSellOfferPrice)} x
                  {formatCompactInt(f.recommendedQuantity)}
                </span>
              </div>
            ))
          )}
          <div className="text-[#64748B] mt-1">
            Tip: Press B or run /bazaarflip for full buy/sell orders, My Orders, and HUD settings.
          </div>
        </div>
      </div>
    </div>
  );
}
