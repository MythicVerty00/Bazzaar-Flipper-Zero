export interface OrderLevel {
  amount: number;
  pricePerUnit: number;
  orders: number;
}

export interface QuickStatus {
  productId: string;
  sellPrice: number;
  sellVolume: number;
  sellMovingWeek: number;
  sellOrders: number;
  buyPrice: number;
  buyVolume: number;
  buyMovingWeek: number;
  buyOrders: number;
}

export interface BazaarProduct {
  product_id: string;
  sell_summary: OrderLevel[];
  buy_summary: OrderLevel[];
  quick_status: QuickStatus;
}

export interface BazaarApiResponse {
  success: boolean;
  lastUpdated: number;
  products: Record<string, BazaarProduct>;
}

export interface ScoringConfig {
  investmentBudget: number;
  sellTaxPercent: number;
  buyTaxPercent: number;
  priceOffset: number;
  maxOrderQuantity: number;
  weightMargin: number;
  weightBuyActivity: number;
  weightSellActivity: number;
  liquidityPenaltyThresholdRatio: number;
  liquidityPenaltyStrength: number;
  useOrderBookTopPrice: boolean;
  topResultsCount: number;
  refreshIntervalSeconds: number;
}

export interface FlipCandidate {
  productId: string;
  displayName: string;
  targetBuyOrderPrice: number;
  targetSellOfferPrice: number;
  netSellPricePerUnit: number;
  netProfitPerUnit: number;
  roiPercent: number;
  recommendedQuantity: number;
  capitalUsed: number;
  estimatedTotalProfit: number;
  buyMovingWeek: number;
  sellMovingWeek: number;
  buyVolume: number;
  sellVolume: number;
  buyOrders: number;
  sellOrders: number;
  buySummary: OrderLevel[];
  sellSummary: OrderLevel[];
  marginScore: number;
  buyActivityScore: number;
  sellActivityScore: number;
  liquidityRatio: number;
  liquidityPenaltyFactor: number;
  rawBalancedScore: number;
  finalScore: number;
  dailyBuyFillCoins: number;
  dailySellFillCoins: number;
}

export interface SnapshotPoint {
  capturedAt: number;
  apiLastUpdated: number;
  productCount: number;
  items: Record<string, { buyPrice: number; sellPrice: number; buyMovingWeek: number; sellMovingWeek: number }>;
}

export interface ModFileEntry {
  path: string;
  size: number;
  content: string;
}

export interface ModTreeResponse {
  rootName: string;
  files: ModFileEntry[];
}

export type OrderType = 'BUY_ORDER' | 'SELL_OFFER';
export type OrderSource = 'MANUAL' | 'AUTHORIZED_API';
export type CompetitionStatus = 'TOP_PRICE' | 'SAME_PRICE' | 'OUTBID' | 'UNDERCUT' | 'INACTIVE';

export interface TrackedOrder {
  id: string;
  productId: string;
  orderType: OrderType;
  pricePerUnit: number;
  originalQuantity: number;
  remainingQuantity: number;
  source: OrderSource;
  createdAt: number;
  updatedAt: number;
}

export interface OrderEvaluation {
  order: TrackedOrder;
  displayName: string;
  status: CompetitionStatus;
  statusMessage: string;
  bestCompetingPrice: number;
  priceDifference: number;
  betterQuantity: number;
  samePriceQuantity: number;
  samePriceOrders: number;
  estimatedAheadQuantity: number;
  estimatedFirstFillMinutes: number;
  estimatedFullFillMinutes: number;
  matchingPriceVisible: boolean;
  buySummary: OrderLevel[];
  sellSummary: OrderLevel[];
  buyMovingWeek: number;
  sellMovingWeek: number;
  buyVolume: number;
  sellVolume: number;
  buyOrders: number;
  sellOrders: number;
}

export interface HudSettings {
  enabled: boolean;
  itemCount: number;
  relativeX: number;
  relativeY: number;
  scale: number;
  bgOpacityPercent: number;
  showBackground: boolean;
  snapGuides: boolean;
  showPrices: boolean;
  showRoi: boolean;
}

