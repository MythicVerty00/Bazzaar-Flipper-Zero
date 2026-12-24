package com.bazaarflipper.hud;

import com.bazaarflipper.config.ModConfig;
import com.bazaarflipper.gui.BazaarFlipScreen;
import com.bazaarflipper.ranking.FlipCandidate;
import com.bazaarflipper.service.BazaarService;
import com.bazaarflipper.service.BazaarService.ServiceState;
import com.bazaarflipper.util.NumberFormatUtil;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Always-available on-screen HUD showing the top-ranked Bazaar flips while playing.
 * Uses Minecraft 26.2's HudElementRegistry and GuiGraphicsExtractor pipeline.
 * Automatically reflects fresh Bazaar API snapshots and GUI/config updates.
 */
public final class BazaarHudOverlay {
    private static final Identifier HUD_ID =
            Identifier.fromNamespaceAndPath("bazaarflipper", "bazaar_hud");
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private static final int PADDING = 5;
    private static final int HEADER_HEIGHT = 12;
    private static final int ROW_HEIGHT = 11;

    private BazaarHudOverlay() {}

    public static void register(BazaarService service) {
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                HUD_ID,
                (graphics, deltaTracker) -> renderHud(graphics, deltaTracker, service)
        );
    }

    private static void renderHud(
            GuiGraphicsExtractor graphics,
            DeltaTracker deltaTracker,
            BazaarService service
    ) {
        ModConfig config = service.getConfig();
        if (!config.hudEnabled) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.screen() instanceof BazaarFlipScreen) {
            return;
        }

        Font font = client.font;
        ServiceState state = service.getState();
        List<FlipCandidate> allFlips = state.topFlips();
        int count = Math.min(Math.max(1, config.hudItemCount), allFlips.size());

        String updatedLabel = state.apiLastUpdatedEpochMs() > 0
                ? TIME_FMT.format(Instant.ofEpochMilli(state.apiLastUpdatedEpochMs()))
                : "loading";
        String title = "BazaarFlip Top " + config.hudItemCount + "  " + updatedLabel
                + (state.fetching() ? " *" : "");

        String[] rows;
        if (state.lastError() != null && allFlips.isEmpty()) {
            rows = new String[]{"API error: " + truncate(state.lastError(), 28)};
        } else if (count == 0) {
            rows = new String[]{"Loading Bazaar API..."};
        } else {
            rows = new String[count];
            for (int i = 0; i < count; i++) {
                FlipCandidate f = allFlips.get(i);
                StringBuilder sb = new StringBuilder();
                sb.append(i + 1).append(". ").append(truncate(f.displayName(), 18))
                        .append("  +").append(NumberFormatUtil.formatCoins(f.estimatedTotalProfit()));
                if (config.hudShowRoi) {
                    sb.append(" (").append(NumberFormatUtil.formatPercent(f.roiPercent())).append(')');
                }
                if (config.hudShowPrices) {
                    sb.append("  ").append(NumberFormatUtil.formatCoins(f.targetBuyOrderPrice()))
                            .append('/').append(NumberFormatUtil.formatCoins(f.targetSellOfferPrice()));
                }
                rows[i] = sb.toString();
            }
        }

        int maxWidth = font.width(title);
        for (String row : rows) {
            maxWidth = Math.max(maxWidth, font.width(row));
        }

        int boxWidth = maxWidth + PADDING * 2;
        int boxHeight = HEADER_HEIGHT + (rows.length * ROW_HEIGHT) + PADDING * 2;
        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();

        int x = switch (config.hudAnchor) {
            case TOP_RIGHT, BOTTOM_RIGHT -> Math.max(2, screenWidth - boxWidth - config.hudOffsetX);
            case TOP_LEFT, BOTTOM_LEFT -> Math.min(Math.max(2, config.hudOffsetX), Math.max(2, screenWidth - boxWidth - 2));
        };
        int y = switch (config.hudAnchor) {
            case BOTTOM_LEFT, BOTTOM_RIGHT -> Math.max(2, screenHeight - boxHeight - config.hudOffsetY);
            case TOP_LEFT, TOP_RIGHT -> Math.min(Math.max(2, config.hudOffsetY), Math.max(2, screenHeight - boxHeight - 2));
        };

        graphics.fill(x, y, x + boxWidth, y + boxHeight, 0xB80D1117);
        graphics.outline(x, y, boxWidth, boxHeight, 0xFF232C3B);

        graphics.text(font, title, x + PADDING, y + PADDING, 0xFFE0A639, true);

        int rowStartY = y + PADDING + HEADER_HEIGHT;
        for (int i = 0; i < rows.length; i++) {
            int color = (state.lastError() != null && allFlips.isEmpty())
                    ? 0xFFF87171
                    : (count == 0 ? 0xFF94A3B8 : 0xFFE6EDF3);
            graphics.text(font, rows[i], x + PADDING, rowStartY + i * ROW_HEIGHT, color, true);
        }
    }

    private static String truncate(String text, int maxChars) {
        if (text == null || text.length() <= maxChars) {
            return text == null ? "" : text;
        }
        return text.substring(0, maxChars - 1) + "…";
    }
}
