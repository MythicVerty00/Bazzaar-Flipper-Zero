import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { RefreshCw, Search, SlidersHorizontal } from 'lucide-react';
import type { BazaarApiResponse, ScoringConfig, SnapshotPoint } from './types/bazaar.ts';
import { DEFAULT_CONFIG, rankTopFlips } from './lib/scoring.ts';
import { formatCoins, formatTime } from './lib/format.ts';
import { TopBar, type ActiveView } from './components/TopBar.tsx';
import { FlipTable } from './components/FlipTable.tsx';
import { FlipInspector } from './components/FlipInspector.tsx';
import { SnapshotsView } from './components/SnapshotsView.tsx';
import { HudPreviewView } from './components/HudPreviewView.tsx';
import { MyOrdersView } from './components/MyOrdersView.tsx';
import { ModExplorerView } from './components/ModExplorerView.tsx';
import { InstallGuideView } from './components/InstallGuideView.tsx';

const CONFIG_STORAGE_KEY = 'bazaarflipper_config_v1';
const SNAPSHOTS_STORAGE_KEY = 'bazaarflipper_snapshots_v1';
const MAX_BROWSER_SNAPSHOTS = 60;

const BUDGET_PRESETS = [
  { label: '1M', value: 1_000_000 },
  { label: '10M', value: 10_000_000 },
  { label: '50M', value: 50_000_000 },
  { label: '250M', value: 250_000_000 },
];

const TAX_PRESETS = [1.25, 1.125, 1.0];

function loadInitialConfig(): ScoringConfig {
  try {
    const raw = localStorage.getItem(CONFIG_STORAGE_KEY);
    if (!raw) return DEFAULT_CONFIG;
    return { ...DEFAULT_CONFIG, ...JSON.parse(raw) };
  } catch {
    return DEFAULT_CONFIG;
  }
}

