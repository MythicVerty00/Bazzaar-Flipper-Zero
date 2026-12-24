package com.bazaarflipper.orders;

import java.util.UUID;

/**
 * Persistent record for a tracked personal Bazaar order.
 * Clearly distinguishes manually entered orders from any authorized retrieval source.
 */
public record TrackedOrder(
        String id,
        String productId,
        OrderType orderType,
        double pricePerUnit,
        long originalQuantity,
        long remainingQuantity,
        OrderSource source,
        long createdAtEpochMs
) {
    public enum OrderType {
        BUY_ORDER("Buy Order"),
        SELL_OFFER("Sell Offer");

        private final String label;

        OrderType(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum OrderSource {
        MANUAL("Manual"),
        AUTHORIZED_API("Authorized API");

        private final String label;

        OrderSource(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public static TrackedOrder createManual(
            String productId,
            OrderType orderType,
            double pricePerUnit,
            long originalQuantity,
            long remainingQuantity
    ) {
        long safeOrig = Math.max(1L, originalQuantity);
        long safeRem = Math.max(0L, Math.min(safeOrig, remainingQuantity));
        return new TrackedOrder(
                UUID.randomUUID().toString(),
                normalizeProductId(productId),
                orderType,
                Math.max(0.1, pricePerUnit),
                safeOrig,
                safeRem,
                OrderSource.MANUAL,
                System.currentTimeMillis()
        );
    }

    public long filledQuantity() {
        return Math.max(0L, originalQuantity - remainingQuantity);
    }

    public double fillPercent() {
        if (originalQuantity <= 0L) {
            return 0.0;
        }
        return (filledQuantity() * 100.0) / originalQuantity;
    }

    public static String normalizeProductId(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toUpperCase().replace(' ', '_');
    }
}
