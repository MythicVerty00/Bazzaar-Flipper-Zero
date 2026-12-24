package com.bazaarflipper.gui;

import com.bazaarflipper.api.BazaarApiResponse.OrderLevel;
import com.bazaarflipper.config.ModConfig;
import com.bazaarflipper.ranking.FlipCandidate;
import com.bazaarflipper.service.BazaarService;
import com.bazaarflipper.service.BazaarService.ServiceState;
import com.bazaarflipper.util.NumberFormatUtil;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Full client-side GUI for Minecraft 26.2+ displaying:
 *  - Budget, sell tax %, and manual refresh controls
 *  - Direct in-GUI HUD customization (toggle, Top 1/3/5/10 count, corner anchor, prices, ROI)
 *  - Complete Top 10 ranked flips list
 *  - Selected item inspector with current top Buy Orders (sell_summary) and Sell Offers (buy_summary)
 *
 * Strictly read-only: never places orders or automates Hypixel menus.
 */
public class BazaarFlipScreen extends Screen {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final int[] HUD_COUNT_PRESETS = {1, 3, 5, 10};

    private static final int ROW_HEIGHT = 15;
    private static final int TABLE_HEADER_Y = 82;
    private static final int TABLE_TOP = 97;

    private final BazaarService service;
    private final Screen parent;

    private EditBox budgetField;
    private EditBox taxField;
    private Button hudToggleBtn;
    private Button hudCountBtn;
    private Button hudCornerBtn;
    private Button hudPricesBtn;
    private Button hudRoiBtn;

    private int selectedIndex = 0;
    private String feedbackMessage = "";

    public BazaarFlipScreen(BazaarService service, Screen parent) {
        super(Component.translatable("screen.bazaarflipper.title"));
        this.service = service;
        this.parent = parent;
    }

    @Override
    protected void init() {
        ModConfig config = service.getConfig();
        int panelWidth = Math.min(760, this.width - 24);
        int left = Math.max(12, (this.width - panelWidth) / 2);

        // Row 1: Market & budget controls
        this.budgetField = new EditBox(this.font, left + 78, 30, 108, 18, Component.literal("Budget"));
        this.budgetField.setMaxLength(16);
        this.budgetField.setValue(String.valueOf((long) config.investmentBudget));
        this.addRenderableWidget(this.budgetField);

        this.taxField = new EditBox(this.font, left + 236, 30, 48, 18, Component.literal("Tax"));
        this.taxField.setMaxLength(8);
        this.taxField.setValue(String.valueOf(config.sellTaxPercent));
        this.addRenderableWidget(this.taxField);

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.apply"), btn -> applySettings())
                .bounds(left + 292, 29, 54, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.refresh"), btn -> {
            service.triggerManualRefresh();
            feedbackMessage = "Refreshing public Bazaar API...";
        }).bounds(left + 352, 29, 62, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.copy_id"), btn -> copySelectedId())
                .bounds(left + 420, 29, 62, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.close"), btn -> this.onClose())
                .bounds(left + panelWidth - 56, 29, 56, 20)
                .build());

        // Row 2: Customizable On-Screen HUD controls (all accessible without commands)
        this.hudToggleBtn = this.addRenderableWidget(Button.builder(hudToggleLabel(config), btn -> {
            config.hudEnabled = !config.hudEnabled;
            config.save();
            btn.setMessage(hudToggleLabel(config));
            feedbackMessage = "On-screen HUD " + (config.hudEnabled ? "enabled." : "disabled.");
        }).bounds(left, 54, 86, 20).build());

        this.hudCountBtn = this.addRenderableWidget(Button.builder(hudCountLabel(config), btn -> {
            config.hudItemCount = nextHudCount(config.hudItemCount);
            config.save();
            btn.setMessage(hudCountLabel(config));
            feedbackMessage = "HUD now displays Top " + config.hudItemCount + " flips.";
        }).bounds(left + 92, 54, 96, 20).build());

        this.hudCornerBtn = this.addRenderableWidget(Button.builder(hudCornerLabel(config), btn -> {
            config.hudAnchor = config.hudAnchor.next();
            config.save();
            btn.setMessage(hudCornerLabel(config));
            feedbackMessage = "HUD corner moved to " + config.hudAnchor.label() + ".";
        }).bounds(left + 194, 54, 128, 20).build());

        this.hudPricesBtn = this.addRenderableWidget(Button.builder(hudPricesLabel(config), btn -> {
            config.hudShowPrices = !config.hudShowPrices;
            config.save();
            btn.setMessage(hudPricesLabel(config));
        }).bounds(left + 328, 54, 92, 20).build());

        this.hudRoiBtn = this.addRenderableWidget(Button.builder(hudRoiLabel(config), btn -> {
            config.hudShowRoi = !config.hudShowRoi;
            config.save();
            btn.setMessage(hudRoiLabel(config));
        }).bounds(left + 426, 54, 78, 20).build());
    }

