package com.bazaarflipper.orders;

import com.bazaarflipper.api.BazaarApiResponse.OrderLevel;
import java.util.List;

/**
 * Live competition and queue evaluation for a tracked personal Bazaar order.
 * Queue quantities and waiting times are clearly labeled estimates based only
 * on official public order-book depth and trailing 7-day moving volume.
 * Never claims a public Bazaar order belongs to the player.
 */
public record OrderEvaluation(
        TrackedOrder order,
        String displayName,
        CompetitionStatus status,
        String statusMessage,
        double bestCompetingPrice,
        double priceDifference,
        long betterPriceQty,
        long samePriceQty,
        int samePriceOrderCount,
        long estimatedAheadQty,
        double estimatedFirstFillMinutes,
        double estimatedFullFillMinutes,
        boolean matchingPriceVisibleInBook,
        List<OrderLevel> topBuyOrders,
        List<OrderLevel> topSellOffers,
        long buyMovingWeek,
        long sellMovingWeek,
        long buyVolume,
        long sellVolume,
        int buyOrders,
        int sellOrders
) {
    public enum CompetitionStatus {
        TOP_PRICE("TOP PRICE", 0xFF4ADE80),
        SAME_PRICE("SAME PRICE", 0xFFFBBF24),
        OUTBID("OUTBID", 0xFFF87171),
        UNDERCUT("UNDERCUT", 0xFFF87171),
        INACTIVE("INACTIVE", 0xFF94A3B8);

        private final String label;
        private final int argbColor;

        CompetitionStatus(String label, int argbColor) {
            this.label = label;
            this.argbColor = argbColor;
        }

        public String label() {
            return label;
        }

        public int argbColor() {
            return argbColor;
        }
    }

    public boolean isUncertainQueue() {
        return status == CompetitionStatus.SAME_PRICE || (samePriceOrderCount > 1);
    }

    public static String formatEstimateMinutes(double minutes) {
        if (!Double.isFinite(minutes) || minutes < 0.0) {
            return "n/a";
        }
        if (minutes < 1.0) {
            return "~<1m";
        }
        if (minutes < 60.0) {
            return "~" + Math.round(minutes) + "m";
        }
        double hours = minutes / 60.0;
        if (hours < 24.0) {
            return String.format("~%.1fh", hours);
        }
        return String.format("~%.1fd", hours / 24.0);
    }
}
