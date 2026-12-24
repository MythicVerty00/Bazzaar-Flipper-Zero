import { useState } from 'react';
import type { FlipCandidate } from '../types/bazaar.ts';
import { formatCoins, formatCompactInt, formatPercent, formatTime } from '../lib/format.ts';

type HudAnchor = 'top-left' | 'top-right' | 'bottom-left' | 'bottom-right';
const COUNT_OPTIONS = [1, 3, 5, 10] as const;
const ANCHOR_OPTIONS: { id: HudAnchor; label: string }[] = [
  { id: 'top-left', label: 'Top-Left' },
  { id: 'top-right', label: 'Top-Right' },
  { id: 'bottom-left', label: 'Bottom-Left' },
  { id: 'bottom-right', label: 'Bottom-Right' },
];

interface HudPreviewViewProps {
  flips: FlipCandidate[];
  lastUpdated: number;
  budget: number;
  taxPercent: number;
}

export function HudPreviewView({ flips, lastUpdated, budget, taxPercent }: HudPreviewViewProps) {
  const [hudEnabled, setHudEnabled] = useState(true);
  const [itemCount, setItemCount] = useState<number>(5);
  const [anchor, setAnchor] = useState<HudAnchor>('top-left');
  const [showPrices, setShowPrices] = useState(true);
  const [showRoi, setShowRoi] = useState(true);

  const visibleFlips = flips.slice(0, itemCount);

  const positionClass =
    anchor === 'top-left'
      ? 'top-4 left-4'
      : anchor === 'top-right'
        ? 'top-4 right-4'
        : anchor === 'bottom-left'
          ? 'bottom-4 left-4'
          : 'bottom-4 right-4';

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-2xl font-semibold tracking-tight text-[#E6EDF3]">
          Display Modes & HUD Preview
        </h1>
        <p className="mt-1 text-sm text-[#8B949E]">
          Preview the live on-screen HUD overlay and optional chat output using current official Bazaar data. All of these controls are built directly into the mod&apos;s Full GUI.
        </p>
      </div>

      {/* Interactive HUD Controls */}
      <div className="flex flex-wrap items-center gap-4 rounded-lg border border-[#232C3B] bg-[#131922] p-4">
        <button
          type="button"
          onClick={() => setHudEnabled((v) => !v)}
          className={`rounded-md border px-3.5 py-1.5 text-xs font-medium transition-colors cursor-pointer whitespace-nowrap ${
            hudEnabled
              ? 'border-[#4ADE80]/40 bg-[#14231A] text-[#4ADE80]'
              : 'border-[#303B4E] bg-[#1B2330] text-[#94A3B8]'
          }`}
        >
          HUD: {hudEnabled ? 'ON' : 'OFF'}
        </button>

        <div className="flex items-center gap-1 rounded-md border border-[#232C3B] bg-[#0C1016] p-1">
          {COUNT_OPTIONS.map((n) => (
            <button
              key={n}
              type="button"
              onClick={() => setItemCount(n)}
              className={`rounded px-2.5 py-1 font-mono text-xs transition-colors cursor-pointer whitespace-nowrap ${
                itemCount === n ? 'bg-[#1D2736] text-[#E0A639]' : 'text-[#8B949E] hover:text-[#E6EDF3]'
              }`}
            >
              Top {n}
            </button>
          ))}
        </div>

        <div className="flex items-center gap-1 rounded-md border border-[#232C3B] bg-[#0C1016] p-1">
          {ANCHOR_OPTIONS.map((opt) => (
            <button
              key={opt.id}
              type="button"
              onClick={() => setAnchor(opt.id)}
              className={`rounded px-2.5 py-1 text-xs transition-colors cursor-pointer whitespace-nowrap ${
                anchor === opt.id ? 'bg-[#1D2736] text-[#E6EDF3]' : 'text-[#8B949E] hover:text-[#E6EDF3]'
              }`}
            >
              {opt.label}
            </button>
          ))}
        </div>

        <label className="inline-flex items-center gap-2 text-xs text-[#CBD5E1] cursor-pointer whitespace-nowrap">
          <input
            type="checkbox"
            checked={showPrices}
            onChange={(e) => setShowPrices(e.target.checked)}
            className="accent-[#E0A639]"
          />
          Show Prices
        </label>

        <label className="inline-flex items-center gap-2 text-xs text-[#CBD5E1] cursor-pointer whitespace-nowrap">
          <input
            type="checkbox"
            checked={showRoi}
            onChange={(e) => setShowRoi(e.target.checked)}
            className="accent-[#E0A639]"
          />
          Show ROI
        </label>
      </div>

      {/* Simulated Minecraft Viewport */}
      <div className="relative h-[320px] w-full overflow-hidden rounded-lg border border-[#232C3B] bg-gradient-to-b from-[#172130] via-[#101722] to-[#0B0F16]">
        {/* Crosshair hint in center */}
        <div
          className="pointer-events-none absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 font-mono text-lg text-[#475569]/60 select-none"
          aria-hidden="true"
        >
          +
        </div>

        {/* Live HUD Box */}
        {hudEnabled ? (
          <div
            className={`absolute ${positionClass} max-w-[92%] rounded border border-[#232C3B] bg-[#0D1117]/85 px-3 py-2 font-mono text-[11px] leading-[1.55] shadow-lg`}
          >
            <div className="mb-1 flex items-center justify-between gap-4 text-[#E0A639] font-semibold">
              <span>BazaarFlip Top {itemCount}</span>
              <span className="text-[10px] font-normal text-[#94A3B8]">
                {lastUpdated ? formatTime(lastUpdated) : 'loading'}
              </span>
            </div>
            {visibleFlips.length === 0 ? (
              <div className="text-[#94A3B8]">Loading Bazaar API...</div>
            ) : (
              <div className="space-y-0.5 tabular-nums">
                {visibleFlips.map((flip, idx) => (
                  <div key={flip.productId} className="whitespace-nowrap text-[#E6EDF3]">
                    <span className="text-[#64748B]">{idx + 1}.</span>{' '}
                    <span>
                      {flip.displayName.length > 18
                        ? `${flip.displayName.slice(0, 17)}…`
                        : flip.displayName}
                    </span>{' '}
                    <span className="text-[#4ADE80]">
                      +{formatCoins(flip.estimatedTotalProfit)}
                    </span>
                    {showRoi && (
                      <span className="text-[#4ADE80]"> ({formatPercent(flip.roiPercent, 1)})</span>
                    )}
                    {showPrices && (
                      <span className="text-[#94A3B8]">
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
            On-screen HUD is disabled — toggle HUD ON above or press your keybind / open the Full GUI in-game.
          </div>
        )}
      </div>

      {/* Chat View Output Preview */}
      <div className="rounded-lg border border-[#232C3B] bg-[#131922] p-5">
        <div className="flex flex-wrap items-center justify-between gap-2 mb-3">
          <h2 className="font-display text-base font-semibold text-[#E6EDF3]">
            Chat View Output (/bazaarflip chat {itemCount})
          </h2>
          <span className="font-mono text-xs text-[#8B949E]">
            Toggle HUD: /bazaarflip hud · Set count: /bazaarflip hud count {itemCount}
          </span>
        </div>
        <div className="rounded border border-[#232C3B] bg-[#0C1016] p-3.5 font-mono text-[12px] leading-[1.65] tabular-nums overflow-x-auto">
          <div className="font-semibold text-[#E0A639]">
            Top {visibleFlips.length || itemCount} Bazaar Flips (Budget {formatCoins(budget)}, Tax{' '}
            {taxPercent}%):
          </div>
          {visibleFlips.length === 0 ? (
            <div className="text-[#8B949E]">[BazaarFlip] Still loading official Bazaar API data...</div>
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
            Tip: Press B or run /bazaarflip for full buy/sell orders and HUD settings.
          </div>
        </div>
      </div>
    </div>
  );
}
