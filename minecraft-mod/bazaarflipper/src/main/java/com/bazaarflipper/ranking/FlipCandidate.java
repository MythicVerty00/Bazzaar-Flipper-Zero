package com.bazaarflipper.ranking;

import com.bazaarflipper.api.BazaarApiResponse.OrderLevel;
import java.util.List;

/**
 * Immutable evaluation result for a single Bazaar product.
 * All volume and order fields map directly to official Hypixel Bazaar v2 quick_status fields.
 * {@code topBuyOrders} comes from {@code sell_summary} (existing player Buy Orders).
 * {@code topSellOffers} comes from {@code buy_summary} (existing player Sell Offers).
 * No trade counts or fill times are invented or estimated.
 */
public record FlipCandidate(
        String productId,
        String displayName,
        double targetBuyOrderPrice,
        double targetSellOfferPrice,
        double netSellPricePerUnit,
        double netProfitPerUnit,
        double roiPercent,
        long recommendedQuantity,
        double capitalUsed,
        double estimatedTotalProfit,
        long buyMovingWeek,
        long sellMovingWeek,
        long buyVolume,
        long sellVolume,
        int buyOrders,
        int sellOrders,
        List<OrderLevel> topBuyOrders,
        List<OrderLevel> topSellOffers,
        double marginScore,
        double buyActivityScore,
        double sellActivityScore,
        double liquidityRatio,
        double liquidityPenaltyFactor,
        double rawBalancedScore,
        double finalScore
) {}
