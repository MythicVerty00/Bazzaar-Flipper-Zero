package com.bazaarflipper.snapshot;

import java.util.Map;

/**
 * Lightweight persisted snapshot of official Bazaar prices and volumes.
 */
public record PriceSnapshot(
        long capturedAtEpochMs,
        long apiLastUpdatedEpochMs,
        Map<String, ProductEntry> products
) {
    public record ProductEntry(
            double buyPrice,
            double sellPrice,
            long buyVolume,
            long sellVolume,
            long buyMovingWeek,
            long sellMovingWeek
    ) {}
}
