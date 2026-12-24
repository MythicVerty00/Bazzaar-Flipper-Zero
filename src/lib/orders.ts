import type {
  BazaarApiResponse,
  CompetitionStatus,
  OrderEvaluation,
  OrderLevel,
  TrackedOrder,
} from '../types/bazaar.ts';
import { prettifyProductId } from './format.ts';

const PRICE_EPSILON = 0.005;
const MINUTES_PER_WEEK = 7 * 24 * 60;

export function normalizeProductId(raw: string): string {
  return raw
    .trim()
    .toUpperCase()
    .replace(/\s+/g, '_')
    .replace(/[^A-Z0-9_:]/g, '');
}

export function getFilledQuantity(order: TrackedOrder): number {
  return Math.max(0, order.originalQuantity - order.remainingQuantity);
}

export function getFillPercent(order: TrackedOrder): number {
  if (order.originalQuantity <= 0) return 0;
  return Math.min(100, Math.max(0, (getFilledQuantity(order) / order.originalQuantity) * 100));
}

export function formatEstimateMinutes(minutes: number): string {
  if (!Number.isFinite(minutes) || minutes < 0) return 'Insufficient data';
  if (minutes < 0.05) return '< 1m*';
  if (minutes < 60) return `~${Math.max(1, Math.round(minutes))}m*`;
  const hours = minutes / 60;
  if (hours < 24) return `~${hours.toFixed(1)}h*`;
  const days = hours / 24;
  return `~${days.toFixed(1)}d*`;
}

export function formatStatusLabel(status: CompetitionStatus): string {
  switch (status) {
    case 'TOP_PRICE':
      return 'TOP PRICE';
    case 'OUTBID':
      return 'OUTBID';
    case 'UNDERCUT':
      return 'UNDERCUT';
    case 'SAME_PRICE':
      return 'SAME PRICE';
    default:
      return 'INACTIVE';
  }
}

export function statusColorClass(status: CompetitionStatus): string {
  switch (status) {
    case 'TOP_PRICE':
      return 'text-[#4ADE80]';
    case 'OUTBID':
    case 'UNDERCUT':
      return 'text-[#F87171]';
    case 'SAME_PRICE':
      return 'text-[#FACC15]';
    default:
      return 'text-[#8B949E]';
  }
}

export function statusSortRank(status: CompetitionStatus): number {
  switch (status) {
    case 'OUTBID':
      return 0;
    case 'UNDERCUT':
      return 1;
    case 'SAME_PRICE':
      return 2;
    case 'TOP_PRICE':
      return 3;
    default:
      return 4;
  }
}

function limitLevels(levels: OrderLevel[] | undefined, max: number): OrderLevel[] {
  if (!Array.isArray(levels) || levels.length === 0) return [];
  return levels.slice(0, max);
}

function inactiveEvaluation(
  order: TrackedOrder,
  displayName: string,
  message: string,
  apiData: BazaarApiResponse | null
): OrderEvaluation {
  const product = apiData?.products?.[order.productId];
  const qs = product?.quick_status;
  return {
    order,
    displayName,
    status: 'INACTIVE',
    statusMessage: message,
    bestCompetingPrice: 0,
    priceDifference: 0,
    betterQuantity: 0,
    samePriceQuantity: 0,
    samePriceOrders: 0,
    estimatedAheadQuantity: 0,
    estimatedFirstFillMinutes: -1,
    estimatedFullFillMinutes: -1,
    matchingPriceVisible: false,
    // Official Hypixel naming: sell_summary = Buy Orders, buy_summary = Sell Offers
    buySummary: limitLevels(product?.buy_summary, 5),
    sellSummary: limitLevels(product?.sell_summary, 5),
    buyMovingWeek: qs?.buyMovingWeek ?? 0,
    sellMovingWeek: qs?.sellMovingWeek ?? 0,
    buyVolume: qs?.buyVolume ?? 0,
    sellVolume: qs?.sellVolume ?? 0,
    buyOrders: qs?.buyOrders ?? 0,
    sellOrders: qs?.sellOrders ?? 0,
  };
}

