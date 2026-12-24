package com.bazaarflipper.ranking;

/**
 * Immutable evaluation result for a single Bazaar product.
 * All volume and order fields map directly to official Hypixel Bazaar v2 quick_status fields.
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
        double marginScore,
        double buyActivityScore,
        double sellActivityScore,
        double liquidityRatio,
        double liquidityPenaltyFactor,
        double rawBalancedScore,
        double finalScore
) {}
