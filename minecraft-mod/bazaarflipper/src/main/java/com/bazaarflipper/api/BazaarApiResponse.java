package com.bazaarflipper.api;

import com.google.gson.annotations.SerializedName;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Exact representation of the official Hypixel SkyBlock Bazaar v2 API response:
 * GET https://api.hypixel.net/v2/skyblock/bazaar (no API key required).
 *
 * IMPORTANT OFFICIAL API PERSPECTIVE NOTE:
 * Hypixel names order arrays from the perspective of a player performing an INSTANT action:
 * - {@code buy_summary} holds active SELL OFFERS (items players can instantly buy; lowest price first).
 * - {@code sell_summary} holds active BUY ORDERS (offers players can instantly sell into; highest price first).
 * - {@code quick_status.buyPrice} is the weighted instant-buy price (from buy_summary).
 * - {@code quick_status.sellPrice} is the weighted instant-sell price (from sell_summary).
 * - {@code quick_status.buyMovingWeek} is trailing 7-day instant-buy volume (sell offers filled).
 * - {@code quick_status.sellMovingWeek} is trailing 7-day instant-sell volume (buy orders filled).
 */
public record BazaarApiResponse(
        boolean success,
        long lastUpdated,
        Map<String, BazaarProduct> products
) {
    public Map<String, BazaarProduct> safeProducts() {
        return products == null ? Collections.emptyMap() : products;
    }

    public record BazaarProduct(
            @SerializedName("product_id") String productId,
            @SerializedName("sell_summary") List<OrderLevel> sellSummary,
            @SerializedName("buy_summary") List<OrderLevel> buySummary,
            @SerializedName("quick_status") QuickStatus quickStatus
    ) {
        /** Existing player Buy Orders (prices you compete with when placing a Buy Order). */
        public List<OrderLevel> safeSellSummary() {
            return sellSummary == null ? Collections.emptyList() : sellSummary;
        }

        /** Existing player Sell Offers (prices you compete with when placing a Sell Offer). */
        public List<OrderLevel> safeBuySummary() {
            return buySummary == null ? Collections.emptyList() : buySummary;
        }
    }

    public record OrderLevel(
            long amount,
            double pricePerUnit,
            int orders
    ) {}

    public record QuickStatus(
            String productId,
            double sellPrice,
            long sellVolume,
            long sellMovingWeek,
            int sellOrders,
            double buyPrice,
            long buyVolume,
            long buyMovingWeek,
            int buyOrders
    ) {}
}
