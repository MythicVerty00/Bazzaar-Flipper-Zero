import type { FlipCandidate } from '../types/bazaar.ts';
import { formatCoins, formatCompactInt, formatPercent } from '../lib/format.ts';

interface FlipTableProps {
  flips: FlipCandidate[];
  loading: boolean;
  error: string | null;
  selectedId: string | null;
  onSelect: (productId: string) => void;
  onRetry: () => void;
}

export function FlipTable({
  flips,
  loading,
  error,
  selectedId,
  onSelect,
  onRetry,
}: FlipTableProps) {
  if (error && flips.length === 0) {
    return (
      <div className="rounded-lg border border-[#3B2326] bg-[#161215] px-6 py-10 text-center">
        <p className="text-sm font-medium text-[#FCA5A5]">
          Could not load official Hypixel Bazaar data
        </p>
        <p className="mt-1.5 text-xs text-[#94A3B8]">{error}</p>
        <button
          type="button"
          onClick={onRetry}
          className="mt-4 rounded-md border border-[#334155] bg-[#1B2330] px-4 py-2 text-xs font-medium text-[#E6EDF3] hover:bg-[#242F40] transition-colors cursor-pointer whitespace-nowrap"
        >
          Retry Fetch
        </button>
      </div>
    );
  }

  return (
    <div className="overflow-x-auto rounded-lg border border-[#232C3B] bg-[#131922]">
      <table className="w-full min-w-[920px] border-collapse text-left text-[13px]">
        <thead>
          <tr className="border-b border-[#232C3B] bg-[#0F141C] text-[12px] font-medium text-[#8B949E]">
            <th className="w-10 px-3 py-2.5 text-right">#</th>
            <th className="px-3 py-2.5">Product</th>
            <th className="px-3 py-2.5 text-right">Buy Order / Sell Offer</th>
            <th className="px-3 py-2.5 text-right">Qty</th>
            <th className="px-3 py-2.5 text-right">Est. Net Profit</th>
            <th className="px-3 py-2.5 text-right">Net ROI</th>
            <th className="px-3 py-2.5 text-right">7d Vol (Buy / Sell)</th>
            <th className="px-3 py-2.5 text-right">Liquidity Factor</th>
            <th className="px-4 py-2.5 text-right">Score</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-[#1D2532]">
          {loading && flips.length === 0 ? (
            Array.from({ length: 10 }).map((_, idx) => (
              <tr key={idx} className="h-[42px]">
                <td className="px-3 py-2.5" colSpan={9}>
                  <div className="h-4 w-full animate-pulse rounded bg-[#1B2330]" />
                </td>
              </tr>
            ))
          ) : flips.length === 0 ? (
            <tr>
              <td colSpan={9} className="px-4 py-12 text-center text-sm text-[#8B949E]">
                No profitable flips match your current budget, tax, or search filter. Try raising the investment budget or clearing the search query.
              </td>
            </tr>
          ) : (
            flips.map((flip, index) => {
              const isSelected = selectedId === flip.productId;
              const penaltyLabel =
                flip.liquidityPenaltyFactor >= 0.85
                  ? 'Deep'
                  : flip.liquidityPenaltyFactor >= 0.5
                    ? 'Moderate'
                    : 'Thin';
              const penaltyColor =
                flip.liquidityPenaltyFactor >= 0.85
                  ? 'text-[#CBD5E1]'
                  : flip.liquidityPenaltyFactor >= 0.5
                    ? 'text-[#FBBF24]'
                    : 'text-[#F87171]';

              return (
                <tr
                  key={flip.productId}
                  onClick={() => onSelect(flip.productId)}
                  className={`h-[44px] cursor-pointer transition-colors ${
                    isSelected ? 'bg-[#1D2736]' : 'hover:bg-[#18202C]'
                  }`}
                >
                  <td className="px-3 py-2.5 text-right font-mono tabular-nums text-[#64748B]">
                    {index + 1}
                  </td>
                  <td className="px-3 py-2.5">
                    <div className="font-medium text-[#E6EDF3] leading-tight">
                      {flip.displayName}
                    </div>
                    <div className="font-mono text-[11px] text-[#7D8590] leading-tight mt-0.5">
                      {flip.productId}
                    </div>
                  </td>
                  <td className="px-3 py-2.5 text-right font-mono tabular-nums text-[#CBD5E1]">
                    <span>{formatCoins(flip.targetBuyOrderPrice)}</span>
                    <span className="mx-1.5 text-[#475569]">/</span>
                    <span>{formatCoins(flip.targetSellOfferPrice)}</span>
                  </td>
                  <td className="px-3 py-2.5 text-right font-mono tabular-nums text-[#CBD5E1]">
                    {formatCompactInt(flip.recommendedQuantity)}
                  </td>
                  <td className="px-3 py-2.5 text-right font-mono tabular-nums font-medium text-[#4ADE80]">
                    +{formatCoins(flip.estimatedTotalProfit)}
                  </td>
                  <td className="px-3 py-2.5 text-right font-mono tabular-nums text-[#4ADE80]">
                    {formatPercent(flip.roiPercent, 1)}
                  </td>
                  <td className="px-3 py-2.5 text-right font-mono tabular-nums text-[#94A3B8]">
                    <span>{formatCompactInt(flip.sellMovingWeek)}</span>
                    <span className="mx-1.5 text-[#475569]">/</span>
                    <span>{formatCompactInt(flip.buyMovingWeek)}</span>
                  </td>
                  <td className={`px-3 py-2.5 text-right font-mono tabular-nums ${penaltyColor}`}>
                    <span>{formatPercent(flip.liquidityPenaltyFactor * 100, 0)}</span>
                    <span className="ml-1.5 font-sans text-[11px] text-[#8B949E]">
                      {penaltyLabel}
                    </span>
                  </td>
                  <td className="px-4 py-2.5 text-right font-mono tabular-nums font-semibold text-[#E0A639]">
                    {flip.finalScore.toFixed(1)}
                  </td>
                </tr>
              );
            })
          )}
        </tbody>
      </table>
    </div>
  );
}
