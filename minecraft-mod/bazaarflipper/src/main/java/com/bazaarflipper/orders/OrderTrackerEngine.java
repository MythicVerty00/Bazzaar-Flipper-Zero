package com.bazaarflipper.orders;

import com.bazaarflipper.api.BazaarApiResponse;
import com.bazaarflipper.api.BazaarApiResponse.BazaarProduct;
import com.bazaarflipper.api.BazaarApiResponse.OrderLevel;
import com.bazaarflipper.api.BazaarApiResponse.QuickStatus;
import com.bazaarflipper.orders.OrderEvaluation.CompetitionStatus;
import com.bazaarflipper.orders.TrackedOrder.OrderType;
import com.bazaarflipper.util.NumberFormatUtil;
import java.util.ArrayList;
import java.util.List;

/**
 * Compares tracked personal orders against the shared official Bazaar API order book.
 * Never assumes a public order belongs to the player solely because price and quantity match.
 */
public class OrderTrackerEngine {
    private static final double PRICE_EPSILON = 0.005;
    private static final double MINUTES_PER_WEEK = 7.0 * 24.0 * 60.0;

    public List<OrderEvaluation> evaluateAll(List<TrackedOrder> orders, BazaarApiResponse apiResponse) {
        if (orders == null || orders.isEmpty()) {
            return List.of();
        }
        List<OrderEvaluation> results = new ArrayList<>(orders.size());
        for (TrackedOrder order : orders) {
            results.add(evaluateOne(order, apiResponse));
        }
        return results;
    }

    public OrderEvaluation evaluateOne(TrackedOrder order, BazaarApiResponse apiResponse) {
        String displayName = NumberFormatUtil.prettifyProductId(order.productId());
        if (order.remainingQuantity() <= 0L) {
            return inactive(order, displayName, "Order completed (0 remaining).", apiResponse);
        }
        if (apiResponse == null || apiResponse.safeProducts().isEmpty()) {
            return inactive(order, displayName, "Waiting for live Bazaar API data.", null);
        }

        BazaarProduct product = apiResponse.safeProducts().get(order.productId());
        if (product == null || product.quickStatus() == null) {
            return inactive(order, displayName, "Product not found in Hypixel Bazaar API.", apiResponse);
        }

        QuickStatus qs = product.quickStatus();
        // Official Hypixel naming:
        // sell_summary = existing Buy Orders (highest price first)
        // buy_summary  = existing Sell Offers (lowest price first)
        List<OrderLevel> buyBook = limit(product.safeSellSummary(), 5);
        List<OrderLevel> sellBook = limit(product.safeBuySummary(), 5);
        List<OrderLevel> sameSideBook = order.orderType() == OrderType.BUY_ORDER
                ? product.safeSellSummary()
                : product.safeBuySummary();

        double bestPrice = resolveBestPrice(order.orderType(), sameSideBook, qs);
        if (bestPrice <= 0.0) {
            return inactive(order, displayName, "Insufficient order-book data.", apiResponse);
        }

        long betterQty = 0L;
        long sameQty = 0L;
        int sameOrders = 0;
        boolean matchingPriceVisible = false;

        for (OrderLevel level : sameSideBook) {
            double diff = order.orderType() == OrderType.BUY_ORDER
                    ? (level.pricePerUnit() - order.pricePerUnit())
                    : (order.pricePerUnit() - level.pricePerUnit());

            if (diff > PRICE_EPSILON) {
                betterQty += level.amount();
            } else if (Math.abs(diff) <= PRICE_EPSILON) {
                sameQty += level.amount();
                sameOrders += level.orders();
                matchingPriceVisible = true;
            }
        }

        double priceDiff;
        CompetitionStatus status;
        String statusMessage;

        if (order.orderType() == OrderType.BUY_ORDER) {
            priceDiff = bestPrice - order.pricePerUnit();
            if (priceDiff > PRICE_EPSILON) {
                status = CompetitionStatus.OUTBID;
                statusMessage = String.format("Another buy order is %.2f coins higher than yours.", priceDiff);
            } else if (sameOrders > 1) {
                status = CompetitionStatus.SAME_PRICE;
                statusMessage = "Top price shared with " + (sameOrders - 1)
                        + " other order(s); queue position uncertain.";
            } else if (sameOrders == 1 && Math.abs(priceDiff) <= PRICE_EPSILON) {
                status = CompetitionStatus.TOP_PRICE;
                statusMessage = "Matches highest buy order (public book cannot verify ownership).";
            } else {
                status = CompetitionStatus.TOP_PRICE;
                statusMessage = "At or above highest visible buy order.";
            }
        } else {
            priceDiff = order.pricePerUnit() - bestPrice;
            if (priceDiff > PRICE_EPSILON) {
                status = CompetitionStatus.UNDERCUT;
                statusMessage = String.format("Another sell offer is %.2f coins cheaper than yours.", priceDiff);
            } else if (sameOrders > 1) {
                status = CompetitionStatus.SAME_PRICE;
                statusMessage = "Top price shared with " + (sameOrders - 1)
                        + " other offer(s); queue position uncertain.";
            } else if (sameOrders == 1 && Math.abs(priceDiff) <= PRICE_EPSILON) {
                status = CompetitionStatus.TOP_PRICE;
                statusMessage = "Matches lowest sell offer (public book cannot verify ownership).";
            } else {
                status = CompetitionStatus.TOP_PRICE;
                statusMessage = "At or below lowest visible sell offer.";
            }
        }

        // Conservative estimate: includes better-priced volume plus same-price volume
        // because public API cannot separate your order from same-price competitors.
        long estimatedAhead = betterQty + (sameOrders > 1 ? Math.max(0L, sameQty - order.remainingQuantity()) : 0L);

        // Moving-week volume used strictly for rough, clearly-labeled estimates.
        long weeklyFlow = order.orderType() == OrderType.BUY_ORDER
                ? qs.sellMovingWeek()
                : qs.buyMovingWeek();

        double firstFillMinutes = -1.0;
        double fullFillMinutes = -1.0;
        if (weeklyFlow > 0L) {
            double itemsPerMin = weeklyFlow / MINUTES_PER_WEEK;
            if (itemsPerMin > 0.0) {
                firstFillMinutes = betterQty / itemsPerMin;
                fullFillMinutes = (estimatedAhead + order.remainingQuantity()) / itemsPerMin;
            }
        }

        return new OrderEvaluation(
                order,
                displayName,
                status,
                statusMessage,
                bestPrice,
                Math.max(0.0, priceDiff),
                betterQty,
                sameQty,
                sameOrders,
                estimatedAhead,
                firstFillMinutes,
                fullFillMinutes,
                matchingPriceVisible,
                buyBook,
                sellBook,
                qs.buyMovingWeek(),
                qs.sellMovingWeek(),
                qs.buyVolume(),
                qs.sellVolume(),
                qs.buyOrders(),
                qs.sellOrders()
        );
    }

