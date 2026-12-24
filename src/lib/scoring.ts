import type { BazaarApiResponse, FlipCandidate, ScoringConfig } from '../types/bazaar.ts';
import { prettifyProductId } from './format.ts';

/**
 * Exact TypeScript mirror of com.bazaarflipper.ranking.FlipScoringEngine.
 * Uses only official Hypixel Bazaar v2 API fields — never invents trade counts or fill times.
 */
const ROI_NORMALIZATION_CAP_PERCENT = 100.0;

export const DEFAULT_CONFIG: ScoringConfig = {
  investmentBudget: 10_000_000,
  sellTaxPercent: 1.25,
  buyTaxPercent: 0,
  priceOffset: 0.1,
  maxOrderQuantity: 71_680,
  weightMargin: 0.4,
  weightBuyActivity: 0.3,
  weightSellActivity: 0.3,
  liquidityPenaltyThresholdRatio: 0.05,
  liquidityPenaltyStrength: 4.0,
  useOrderBookTopPrice: true,
  topResultsCount: 10,
  refreshIntervalSeconds: 60,
};

interface DraftEval {
  productId: string;
  buyPrice: number;
  sellPrice: number;
  netSellProceeds: number;
  netProfitPerUnit: number;
  roiPercent: number;
  roiCapped: number;
  quantity: number;
  capitalUsed: number;
  estimatedTotalProfit: number;
  buyActivityRaw: number;
  sellActivityRaw: number;
  buyMovingWeek: number;
  sellMovingWeek: number;
  buyVolume: number;
  sellVolume: number;
  buyOrders: number;
  sellOrders: number;
  buySummary: { amount: number; pricePerUnit: number; orders: number }[];
  sellSummary: { amount: number; pricePerUnit: number; orders: number }[];
}