    private Component hudToggleLabel(ModConfig config) {
        return Component.literal("HUD: " + (config.hudEnabled ? "ON" : "OFF"));
    }

    private Component hudCountLabel(ModConfig config) {
        return Component.literal("HUD: Top " + config.hudItemCount);
    }

    private Component hudCornerLabel(ModConfig config) {
        return Component.literal("Pos: " + config.hudAnchor.label());
    }

    private Component hudPricesLabel(ModConfig config) {
        return Component.literal("Prices: " + (config.hudShowPrices ? "ON" : "OFF"));
    }

    private Component hudRoiLabel(ModConfig config) {
        return Component.literal("ROI: " + (config.hudShowRoi ? "ON" : "OFF"));
    }

    private int nextHudCount(int current) {
        for (int i = 0; i < HUD_COUNT_PRESETS.length; i++) {
            if (HUD_COUNT_PRESETS[i] == current) {
                return HUD_COUNT_PRESETS[(i + 1) % HUD_COUNT_PRESETS.length];
            }
        }
        return 5;
    }

    private void applySettings() {
        ModConfig config = service.getConfig();
        try {
            double parsedBudget = Double.parseDouble(budgetField.getValue().replace(",", "").trim());
            double parsedTax = Double.parseDouble(taxField.getValue().replace("%", "").trim());
            if (parsedBudget < 1_000.0) {
                feedbackMessage = "Budget must be at least 1,000 coins.";
                return;
            }
            if (parsedTax < 0.0 || parsedTax > 25.0) {
                feedbackMessage = "Tax must be between 0% and 25%.";
                return;
            }
            config.investmentBudget = parsedBudget;
            config.sellTaxPercent = parsedTax;
            config.save();
            service.recomputeWithCurrentConfig();
            feedbackMessage = "Updated budget & tax. Re-ranked cached products.";
        } catch (NumberFormatException e) {
            feedbackMessage = "Invalid number in budget or tax field.";
        }
    }

