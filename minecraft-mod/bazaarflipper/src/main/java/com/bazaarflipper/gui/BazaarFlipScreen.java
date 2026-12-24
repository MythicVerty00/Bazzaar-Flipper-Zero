package com.bazaarflipper.gui;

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
 * Clean client-side GUI for Minecraft 26.2+ displaying the Top 10 ranked Bazaar flips.
 * Uses the modern GuiGraphicsExtractor / extractRenderState rendering pipeline and
 * structured MouseButtonEvent input handling.
 * Strictly read-only: never places orders or automates Hypixel menus.
 */
public class BazaarFlipScreen extends Screen {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private static final int ROW_HEIGHT = 20;
    private static final int TABLE_TOP = 84;

    private final BazaarService service;
    private final Screen parent;

    private EditBox budgetField;
    private EditBox taxField;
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
        int panelWidth = Math.min(740, this.width - 32);
        int left = Math.max(16, (this.width - panelWidth) / 2);

        this.budgetField = new EditBox(this.font, left + 86, 36, 118, 18, Component.literal("Budget"));
        this.budgetField.setMaxLength(16);
        this.budgetField.setValue(String.valueOf((long) config.investmentBudget));
        this.addRenderableWidget(this.budgetField);

        this.taxField = new EditBox(this.font, left + 272, 36, 54, 18, Component.literal("Tax"));
        this.taxField.setMaxLength(8);
        this.taxField.setValue(String.valueOf(config.sellTaxPercent));
        this.addRenderableWidget(this.taxField);

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.apply"), btn -> applySettings())
                .bounds(left + 334, 35, 56, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.refresh"), btn -> {
            service.triggerManualRefresh();
            feedbackMessage = "Refreshing public Bazaar API...";
        }).bounds(left + 396, 35, 64, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.copy_id"), btn -> copySelectedId())
                .bounds(left + 466, 35, 64, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.close"), btn -> this.onClose())
                .bounds(left + panelWidth - 56, 35, 56, 20)
                .build());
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
        int panelWidth = Math.min(740, this.width - 32);
        int left = Math.max(16, (this.width - panelWidth) / 2);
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
        int panelWidth = Math.min(740, this.width - 32);
        int left = Math.max(16, (this.width - panelWidth) / 2);
        graphics.fill(left - 6, 10, left + panelWidth + 6, this.height - 12, 0xD90D1117);
        graphics.outline(left - 6, 10, panelWidth + 12, this.height - 22, 0xFF232C3B);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        int panelWidth = Math.min(740, this.width - 32);
        int left = Math.max(16, (this.width - panelWidth) / 2);
        ServiceState state = service.getState();
        List<FlipCandidate> flips = state.topFlips();

        // Header title & metadata (ARGB colors required on MC 26.2+)
        graphics.text(this.font, this.title, left, 16, 0xFFE0A639, true);
        String updatedStr = state.apiLastUpdatedEpochMs() > 0
                ? TIME_FMT.format(Instant.ofEpochMilli(state.apiLastUpdatedEpochMs()))
                : "pending";
        String meta = state.productCount() + " products | Snapshots: " + state.snapshotCount()
                + " | API: " + updatedStr
                + (state.fetching() ? " (updating...)" : "");
        graphics.text(this.font, meta, left + panelWidth - this.font.width(meta), 16, 0xFF94A3B8, true);

        // Input labels
        graphics.text(this.font, "Budget (coins):", left, 41, 0xFFCBD5E1, true);
        graphics.text(this.font, "Sell Tax %:", left + 212, 41, 0xFFCBD5E1, true);

        // Table column headers
        int headerY = 66;
        graphics.fill(left, headerY - 2, left + panelWidth, headerY + 13, 0xFF161D28);
        graphics.text(this.font, "#", left + 4, headerY + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Item", left + 22, headerY + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Buy / Sell", left + 206, headerY + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Qty", left + 332, headerY + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Est. Profit", left + 388, headerY + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "ROI", left + 468, headerY + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "7d Vol (B / S)", left + 522, headerY + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Liq.", left + 634, headerY + 2, 0xFF94A3B8, true);
        graphics.text(this.font, "Score", left + 686, headerY + 2, 0xFF94A3B8, true);

        if (state.lastError() != null) {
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

                int textY = rowY + 6;
                graphics.text(this.font, String.valueOf(i + 1), left + 4, textY, 0xFF64748B, true);
                graphics.text(this.font, truncate(f.displayName(), 28), left + 22, textY, 0xFFE6EDF3, true);

                String prices = NumberFormatUtil.formatCoins(f.targetBuyOrderPrice()) + " / "
                        + NumberFormatUtil.formatCoins(f.targetSellOfferPrice());
                graphics.text(this.font, prices, left + 206, textY, 0xFFCBD5E1, true);
                graphics.text(this.font, NumberFormatUtil.formatCompactLong(f.recommendedQuantity()), left + 332, textY, 0xFFCBD5E1, true);
                graphics.text(this.font, "+" + NumberFormatUtil.formatCoins(f.estimatedTotalProfit()), left + 388, textY, 0xFF4ADE80, true);
                graphics.text(this.font, NumberFormatUtil.formatPercent(f.roiPercent()), left + 468, textY, 0xFF4ADE80, true);

                String vol7d = NumberFormatUtil.formatCompactLong(f.sellMovingWeek()) + " / "
                        + NumberFormatUtil.formatCompactLong(f.buyMovingWeek());
                graphics.text(this.font, vol7d, left + 522, textY, 0xFF94A3B8, true);

                int liqColor = f.liquidityPenaltyFactor() >= 0.85 ? 0xFF94A3B8
                        : (f.liquidityPenaltyFactor() >= 0.5 ? 0xFFFBBF24 : 0xFFF87171);
                graphics.text(this.font, NumberFormatUtil.formatPercent(f.liquidityPenaltyFactor() * 100.0), left + 634, textY, liqColor, true);
                graphics.text(this.font, String.format("%.1f", f.finalScore()), left + 686, textY, 0xFFE0A639, true);
            }

            if (selectedIndex >= 0 && selectedIndex < flips.size()) {
                FlipCandidate sel = flips.get(selectedIndex);
                int detailY = Math.min(this.height - 56, TABLE_TOP + flips.size() * ROW_HEIGHT + 12);
                graphics.fill(left, detailY - 4, left + panelWidth, detailY + 26, 0xFF131922);
                graphics.text(this.font,
                        sel.productId() + " | Book Vol (Buy Orders/Sell Offers): "
                                + NumberFormatUtil.formatCompactLong(sel.sellVolume()) + " / "
                                + NumberFormatUtil.formatCompactLong(sel.buyVolume())
                                + " | Active Orders: " + sel.sellOrders() + " / " + sel.buyOrders(),
                        left + 6, detailY + 2, 0xFFCBD5E1, true);
                graphics.text(this.font,
                        String.format("Scores (40/30/30): Margin %.1f | Buy-Side %.1f | Sell-Side %.1f | Liquidity Factor %.2fx",
                                sel.marginScore(), sel.buyActivityScore(), sel.sellActivityScore(), sel.liquidityPenaltyFactor()),
                        left + 6, detailY + 14, 0xFF94A3B8, true);
            }
        }

        String footer = !feedbackMessage.isEmpty()
                ? feedbackMessage
                : Component.translatable("screen.bazaarflipper.manual_notice").getString();
        graphics.text(this.font, footer, left, this.height - 24, 0xFF64748B, true);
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
