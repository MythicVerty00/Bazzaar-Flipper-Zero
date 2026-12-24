import { useEffect, useMemo, useState } from 'react';
import { ArrowUpDown, Edit2, Plus, RefreshCw, Trash2, X } from 'lucide-react';
import type {
  BazaarApiResponse,
  OrderEvaluation,
  OrderType,
  TrackedOrder,
} from '../types/bazaar.ts';
import {
  evaluateAllOrders,
  formatEstimateMinutes,
  formatStatusLabel,
  getFilledQuantity,
  getFillPercent,
  normalizeProductId,
  statusColorClass,
  statusSortRank,
} from '../lib/orders.ts';
import { formatCompactInt, formatTime, prettifyProductId } from '../lib/format.ts';

const ORDERS_STORAGE_KEY = 'bazaarflipper_orders_v1';

type OrderFilter = 'all' | 'buy' | 'sell' | 'outbid' | 'undercut';
type OrderSort = 'diff' | 'remaining' | 'fill' | 'wait' | 'status';

const FILTER_OPTIONS: { id: OrderFilter; label: string }[] = [
  { id: 'all', label: 'All Orders' },
  { id: 'buy', label: 'Buy Orders' },
  { id: 'sell', label: 'Sell Offers' },
  { id: 'outbid', label: 'Outbid' },
  { id: 'undercut', label: 'Undercut' },
];

const SORT_OPTIONS: { id: OrderSort; label: string }[] = [
  { id: 'status', label: 'Status' },
  { id: 'diff', label: 'Price Diff' },
  { id: 'remaining', label: 'Remaining' },
  { id: 'fill', label: 'Fill %' },
  { id: 'wait', label: 'Est. Wait' },
];

