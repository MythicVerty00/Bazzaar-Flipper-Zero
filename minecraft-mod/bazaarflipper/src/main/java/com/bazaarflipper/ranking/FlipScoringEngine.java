package com.bazaarflipper.ranking;

import com.bazaarflipper.api.BazaarApiResponse;
import com.bazaarflipper.api.BazaarApiResponse.BazaarProduct;
import com.bazaarflipper.api.BazaarApiResponse.OrderLevel;
import com.bazaarflipper.api.BazaarApiResponse.QuickStatus;
import com.bazaarflipper.config.ModConfig;
import com.bazaarflipper.util.NumberFormatUtil;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Modular scoring engine for Hypixel SkyBlock Bazaar flips.
 *
 * Scoring breakdown (normalized weights, default 40/30/30):
 *  - 40% net profit margin (winsorized ROI % after configurable taxes)
 *  - 30% buy-side trading activity (log1p of official quick_status.sellMovingWeek —
 *        trailing 7-day volume sold directly into Buy Orders)
 *  - 30% sell-side trading activity (log1p of official quick_status.buyMovingWeek —
 *        trailing 7-day volume bought directly from Sell Offers)
 *
 * Liquidity penalty:
 *  Compares required investment (capitalUsed) against the smaller of the two
 *  official 7-day-averaged daily coin flows:
 *    dailyBuyFillCoins  = (sellMovingWeek / 7.0) * targetBuyOrderPrice
 *    dailySellFillCoins = (buyMovingWeek  / 7.0) * targetSellOfferPrice
 *  Also penalizes if live book depth (buyVolume or sellVolume) is empty.
 */
public class FlipScoringEngine {
    /** Caps extreme outlier ROIs during normalization so illiquid spikes do not flatten the ranking. */
    private static final double ROI_NORMALIZATION_CAP_PERCENT = 100.0;