export function evaluateOrder(
  order: TrackedOrder,
  apiData: BazaarApiResponse | null
): OrderEvaluation {
  const displayName = prettifyProductId(order.productId);
  if (order.remainingQuantity <= 0) {
    return inactiveEvaluation(order, displayName, 'Order completed (0 remaining).', apiData);
  }
  if (!apiData?.products || Object.keys(apiData.products).length === 0) {
    return inactiveEvaluation(order, displayName, 'Waiting for live Bazaar API data.', null);
  }

  const product = apiData.products[order.productId];
  if (!product?.quick_status) {
    return inactiveEvaluation(
      order,
      displayName,
      'Product not found in Hypixel Bazaar API.',
      apiData
    );
  }

  const qs = product.quick_status;
  const sameSideBook =
    order.orderType === 'BUY_ORDER' ? product.sell_summary ?? [] : product.buy_summary ?? [];
  const bestCompetingPrice =
    sameSideBook.length > 0 && sameSideBook[0].pricePerUnit > 0
      ? sameSideBook[0].pricePerUnit
      : order.orderType === 'BUY_ORDER'
        ? qs.sellPrice
        : qs.buyPrice;

  if (!bestCompetingPrice || bestCompetingPrice <= 0) {
    return inactiveEvaluation(order, displayName, 'Insufficient order-book data.', apiData);
  }

  let betterQty = 0;
  let sameQty = 0;
  let sameOrders = 0;
  let matchingPriceVisible = false;

  for (const level of sameSideBook) {
    const diff =
      order.orderType === 'BUY_ORDER'
        ? level.pricePerUnit - order.pricePerUnit
        : order.pricePerUnit - level.pricePerUnit;

    if (diff > PRICE_EPSILON) {
      betterQty += level.amount;
    } else if (Math.abs(diff) <= PRICE_EPSILON) {
      sameQty += level.amount;
      sameOrders += level.orders;
      matchingPriceVisible = true;
    }
  }

  let priceDiff = 0;
  let status: CompetitionStatus = 'INACTIVE';
  let statusMessage = '';

  if (order.orderType === 'BUY_ORDER') {
    priceDiff = bestCompetingPrice - order.pricePerUnit;
    if (priceDiff > PRICE_EPSILON) {
      status = 'OUTBID';
      statusMessage = `Another buy order is ${priceDiff.toFixed(2)} coins higher than yours.`;
    } else if (sameOrders > 1) {
      status = 'SAME_PRICE';
      statusMessage = `Top price shared with ${sameOrders - 1} other order(s); queue position uncertain.`;
    } else if (sameOrders === 1 && Math.abs(priceDiff) <= PRICE_EPSILON) {
      status = 'TOP_PRICE';
      statusMessage = 'Matches highest buy order (public book cannot verify ownership).';
    } else {
      status = 'TOP_PRICE';
      statusMessage = 'At or above highest visible buy order.';
    }
  } else {
    priceDiff = order.pricePerUnit - bestCompetingPrice;
    if (priceDiff > PRICE_EPSILON) {
      status = 'UNDERCUT';
      statusMessage = `Another sell offer is ${priceDiff.toFixed(2)} coins cheaper than yours.`;
    } else if (sameOrders > 1) {
      status = 'SAME_PRICE';
      statusMessage = `Top price shared with ${sameOrders - 1} other offer(s); queue position uncertain.`;
    } else if (sameOrders === 1 && Math.abs(priceDiff) <= PRICE_EPSILON) {
      status = 'TOP_PRICE';
      statusMessage = 'Matches lowest sell offer (public book cannot verify ownership).';
    } else {
      status = 'TOP_PRICE';
      statusMessage = 'At or below lowest visible sell offer.';
    }
  }

  const estimatedAheadQuantity =
    betterQty + (sameOrders > 1 ? Math.max(0, sameQty - order.remainingQuantity) : 0);

  const weeklyFlow =
    order.orderType === 'BUY_ORDER' ? qs.sellMovingWeek : qs.buyMovingWeek;

  let estimatedFirstFillMinutes = -1;
  let estimatedFullFillMinutes = -1;
  if (weeklyFlow > 0) {
    const itemsPerMin = weeklyFlow / MINUTES_PER_WEEK;
    if (itemsPerMin > 0) {
      estimatedFirstFillMinutes = betterQty / itemsPerMin;
      estimatedFullFillMinutes = (estimatedAheadQuantity + order.remainingQuantity) / itemsPerMin;
    }
  }

  return {
    order,
    displayName,
    status,
    statusMessage,
    bestCompetingPrice,
    priceDifference: Math.max(0, priceDiff),
    betterQuantity: betterQty,
    samePriceQuantity: sameQty,
    samePriceOrders: sameOrders,
    estimatedAheadQuantity,
    estimatedFirstFillMinutes,
    estimatedFullFillMinutes,
    matchingPriceVisible,
    buySummary: limitLevels(product.buy_summary, 5),
    sellSummary: limitLevels(product.sell_summary, 5),
    buyMovingWeek: qs.buyMovingWeek,
    sellMovingWeek: qs.sellMovingWeek,
    buyVolume: qs.buyVolume,
    sellVolume: qs.sellVolume,
    buyOrders: qs.buyOrders,
    sellOrders: qs.sellOrders,
  };
}

export function evaluateAllOrders(
  orders: TrackedOrder[],
  apiData: BazaarApiResponse | null
): OrderEvaluation[] {
  return orders.map((order) => evaluateOrder(order, apiData));
}
