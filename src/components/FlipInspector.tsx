import { useState } from 'react';
import { Check, Copy } from 'lucide-react';
import type { FlipCandidate, ScoringConfig } from '../types/bazaar.ts';
import { formatCoins, formatCompactInt, formatExactCoins, formatPercent } from '../lib/format.ts';

interface FlipInspectorProps {
  flip: FlipCandidate;
  config: ScoringConfig;
}

export function FlipInspector({ flip, config }: FlipInspectorProps) {
  const [copied, setCopied] = useState(false);

  const weightSum = config.weightMargin + config.weightBuyActivity + config.weightSellActivity;
  const wMargin = weightSum > 0 ? Math.round((config.weightMargin / weightSum) * 100) : 40;
  const wBuy = weightSum > 0 ? Math.round((config.weightBuyActivity / weightSum) * 100) : 30;
  const wSell = weightSum > 0 ? Math.round((config.weightSellActivity / weightSum) * 100) : 30;

  async function handleCopyId() {
    try {
      await navigator.clipboard.writeText(flip.productId);
      setCopied(true);
      setTimeout(() => setCopied(false), 1600);
    } catch {
      setCopied(false);
    }
  }

  return (
    <section
      className="rounded-lg border border-[#232C3B] bg-[#131922] p-5 sm:p-6"
      aria-label={`Details for ${flip.displayName}`}
    >
      <div className="flex flex-wrap items-start justify-between gap-4 border-b border-[#1F2937] pb-4">
        <div>
          <h2 className="font-display text-xl font-semibold tracking-tight text-[#E6EDF3]">
            {flip.displayName}
          </h2>
          <p className="mt-1 font-mono text-xs text-[#8B949E]">
            {flip.productId} · Capital Used {formatCoins(flip.capitalUsed)} · Net Profit/Unit{' '}
            {formatExactCoins(flip.netProfitPerUnit)} coins
          </p>
        </div>
        <button
          type="button"
          onClick={handleCopyId}
          className="inline-flex items-center gap-1.5 rounded-md border border-[#303B4E] bg-[#1B2330] px-3 py-1.5 text-xs font-medium text-[#E6EDF3] hover:bg-[#242F40] transition-colors cursor-pointer whitespace-nowrap shrink-0"
        >
          {copied ? (
            <>
              <Check className="h-3.5 w-3.5 text-[#4ADE80]" aria-hidden="true" />
              Copied ID
            </>
          ) : (
            <>
              <Copy className="h-3.5 w-3.5 text-[#94A3B8]" aria-hidden="true" />
              Copy Item ID
            </>
          )}
        </button>
      </div>

      <div className="mt-5 grid grid-cols-1 gap-8 lg:grid-cols-3">
        {/* Column 1: Score Breakdown */}
        <div>
          <h3 className="text-xs font-medium text-[#94A3B8]">
            Score Breakdown ({wMargin} / {wBuy} / {wSell})
          </h3>
          <dl className="mt-3 space-y-2.5 text-[13px]">
            <div className="flex items-center justify-between gap-4">
              <dt className="text-[#CBD5E1]">Net Profit Margin ({wMargin}%)</dt>
              <dd className="font-mono tabular-nums text-[#E6EDF3]">{flip.marginScore.toFixed(1)}</dd>
            </div>
            <div className="flex items-center justify-between gap-4">
              <dt className="text-[#CBD5E1]">Buy-Side Activity ({wBuy}%)</dt>
              <dd className="font-mono tabular-nums text-[#E6EDF3]">{flip.buyActivityScore.toFixed(1)}</dd>
            </div>
            <div className="flex items-center justify-between gap-4">
              <dt className="text-[#CBD5E1]">Sell-Side Activity ({wSell}%)</dt>
              <dd className="font-mono tabular-nums text-[#E6EDF3]">{flip.sellActivityScore.toFixed(1)}</dd>
            </div>
            <div className="border-t border-[#1F2937] pt-2.5 flex items-center justify-between gap-4">
              <dt className="text-[#94A3B8]">Raw Balanced Score</dt>
              <dd className="font-mono tabular-nums text-[#CBD5E1]">{flip.rawBalancedScore.toFixed(1)}</dd>
            </div>
            <div className="flex items-center justify-between gap-4">
              <dt className="text-[#94A3B8]">Liquidity Factor</dt>
              <dd className="font-mono tabular-nums text-[#CBD5E1]">
                {flip.liquidityPenaltyFactor.toFixed(2)}× (
                {Number.isFinite(flip.liquidityRatio)
                  ? `${formatPercent(flip.liquidityRatio * 100, 1)} of daily vol`
                  : 'no flow'}
                )
              </dd>
            </div>
            <div className="flex items-center justify-between gap-4 pt-1">
              <dt className="font-medium text-[#E6EDF3]">Final Score</dt>
              <dd className="font-mono tabular-nums font-semibold text-[#E0A639]">
                {flip.finalScore.toFixed(1)}
              </dd>
            </div>
          </dl>
        </div>

        {/* Column 2: Official quick_status metrics */}
        <div>
          <h3 className="text-xs font-medium text-[#94A3B8]">
            Official quick_status Fields
          </h3>
          <dl className="mt-3 space-y-2.5 text-[13px]">
            <div className="flex items-center justify-between gap-4">
              <dt className="text-[#CBD5E1]">sellMovingWeek (into Buy Orders)</dt>
              <dd className="font-mono tabular-nums text-[#E6EDF3]">
                {formatCompactInt(flip.sellMovingWeek)}
              </dd>
            </div>
            <div className="flex items-center justify-between gap-4">
              <dt className="text-[#CBD5E1]">buyMovingWeek (from Sell Offers)</dt>
              <dd className="font-mono tabular-nums text-[#E6EDF3]">
                {formatCompactInt(flip.buyMovingWeek)}
              </dd>
            </div>
            <div className="flex items-center justify-between gap-4">
              <dt className="text-[#CBD5E1]">sellVolume (Buy Order Book)</dt>
              <dd className="font-mono tabular-nums text-[#E6EDF3]">
                {formatCompactInt(flip.sellVolume)}
              </dd>
            </div>
            <div className="flex items-center justify-between gap-4">
              <dt className="text-[#CBD5E1]">buyVolume (Sell Offer Book)</dt>
              <dd className="font-mono tabular-nums text-[#E6EDF3]">
                {formatCompactInt(flip.buyVolume)}
              </dd>
            </div>
            <div className="flex items-center justify-between gap-4">
              <dt className="text-[#CBD5E1]">Active Orders (sellOrders / buyOrders)</dt>
              <dd className="font-mono tabular-nums text-[#E6EDF3]">
                {flip.sellOrders} / {flip.buyOrders}
              </dd>
            </div>
            <div className="flex items-center justify-between gap-4">
              <dt className="text-[#94A3B8]">Est. Daily Coin Flow (7d avg)</dt>
              <dd className="font-mono tabular-nums text-[#CBD5E1]">
                {formatCoins(Math.min(flip.dailyBuyFillCoins, flip.dailySellFillCoins))}
              </dd>
            </div>
          </dl>
        </div>

        {/* Column 3: Top Order Book Depth */}
        <div>
          <h3 className="text-xs font-medium text-[#94A3B8]">
            Top Order Book Depth
          </h3>
          <div className="mt-3 grid grid-cols-2 gap-4 text-[12px]">
            <div>
              <div className="mb-1.5 text-[#8B949E]">Buy Orders (sell_summary)</div>
              <div className="space-y-1 font-mono tabular-nums">
                {flip.sellSummary.slice(0, 5).map((lvl, idx) => (
                  <div key={idx} className="flex items-center justify-between text-[#CBD5E1]">
                    <span>{formatExactCoins(lvl.pricePerUnit)}</span>
                    <span className="text-[#7D8590]">{formatCompactInt(lvl.amount)}</span>
                  </div>
                ))}
                {flip.sellSummary.length === 0 && (
                  <div className="text-[#64748B]">No entries</div>
                )}
              </div>
            </div>
            <div>
              <div className="mb-1.5 text-[#8B949E]">Sell Offers (buy_summary)</div>
              <div className="space-y-1 font-mono tabular-nums">
                {flip.buySummary.slice(0, 5).map((lvl, idx) => (
                  <div key={idx} className="flex items-center justify-between text-[#CBD5E1]">
                    <span>{formatExactCoins(lvl.pricePerUnit)}</span>
                    <span className="text-[#7D8590]">{formatCompactInt(lvl.amount)}</span>
                  </div>
                ))}
                {flip.buySummary.length === 0 && (
                  <div className="text-[#64748B]">No entries</div>
                )}
              </div>
            </div>
          </div>
          <p className="mt-4 text-[11px] leading-relaxed text-[#7D8590]">
            Target manual prices: Buy Order at{' '}
            <span className="font-mono text-[#CBD5E1]">
              {formatExactCoins(flip.targetBuyOrderPrice)}
            </span>{' '}
            and Sell Offer at{' '}
            <span className="font-mono text-[#CBD5E1]">
              {formatExactCoins(flip.targetSellOfferPrice)}
            </span>{' '}
            ({config.sellTaxPercent}% sell tax applied). All orders must be placed manually in-game.
          </p>
        </div>
      </div>
    </section>
  );
}
