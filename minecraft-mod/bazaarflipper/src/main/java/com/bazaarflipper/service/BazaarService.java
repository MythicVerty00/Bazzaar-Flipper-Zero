package com.bazaarflipper.service;

import com.bazaarflipper.api.BazaarApiClient;
import com.bazaarflipper.api.BazaarApiResponse;
import com.bazaarflipper.config.ModConfig;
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
 * Coordinates background Bazaar polling, snapshot persistence, and flip ranking.
 * Read-only: never sends game packets, chat commands, or automated Bazaar orders.
 */
public class BazaarService {
    private static final Logger LOGGER = LoggerFactory.getLogger("bazaarflipper");

    private final ModConfig config;
    private final BazaarApiClient apiClient;
    private final FlipScoringEngine scoringEngine;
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
        this.snapshotStore = new SnapshotStore();
    }

    public ModConfig getConfig() {
        return config;
    }

    public ServiceState getState() {
        return state.get();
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

    /** Re-ranks existing cached Bazaar data immediately when budget or tax changes. */
    public void recomputeWithCurrentConfig() {
        BazaarApiResponse cached = latestResponse.get();
        if (cached == null) {
            return;
        }
        List<FlipCandidate> ranked = scoringEngine.rankTopFlips(cached, config);
        ServiceState current = state.get();
        state.set(new ServiceState(
                ranked,
                cached.lastUpdated(),
                current.lastFetchEpochMs(),
                cached.safeProducts().size(),
                current.snapshotCount(),
                false,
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
                prev.apiLastUpdatedEpochMs(),
                prev.lastFetchEpochMs(),
                prev.productCount(),
                prev.snapshotCount(),
                true,
                null
        ));
        try {
            BazaarApiResponse response = apiClient.fetchAllProducts();
            latestResponse.set(response);
            snapshotStore.save(response, config.snapshotRetentionCount);
            List<FlipCandidate> ranked = scoringEngine.rankTopFlips(response, config);
            int totalSnapshots = snapshotStore.countSnapshots();

            state.set(new ServiceState(
                    ranked,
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
            long apiLastUpdatedEpochMs,
            long lastFetchEpochMs,
            int productCount,
            int snapshotCount,
            boolean fetching,
            String lastError
    ) {
        public static ServiceState initial() {
            return new ServiceState(List.of(), 0L, 0L, 0, 0, false, null);
        }
    }
}
