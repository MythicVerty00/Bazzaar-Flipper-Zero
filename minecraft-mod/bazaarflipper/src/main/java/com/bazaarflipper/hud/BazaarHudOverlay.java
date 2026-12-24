package com.bazaarflipper.hud;

import com.bazaarflipper.config.ModConfig;
import com.bazaarflipper.gui.BazaarFlipScreen;
import com.bazaarflipper.gui.HudEditorScreen;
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
import org.joml.Matrix3x2fStack;

/**
 * Customizable on-screen HUD overlay using Minecraft 26.2 HudElementRegistry,
 * GuiGraphicsExtractor, and JOML Matrix3x2fStack scaling.
 *
 * Supports:
 *  - Free-form relative positioning (0.0..1.0) resilient to resolution & GUI scale changes
 *  - Independent HUD scale (50%..200%)
 *  - Background-only opacity (0%..100%) and optional background visibility toggle
 *  - Text ALWAYS renders at full 100% opacity so background dimming never affects legibility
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
        if (client.player == null
                || client.gui.screen() instanceof BazaarFlipScreen
                || client.gui.screen() instanceof HudEditorScreen) {
            return;
        }
        renderAt(graphics, client.font, service, config, false);
    }

    /** Shared renderer used by both live gameplay and the interactive HUD Editor preview. */
    public static HudBounds renderAt(
            GuiGraphicsExtractor graphics,
            Font font,
            BazaarService service,
            ModConfig config,
            boolean previewMode
    ) {
        HudContent content = buildContent(font, service, config, previewMode);
        float scale = Math.max(0.5f, Math.min(2.0f, config.hudScale));
        int scaledW = Math.max(1, Math.round(content.baseWidth * scale));
        int scaledH = Math.max(1, Math.round(content.baseHeight * scale));
        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();

        int maxX = Math.max(0, screenW - scaledW);
        int maxY = Math.max(0, screenH - scaledH);
        int x = clamp((int) Math.round(config.hudRelativeX * maxX), 0, maxX);
        int y = clamp((int) Math.round(config.hudRelativeY * maxY), 0, maxY);

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);

        // Background-only opacity: text stays 100% opaque (0xFF alpha).
        if (config.hudShowBackground && config.hudBgOpacityPercent > 0) {
            int bgAlpha = clamp((config.hudBgOpacityPercent * 255) / 100, 0, 255);
            int bgColor = (bgAlpha << 24) | 0x000D1117;
            graphics.fill(0, 0, content.baseWidth, content.baseHeight, bgColor);

            int borderAlpha = clamp(Math.min(255, bgAlpha + 40), 0, 255);
            int borderColor = (borderAlpha << 24) | 0x00232C3B;
            graphics.outline(0, 0, content.baseWidth, content.baseHeight, borderColor);
        }

        if (previewMode) {
            graphics.outline(-1, -1, content.baseWidth + 2, content.baseHeight + 2, 0xFFE0A639);
        }

        // Crisp full-opacity text regardless of background opacity setting.
        graphics.text(font, content.title, PADDING, PADDING, 0xFFE0A639, true);

        int rowStartY = PADDING + HEADER_HEIGHT;
        for (int i = 0; i < content.rows.length; i++) {
            graphics.text(font, content.rows[i], PADDING, rowStartY + i * ROW_HEIGHT, content.rowColor, true);
        }

        pose.popMatrix();
        return new HudBounds(x, y, scaledW, scaledH, screenW, screenH);
    }

    public static HudBounds measureBounds(
            Font font,
            BazaarService service,
            ModConfig config,
            int screenW,
            int screenH,
            boolean previewMode
    ) {
        HudContent content = buildContent(font, service, config, previewMode);
        float scale = Math.max(0.5f, Math.min(2.0f, config.hudScale));
        int scaledW = Math.max(1, Math.round(content.baseWidth * scale));
        int scaledH = Math.max(1, Math.round(content.baseHeight * scale));
        int maxX = Math.max(0, screenW - scaledW);
        int maxY = Math.max(0, screenH - scaledH);
        int x = clamp((int) Math.round(config.hudRelativeX * maxX), 0, maxX);
        int y = clamp((int) Math.round(config.hudRelativeY * maxY), 0, maxY);
        return new HudBounds(x, y, scaledW, scaledH, screenW, screenH);
    }

    private static HudContent buildContent(
            Font font,
            BazaarService service,
            ModConfig config,
            boolean previewMode
    ) {
        ServiceState state = service.getState();
        List<FlipCandidate> allFlips = state.topFlips();
        int targetCount = Math.max(1, Math.min(10, config.hudItemCount));
        int count = Math.min(targetCount, allFlips.size());

        String updatedLabel = state.apiLastUpdatedEpochMs() > 0
                ? TIME_FMT.format(Instant.ofEpochMilli(state.apiLastUpdatedEpochMs()))
                : "loading";
        String staleTag = service.isDataStale() ? " (stale)" : "";
        String title = "BazaarFlip Top " + targetCount + "  " + updatedLabel + staleTag
                + (state.fetching() ? " *" : "");

        String[] rows;
        int rowColor = 0xFFE6EDF3;

        if (state.lastError() != null && allFlips.isEmpty() && !previewMode) {
            rows = new String[]{"API error: " + truncate(state.lastError(), 28)};
            rowColor = 0xFFF87171;
        } else if (count == 0 && previewMode) {
            rows = new String[targetCount];
            for (int i = 0; i < targetCount; i++) {
                StringBuilder sb = new StringBuilder();
                sb.append(i + 1).append(". Sample Item  +125.0K");
                if (config.hudShowRoi) {
                    sb.append(" (6.4%)");
                }
                if (config.hudShowPrices) {
                    sb.append("  1.2K/1.3K");
                }
                rows[i] = sb.toString();
            }
            rowColor = 0xFFCBD5E1;
        } else if (count == 0) {
            rows = new String[]{"Loading Bazaar API..."};
            rowColor = 0xFF94A3B8;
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

        int baseW = maxWidth + PADDING * 2;
        int baseH = HEADER_HEIGHT + (rows.length * ROW_HEIGHT) + PADDING * 2;
        return new HudContent(title, rows, rowColor, baseW, baseH);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String truncate(String text, int maxChars) {
        if (text == null || text.length() <= maxChars) {
            return text == null ? "" : text;
        }
        return text.substring(0, maxChars - 1) + "…";
    }

    private record HudContent(String title, String[] rows, int rowColor, int baseWidth, int baseHeight) {}

    public record HudBounds(int x, int y, int width, int height, int screenWidth, int screenHeight) {
        public boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
        }
    }
}
