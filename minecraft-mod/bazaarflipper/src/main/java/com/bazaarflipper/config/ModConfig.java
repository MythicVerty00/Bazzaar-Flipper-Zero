package com.bazaarflipper.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Persistent JSON configuration stored under config/bazaarflipper/config.json.
 * All defaults match standard Hypixel SkyBlock Bazaar mechanics.
 */
public class ModConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("bazaarflipper");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Player investment budget in SkyBlock coins. */
    public double investmentBudget = 10_000_000.0;

    /**
     * Bazaar sales tax percentage deducted when a Sell Offer fills.
     * Standard is 1.25% (1.125% with Flipper Upgrade I, 1.0% with Upgrade II).
     */
    public double sellTaxPercent = 1.25;

    /** Optional buy-side fee percentage (0.0 by default in Hypixel SkyBlock). */
    public double buyTaxPercent = 0.0;

    /** Price step added to best buy order / subtracted from best sell offer. */
    public double priceOffset = 0.1;

    /** Maximum items per recommended flip (71,680 is the Hypixel single-order limit). */
    public int maxOrderQuantity = 71_680;

    /** How often to fetch fresh Bazaar data and store a snapshot (minimum 30s). */
    public int refreshIntervalSeconds = 60;

    /** Maximum number of saved price snapshot JSON files kept on disk. */
    public int snapshotRetentionCount = 120;

    /** Number of top flips shown in the GUI. */
    public int topResultsCount = 10;

    /** Balanced ranking weights (automatically normalized if modified). */
    public double weightMargin = 0.40;
    public double weightBuyActivity = 0.30;
    public double weightSellActivity = 0.30;

    /**
     * Threshold ratio (investment / estimatedDailyCoinLiquidity) above which the
     * liquidity penalty begins reducing a product's final score.
     */
    public double liquidityPenaltyThresholdRatio = 0.05;

    /** Multiplier controlling how aggressively illiquid items are penalized. */
    public double liquidityPenaltyStrength = 4.0;

    /** Use top order book levels (sell_summary[0] / buy_summary[0]) when present. */
    public boolean useOrderBookTopPrice = true;

    /** Product IDs to exclude from recommendations. */
    public Set<String> excludedProductIds = new HashSet<>();

    /** On-screen HUD overlay settings (editable directly inside the Full GUI or via command). */
    public boolean hudEnabled = true;
    public int hudItemCount = 5;
    public HudAnchor hudAnchor = HudAnchor.TOP_LEFT;
    public int hudOffsetX = 8;
    public int hudOffsetY = 8;
    public boolean hudShowPrices = true;
    public boolean hudShowRoi = true;

    public enum HudAnchor {
        TOP_LEFT("Top-Left"),
        TOP_RIGHT("Top-Right"),
        BOTTOM_LEFT("Bottom-Left"),
        BOTTOM_RIGHT("Bottom-Right");

        private final String label;

        HudAnchor(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public HudAnchor next() {
            HudAnchor[] values = values();
            return values[(this.ordinal() + 1) % values.length];
        }
    }

    public static Path getConfigDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("bazaarflipper");
    }

    public static Path getConfigFile() {
        return getConfigDir().resolve("config.json");
    }

    public static ModConfig load() {
        Path file = getConfigFile();
        if (Files.exists(file)) {
            try {
                String json = Files.readString(file, StandardCharsets.UTF_8);
                ModConfig loaded = GSON.fromJson(json, ModConfig.class);
                if (loaded != null) {
                    loaded.sanitize();
                    return loaded;
                }
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("Failed to read config.json, reverting to defaults", e);
            }
        }
        ModConfig defaults = new ModConfig();
        defaults.save();
        return defaults;
    }

    public void save() {
        sanitize();
        try {
            Files.createDirectories(getConfigDir());
            Files.writeString(getConfigFile(), GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Failed to save config.json", e);
        }
    }

    public void sanitize() {
        if (!Double.isFinite(investmentBudget) || investmentBudget < 1_000.0) {
            investmentBudget = 1_000.0;
        }
        if (!Double.isFinite(sellTaxPercent) || sellTaxPercent < 0.0 || sellTaxPercent > 25.0) {
            sellTaxPercent = 1.25;
        }
        if (!Double.isFinite(buyTaxPercent) || buyTaxPercent < 0.0 || buyTaxPercent > 25.0) {
            buyTaxPercent = 0.0;
        }
        if (!Double.isFinite(priceOffset) || priceOffset < 0.0 || priceOffset > 1_000.0) {
            priceOffset = 0.1;
        }
        if (maxOrderQuantity < 1) {
            maxOrderQuantity = 71_680;
        }
        if (refreshIntervalSeconds < 30) {
            refreshIntervalSeconds = 30;
        }
        if (snapshotRetentionCount < 5) {
            snapshotRetentionCount = 5;
        }
        if (topResultsCount < 1 || topResultsCount > 50) {
            topResultsCount = 10;
        }
        if (excludedProductIds == null) {
            excludedProductIds = new HashSet<>();
        }
        if (hudItemCount < 1 || hudItemCount > 10) {
            hudItemCount = 5;
        }
        if (hudAnchor == null) {
            hudAnchor = HudAnchor.TOP_LEFT;
        }
        if (hudOffsetX < 0 || hudOffsetX > 400) {
            hudOffsetX = 8;
        }
        if (hudOffsetY < 0 || hudOffsetY > 400) {
            hudOffsetY = 8;
        }
    }
}
