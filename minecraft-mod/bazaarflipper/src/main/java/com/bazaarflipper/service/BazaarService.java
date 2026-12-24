package com.bazaarflipper.service;

import com.bazaarflipper.api.BazaarApiClient;
import com.bazaarflipper.api.BazaarApiResponse;
import com.bazaarflipper.config.ModConfig;
import com.bazaarflipper.orders.OrderEvaluation;
import com.bazaarflipper.orders.OrderStore;
import com.bazaarflipper.orders.OrderTrackerEngine;
import com.bazaarflipper.orders.TrackedOrder;
import com.bazaarflipper.ranking.FlipCandidate;
import com.bazaarflipper.ranking.FlipScoringEngine;
import com.bazaarflipper.snapshot.SnapshotStore;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared coordinator for Bazaar polling, snapshot persistence, flip ranking,
 * and automatic competition tracking of personal orders.
 * GUI, HUD, and My Orders all read from the same cached Bazaar response to
 * avoid duplicate API calls and respect rate limits.
 */
public class BazaarService {
    private static final Logger LOGGER = LoggerFactory.getLogger("bazaarflipper");

    private final ModConfig config;
    private final BazaarApiClient apiClient;
    private final FlipScoringEngine scoringEngine;
    private final OrderStore orderStore;
    private final OrderTrackerEngine orderTrackerEngine;
    private final SnapshotStore snapshotStore;

    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "BazaarFlipper-Poller");
        t.setDaemon(true);
        return t;
    });

    private final AtomicReference<BazaarApiResponse> latestResponse = new AtomicReference<>();
    private final AtomicReference<ServiceState> state = new AtomicReference<>(ServiceState.initial());
    private ScheduledFuture<?> scheduledTask;

    public BazaarService(ModConfig config) {
        this.config = config;
        this.apiClient = new BazaarApiClient();
        this.scoringEngine = new FlipScoringEngine();
        this.orderStore = new OrderStore();
        this.orderTrackerEngine = new OrderTrackerEngine();
        this.snapshotStore = new SnapshotStore();
        recomputeOrderEvaluations();
    }

    public ModConfig getConfig() {
        return config;
    }

    public OrderStore getOrderStore() {
        return orderStore;
    }

    public BazaarApiResponse getLatestResponse() {
        return latestResponse.get();
    }

    public ServiceState getState() {
        return state.get();
    }

    public boolean isDataStale() {
        ServiceState s = state.get();
        if (s.lastFetchEpochMs() <= 0L) {
            return false;
        }
        long staleThresholdMs = Math.max(120L, config.refreshIntervalSeconds * 2L) * 1000L;
        return (System.currentTimeMillis() - s.lastFetchEpochMs()) > staleThresholdMs
                || s.lastError() != null;
    }

    public synchronized void start() {
        reschedule();
    }

    public synchronized void reschedule() {
        if (scheduledTask != null) {
            scheduledTask.cancel(false);
        }
        long intervalSeconds = Math.max(30, config.refreshIntervalSeconds);
        scheduledTask = executor.scheduleAtFixedRate(this::refreshNowSafe, 0, intervalSeconds, TimeUnit.SECONDS);
    }

    public void triggerManualRefresh() {
        executor.execute(this::refreshNowSafe);
    }

    public void addTrackedOrder(TrackedOrder order) {
        orderStore.add(order);
        recomputeOrderEvaluations();
    }

    public void updateTrackedOrder(TrackedOrder order) {
        orderStore.update(order);
        recomputeOrderEvaluations();
    }

    public void removeTrackedOrder(String orderId) {
        orderStore.remove(orderId);
        recomputeOrderEvaluations();
    }

    /** Re-ranks flips and re-evaluates tracked orders using cached Bazaar data. */
    public void recomputeWithCurrentConfig() {
        BazaarApiResponse cached = latestResponse.get();
        List<OrderEvaluation> evaluatedOrders = orderTrackerEngine.evaluateAll(orderStore.list(), cached);
        if (cached == null) {
            ServiceState current = state.get();
            state.set(new ServiceState(
                    current.topFlips(),
                    evaluatedOrders,
                    current.apiLastUpdatedEpochMs(),
                    current.lastFetchEpochMs(),
                    current.productCount(),
                    current.snapshotCount(),
                    current.fetching(),
                    current.lastError()
            ));
            return;
        }
        List<FlipCandidate> ranked = scoringEngine.rankTopFlips(cached, config);
        ServiceState current = state.get();
        state.set(new ServiceState(
                ranked,
                evaluatedOrders,
                cached.lastUpdated(),
                current.lastFetchEpochMs(),
                cached.safeProducts().size(),
                current.snapshotCount(),
                false,
                current.lastError()
        ));
    }

    public void recomputeOrderEvaluations() {
        BazaarApiResponse cached = latestResponse.get();
        List<OrderEvaluation> evaluatedOrders = orderTrackerEngine.evaluateAll(orderStore.list(), cached);
        ServiceState current = state.get();
        state.set(new ServiceState(
                current.topFlips(),
                evaluatedOrders,
                current.apiLastUpdatedEpochMs(),
                current.lastFetchEpochMs(),
                current.productCount(),
                current.snapshotCount(),
                current.fetching(),
                current.lastError()
        ));
    }

    public void shutdown() {
        if (scheduledTask != null) {
            scheduledTask.cancel(true);
        }
        executor.shutdownNow();
    }

    private void refreshNowSafe() {
        ServiceState prev = state.get();
        state.set(new ServiceState(
                prev.topFlips(),
                prev.trackedOrders(),
                prev.apiLastUpdatedEpochMs(),
                prev.lastFetchEpochMs(),
                prev.productCount(),
                prev.snapshotCount(),
                true,
                prev.lastError()
        ));
        try {
            BazaarApiResponse response = apiClient.fetchAllProducts();
            latestResponse.set(response);
            snapshotStore.save(response, config.snapshotRetentionCount);
            List<FlipCandidate> ranked = scoringEngine.rankTopFlips(response, config);
            List<OrderEvaluation> evaluatedOrders = orderTrackerEngine.evaluateAll(orderStore.list(), response);
            int totalSnapshots = snapshotStore.countSnapshots();

            state.set(new ServiceState(
                    ranked,
                    evaluatedOrders,
                    response.lastUpdated(),
                    System.currentTimeMillis(),
                    response.safeProducts().size(),
                    totalSnapshots,
                    false,
                    null
            ));
        } catch (Exception e) {
            LOGGER.warn("Failed to refresh Hypixel Bazaar data: {}", e.getMessage());
            state.set(new ServiceState(
                    prev.topFlips(),
                    prev.trackedOrders(),
                    prev.apiLastUpdatedEpochMs(),
                    prev.lastFetchEpochMs(),
                    prev.productCount(),
                    prev.snapshotCount(),
                    false,
                    e.getMessage() != null ? e.getMessage() : "Network error"
            ));
        }
    }

    public record ServiceState(
            List<FlipCandidate> topFlips,
            List<OrderEvaluation> trackedOrders,
            long apiLastUpdatedEpochMs,
            long lastFetchEpochMs,
            int productCount,
            int snapshotCount,
            boolean fetching,
            String lastError
    ) {
        public static ServiceState initial() {
            return new ServiceState(List.of(), List.of(), 0L, 0L, 0, 0, false, null);
        }
    }
}