    private void copySelectedId() {
        List<FlipCandidate> flips = service.getState().topFlips();
        if (flips.isEmpty() || selectedIndex < 0 || selectedIndex >= flips.size()) {
            return;
        }
        String id = flips.get(selectedIndex).productId();
        if (this.minecraft != null) {
            this.minecraft.keyboardHandler.setClipboard(id);
            feedbackMessage = "Copied " + id + " to clipboard.";
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int panelWidth = Math.min(760, this.width - 24);
        int left = Math.max(12, (this.width - panelWidth) / 2);
        List<FlipCandidate> flips = service.getState().topFlips();

        double mouseX = event.x();
        double mouseY = event.y();
        if (event.button() == 0 && mouseX >= left && mouseX <= left + panelWidth && mouseY >= TABLE_TOP) {
            int row = (int) ((mouseY - TABLE_TOP) / ROW_HEIGHT);
            if (row >= 0 && row < flips.size()) {
                selectedIndex = row;
                return true;
            }
        }
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        int panelWidth = Math.min(760, this.width - 24);
        int left = Math.max(12, (this.width - panelWidth) / 2);
        graphics.fill(left - 6, 8, left + panelWidth + 6, this.height - 8, 0xDF0D1117);
        graphics.outline(left - 6, 8, panelWidth + 12, this.height - 16, 0xFF232C3B);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        int panelWidth = Math.min(760, this.width - 24);
        int left = Math.max(12, (this.width - panelWidth) / 2);
        ServiceState state = service.getState();
        List<FlipCandidate> flips = state.topFlips();

        // Header title & metadata
        graphics.text(this.font, this.title, left, 14, 0xFFE0A639, true);
        String updatedStr = state.apiLastUpdatedEpochMs() > 0
                ? TIME_FMT.format(Instant.ofEpochMilli(state.apiLastUpdatedEpochMs()))
                : "pending";
        String meta = state.productCount() + " products | Snapshots: " + state.snapshotCount()
                + " | API: " + updatedStr
                + (state.fetching() ? " (updating...)" : "");
        graphics.text(this.font, meta, left + panelWidth - this.font.width(meta), 14, 0xFF94A3B8, true);

        // Input labels
        graphics.text(this.font, "Budget:", left, 35, 0xFFCBD5E1, true);
        graphics.text(this.font, "Tax %:", left + 194, 35, 0xFFCBD5E1, true);

        // Table column headers
        graphics.fill(left, TABLE_HEADER_Y - 1, left + panelWidth, TABLE_HEADER_Y + 13, 0xFF161D28);
        graphics.text(this.font, "#", left + 4, TABLE_HEADER_Y + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Item (click for orders)", left + 22, TABLE_HEADER_Y + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Buy / Sell", left + 210, TABLE_HEADER_Y + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Qty", left + 338, TABLE_HEADER_Y + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Est. Profit", left + 394, TABLE_HEADER_Y + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "ROI", left + 474, TABLE_HEADER_Y + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "7d Vol (B / S)", left + 530, TABLE_HEADER_Y + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Liq.", left + 644, TABLE_HEADER_Y + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Score", left + 698, TABLE_HEADER_Y + 2, 0xFF94A3B8, true);

        if (state.lastError() != null && flips.isEmpty()) {
            graphics.text(this.font, "API Error: " + state.lastError(), left + 4, TABLE_TOP + 6, 0xFFF87171, true);
        } else if (flips.isEmpty()) {
            graphics.text(this.font, "Loading official Hypixel Bazaar data...", left + 4, TABLE_TOP + 6, 0xFF94A3B8, true);
        } else {
            for (int i = 0; i < flips.size(); i++) {
                FlipCandidate f = flips.get(i);
                int rowY = TABLE_TOP + i * ROW_HEIGHT;
                boolean selected = i == selectedIndex;
                boolean hovered = mouseX >= left && mouseX <= left + panelWidth
                        && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;

                if (selected) {
                    graphics.fill(left, rowY, left + panelWidth, rowY + ROW_HEIGHT - 1, 0xFF1E293B);
                } else if (hovered) {
                    graphics.fill(left, rowY, left + panelWidth, rowY + ROW_HEIGHT - 1, 0xFF17202D);
                } else if (i % 2 == 1) {
                    graphics.fill(left, rowY, left + panelWidth, rowY + ROW_HEIGHT - 1, 0xFF111722);
                }

                int textY = rowY + 3;
                graphics.text(this.font, String.valueOf(i + 1), left + 4, textY, 0xFF64748B, true);
                graphics.text(this.font, truncate(f.displayName(), 28), left + 22, textY, 0xFFE6EDF3, true);

                String prices = NumberFormatUtil.formatCoins(f.targetBuyOrderPrice()) + " / "
                        + NumberFormatUtil.formatCoins(f.targetSellOfferPrice());
                graphics.text(this.font, prices, left + 210, textY, 0xFFCBD5E1, true);
                graphics.text(this.font, NumberFormatUtil.formatCompactLong(f.recommendedQuantity()), left + 338, textY, 0xFFCBD5E1, true);
                graphics.text(this.font, "+" + NumberFormatUtil.formatCoins(f.estimatedTotalProfit()), left + 394, textY, 0xFF4ADE80, true);
                graphics.text(this.font, NumberFormatUtil.formatPercent(f.roiPercent()), left + 474, textY, 0xFF4ADE80, true);

                String vol7d = NumberFormatUtil.formatCompactLong(f.sellMovingWeek()) + " / "
                        + NumberFormatUtil.formatCompactLong(f.buyMovingWeek());
                graphics.text(this.font, vol7d, left + 530, textY, 0xFF94A3B8, true);

                int liqColor = f.liquidityPenaltyFactor() >= 0.85 ? 0xFF94A3B8
                        : (f.liquidityPenaltyFactor() >= 0.5 ? 0xFFFBBF24 : 0xFFF87171);
                graphics.text(this.font, NumberFormatUtil.formatPercent(f.liquidityPenaltyFactor() * 100.0), left + 644, textY, liqColor, true);
                graphics.text(this.font, String.format("%.1f", f.finalScore()), left + 698, textY, 0xFFE0A639, true);
            }

            if (selectedIndex >= 0 && selectedIndex < flips.size()) {
                renderSelectedInspector(graphics, left, panelWidth, TABLE_TOP + flips.size() * ROW_HEIGHT + 6, flips.get(selectedIndex));
            }
        }

        String footer = !feedbackMessage.isEmpty()
                ? feedbackMessage
                : Component.translatable("screen.bazaarflipper.manual_notice").getString();
        graphics.text(this.font, footer, left, this.height - 20, 0xFF64748B, true);
    }

    private void renderSelectedInspector(
            GuiGraphicsExtractor graphics,
            int left,
            int panelWidth,
            int topY,
            FlipCandidate sel
    ) {
        int availableHeight = this.height - 24 - topY;
        if (availableHeight < 42) {
            return;
        }

        int panelHeight = Math.min(92, availableHeight);
        graphics.fill(left, topY, left + panelWidth, topY + panelHeight, 0xFF131922);
        graphics.outline(left, topY, panelWidth, panelHeight, 0xFF232C3B);

        // Header line with selected item summary
        graphics.text(this.font,
                sel.displayName() + " (" + sel.productId() + ")  |  Capital "
                        + NumberFormatUtil.formatCoins(sel.capitalUsed())
                        + "  |  Net/unit " + NumberFormatUtil.formatCoins(sel.netProfitPerUnit()),
                left + 6, topY + 5, 0xFFE0A639, true);

        // 3 columns: Buy Orders, Sell Offers, Score & Book Summary
        int colWidth = (panelWidth - 24) / 3;
        int col1X = left + 6;
        int col2X = col1X + colWidth + 6;
        int col3X = col2X + colWidth + 6;
        int subY = topY + 18;

        graphics.text(this.font, "Buy Orders (sell_summary)", col1X, subY, 0xFF4ADE80, true);
        graphics.text(this.font, "Sell Offers (buy_summary)", col2X, subY, 0xFFE0A639, true);
        graphics.text(this.font, "Metrics (40/30/30)", col3X, subY, 0xFF94A3B8, true);

        int maxOrderRows = Math.min(5, Math.max(1, (panelHeight - 32) / 11));
        renderOrderColumn(graphics, col1X, subY + 12, maxOrderRows, sel.topBuyOrders());
        renderOrderColumn(graphics, col2X, subY + 12, maxOrderRows, sel.topSellOffers());

        graphics.text(this.font,
                String.format("Margin %.1f | Buy %.1f | Sell %.1f",
                        sel.marginScore(), sel.buyActivityScore(), sel.sellActivityScore()),
                col3X, subY + 12, 0xFFE6EDF3, true);
        if (panelHeight >= 56) {
            graphics.text(this.font,
                    "Liquidity Factor: " + String.format("%.2fx", sel.liquidityPenaltyFactor()),
                    col3X, subY + 23, 0xFFCBD5E1, true);
        }
        if (panelHeight >= 67) {
            graphics.text(this.font,
                    "Book Vol: " + NumberFormatUtil.formatCompactLong(sel.sellVolume())
                            + " / " + NumberFormatUtil.formatCompactLong(sel.buyVolume()),
                    col3X, subY + 34, 0xFF94A3B8, true);
        }
        if (panelHeight >= 78) {
            graphics.text(this.font,
                    "Active Orders: " + sel.sellOrders() + " / " + sel.buyOrders(),
                    col3X, subY + 45, 0xFF94A3B8, true);
        }
    }

    private void renderOrderColumn(
            GuiGraphicsExtractor graphics,
            int x,
            int startY,
            int maxRows,
            List<OrderLevel> levels
    ) {
        if (levels == null || levels.isEmpty()) {
            graphics.text(this.font, "No active orders", x, startY, 0xFF64748B, true);
            return;
        }
        int rows = Math.min(maxRows, levels.size());
        for (int i = 0; i < rows; i++) {
            OrderLevel lvl = levels.get(i);
            String line = NumberFormatUtil.formatCoins(lvl.pricePerUnit())
                    + "  x" + NumberFormatUtil.formatCompactLong(lvl.amount())
                    + " (" + lvl.orders() + ")";
            graphics.text(this.font, line, x, startY + i * 11, 0xFFCBD5E1, true);
        }
    }

    private String truncate(String text, int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars - 1) + "…";
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