function loadInitialSnapshots(): SnapshotPoint[] {
  try {
    const raw = localStorage.getItem(SNAPSHOTS_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function createSnapshotFromResponse(response: BazaarApiResponse): SnapshotPoint {
  const items: SnapshotPoint['items'] = {};
  for (const [id, prod] of Object.entries(response.products)) {
    if (!prod?.quick_status) continue;
    items[id] = {
      buyPrice: prod.quick_status.buyPrice,
      sellPrice: prod.quick_status.sellPrice,
      buyMovingWeek: prod.quick_status.buyMovingWeek,
      sellMovingWeek: prod.quick_status.sellMovingWeek,
    };
  }
  return {
    capturedAt: Date.now(),
    apiLastUpdated: response.lastUpdated,
    productCount: Object.keys(items).length,
    items,
  };
}

export default function App() {
  const [activeView, setActiveView] = useState<ActiveView>('flips');
  const [config, setConfig] = useState<ScoringConfig>(loadInitialConfig);
  const [budgetDraft, setBudgetDraft] = useState<string>(String(Math.round(loadInitialConfig().investmentBudget)));
  const [taxDraft, setTaxDraft] = useState<string>(String(loadInitialConfig().sellTaxPercent));
  const [searchQuery, setSearchQuery] = useState('');
  const [showAdvanced, setShowAdvanced] = useState(false);

  const [apiData, setApiData] = useState<BazaarApiResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [selectedProductId, setSelectedProductId] = useState<string | null>(null);
  const [snapshots, setSnapshots] = useState<SnapshotPoint[]>(loadInitialSnapshots);
  const [downloading, setDownloading] = useState(false);

  const latestFetchRef = useRef<number>(0);

  useEffect(() => {
    try {
      localStorage.setItem(CONFIG_STORAGE_KEY, JSON.stringify(config));
    } catch {
      // Ignore storage quota errors
    }
  }, [config]);

  useEffect(() => {
    try {
      localStorage.setItem(SNAPSHOTS_STORAGE_KEY, JSON.stringify(snapshots));
    } catch {
      // Keep only recent snapshots if storage is constrained
    }
  }, [snapshots]);

  const appendSnapshot = useCallback((data: BazaarApiResponse) => {
    const snap = createSnapshotFromResponse(data);
    setSnapshots((prev) => {
      const next = [...prev, snap];
      return next.length > MAX_BROWSER_SNAPSHOTS
        ? next.slice(next.length - MAX_BROWSER_SNAPSHOTS)
        : next;
    });
  }, []);

  const fetchBazaar = useCallback(
    async (force = false, recordSnapshot = true) => {
      const requestId = ++latestFetchRef.current;
      setRefreshing(true);
      setError(null);
      try {
        const res = await fetch(force ? '/api/bazaar?force=1' : '/api/bazaar');
        if (!res.ok) {
          throw new Error(`API proxy returned HTTP ${res.status}`);
        }
        const data = (await res.json()) as BazaarApiResponse;
        if (requestId !== latestFetchRef.current) return;
        if (!data?.success || !data.products) {
          throw new Error('Official Bazaar API returned an invalid payload');
        }
        setApiData(data);
        if (recordSnapshot) {
          appendSnapshot(data);
        }
      } catch (err) {
        if (requestId !== latestFetchRef.current) return;
        setError(err instanceof Error ? err.message : 'Unable to fetch Bazaar products');
      } finally {
        if (requestId === latestFetchRef.current) {
          setLoading(false);
          setRefreshing(false);
        }
      }
    },
    [appendSnapshot]
  );

  // Initial fetch + periodic polling matching config.refreshIntervalSeconds
  useEffect(() => {
    fetchBazaar(false, true);
    const intervalMs = Math.max(30, config.refreshIntervalSeconds) * 1000;
    const timer = window.setInterval(() => {
      fetchBazaar(true, true);
    }, intervalMs);
    return () => window.clearInterval(timer);
  }, [config.refreshIntervalSeconds, fetchBazaar]);

  const { topFlips, totalEvaluated, totalProfitable } = useMemo(
    () => rankTopFlips(apiData, config, searchQuery),
    [apiData, config, searchQuery]
  );

  const selectedFlip = useMemo(() => {
    if (topFlips.length === 0) return null;
    if (selectedProductId) {
      const found = topFlips.find((f) => f.productId === selectedProductId);
      if (found) return found;
    }
    return topFlips[0];
  }, [topFlips, selectedProductId]);

  const isDataStale = useMemo(() => {
    if (error && apiData) return true;
    if (!apiData?.lastUpdated) return false;
    const staleAfterMs = Math.max(120, config.refreshIntervalSeconds * 3) * 1000;
    return Date.now() - apiData.lastUpdated > staleAfterMs;
  }, [apiData, error, config.refreshIntervalSeconds]);

  function handleBudgetCommit(raw: string) {
    setBudgetDraft(raw);
    const parsed = Number(raw.replace(/[,_\s]/g, ''));
    if (Number.isFinite(parsed) && parsed >= 1_000) {
      setConfig((prev) => ({ ...prev, investmentBudget: parsed }));
    }
  }

  function handleTaxCommit(raw: string) {
    setTaxDraft(raw);
    const parsed = Number(raw.replace(/[%\s]/g, ''));
    if (Number.isFinite(parsed) && parsed >= 0 && parsed <= 25) {
      setConfig((prev) => ({ ...prev, sellTaxPercent: parsed }));
    }
  }

  async function handleDownloadMod() {
    setDownloading(true);
    try {
      const res = await fetch('/api/mod/download');
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'bazaarflipper-fabric-26.2.zip';
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to download mod ZIP');
    } finally {
      setDownloading(false);
    }
  }

  return (
    <div className="min-h-screen bg-[#0C1016] text-[#E6EDF3]">
      <TopBar
        activeView={activeView}
        onChangeView={setActiveView}
        onDownloadMod={handleDownloadMod}
        downloading={downloading}
      />

      <main className="mx-auto max-w-[1360px] px-4 py-6 sm:px-6 sm:py-8">
        {activeView === 'flips' && (
          <div className="space-y-6">
            {/* Compact Workspace Header */}
            <div className="flex flex-wrap items-end justify-between gap-4">
              <div>
                <h1 className="font-display text-2xl sm:text-[28px] font-semibold tracking-tight text-[#E6EDF3] [text-wrap:balance]">
                  Top 10 Bazaar Flip Recommendations
                </h1>
                <p className="mt-1 text-sm text-[#8B949E]">
                  Live official Hypixel Bazaar v2 data · No API key required · Manual orders only
                </p>
              </div>
              <div className="flex items-center gap-2 text-xs font-mono tabular-nums text-[#8B949E]">
                <span>Updated {apiData ? formatTime(apiData.lastUpdated) : 'Pending'}</span>
                <span aria-hidden="true">·</span>
                <span>{snapshots.length} snapshots</span>
              </div>
            </div>

            {/* Summary KPI Strip (unboxed hairline-divided row) */}
            <div className="grid grid-cols-2 divide-y divide-[#232C3B] rounded-lg border border-[#232C3B] bg-[#131922] sm:grid-cols-4 sm:divide-x sm:divide-y-0">
              <div className="px-4 py-3.5">
                <div className="text-xs text-[#8B949E]">Products Scanned</div>
                <div className="mt-1 font-mono text-xl font-semibold tabular-nums text-[#E6EDF3]">
                  {totalEvaluated > 0 ? totalEvaluated.toLocaleString('en-US') : '—'}
                </div>
              </div>
              <div className="px-4 py-3.5">
                <div className="text-xs text-[#8B949E]">Profitable Candidates</div>
                <div className="mt-1 font-mono text-xl font-semibold tabular-nums text-[#E6EDF3]">
                  {totalProfitable > 0 ? totalProfitable.toLocaleString('en-US') : '—'}
                </div>
              </div>
              <div className="px-4 py-3.5">
                <div className="text-xs text-[#8B949E]">#1 Est. Net Profit</div>
                <div className="mt-1 font-mono text-xl font-semibold tabular-nums text-[#4ADE80]">
                  {topFlips[0] ? `+${formatCoins(topFlips[0].estimatedTotalProfit)}` : '—'}
                </div>
              </div>
              <div className="px-4 py-3.5">
                <div className="text-xs text-[#8B949E]">Active Investment Budget</div>
                <div className="mt-1 font-mono text-xl font-semibold tabular-nums text-[#E0A639]">
                  {formatCoins(config.investmentBudget)}
                </div>
              </div>
            </div>

            {/* Controls Toolbar */}
            <div className="flex flex-wrap items-end justify-between gap-4 rounded-lg border border-[#232C3B] bg-[#131922] p-4">
              <div className="flex flex-wrap items-end gap-4">
                <div>
                  <label htmlFor="budget-input" className="block text-xs font-medium text-[#94A3B8] mb-1.5">
                    Investment Budget (coins)
                  </label>
                  <div className="flex items-center gap-1.5">
                    <input
                      id="budget-input"
                      type="text"
                      inputMode="numeric"
                      value={budgetDraft}
                      onChange={(e) => handleBudgetCommit(e.target.value)}
                      className="w-36 rounded-md border border-[#303B4E] bg-[#0C1016] px-3 py-1.5 font-mono text-sm tabular-nums text-[#E6EDF3] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639]"
                    />
                    <div className="hidden sm:flex items-center gap-1 rounded-md bg-[#0C1016] p-1 border border-[#232C3B]">
                      {BUDGET_PRESETS.map((preset) => (
                        <button
                          key={preset.label}
                          type="button"
                          onClick={() => {
                            setBudgetDraft(String(preset.value));
                            setConfig((prev) => ({ ...prev, investmentBudget: preset.value }));
                          }}
                          className={`rounded px-2 py-1 font-mono text-[11px] font-medium transition-colors cursor-pointer whitespace-nowrap ${
                            config.investmentBudget === preset.value
                              ? 'bg-[#1D2736] text-[#E0A639]'
                              : 'text-[#8B949E] hover:text-[#E6EDF3]'
                          }`}
                        >
                          {preset.label}
                        </button>
                      ))}
                    </div>
                  </div>
                </div>

                <div>
                  <label htmlFor="tax-input" className="block text-xs font-medium text-[#94A3B8] mb-1.5">
                    Sell Tax (%)
                  </label>
                  <div className="flex items-center gap-1.5">
                    <input
                      id="tax-input"
                      type="text"
                      inputMode="decimal"
                      value={taxDraft}
                      onChange={(e) => handleTaxCommit(e.target.value)}
                      className="w-20 rounded-md border border-[#303B4E] bg-[#0C1016] px-3 py-1.5 font-mono text-sm tabular-nums text-[#E6EDF3] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639]"
                    />
                    <div className="hidden md:flex items-center gap-1 rounded-md bg-[#0C1016] p-1 border border-[#232C3B]">
                      {TAX_PRESETS.map((tax) => (
                        <button
                          key={tax}
                          type="button"
                          onClick={() => {
                            setTaxDraft(String(tax));
                            setConfig((prev) => ({ ...prev, sellTaxPercent: tax }));
                          }}
                          className={`rounded px-2 py-1 font-mono text-[11px] font-medium transition-colors cursor-pointer whitespace-nowrap ${
                            config.sellTaxPercent === tax
                              ? 'bg-[#1D2736] text-[#E0A639]'
                              : 'text-[#8B949E] hover:text-[#E6EDF3]'
                          }`}
                        >
                          {tax}%
                        </button>
                      ))}
                    </div>
                  </div>
                </div>

                <div>
                  <label htmlFor="search-input" className="block text-xs font-medium text-[#94A3B8] mb-1.5">
                    Filter Item
                  </label>
                  <div className="relative">
                    <Search className="pointer-events-none absolute left-2.5 top-2 h-4 w-4 text-[#64748B]" aria-hidden="true" />
                    <input
                      id="search-input"
                      type="text"
                      placeholder="Search product..."
                      value={searchQuery}
                      onChange={(e) => setSearchQuery(e.target.value)}
                      className="w-48 rounded-md border border-[#303B4E] bg-[#0C1016] pl-8 pr-3 py-1.5 text-sm text-[#E6EDF3] placeholder:text-[#64748B] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639]"
                    />
                  </div>
                </div>
              </div>

              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => setShowAdvanced((v) => !v)}
                  className={`inline-flex items-center gap-1.5 rounded-md border px-3 py-2 text-xs font-medium transition-colors cursor-pointer whitespace-nowrap ${
                    showAdvanced
                      ? 'border-[#E0A639]/50 bg-[#1D2736] text-[#E0A639]'
                      : 'border-[#303B4E] bg-[#1B2330] text-[#CBD5E1] hover:bg-[#242F40]'
                  }`}
                >
                  <SlidersHorizontal className="h-3.5 w-3.5" aria-hidden="true" />
                  Weights & Penalty
                </button>
                <button
                  type="button"
                  onClick={() => fetchBazaar(true, true)}
                  disabled={refreshing}
                  className="inline-flex items-center gap-1.5 rounded-md border border-[#303B4E] bg-[#1B2330] px-3 py-2 text-xs font-medium text-[#E6EDF3] hover:bg-[#242F40] disabled:opacity-60 transition-colors cursor-pointer whitespace-nowrap"
                >
                  <RefreshCw className={`h-3.5 w-3.5 ${refreshing ? 'animate-spin' : ''}`} aria-hidden="true" />
                  {refreshing ? 'Refreshing' : 'Refresh'}
                </button>
              </div>
            </div>

            {/* Collapsible Weights & Liquidity Penalty Drawer */}
            {showAdvanced && (
              <div className="grid grid-cols-1 gap-5 rounded-lg border border-[#232C3B] bg-[#131922] p-5 sm:grid-cols-2 lg:grid-cols-4">
                <div>
                  <label htmlFor="weight-margin" className="block text-xs text-[#94A3B8] mb-1">
                    Margin Weight ({Math.round(config.weightMargin * 100)}%)
                  </label>
                  <input
                    id="weight-margin"
                    type="range"
                    min="0"
                    max="1"
                    step="0.05"
                    value={config.weightMargin}
                    onChange={(e) =>
                      setConfig((prev) => ({ ...prev, weightMargin: Number(e.target.value) }))
                    }
                    className="w-full accent-[#E0A639]"
                  />
                </div>
                <div>
                  <label htmlFor="weight-buy" className="block text-xs text-[#94A3B8] mb-1">
                    Buy-Side Activity Weight ({Math.round(config.weightBuyActivity * 100)}%)
                  </label>
                  <input
                    id="weight-buy"
                    type="range"
                    min="0"
                    max="1"
                    step="0.05"
                    value={config.weightBuyActivity}
                    onChange={(e) =>
                      setConfig((prev) => ({ ...prev, weightBuyActivity: Number(e.target.value) }))
                    }
                    className="w-full accent-[#E0A639]"
                  />
                </div>
                <div>
                  <label htmlFor="weight-sell" className="block text-xs text-[#94A3B8] mb-1">
                    Sell-Side Activity Weight ({Math.round(config.weightSellActivity * 100)}%)
                  </label>
                  <input
                    id="weight-sell"
                    type="range"
                    min="0"
                    max="1"
                    step="0.05"
                    value={config.weightSellActivity}
                    onChange={(e) =>
                      setConfig((prev) => ({ ...prev, weightSellActivity: Number(e.target.value) }))
                    }
                    className="w-full accent-[#E0A639]"
                  />
                </div>
                <div>
                  <label htmlFor="penalty-strength" className="block text-xs text-[#94A3B8] mb-1">
                    Liquidity Penalty Strength ({config.liquidityPenaltyStrength.toFixed(1)}×)
                  </label>
                  <input
                    id="penalty-strength"
                    type="range"
                    min="0"
                    max="10"
                    step="0.5"
                    value={config.liquidityPenaltyStrength}
                    onChange={(e) =>
                      setConfig((prev) => ({
                        ...prev,
                        liquidityPenaltyStrength: Number(e.target.value),
                      }))
                    }
                    className="w-full accent-[#E0A639]"
                  />
                </div>
                <div>
                  <label htmlFor="price-offset" className="block text-xs text-[#94A3B8] mb-1">
                    Order Price Offset (coins)
                  </label>
                  <input
                    id="price-offset"
                    type="number"
                    min="0"
                    step="0.1"
                    value={config.priceOffset}
                    onChange={(e) =>
                      setConfig((prev) => ({
                        ...prev,
                        priceOffset: Math.max(0, Number(e.target.value) || 0),
                      }))
                    }
                    className="w-full rounded-md border border-[#303B4E] bg-[#0C1016] px-2.5 py-1.5 font-mono text-xs text-[#E6EDF3]"
                  />
                </div>
                <div>
                  <label htmlFor="max-qty" className="block text-xs text-[#94A3B8] mb-1">
                    Max Order Quantity
                  </label>
                  <input
                    id="max-qty"
                    type="number"
                    min="1"
                    step="64"
                    value={config.maxOrderQuantity}
                    onChange={(e) =>
                      setConfig((prev) => ({
                        ...prev,
                        maxOrderQuantity: Math.max(1, Math.round(Number(e.target.value) || 1)),
                      }))
                    }
                    className="w-full rounded-md border border-[#303B4E] bg-[#0C1016] px-2.5 py-1.5 font-mono text-xs text-[#E6EDF3]"
                  />
                </div>
                <div className="flex items-end">
                  <label className="inline-flex items-center gap-2 text-xs text-[#CBD5E1] cursor-pointer">
                    <input
                      type="checkbox"
                      checked={config.useOrderBookTopPrice}
                      onChange={(e) =>
                        setConfig((prev) => ({
                          ...prev,
                          useOrderBookTopPrice: e.target.checked,
                        }))
                      }
                      className="rounded border-[#303B4E] accent-[#E0A639]"
                    />
                    Use top order book levels
                  </label>
                </div>
                <div className="flex items-end justify-end">
                  <button
                    type="button"
                    onClick={() => {
                      setConfig(DEFAULT_CONFIG);
                      setBudgetDraft(String(DEFAULT_CONFIG.investmentBudget));
                      setTaxDraft(String(DEFAULT_CONFIG.sellTaxPercent));
                    }}
                    className="rounded-md border border-[#303B4E] bg-[#1B2330] px-3 py-1.5 text-xs font-medium text-[#CBD5E1] hover:bg-[#242F40] transition-colors cursor-pointer"
                  >
                    Reset Defaults (40/30/30)
                  </button>
                </div>
              </div>
            )}

            {/* Main Top 10 Table */}
            <FlipTable
              flips={topFlips}
              loading={loading}
              error={error}
              selectedId={selectedFlip?.productId ?? null}
              onSelect={(id) => setSelectedProductId(id)}
              onRetry={() => fetchBazaar(true, true)}
            />

            {/* Selected Flip Detail Inspector */}
            {selectedFlip && <FlipInspector flip={selectedFlip} config={config} />}
          </div>
        )}

        {activeView === 'orders' && (
          <MyOrdersView
            apiData={apiData}
            refreshing={refreshing}
            isStale={isDataStale}
            error={error}
            onRefresh={() => fetchBazaar(true, true)}
          />
        )}

        {activeView === 'hud' && (
          <HudPreviewView
            flips={topFlips}
            lastUpdated={apiData?.lastUpdated ?? 0}
            budget={config.investmentBudget}
            taxPercent={config.sellTaxPercent}
            isStale={isDataStale}
          />
        )}

        {activeView === 'snapshots' && (
          <SnapshotsView
            snapshots={snapshots}
            topFlips={topFlips}
            onCaptureNow={() => fetchBazaar(true, true)}
            onClearSnapshots={() => setSnapshots([])}
            capturing={refreshing}
          />
        )}

        {activeView === 'source' && (
          <ModExplorerView onDownloadMod={handleDownloadMod} downloading={downloading} />
        )}

        {activeView === 'install' && (
          <InstallGuideView onDownloadMod={handleDownloadMod} downloading={downloading} />
        )}
      </main>

      <footer className="mt-10 border-t border-[#1D2532] py-5">
        <div className="mx-auto flex max-w-[1360px] flex-wrap items-center justify-between gap-4 px-4 text-xs text-[#64748B] sm:px-6">
          <span>BazaarFlip Assistant · Official Hypixel Bazaar API v2 (public endpoint)</span>
          <span>Read-only tool · All Bazaar orders remain strictly manual</span>
        </div>
      </footer>
    </div>
  );
}