    private OrderEvaluation inactive(
            TrackedOrder order,
            String displayName,
            String message,
            BazaarApiResponse apiResponse
    ) {
        BazaarProduct product = apiResponse != null ? apiResponse.safeProducts().get(order.productId()) : null;
        QuickStatus qs = product != null ? product.quickStatus() : null;
        return new OrderEvaluation(
                order,
                displayName,
                CompetitionStatus.INACTIVE,
                message,
                0.0,
                0.0,
                0L,
                0L,
                0,
                0L,
                -1.0,
                -1.0,
                false,
                product != null ? limit(product.safeSellSummary(), 5) : List.of(),
                product != null ? limit(product.safeBuySummary(), 5) : List.of(),
                qs != null ? qs.buyMovingWeek() : 0L,
                qs != null ? qs.sellMovingWeek() : 0L,
                qs != null ? qs.buyVolume() : 0L,
                qs != null ? qs.sellVolume() : 0L,
                qs != null ? qs.buyOrders() : 0,
                qs != null ? qs.sellOrders() : 0
        );
    }

    private double resolveBestPrice(OrderType type, List<OrderLevel> sameSideBook, QuickStatus qs) {
        if (!sameSideBook.isEmpty() && sameSideBook.get(0).pricePerUnit() > 0.0) {
            return sameSideBook.get(0).pricePerUnit();
        }
        return type == OrderType.BUY_ORDER ? qs.sellPrice() : qs.buyPrice();
    }

    private List<OrderLevel> limit(List<OrderLevel> list, int max) {
        if (list == null || list.isEmpty()) {
            return List.of();
        }
        return List.copyOf(list.subList(0, Math.min(max, list.size())));
    }
}
