import { useMemo, useState } from 'react';
import {
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Camera, Download, Trash2 } from 'lucide-react';
import type { FlipCandidate, SnapshotPoint } from '../types/bazaar.ts';
import { formatCoins, formatTime, prettifyProductId } from '../lib/format.ts';

interface SnapshotsViewProps {
  snapshots: SnapshotPoint[];
  topFlips: FlipCandidate[];
  onCaptureNow: () => void;
  onClearSnapshots: () => void;
  capturing: boolean;
}

export function SnapshotsView({
  snapshots,
  topFlips,
  onCaptureNow,
  onClearSnapshots,
  capturing,
}: SnapshotsViewProps) {
  const availableIds = useMemo(() => {
    const ids = new Set<string>();
    for (const flip of topFlips) ids.add(flip.productId);
    if (snapshots.length > 0) {
      for (const id of Object.keys(snapshots[snapshots.length - 1].items).slice(0, 40)) {
        ids.add(id);
      }
    }
    return Array.from(ids);
  }, [snapshots, topFlips]);

  const [selectedProductId, setSelectedProductId] = useState<string>(
    availableIds[0] ?? 'ENCHANTED_DIAMOND'
  );

  const activeId = availableIds.includes(selectedProductId)
    ? selectedProductId
    : availableIds[0] ?? '';

  const chartData = useMemo(() => {
    if (!activeId) return [];
    return snapshots
      .map((snap) => {
        const entry = snap.items[activeId];
        if (!entry) return null;
        return {
          time: formatTime(snap.capturedAt),
          buyOrder: Number(entry.sellPrice.toFixed(2)),
          sellOffer: Number(entry.buyPrice.toFixed(2)),
        };
      })
      .filter((pt): pt is { time: string; buyOrder: number; sellOffer: number } => pt !== null);
  }, [snapshots, activeId]);

  function handleExportJson() {
    const blob = new Blob([JSON.stringify(snapshots, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `bazaarflipper-snapshots-${Date.now()}.json`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-semibold tracking-tight text-[#E6EDF3]">
            Price Snapshots
          </h1>
          <p className="mt-1 text-sm text-[#8B949E]">
            Periodic snapshots saved locally in your browser (mirroring{' '}
            <span className="font-mono text-xs text-[#CBD5E1]">
              config/bazaarflipper/snapshots/
            </span>{' '}
            in the Fabric mod).
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={onCaptureNow}
            disabled={capturing}
            className="inline-flex items-center gap-1.5 rounded-md border border-[#303B4E] bg-[#1B2330] px-3.5 py-2 text-xs font-medium text-[#E6EDF3] hover:bg-[#242F40] disabled:opacity-60 transition-colors cursor-pointer whitespace-nowrap"
          >
            <Camera className="h-3.5 w-3.5" aria-hidden="true" />
            {capturing ? 'Saving' : 'Save Snapshot Now'}
          </button>
          <button
            type="button"
            onClick={handleExportJson}
            disabled={snapshots.length === 0}
            className="inline-flex items-center gap-1.5 rounded-md border border-[#303B4E] bg-[#131922] px-3.5 py-2 text-xs font-medium text-[#CBD5E1] hover:bg-[#1B2330] disabled:opacity-40 transition-colors cursor-pointer whitespace-nowrap"
          >
            <Download className="h-3.5 w-3.5" aria-hidden="true" />
            Export JSON
          </button>
          <button
            type="button"
            onClick={onClearSnapshots}
            disabled={snapshots.length === 0}
            className="inline-flex items-center gap-1.5 rounded-md border border-[#3B2326] bg-[#161215] px-3.5 py-2 text-xs font-medium text-[#FCA5A5] hover:bg-[#22171A] disabled:opacity-40 transition-colors cursor-pointer whitespace-nowrap"
          >
            <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
            Clear
          </button>
        </div>
      </div>

      {/* Price Chart */}
      <div className="rounded-lg border border-[#232C3B] bg-[#131922] p-5">
        <div className="flex flex-wrap items-center justify-between gap-4 mb-5">
          <div className="flex items-center gap-3">
            <label htmlFor="snapshot-item-select" className="text-xs font-medium text-[#8B949E]">
              Track Item
            </label>
            <select
              id="snapshot-item-select"
              value={activeId}
              onChange={(e) => setSelectedProductId(e.target.value)}
              className="rounded-md border border-[#303B4E] bg-[#0C1016] px-3 py-1.5 text-xs text-[#E6EDF3] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639]"
            >
              {availableIds.map((id) => (
                <option key={id} value={id}>
                  {prettifyProductId(id)} ({id})
                </option>
              ))}
            </select>
          </div>
          <div className="flex items-center gap-4 text-xs text-[#94A3B8]">
            <span>Sell Offer (quick_status.buyPrice): Gold</span>
            <span aria-hidden="true">·</span>
            <span>Buy Order (quick_status.sellPrice): Emerald</span>
          </div>
        </div>

        {chartData.length < 2 ? (
          <div className="flex h-[260px] flex-col items-center justify-center rounded border border-dashed border-[#232C3B] text-center px-6">
            <p className="text-sm font-medium text-[#CBD5E1]">
              {snapshots.length === 0
                ? 'No snapshots recorded yet'
                : '1 snapshot recorded — capture another to plot price movement'}
            </p>
            <p className="mt-1 text-xs text-[#7D8590] max-w-md">
              Snapshots are captured automatically whenever the live feed refreshes on your interval, or click Save Snapshot Now above.
            </p>
          </div>
        ) : (
          <div className="h-[280px] w-full">
            <ResponsiveContainer width="100%" height="100%">
              <LineChart data={chartData} margin={{ top: 8, right: 16, bottom: 8, left: 8 }}>
                <CartesianGrid stroke="#1E293B" strokeDasharray="3 3" />
                <XAxis
                  dataKey="time"
                  tick={{ fill: '#8B949E', fontSize: 11 }}
                  stroke="#232C3B"
                />
                <YAxis
                  tick={{ fill: '#8B949E', fontSize: 11 }}
                  stroke="#232C3B"
                  domain={['auto', 'auto']}
                  tickFormatter={(val: number) => formatCoins(val)}
                />
                <Tooltip
                  contentStyle={{
                    backgroundColor: '#0F141C',
                    border: '1px solid #303B4E',
                    borderRadius: '6px',
                    fontSize: '12px',
                    fontFamily: 'JetBrains Mono, monospace',
                  }}
                />
                <Line
                  type="monotone"
                  dataKey="sellOffer"
                  name="Sell Offer"
                  stroke="#E0A639"
                  strokeWidth={2}
                  dot={{ r: 3 }}
                />
                <Line
                  type="monotone"
                  dataKey="buyOrder"
                  name="Buy Order"
                  stroke="#4ADE80"
                  strokeWidth={2}
                  dot={{ r: 3 }}
                />
              </LineChart>
            </ResponsiveContainer>
          </div>
        )}
      </div>

      {/* Snapshot Log Table */}
      <div className="overflow-x-auto rounded-lg border border-[#232C3B] bg-[#131922]">
        <table className="w-full border-collapse text-left text-[13px]">
          <thead>
            <tr className="border-b border-[#232C3B] bg-[#0F141C] text-[12px] font-medium text-[#8B949E]">
              <th className="px-4 py-2.5">Captured</th>
              <th className="px-4 py-2.5">API lastUpdated</th>
              <th className="px-4 py-2.5 text-right">Products Stored</th>
              <th className="px-4 py-2.5 text-right">Tracked Buy / Sell</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[#1D2532]">
            {snapshots.length === 0 ? (
              <tr>
                <td colSpan={4} className="px-4 py-8 text-center text-xs text-[#7D8590]">
                  Captured snapshots will appear here in chronological order.
                </td>
              </tr>
            ) : (
              [...snapshots].reverse().map((snap) => {
                const tracked = activeId ? snap.items[activeId] : undefined;
                return (
                  <tr key={snap.capturedAt} className="h-[40px] hover:bg-[#18202C]">
                    <td className="px-4 py-2 font-mono tabular-nums text-[#E6EDF3]">
                      {formatTime(snap.capturedAt)}
                    </td>
                    <td className="px-4 py-2 font-mono tabular-nums text-[#94A3B8]">
                      {formatTime(snap.apiLastUpdated)}
                    </td>
                    <td className="px-4 py-2 text-right font-mono tabular-nums text-[#CBD5E1]">
                      {snap.productCount}
                    </td>
                    <td className="px-4 py-2 text-right font-mono tabular-nums text-[#CBD5E1]">
                      {tracked
                        ? `${formatCoins(tracked.sellPrice)} / ${formatCoins(tracked.buyPrice)}`
                        : '—'}
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