export function rankTopFlips(
  apiResponse: BazaarApiResponse | null,
  config: ScoringConfig,
  searchQuery = ''
): { topFlips: FlipCandidate[]; totalEvaluated: number; totalProfitable: number } {
  if (!apiResponse?.products) {
    return { topFlips: [], totalEvaluated: 0, totalProfitable: 0 };
  }

  const sellTaxRate = config.sellTaxPercent / 100;
  const buyTaxRate = config.buyTaxPercent / 100;
  const normalizedQuery = searchQuery.trim().toLowerCase();

  const drafts: DraftEval[] = [];
  let maxRoiNorm = 0;
  let maxBuyLog = 0;
  let maxSellLog = 0;
  let totalEvaluated = 0;

  for (const [productId, product] of Object.entries(apiResponse.products)) {
    if (!product?.quick_status) continue;
    totalEvaluated += 1;

    if (normalizedQuery) {
      const pretty = prettifyProductId(productId).toLowerCase();
      if (!productId.toLowerCase().includes(normalizedQuery) && !pretty.includes(normalizedQuery)) {
        continue;
      }
    }

    const qs = product.quick_status;
    const sellSummary = product.sell_summary ?? [];
    const buySummary = product.buy_summary ?? [];

    // Hypixel official naming:
    // sell_summary = existing Buy Orders (highest price first)
    // buy_summary  = existing Sell Offers (lowest price first)
    const bestBuyOrder =
      config.useOrderBookTopPrice && sellSummary.length > 0 && sellSummary[0].pricePerUnit > 0
        ? sellSummary[0].pricePerUnit
        : qs.sellPrice;

    const bestSellOffer =
      config.useOrderBookTopPrice && buySummary.length > 0 && buySummary[0].pricePerUnit > 0
        ? buySummary[0].pricePerUnit
        : qs.buyPrice;

    if (bestBuyOrder <= 0 || bestSellOffer <= 0) continue;

    let targetBuyOrder = bestBuyOrder + config.priceOffset;
    let targetSellOffer = Math.max(0.1, bestSellOffer - config.priceOffset);

    if (targetBuyOrder >= targetSellOffer) {
      targetBuyOrder = bestBuyOrder;
      targetSellOffer = bestSellOffer;
    }

    const effectiveBuyCost = targetBuyOrder * (1 + buyTaxRate);
    const netSellProceeds = targetSellOffer * (1 - sellTaxRate);
    const netProfitPerUnit = netSellProceeds - effectiveBuyCost;
    if (netProfitPerUnit <= 0) continue;

    const affordableQty = Math.floor(config.investmentBudget / effectiveBuyCost);
    const quantity = Math.min(affordableQty, config.maxOrderQuantity);
    if (quantity <= 0) continue;

    const roiPercent = (netProfitPerUnit / effectiveBuyCost) * 100;
    const capitalUsed = effectiveBuyCost * quantity;
    const estimatedTotalProfit = netProfitPerUnit * quantity;

    const buyActivityRaw = Math.log1p(Math.max(0, qs.sellMovingWeek));
    const sellActivityRaw = Math.log1p(Math.max(0, qs.buyMovingWeek));
    const roiCapped = Math.min(roiPercent, ROI_NORMALIZATION_CAP_PERCENT);

    maxRoiNorm = Math.max(maxRoiNorm, roiCapped);
    maxBuyLog = Math.max(maxBuyLog, buyActivityRaw);
    maxSellLog = Math.max(maxSellLog, sellActivityRaw);

    drafts.push({
      productId,
      buyPrice: targetBuyOrder,
      sellPrice: targetSellOffer,
      netSellProceeds,
      netProfitPerUnit,
      roiPercent,
      roiCapped,
      quantity,
      capitalUsed,
      estimatedTotalProfit,
      buyActivityRaw,
      sellActivityRaw,
      buyMovingWeek: qs.buyMovingWeek,
      sellMovingWeek: qs.sellMovingWeek,
      buyVolume: qs.buyVolume,
      sellVolume: qs.sellVolume,
      buyOrders: qs.buyOrders,
      sellOrders: qs.sellOrders,
      buySummary: buySummary.slice(0, 6),
      sellSummary: sellSummary.slice(0, 6),
    });
  }

  if (drafts.length === 0) {
    return { topFlips: [], totalEvaluated, totalProfitable: 0 };
  }

  const weightSum = config.weightMargin + config.weightBuyActivity + config.weightSellActivity;
  const wMargin = weightSum > 0 ? config.weightMargin / weightSum : 0.4;
  const wBuy = weightSum > 0 ? config.weightBuyActivity / weightSum : 0.3;
  const wSell = weightSum > 0 ? config.weightSellActivity / weightSum : 0.3;

  const safeMaxRoi = Math.max(maxRoiNorm, 1e-6);
  const safeMaxBuy = Math.max(maxBuyLog, 1e-6);
  const safeMaxSell = Math.max(maxSellLog, 1e-6);

  const ranked: FlipCandidate[] = drafts.map((d) => {
    const marginScore = (d.roiCapped / safeMaxRoi) * 100;
    const buyActivityScore = (d.buyActivityRaw / safeMaxBuy) * 100;
    const sellActivityScore = (d.sellActivityRaw / safeMaxSell) * 100;

    const rawBalancedScore =
      marginScore * wMargin + buyActivityScore * wBuy + sellActivityScore * wSell;

    const dailyBuyFillCoins = (d.sellMovingWeek / 7) * d.buyPrice;
    const dailySellFillCoins = (d.buyMovingWeek / 7) * d.sellPrice;
    const effectiveDailyCoinLiquidity = Math.min(dailyBuyFillCoins, dailySellFillCoins);

    let liquidityRatio = Number.POSITIVE_INFINITY;
    let liquidityPenaltyFactor = 0.05;

    if (effectiveDailyCoinLiquidity > 0 && d.buyVolume > 0 && d.sellVolume > 0) {
      liquidityRatio = d.capitalUsed / effectiveDailyCoinLiquidity;
      const excess = Math.max(0, liquidityRatio - config.liquidityPenaltyThresholdRatio);
      liquidityPenaltyFactor = 1 / (1 + excess * config.liquidityPenaltyStrength);

      if (d.quantity > d.sellVolume && d.sellVolume > 0) {
        liquidityPenaltyFactor *= 0.85;
      }
    }

    return {
      productId: d.productId,
      displayName: prettifyProductId(d.productId),
      targetBuyOrderPrice: d.buyPrice,
      targetSellOfferPrice: d.sellPrice,
      netSellPricePerUnit: d.netSellProceeds,
      netProfitPerUnit: d.netProfitPerUnit,
      roiPercent: d.roiPercent,
      recommendedQuantity: d.quantity,
      capitalUsed: d.capitalUsed,
      estimatedTotalProfit: d.estimatedTotalProfit,
      buyMovingWeek: d.buyMovingWeek,
      sellMovingWeek: d.sellMovingWeek,
      buyVolume: d.buyVolume,
      sellVolume: d.sellVolume,
      buyOrders: d.buyOrders,
      sellOrders: d.sellOrders,
      buySummary: d.buySummary,
      sellSummary: d.sellSummary,
      marginScore,
      buyActivityScore,
      sellActivityScore,
      liquidityRatio,
      liquidityPenaltyFactor,
      rawBalancedScore,
      finalScore: rawBalancedScore * liquidityPenaltyFactor,
      dailyBuyFillCoins,
      dailySellFillCoins,
    };
  });

  ranked.sort((a, b) => b.finalScore - a.finalScore);
  return {
    topFlips: ranked.slice(0, config.topResultsCount),
    totalEvaluated,
    totalProfitable: ranked.length,
  };
}