function loadInitialOrders(): TrackedOrder[] {
  try {
    const raw = localStorage.getItem(ORDERS_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function formatPrice2(value: number): string {
  if (!Number.isFinite(value) || value <= 0) return '—';
  return value.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

interface MyOrdersViewProps {
  apiData: BazaarApiResponse | null;
  refreshing: boolean;
  isStale: boolean;
  error: string | null;
  onRefresh: () => void;
}

export function MyOrdersView({
  apiData,
  refreshing,
  isStale,
  error,
  onRefresh,
}: MyOrdersViewProps) {
  const [orders, setOrders] = useState<TrackedOrder[]>(loadInitialOrders);
  const [filter, setFilter] = useState<OrderFilter>('all');
  const [sortBy, setSortBy] = useState<OrderSort>('status');
  const [selectedOrderId, setSelectedOrderId] = useState<string | null>(null);

  const [formOpen, setFormOpen] = useState(false);
  const [editingOrder, setEditingOrder] = useState<TrackedOrder | null>(null);
  const [productIdInput, setProductIdInput] = useState('');
  const [orderTypeInput, setOrderTypeInput] = useState<OrderType>('BUY_ORDER');
  const [priceInput, setPriceInput] = useState('');
  const [origQtyInput, setOrigQtyInput] = useState('1000');
  const [remQtyInput, setRemQtyInput] = useState('1000');
  const [formError, setFormError] = useState<string | null>(null);

  useEffect(() => {
    try {
      localStorage.setItem(ORDERS_STORAGE_KEY, JSON.stringify(orders));
    } catch {
      // Ignore storage quota errors
    }
  }, [orders]);

  const productSuggestions = useMemo(() => {
    if (!apiData?.products) return [];
    return Object.keys(apiData.products).sort();
  }, [apiData]);

  const evaluations = useMemo(() => evaluateAllOrders(orders, apiData), [orders, apiData]);

  const counts = useMemo(() => {
    let active = 0;
    let buy = 0;
    let sell = 0;
    let topPrice = 0;
    let outbid = 0;
    let undercut = 0;
    let uncertain = 0;

    for (const ev of evaluations) {
      if (ev.order.remainingQuantity > 0) {
        active += 1;
        if (ev.order.orderType === 'BUY_ORDER') buy += 1;
        else sell += 1;
      }
      if (ev.status === 'TOP_PRICE') topPrice += 1;
      if (ev.status === 'OUTBID') outbid += 1;
      if (ev.status === 'UNDERCUT') undercut += 1;
      if (ev.status === 'SAME_PRICE') uncertain += 1;
    }

    return { active, buy, sell, topPrice, outbid, undercut, uncertain };
  }, [evaluations]);

  const visibleEvaluations = useMemo(() => {
    const filtered = evaluations.filter((ev) => {
      switch (filter) {
        case 'buy':
          return ev.order.orderType === 'BUY_ORDER';
        case 'sell':
          return ev.order.orderType === 'SELL_OFFER';
        case 'outbid':
          return ev.status === 'OUTBID';
        case 'undercut':
          return ev.status === 'UNDERCUT';
        default:
          return true;
      }
    });

    const sorted = [...filtered];
    sorted.sort((a, b) => {
      switch (sortBy) {
        case 'diff':
          return b.priceDifference - a.priceDifference;
        case 'remaining':
          return b.order.remainingQuantity - a.order.remainingQuantity;
        case 'fill':
          return getFillPercent(b.order) - getFillPercent(a.order);
        case 'wait': {
          const wa = a.estimatedFirstFillMinutes < 0 ? Number.POSITIVE_INFINITY : a.estimatedFirstFillMinutes;
          const wb = b.estimatedFirstFillMinutes < 0 ? Number.POSITIVE_INFINITY : b.estimatedFirstFillMinutes;
          return wa - wb;
        }
        case 'status':
        default:
          return statusSortRank(a.status) - statusSortRank(b.status) || b.priceDifference - a.priceDifference;
      }
    });
    return sorted;
  }, [evaluations, filter, sortBy]);

  const selectedEval: OrderEvaluation | null = useMemo(() => {
    if (visibleEvaluations.length === 0) return null;
    if (selectedOrderId) {
      const found = visibleEvaluations.find((ev) => ev.order.id === selectedOrderId);
      if (found) return found;
    }
    return visibleEvaluations[0];
  }, [visibleEvaluations, selectedOrderId]);

  function openAddForm() {
    setEditingOrder(null);
    setProductIdInput('');
    setOrderTypeInput('BUY_ORDER');
    setPriceInput('');
    setOrigQtyInput('1000');
    setRemQtyInput('1000');
    setFormError(null);
    setFormOpen(true);
  }

  function openEditForm(order: TrackedOrder) {
    setEditingOrder(order);
    setProductIdInput(order.productId);
    setOrderTypeInput(order.orderType);
    setPriceInput(String(order.pricePerUnit));
    setOrigQtyInput(String(order.originalQuantity));
    setRemQtyInput(String(order.remainingQuantity));
    setFormError(null);
    setFormOpen(true);
  }

  function handleSaveOrder(e: React.FormEvent) {
    e.preventDefault();
    const productId = normalizeProductId(productIdInput);
    if (!productId) {
      setFormError('Enter a valid Hypixel product ID (e.g. ENCHANTED_DIAMOND).');
      return;
    }
    const price = Number(priceInput.replace(/[,_\s]/g, ''));
    if (!Number.isFinite(price) || price <= 0) {
      setFormError('Order price must be greater than 0.');
      return;
    }
    const originalQty = Math.round(Number(origQtyInput.replace(/[,_\s]/g, '')));
    const remainingQty = Math.round(Number(remQtyInput.replace(/[,_\s]/g, '')));
    if (!Number.isFinite(originalQty) || originalQty <= 0) {
      setFormError('Original quantity must be at least 1.');
      return;
    }
    if (!Number.isFinite(remainingQty) || remainingQty < 0 || remainingQty > originalQty) {
      setFormError('Remaining quantity must be between 0 and original quantity.');
      return;
    }

    const now = Date.now();
    if (editingOrder) {
      setOrders((prev) =>
        prev.map((o) =>
          o.id === editingOrder.id
            ? {
                ...o,
                productId,
                orderType: orderTypeInput,
                pricePerUnit: price,
                originalQuantity: originalQty,
                remainingQuantity: remainingQty,
                updatedAt: now,
              }
            : o
        )
      );
      setSelectedOrderId(editingOrder.id);
    } else {
      const id =
        typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
          ? crypto.randomUUID()
          : `${now}-${Math.random().toString(36).slice(2, 8)}`;
      const created: TrackedOrder = {
        id,
        productId,
        orderType: orderTypeInput,
        pricePerUnit: price,
        originalQuantity: originalQty,
        remainingQuantity: remainingQty,
        source: 'MANUAL',
        createdAt: now,
        updatedAt: now,
      };
      setOrders((prev) => [created, ...prev]);
      setSelectedOrderId(id);
    }
    setFormOpen(false);
    setEditingOrder(null);
  }

  function handleDeleteOrder(id: string) {
    setOrders((prev) => prev.filter((o) => o.id !== id));
    if (selectedOrderId === id) setSelectedOrderId(null);
  }

  function autofillMarketPrice() {
    const id = normalizeProductId(productIdInput);
    const product = apiData?.products?.[id];
    if (!product) return;
    const book = orderTypeInput === 'BUY_ORDER' ? product.sell_summary : product.buy_summary;
    const price =
      book?.[0]?.pricePerUnit ??
      (orderTypeInput === 'BUY_ORDER' ? product.quick_status.sellPrice : product.quick_status.buyPrice);
    if (price > 0) {
      setPriceInput(price.toFixed(2));
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl sm:text-[28px] font-semibold tracking-tight text-[#E6EDF3]">
            My Orders Tracker
          </h1>
          <p className="mt-1 text-sm text-[#8B949E]">
            Manually tracked personal orders compared against the live public order book · Strictly read-only
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-3">
          <span
            className={`font-mono text-xs tabular-nums ${
              isStale || error ? 'text-[#FACC15]' : 'text-[#8B949E]'
            }`}
          >
            {apiData ? `Updated ${formatTime(apiData.lastUpdated)}` : 'Waiting for API'}
            {isStale ? ' (Stale)' : ''}
          </span>
          <button
            type="button"
            onClick={onRefresh}
            disabled={refreshing}
            className="inline-flex items-center gap-1.5 rounded-md border border-[#303B4E] bg-[#1B2330] px-3 py-1.5 text-xs font-medium text-[#E6EDF3] hover:bg-[#242F40] disabled:opacity-60 transition-colors cursor-pointer whitespace-nowrap"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${refreshing ? 'animate-spin' : ''}`} aria-hidden="true" />
            Refresh
          </button>
          <button
            type="button"
            onClick={openAddForm}
            className="inline-flex items-center gap-1.5 rounded-md bg-[#E0A639] px-3.5 py-1.5 text-xs font-semibold text-[#0C1016] hover:bg-[#F0B84B] transition-colors cursor-pointer whitespace-nowrap"
          >
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
            Add Manual Order
          </button>
        </div>
      </div>

      {/* Summary Counts Strip */}
      <div className="grid grid-cols-2 divide-y divide-[#232C3B] rounded-lg border border-[#232C3B] bg-[#131922] sm:grid-cols-4 lg:grid-cols-7 lg:divide-x lg:divide-y-0">
        <div className="px-4 py-3">
          <div className="text-[11px] text-[#8B949E]">Active Orders</div>
          <div className="mt-0.5 font-mono text-lg font-semibold tabular-nums text-[#E6EDF3]">
            {counts.active}
          </div>
        </div>
        <div className="px-4 py-3">
          <div className="text-[11px] text-[#8B949E]">Buy Orders</div>
          <div className="mt-0.5 font-mono text-lg font-semibold tabular-nums text-[#E6EDF3]">
            {counts.buy}
          </div>
        </div>
        <div className="px-4 py-3">
          <div className="text-[11px] text-[#8B949E]">Sell Offers</div>
          <div className="mt-0.5 font-mono text-lg font-semibold tabular-nums text-[#E6EDF3]">
            {counts.sell}
          </div>
        </div>
        <div className="px-4 py-3">
          <div className="text-[11px] text-[#8B949E]">Top Price</div>
          <div className="mt-0.5 font-mono text-lg font-semibold tabular-nums text-[#4ADE80]">
            {counts.topPrice}
          </div>
        </div>
        <div className="px-4 py-3">
          <div className="text-[11px] text-[#8B949E]">Outbid</div>
          <div className="mt-0.5 font-mono text-lg font-semibold tabular-nums text-[#F87171]">
            {counts.outbid}
          </div>
        </div>
        <div className="px-4 py-3">
          <div className="text-[11px] text-[#8B949E]">Undercut</div>
          <div className="mt-0.5 font-mono text-lg font-semibold tabular-nums text-[#F87171]">
            {counts.undercut}
          </div>
        </div>
        <div className="px-4 py-3">
          <div className="text-[11px] text-[#8B949E]">Uncertain Queue</div>
          <div className="mt-0.5 font-mono text-lg font-semibold tabular-nums text-[#FACC15]">
            {counts.uncertain}
          </div>
        </div>
      </div>

      {/* Add / Edit Form Panel */}
      {formOpen && (
        <form
          onSubmit={handleSaveOrder}
          className="rounded-lg border border-[#303B4E] bg-[#131922] p-5 space-y-4"
        >
          <div className="flex items-center justify-between gap-4">
            <div>
              <h2 className="font-display text-base font-semibold text-[#E6EDF3]">
                {editingOrder ? 'Edit Manually Tracked Order' : 'Add Manually Tracked Order'}
              </h2>
              <p className="mt-0.5 text-xs text-[#8B949E]">
                Saved locally in your browser (in the Fabric mod, stored at{' '}
                <span className="font-mono text-[#CBD5E1]">config/bazaarflipper/orders.json</span>).
                Public Bazaar data never reveals personal ownership.
              </p>
            </div>
            <button
              type="button"
              onClick={() => setFormOpen(false)}
              className="rounded p-1 text-[#8B949E] hover:text-[#E6EDF3] cursor-pointer"
              aria-label="Close form"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-5">
            <div className="lg:col-span-2">
              <label htmlFor="order-product-id" className="block text-xs text-[#94A3B8] mb-1">
                Product ID
              </label>
              <input
                id="order-product-id"
                list="bazaar-product-ids"
                type="text"
                value={productIdInput}
                onChange={(e) => setProductIdInput(e.target.value)}
                placeholder="ENCHANTED_DIAMOND"
                className="w-full rounded-md border border-[#303B4E] bg-[#0C1016] px-3 py-1.5 font-mono text-xs text-[#E6EDF3] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639]"
              />
              <datalist id="bazaar-product-ids">
                {productSuggestions.map((id) => (
                  <option key={id} value={id}>
                    {prettifyProductId(id)}
                  </option>
                ))}
              </datalist>
            </div>

            <div>
              <label htmlFor="order-type" className="block text-xs text-[#94A3B8] mb-1">
                Order Type
              </label>
              <select
                id="order-type"
                value={orderTypeInput}
                onChange={(e) => setOrderTypeInput(e.target.value as OrderType)}
                className="w-full rounded-md border border-[#303B4E] bg-[#0C1016] px-3 py-1.5 text-xs text-[#E6EDF3] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639]"
              >
                <option value="BUY_ORDER">Buy Order</option>
                <option value="SELL_OFFER">Sell Offer</option>
              </select>
            </div>

            <div>
              <div className="flex items-center justify-between mb-1">
                <label htmlFor="order-price" className="text-xs text-[#94A3B8]">
                  My Price / Unit
                </label>
                <button
                  type="button"
                  onClick={autofillMarketPrice}
                  className="text-[11px] text-[#E0A639] hover:underline cursor-pointer"
                >
                  Use top
                </button>
              </div>
              <input
                id="order-price"
                type="text"
                inputMode="decimal"
                value={priceInput}
                onChange={(e) => setPriceInput(e.target.value)}
                placeholder="13.20"
                className="w-full rounded-md border border-[#303B4E] bg-[#0C1016] px-3 py-1.5 font-mono text-xs tabular-nums text-[#E6EDF3] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639]"
              />
            </div>

            <div className="grid grid-cols-2 gap-2">
              <div>
                <label htmlFor="order-orig-qty" className="block text-xs text-[#94A3B8] mb-1">
                  Original
                </label>
                <input
                  id="order-orig-qty"
                  type="text"
                  inputMode="numeric"
                  value={origQtyInput}
                  onChange={(e) => setOrigQtyInput(e.target.value)}
                  className="w-full rounded-md border border-[#303B4E] bg-[#0C1016] px-2.5 py-1.5 font-mono text-xs tabular-nums text-[#E6EDF3] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639]"
                />
              </div>
              <div>
                <label htmlFor="order-rem-qty" className="block text-xs text-[#94A3B8] mb-1">
                  Remaining
                </label>
                <input
                  id="order-rem-qty"
                  type="text"
                  inputMode="numeric"
                  value={remQtyInput}
                  onChange={(e) => setRemQtyInput(e.target.value)}
                  className="w-full rounded-md border border-[#303B4E] bg-[#0C1016] px-2.5 py-1.5 font-mono text-xs tabular-nums text-[#E6EDF3] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639]"
                />
              </div>
            </div>
          </div>

          {formError && <p className="text-xs text-[#F87171]">{formError}</p>}

          <div className="flex items-center justify-end gap-2">
            <button
              type="button"
              onClick={() => setFormOpen(false)}
              className="rounded-md border border-[#303B4E] bg-[#1B2330] px-3.5 py-1.5 text-xs font-medium text-[#CBD5E1] hover:bg-[#242F40] cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="rounded-md bg-[#E0A639] px-4 py-1.5 text-xs font-semibold text-[#0C1016] hover:bg-[#F0B84B] cursor-pointer"
            >
              {editingOrder ? 'Save Changes' : 'Track Order'}
            </button>
          </div>
        </form>
      )}

      {/* Filter & Sort Controls */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-[#232C3B] bg-[#131922] px-4 py-3">
        <div className="flex flex-wrap items-center gap-1 rounded-md border border-[#232C3B] bg-[#0C1016] p-1">
          {FILTER_OPTIONS.map((opt) => (
            <button
              key={opt.id}
              type="button"
              onClick={() => setFilter(opt.id)}
              className={`rounded px-2.5 py-1 text-xs font-medium transition-colors cursor-pointer whitespace-nowrap ${
                filter === opt.id ? 'bg-[#1D2736] text-[#E0A639]' : 'text-[#8B949E] hover:text-[#E6EDF3]'
              }`}
            >
              {opt.label}
            </button>
          ))}
        </div>

        <div className="flex items-center gap-2 text-xs text-[#94A3B8]">
          <ArrowUpDown className="h-3.5 w-3.5" aria-hidden="true" />
          <label htmlFor="orders-sort" className="whitespace-nowrap">
            Sort by
          </label>
          <select
            id="orders-sort"
            value={sortBy}
            onChange={(e) => setSortBy(e.target.value as OrderSort)}
            className="rounded-md border border-[#303B4E] bg-[#0C1016] px-2.5 py-1 text-xs text-[#E6EDF3] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639]"
          >
            {SORT_OPTIONS.map((opt) => (
              <option key={opt.id} value={opt.id}>
                {opt.label}
              </option>
            ))}
          </select>
        </div>
      </div>

      {/* Orders Table */}
      <div className="overflow-x-auto rounded-lg border border-[#232C3B] bg-[#131922]">
        <table className="w-full min-w-[920px] border-collapse text-left text-[13px]">
          <thead>
            <tr className="border-b border-[#232C3B] bg-[#0F141C] text-[11px] font-medium text-[#8B949E]">
              <th className="px-4 py-2.5">Item & Source</th>
              <th className="px-3 py-2.5">Type</th>
              <th className="px-3 py-2.5 text-right">My Price</th>
              <th className="px-3 py-2.5 text-right">Best Price</th>
              <th className="px-3 py-2.5 text-right">Diff</th>
              <th className="px-3 py-2.5">Fill Progress</th>
              <th className="px-3 py-2.5">Status</th>
              <th className="px-3 py-2.5 text-right">Est. Ahead</th>
              <th className="px-3 py-2.5 text-right">Est. First / Full</th>
              <th className="px-3 py-2.5 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[#1D2532]">
            {visibleEvaluations.length === 0 ? (
              <tr>
                <td colSpan={10} className="px-4 py-10 text-center text-sm text-[#8B949E]">
                  {orders.length === 0
                    ? 'No tracked orders yet. Click "Add Manual Order" to monitor your Buy Orders and Sell Offers against the live order book.'
                    : 'No tracked orders match the active filter.'}
                </td>
              </tr>
            ) : (
              visibleEvaluations.map((ev) => {
                const filled = getFilledQuantity(ev.order);
                const pct = getFillPercent(ev.order);
                const isSelected = selectedEval?.order.id === ev.order.id;
                return (
                  <tr
                    key={ev.order.id}
                    onClick={() => setSelectedOrderId(ev.order.id)}
                    className={`cursor-pointer transition-colors ${
                      isSelected ? 'bg-[#1A2433]' : 'hover:bg-[#17202D]'
                    }`}
                  >
                    <td className="px-4 py-3">
                      <div className="font-medium text-[#E6EDF3]">{ev.displayName}</div>
                      <div className="mt-0.5 font-mono text-[11px] text-[#7D8590]">
                        {ev.order.productId} · {ev.order.source === 'MANUAL' ? 'Manual' : 'API'}
                      </div>
                      <div className={`mt-1 text-[11px] ${statusColorClass(ev.status)}`}>
                        {ev.statusMessage}
                      </div>
                    </td>
                    <td className="px-3 py-3 whitespace-nowrap text-xs text-[#CBD5E1]">
                      {ev.order.orderType === 'BUY_ORDER' ? 'Buy Order' : 'Sell Offer'}
                    </td>
                    <td className="px-3 py-3 text-right font-mono tabular-nums text-[#E6EDF3]">
                      {formatPrice2(ev.order.pricePerUnit)}
                    </td>
                    <td className="px-3 py-3 text-right font-mono tabular-nums text-[#CBD5E1]">
                      {formatPrice2(ev.bestCompetingPrice)}
                    </td>
                    <td
                      className={`px-3 py-3 text-right font-mono tabular-nums ${
                        ev.priceDifference > 0.005 ? 'text-[#F87171]' : 'text-[#8B949E]'
                      }`}
                    >
                      {ev.bestCompetingPrice > 0 ? ev.priceDifference.toFixed(2) : '—'}
                    </td>
                    <td className="px-3 py-3 min-w-[140px]">
                      <div className="flex items-center justify-between font-mono text-[11px] tabular-nums text-[#CBD5E1]">
                        <span>
                          {formatCompactInt(filled)} / {formatCompactInt(ev.order.originalQuantity)}
                        </span>
                        <span>{pct.toFixed(0)}%</span>
                      </div>
                      <div className="mt-1 h-1.5 w-full overflow-hidden rounded-full bg-[#0C1016]">
                        <div
                          className="h-full rounded-full bg-[#E0A639] transition-all"
                          style={{ width: `${pct}%` }}
                        />
                      </div>
                      <div className="mt-0.5 font-mono text-[10px] text-[#7D8590]">
                        {formatCompactInt(ev.order.remainingQuantity)} left
                      </div>
                    </td>
                    <td
                      className={`px-3 py-3 whitespace-nowrap font-mono text-xs font-semibold ${statusColorClass(
                        ev.status
                      )}`}
                    >
                      {formatStatusLabel(ev.status)}
                    </td>
                    <td className="px-3 py-3 text-right font-mono tabular-nums text-[#CBD5E1]">
                      {ev.status === 'INACTIVE' ? '—' : `~${formatCompactInt(ev.estimatedAheadQuantity)}`}
                    </td>
                    <td className="px-3 py-3 text-right font-mono text-xs tabular-nums text-[#94A3B8] whitespace-nowrap">
                      {ev.status === 'INACTIVE'
                        ? '—'
                        : `${formatEstimateMinutes(ev.estimatedFirstFillMinutes)} / ${formatEstimateMinutes(
                            ev.estimatedFullFillMinutes
                          )}`}
                    </td>
                    <td
                      className="px-3 py-3 text-right whitespace-nowrap"
                      onClick={(e) => e.stopPropagation()}
                    >
                      <div className="inline-flex items-center gap-1">
                        <button
                          type="button"
                          onClick={() => openEditForm(ev.order)}
                          className="rounded p-1.5 text-[#94A3B8] hover:bg-[#242F40] hover:text-[#E6EDF3] cursor-pointer"
                          aria-label={`Edit ${ev.displayName}`}
                        >
                          <Edit2 className="h-3.5 w-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => handleDeleteOrder(ev.order.id)}
                          className="rounded p-1.5 text-[#94A3B8] hover:bg-[#2E1E21] hover:text-[#F87171] cursor-pointer"
                          aria-label={`Remove ${ev.displayName}`}
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>

      {/* Selected Order Detailed Order Book */}
      {selectedEval && (
        <section
          className="rounded-lg border border-[#232C3B] bg-[#131922] p-5"
          aria-label={`Order book for ${selectedEval.displayName}`}
        >
          <div className="flex flex-wrap items-start justify-between gap-4 border-b border-[#1F2937] pb-3.5">
            <div>
              <h2 className="font-display text-lg font-semibold text-[#E6EDF3]">
                {selectedEval.displayName} — Competing Order Book
              </h2>
              <p className="mt-0.5 text-xs text-[#8B949E]">
                Tracked {selectedEval.order.orderType === 'BUY_ORDER' ? 'Buy Order' : 'Sell Offer'} at{' '}
                <span className="font-mono text-[#E0A639]">
                  {formatPrice2(selectedEval.order.pricePerUnit)}
                </span>{' '}
                · Better qty:{' '}
                <span className="font-mono text-[#CBD5E1]">
                  {formatCompactInt(selectedEval.betterQuantity)}
                </span>{' '}
                · Same-price qty:{' '}
                <span className="font-mono text-[#CBD5E1]">
                  {formatCompactInt(selectedEval.samePriceQuantity)} ({selectedEval.samePriceOrders}{' '}
                  order(s))
                </span>
              </p>
            </div>
            <span className={`font-mono text-xs font-semibold ${statusColorClass(selectedEval.status)}`}>
              {formatStatusLabel(selectedEval.status)}
            </span>
          </div>

          <div className="mt-4 grid grid-cols-1 gap-6 md:grid-cols-2">
            <div>
              <div className="mb-2 text-xs font-medium text-[#94A3B8]">
                Buy Orders (sell_summary · {selectedEval.sellOrders} active)
              </div>
              <div className="space-y-1 font-mono text-xs tabular-nums">
                {selectedEval.sellSummary.map((lvl, idx) => {
                  const highlight =
                    selectedEval.order.orderType === 'BUY_ORDER' &&
                    Math.abs(lvl.pricePerUnit - selectedEval.order.pricePerUnit) <= 0.005;
                  return (
                    <div
                      key={idx}
                      className={`flex items-center justify-between rounded px-2.5 py-1.5 ${
                        highlight ? 'bg-[#E0A639]/15 text-[#E0A639]' : 'bg-[#0C1016] text-[#CBD5E1]'
                      }`}
                    >
                      <span>
                        {formatPrice2(lvl.pricePerUnit)}
                        {highlight ? '  (matches your price)' : ''}
                      </span>
                      <span className="text-[#8B949E]">
                        {formatCompactInt(lvl.amount)} · {lvl.orders} ord
                      </span>
                    </div>
                  );
                })}
                {selectedEval.sellSummary.length === 0 && (
                  <div className="text-[#64748B]">No buy orders in book</div>
                )}
              </div>
            </div>

            <div>
              <div className="mb-2 text-xs font-medium text-[#94A3B8]">
                Sell Offers (buy_summary · {selectedEval.buyOrders} active)
              </div>
              <div className="space-y-1 font-mono text-xs tabular-nums">
                {selectedEval.buySummary.map((lvl, idx) => {
                  const highlight =
                    selectedEval.order.orderType === 'SELL_OFFER' &&
                    Math.abs(lvl.pricePerUnit - selectedEval.order.pricePerUnit) <= 0.005;
                  return (
                    <div
                      key={idx}
                      className={`flex items-center justify-between rounded px-2.5 py-1.5 ${
                        highlight ? 'bg-[#E0A639]/15 text-[#E0A639]' : 'bg-[#0C1016] text-[#CBD5E1]'
                      }`}
                    >
                      <span>
                        {formatPrice2(lvl.pricePerUnit)}
                        {highlight ? '  (matches your price)' : ''}
                      </span>
                      <span className="text-[#8B949E]">
                        {formatCompactInt(lvl.amount)} · {lvl.orders} ord
                      </span>
                    </div>
                  );
                })}
                {selectedEval.buySummary.length === 0 && (
                  <div className="text-[#64748B]">No sell offers in book</div>
                )}
              </div>
            </div>
          </div>

          <p className="mt-4 text-[11px] leading-relaxed text-[#7D8590]">
            * Queue and wait-time figures are rough estimates derived from 7-day moving volume (
            <span className="font-mono text-[#94A3B8]">
              sellMovingWeek {formatCompactInt(selectedEval.sellMovingWeek)} / buyMovingWeek{' '}
              {formatCompactInt(selectedEval.buyMovingWeek)}
            </span>
            ). The public Bazaar API does not disclose exact queue order or verify which order belongs to you.
          </p>
        </section>
      )}
    </div>
  );
}