    public List<FlipCandidate> rankTopFlips(BazaarApiResponse apiResponse, ModConfig config) {
        if (apiResponse == null || apiResponse.safeProducts().isEmpty()) {
            return List.of();
        }

        double sellTaxRate = config.sellTaxPercent / 100.0;
        double buyTaxRate = config.buyTaxPercent / 100.0;

        List<DraftEvaluation> drafts = new ArrayList<>();
        double maxRoiNorm = 0.0;
        double maxBuyLog = 0.0;
        double maxSellLog = 0.0;

        for (Map.Entry<String, BazaarProduct> entry : apiResponse.safeProducts().entrySet()) {
            String productId = entry.getKey();
            BazaarProduct product = entry.getValue();
            if (product == null || product.quickStatus() == null) {
                continue;
            }
            if (config.excludedProductIds != null && config.excludedProductIds.contains(productId)) {
                continue;
            }

            QuickStatus qs = product.quickStatus();

            // Resolve top order prices from official order book arrays when available.
            // sell_summary = existing Buy Orders (highest price first).
            // buy_summary  = existing Sell Offers (lowest price first).
            double bestBuyOrder = resolveBestBuyOrder(product, qs, config.useOrderBookTopPrice);
            double bestSellOffer = resolveBestSellOffer(product, qs, config.useOrderBookTopPrice);

            if (bestBuyOrder <= 0.0 || bestSellOffer <= 0.0) {
                continue;
            }

            double targetBuyOrder = bestBuyOrder + config.priceOffset;
            double targetSellOffer = Math.max(0.1, bestSellOffer - config.priceOffset);

            // Prevent crossing the spread when offset exceeds the spread itself.
            if (targetBuyOrder >= targetSellOffer) {
                targetBuyOrder = bestBuyOrder;
                targetSellOffer = bestSellOffer;
            }

            double effectiveBuyCost = targetBuyOrder * (1.0 + buyTaxRate);
            double netSellProceeds = targetSellOffer * (1.0 - sellTaxRate);
            double netProfitPerUnit = netSellProceeds - effectiveBuyCost;

            if (netProfitPerUnit <= 0.0) {
                continue;
            }

            long affordableQty = (long) Math.floor(config.investmentBudget / effectiveBuyCost);
            long quantity = Math.min(affordableQty, config.maxOrderQuantity);
            if (quantity <= 0) {
                continue;
            }

            double roiPercent = (netProfitPerUnit / effectiveBuyCost) * 100.0;
            double capitalUsed = effectiveBuyCost * quantity;
            double estimatedTotalProfit = netProfitPerUnit * quantity;

            // Activity signals derived strictly from official 7-day moving volume fields.
            double buyActivityRaw = Math.log1p(Math.max(0L, qs.sellMovingWeek()));
            double sellActivityRaw = Math.log1p(Math.max(0L, qs.buyMovingWeek()));
            double roiCapped = Math.min(roiPercent, ROI_NORMALIZATION_CAP_PERCENT);

            maxRoiNorm = Math.max(maxRoiNorm, roiCapped);
            maxBuyLog = Math.max(maxBuyLog, buyActivityRaw);
            maxSellLog = Math.max(maxSellLog, sellActivityRaw);

            List<OrderLevel> topBuyOrders = limitOrders(product.safeSellSummary(), 5);
            List<OrderLevel> topSellOffers = limitOrders(product.safeBuySummary(), 5);

            drafts.add(new DraftEvaluation(
                    productId,
                    qs,
                    topBuyOrders,
                    topSellOffers,
                    targetBuyOrder,
                    targetSellOffer,
                    netSellProceeds,
                    netProfitPerUnit,
                    roiPercent,
                    roiCapped,
                    quantity,
                    capitalUsed,
                    estimatedTotalProfit,
                    buyActivityRaw,
                    sellActivityRaw
            ));
        }

        if (drafts.isEmpty()) {
            return List.of();
        }

        double weightSum = config.weightMargin + config.weightBuyActivity + config.weightSellActivity;
        double wMargin = weightSum > 0 ? config.weightMargin / weightSum : 0.40;
        double wBuy = weightSum > 0 ? config.weightBuyActivity / weightSum : 0.30;
        double wSell = weightSum > 0 ? config.weightSellActivity / weightSum : 0.30;

        double safeMaxRoi = Math.max(maxRoiNorm, 1e-6);
        double safeMaxBuy = Math.max(maxBuyLog, 1e-6);
        double safeMaxSell = Math.max(maxSellLog, 1e-6);

        List<FlipCandidate> ranked = new ArrayList<>(drafts.size());
        for (DraftEvaluation d : drafts) {
            double marginScore = (d.roiCapped / safeMaxRoi) * 100.0;
            double buyActivityScore = (d.buyActivityRaw / safeMaxBuy) * 100.0;
            double sellActivityScore = (d.sellActivityRaw / safeMaxSell) * 100.0;

            double rawBalanced = (marginScore * wMargin)
                    + (buyActivityScore * wBuy)
                    + (sellActivityScore * wSell);

            // Liquidity penalty based strictly on official moving-week flow and book depth.
            double dailyBuyFillCoins = (d.qs.sellMovingWeek() / 7.0) * d.targetBuyOrder;
            double dailySellFillCoins = (d.qs.buyMovingWeek() / 7.0) * d.targetSellOffer;
            double effectiveDailyCoinLiquidity = Math.min(dailyBuyFillCoins, dailySellFillCoins);

            double liquidityRatio;
            double liquidityPenaltyFactor;
            if (effectiveDailyCoinLiquidity <= 0.0 || d.qs.buyVolume() <= 0L || d.qs.sellVolume() <= 0L) {
                liquidityRatio = Double.POSITIVE_INFINITY;
                liquidityPenaltyFactor = 0.05;
            } else {
                liquidityRatio = d.capitalUsed / effectiveDailyCoinLiquidity;
                double excess = Math.max(0.0, liquidityRatio - config.liquidityPenaltyThresholdRatio);
                liquidityPenaltyFactor = 1.0 / (1.0 + excess * config.liquidityPenaltyStrength);

                // Additional gentle penalty if recommended quantity exceeds current opposite book volume.
                if (d.quantity > d.qs.sellVolume() && d.qs.sellVolume() > 0L) {
                    liquidityPenaltyFactor *= 0.85;
                }
            }

            double finalScore = rawBalanced * liquidityPenaltyFactor;

            ranked.add(new FlipCandidate(
                    d.productId,
                    NumberFormatUtil.prettifyProductId(d.productId),
                    d.targetBuyOrder,
                    d.targetSellOffer,
                    d.netSellProceeds,
                    d.netProfitPerUnit,
                    d.roiPercent,
                    d.quantity,
                    d.capitalUsed,
                    d.estimatedTotalProfit,
                    d.qs.buyMovingWeek(),
                    d.qs.sellMovingWeek(),
                    d.qs.buyVolume(),
                    d.qs.sellVolume(),
                    d.qs.buyOrders(),
                    d.qs.sellOrders(),
                    d.topBuyOrders,
                    d.topSellOffers,
                    marginScore,
                    buyActivityScore,
                    sellActivityScore,
                    liquidityRatio,
                    liquidityPenaltyFactor,
                    rawBalanced,
                    finalScore
            ));
        }

        ranked.sort(Comparator.comparingDouble(FlipCandidate::finalScore).reversed());
        int limit = Math.min(config.topResultsCount, ranked.size());
        return List.copyOf(ranked.subList(0, limit));
    }

    private double resolveBestBuyOrder(BazaarProduct product, QuickStatus qs, boolean useBook) {
        if (useBook && !product.safeSellSummary().isEmpty()) {
            double top = product.safeSellSummary().get(0).pricePerUnit();
            if (top > 0.0) {
                return top;
            }
        }
        return qs.sellPrice();
    }

    private double resolveBestSellOffer(BazaarProduct product, QuickStatus qs, boolean useBook) {
        if (useBook && !product.safeBuySummary().isEmpty()) {
            double top = product.safeBuySummary().get(0).pricePerUnit();
            if (top > 0.0) {
                return top;
            }
        }
        return qs.buyPrice();
    }

    private List<OrderLevel> limitOrders(List<OrderLevel> orders, int max) {
        if (orders == null || orders.isEmpty()) {
            return List.of();
        }
        return List.copyOf(orders.subList(0, Math.min(max, orders.size())));
    }

    private record DraftEvaluation(
            String productId,
            QuickStatus qs,
            List<OrderLevel> topBuyOrders,
            List<OrderLevel> topSellOffers,
            double targetBuyOrder,
            double targetSellOffer,
            double netSellProceeds,
            double netProfitPerUnit,
            double roiPercent,
            double roiCapped,
            long quantity,
            double capitalUsed,
            double estimatedTotalProfit,
            double buyActivityRaw,
            double sellActivityRaw
    ) {}
}
