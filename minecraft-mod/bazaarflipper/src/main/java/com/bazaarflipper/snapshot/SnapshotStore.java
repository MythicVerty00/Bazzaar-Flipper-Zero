package com.bazaarflipper.snapshot;

import com.bazaarflipper.api.BazaarApiResponse;
import com.bazaarflipper.api.BazaarApiResponse.BazaarProduct;
import com.bazaarflipper.api.BazaarApiResponse.QuickStatus;
import com.bazaarflipper.config.ModConfig;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stores periodic JSON snapshots under config/bazaarflipper/snapshots/
 * and prunes old snapshots according to ModConfig.snapshotRetentionCount.
 */
public class SnapshotStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("bazaarflipper");
    private static final Gson GSON = new GsonBuilder().create();

    private final Path snapshotDir;

    public SnapshotStore() {
        this.snapshotDir = ModConfig.getConfigDir().resolve("snapshots");
    }

    public SnapshotStore(Path snapshotDir) {
        this.snapshotDir = snapshotDir;
    }

    public PriceSnapshot save(BazaarApiResponse apiResponse, int retentionCount) {
        Map<String, PriceSnapshot.ProductEntry> entries = new LinkedHashMap<>();
        for (Map.Entry<String, BazaarProduct> e : apiResponse.safeProducts().entrySet()) {
            BazaarProduct product = e.getValue();
            if (product == null || product.quickStatus() == null) {
                continue;
            }
            QuickStatus qs = product.quickStatus();
            entries.put(e.getKey(), new PriceSnapshot.ProductEntry(
                    qs.buyPrice(),
                    qs.sellPrice(),
                    qs.buyVolume(),
                    qs.sellVolume(),
                    qs.buyMovingWeek(),
                    qs.sellMovingWeek()
            ));
        }

        long now = System.currentTimeMillis();
        PriceSnapshot snapshot = new PriceSnapshot(now, apiResponse.lastUpdated(), entries);
        try {
            Files.createDirectories(snapshotDir);
            Path file = snapshotDir.resolve("snapshot-" + now + ".json");
            Files.writeString(file, GSON.toJson(snapshot), StandardCharsets.UTF_8);
            pruneOldSnapshots(retentionCount);
        } catch (IOException e) {
            LOGGER.warn("Failed to persist Bazaar snapshot", e);
        }
        return snapshot;
    }

    public int countSnapshots() {
        if (!Files.isDirectory(snapshotDir)) {
            return 0;
        }
        try (Stream<Path> stream = Files.list(snapshotDir)) {
            return (int) stream.filter(this::isSnapshotFile).count();
        } catch (IOException e) {
            return 0;
        }
    }

    public PriceSnapshot loadOldestRecentSnapshot() {
        if (!Files.isDirectory(snapshotDir)) {
            return null;
        }
        try (Stream<Path> stream = Files.list(snapshotDir)) {
            List<Path> files = stream
                    .filter(this::isSnapshotFile)
                    .sorted(Comparator.comparing(Path::getFileName))
                    .toList();
            if (files.isEmpty()) {
                return null;
            }
            String json = Files.readString(files.get(0), StandardCharsets.UTF_8);
            return GSON.fromJson(json, PriceSnapshot.class);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private void pruneOldSnapshots(int retentionCount) throws IOException {
        try (Stream<Path> stream = Files.list(snapshotDir)) {
            List<Path> files = stream
                    .filter(this::isSnapshotFile)
                    .sorted(Comparator.comparing(Path::getFileName))
                    .toList();
            int excess = files.size() - retentionCount;
            for (int i = 0; i < excess; i++) {
                Files.deleteIfExists(files.get(i));
            }
        }
    }

    private boolean isSnapshotFile(Path path) {
        String name = path.getFileName().toString();
        return name.startsWith("snapshot-") && name.endsWith(".json");
    }
}
