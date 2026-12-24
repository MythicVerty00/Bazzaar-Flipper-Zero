package com.bazaarflipper.gui;

import com.bazaarflipper.api.BazaarApiResponse;
import com.bazaarflipper.api.BazaarApiResponse.BazaarProduct;
import com.bazaarflipper.api.BazaarApiResponse.OrderLevel;
import com.bazaarflipper.api.BazaarApiResponse.QuickStatus;
import com.bazaarflipper.config.ModConfig;
import com.bazaarflipper.orders.OrderEvaluation;
import com.bazaarflipper.orders.OrderEvaluation.CompetitionStatus;
import com.bazaarflipper.orders.TrackedOrder;
import com.bazaarflipper.orders.TrackedOrder.OrderType;
import com.bazaarflipper.ranking.FlipCandidate;
import com.bazaarflipper.service.BazaarService;
import com.bazaarflipper.service.BazaarService.ServiceState;
import com.bazaarflipper.util.NumberFormatUtil;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Main BazaarFlip Assistant GUI (keybind 'B' or /bazaarflip) for Minecraft 26.2+.
 * Includes:
 *  - Top Flips tab: Top 10 list, live buy/sell order book, budget/tax controls, HUD editor button
 *  - My Orders tab: Tracked manual orders with competition tracking, fill bars, filters, sorting,
 *    queue & wait-time estimates, and click-to-inspect order book highlighting your price tier
 */
public class BazaarFlipScreen extends Screen {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final int[] HUD_COUNT_PRESETS = {1, 3, 5, 10};
    private static final double HIGHLIGHT_EPSILON = 0.005;

    private static final int ROW_HEIGHT = 15;
    private static final int ORDER_ROW_HEIGHT = 28;
    private static final int TABLE_HEADER_Y = 82;
    private static final int TABLE_TOP = 97;

    private enum Tab { TOP_FLIPS, MY_ORDERS }

    private enum OrderFilter {
        ALL("All"),
        BUY("Buy Orders"),
        SELL("Sell Offers"),
        OUTBID("Outbid"),
        UNDERCUT("Undercut");

        final String label;
        OrderFilter(String label) { this.label = label; }
        OrderFilter next() {
            OrderFilter[] v = values();
            return v[(ordinal() + 1) % v.length];
        }
    }

    private enum OrderSort {
        PRICE_DIFF("Price Diff"),
        REMAINING("Remaining"),
        FILL_PCT("Fill %"),
        WAIT_TIME("Est. Wait"),
        STATUS("Status");

        final String label;
        OrderSort(String label) { this.label = label; }
        OrderSort next() {
            OrderSort[] v = values();
            return v[(ordinal() + 1) % v.length];
        }
    }

    private final BazaarService service;
    private final Screen parent;

    private Tab activeTab = Tab.TOP_FLIPS;
    private OrderFilter orderFilter = OrderFilter.ALL;
    private OrderSort orderSort = OrderSort.STATUS;

    private EditBox budgetField;
    private EditBox taxField;

    private int selectedFlipIndex = 0;
    private int selectedOrderIndex = 0;
    private String inspectedProductIdOverride = null;
    private TrackedOrder highlightedOrder = null;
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

        // Top tab bar + shared actions
        this.addRenderableWidget(Button.builder(
                        Component.literal(activeTab == Tab.TOP_FLIPS ? "[Top Flips]" : "Top Flips"),
                        btn -> {
                            activeTab = Tab.TOP_FLIPS;
                            inspectedProductIdOverride = null;
                            highlightedOrder = null;
                            rebuildWidgets();
                        })
                .bounds(left, 26, 76, 20)
                .build());

        int orderCount = service.getState().trackedOrders().size();
        this.addRenderableWidget(Button.builder(
                        Component.literal((activeTab == Tab.MY_ORDERS ? "[My Orders " : "My Orders ") + "(" + orderCount + ")" + (activeTab == Tab.MY_ORDERS ? "]" : "")),
                        btn -> {
                            activeTab = Tab.MY_ORDERS;
                            rebuildWidgets();
                        })
                .bounds(left + 80, 26, 102, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.literal("Edit HUD Position"), btn -> {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new HudEditorScreen(service, this));
            }
        }).bounds(left + 188, 26, 114, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.refresh"), btn -> {
            service.triggerManualRefresh();
            feedbackMessage = "Refreshing public Bazaar API...";
        }).bounds(left + panelWidth - 122, 26, 62, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.close"), btn -> this.onClose())
                .bounds(left + panelWidth - 56, 26, 56, 20)
                .build());

        if (activeTab == Tab.TOP_FLIPS) {
            initTopFlipsControls(left, panelWidth, config);
        } else {
            initMyOrdersControls(left, panelWidth);
        }
    }

    private void initTopFlipsControls(int left, int panelWidth, ModConfig config) {
        this.budgetField = new EditBox(this.font, left + 46, 53, 86, 18, Component.literal("Budget"));
        this.budgetField.setMaxLength(16);
        this.budgetField.setValue(String.valueOf((long) config.investmentBudget));
        this.addRenderableWidget(this.budgetField);

        this.taxField = new EditBox(this.font, left + 174, 53, 44, 18, Component.literal("Tax"));
        this.taxField.setMaxLength(8);
        this.taxField.setValue(String.valueOf(config.sellTaxPercent));
        this.addRenderableWidget(this.taxField);

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.apply"), btn -> applySettings())
                .bounds(left + 224, 52, 48, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.translatable("screen.bazaarflipper.copy_id"), btn -> copySelectedId())
                .bounds(left + 276, 52, 54, 20)
                .build());

        // Quick HUD toggles preserved in GUI
        this.addRenderableWidget(Button.builder(Component.literal("HUD: " + (config.hudEnabled ? "ON" : "OFF")), btn -> {
            config.hudEnabled = !config.hudEnabled;
            config.save();
            btn.setMessage(Component.literal("HUD: " + (config.hudEnabled ? "ON" : "OFF")));
        }).bounds(left + 336, 52, 74, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Top " + config.hudItemCount), btn -> {
            config.hudItemCount = nextHudCount(config.hudItemCount);
            config.save();
            btn.setMessage(Component.literal("Top " + config.hudItemCount));
        }).bounds(left + 414, 52, 54, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("BG: " + config.hudBgOpacityPercent + "%"), btn -> {
            config.hudBgOpacityPercent = (config.hudBgOpacityPercent + 25) > 100 ? 0 : config.hudBgOpacityPercent + 25;
            config.save();
            btn.setMessage(Component.literal("BG: " + config.hudBgOpacityPercent + "%"));
        }).bounds(left + 472, 52, 68, 20).build());

        if (inspectedProductIdOverride != null) {
            this.addRenderableWidget(Button.builder(Component.literal("Clear Focus"), btn -> {
                inspectedProductIdOverride = null;
                highlightedOrder = null;
                rebuildWidgets();
            }).bounds(left + panelWidth - 78, 52, 78, 20).build());
        }
    }

    private void initMyOrdersControls(int left, int panelWidth) {
        this.addRenderableWidget(Button.builder(Component.literal("+ Add Order"), btn -> {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new OrderFormScreen(service, this, null));
            }
        }).bounds(left, 52, 84, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Edit"), btn -> editSelectedOrder())
                .bounds(left + 88, 52, 46, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.literal("Remove"), btn -> removeSelectedOrder())
                .bounds(left + 138, 52, 58, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.literal("Order Book"), btn -> openSelectedOrderBook())
                .bounds(left + 200, 52, 78, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.literal("Filter: " + orderFilter.label), btn -> {
            orderFilter = orderFilter.next();
            selectedOrderIndex = 0;
            btn.setMessage(Component.literal("Filter: " + orderFilter.label));
        }).bounds(left + 284, 52, 122, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Sort: " + orderSort.label), btn -> {
            orderSort = orderSort.next();
            selectedOrderIndex = 0;
            btn.setMessage(Component.literal("Sort: " + orderSort.label));
        }).bounds(left + 410, 52, 114, 20).build());
    }

    private void rebuildWidgets() {
        this.clearWidgets();
        this.init();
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
        String id = inspectedProductIdOverride;
        if (id == null) {
            List<FlipCandidate> flips = service.getState().topFlips();
            if (!flips.isEmpty() && selectedFlipIndex >= 0 && selectedFlipIndex < flips.size()) {
                id = flips.get(selectedFlipIndex).productId();
            }
        }
        if (id != null && this.minecraft != null) {
            this.minecraft.keyboardHandler.setClipboard(id);
            feedbackMessage = "Copied " + id + " to clipboard.";
        }
    }

    private void editSelectedOrder() {
        List<OrderEvaluation> list = filteredAndSortedOrders();
        if (list.isEmpty() || selectedOrderIndex < 0 || selectedOrderIndex >= list.size()) {
            return;
        }
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(new OrderFormScreen(service, this, list.get(selectedOrderIndex).order()));
        }
    }

    private void removeSelectedOrder() {
        List<OrderEvaluation> list = filteredAndSortedOrders();
        if (list.isEmpty() || selectedOrderIndex < 0 || selectedOrderIndex >= list.size()) {
            return;
        }
        OrderEvaluation target = list.get(selectedOrderIndex);
        service.removeTrackedOrder(target.order().id());
        selectedOrderIndex = Math.max(0, selectedOrderIndex - 1);
        feedbackMessage = "Removed tracked order for " + target.displayName() + ".";
        rebuildWidgets();
    }

    private void openSelectedOrderBook() {
        List<OrderEvaluation> list = filteredAndSortedOrders();
        if (list.isEmpty() || selectedOrderIndex < 0 || selectedOrderIndex >= list.size()) {
            return;
        }
        OrderEvaluation eval = list.get(selectedOrderIndex);
        inspectedProductIdOverride = eval.order().productId();
        highlightedOrder = eval.order();
        activeTab = Tab.TOP_FLIPS;
        feedbackMessage = "Viewing order book for " + eval.displayName() + " (tracked price highlighted when visible).";
        rebuildWidgets();
    }

    private List<OrderEvaluation> filteredAndSortedOrders() {
        List<OrderEvaluation> all = service.getState().trackedOrders();
        List<OrderEvaluation> filtered = new ArrayList<>();
        for (OrderEvaluation eval : all) {
            boolean keep = switch (orderFilter) {
                case ALL -> true;
                case BUY -> eval.order().orderType() == OrderType.BUY_ORDER;
                case SELL -> eval.order().orderType() == OrderType.SELL_OFFER;
                case OUTBID -> eval.status() == CompetitionStatus.OUTBID;
                case UNDERCUT -> eval.status() == CompetitionStatus.UNDERCUT;
            };
            if (keep) {
                filtered.add(eval);
            }
        }

        Comparator<OrderEvaluation> cmp = switch (orderSort) {
            case PRICE_DIFF -> Comparator.comparingDouble(OrderEvaluation::priceDifference).reversed();
            case REMAINING -> Comparator.comparingLong((OrderEvaluation e) -> e.order().remainingQuantity()).reversed();
            case FILL_PCT -> Comparator.comparingDouble((OrderEvaluation e) -> e.order().fillPercent()).reversed();
            case WAIT_TIME -> Comparator.comparingDouble(e -> e.estimatedFirstFillMinutes() < 0 ? Double.MAX_VALUE : e.estimatedFirstFillMinutes());
            case STATUS -> Comparator.comparingInt(e -> statusPriority(e.status()));
        };
        filtered.sort(cmp);
        return filtered;
    }

    private int statusPriority(CompetitionStatus s) {
        return switch (s) {
            case OUTBID, UNDERCUT -> 0;
            case SAME_PRICE -> 1;
            case TOP_PRICE -> 2;
            case INACTIVE -> 3;
        };
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int panelWidth = Math.min(760, this.width - 24);
        int left = Math.max(12, (this.width - panelWidth) / 2);

        double mouseX = event.x();
        double mouseY = event.y();
        if (event.button() == 0 && mouseX >= left && mouseX <= left + panelWidth) {
            if (activeTab == Tab.TOP_FLIPS && mouseY >= TABLE_TOP) {
                List<FlipCandidate> flips = service.getState().topFlips();
                int row = (int) ((mouseY - TABLE_TOP) / ROW_HEIGHT);
                if (row >= 0 && row < flips.size()) {
                    selectedFlipIndex = row;
                    inspectedProductIdOverride = null;
                    highlightedOrder = null;
                    return true;
                }
            } else if (activeTab == Tab.MY_ORDERS && mouseY >= 102) {
                List<OrderEvaluation> orders = filteredAndSortedOrders();
                int row = (int) ((mouseY - 102) / ORDER_ROW_HEIGHT);
                if (row >= 0 && row < orders.size()) {
                    selectedOrderIndex = row;
                    if (doubleClick) {
                        openSelectedOrderBook();
                    }
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        int panelWidth = Math.min(760, this.width - 24);
        int left = Math.max(12, (this.width - panelWidth) / 2);
        graphics.fill(left - 6, 6, left + panelWidth + 6, this.height - 6, 0xE20D1117);
        graphics.outline(left - 6, 6, panelWidth + 12, this.height - 12, 0xFF232C3B);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        int panelWidth = Math.min(760, this.width - 24);
        int left = Math.max(12, (this.width - panelWidth) / 2);
        ServiceState state = service.getState();

        // Header title + shared data timestamp + stale data indicator
        graphics.text(this.font, this.title, left, 12, 0xFFE0A639, true);
        String updatedStr = state.apiLastUpdatedEpochMs() > 0
                ? TIME_FMT.format(Instant.ofEpochMilli(state.apiLastUpdatedEpochMs()))
                : "pending";
        boolean stale = service.isDataStale();
        String meta = state.productCount() + " items | API: " + updatedStr
                + (stale ? " [STALE]" : "")
                + (state.fetching() ? " (updating...)" : "");
        graphics.text(this.font, meta, left + panelWidth - this.font.width(meta), 12,
                stale ? 0xFFFBBF24 : 0xFF94A3B8, true);

        if (activeTab == Tab.TOP_FLIPS) {
            renderTopFlipsTab(graphics, left, panelWidth, mouseX, mouseY, state);
        } else {
            renderMyOrdersTab(graphics, left, panelWidth, mouseX, mouseY, state);
        }

        String footer = !feedbackMessage.isEmpty()
                ? feedbackMessage
                : Component.translatable("screen.bazaarflipper.manual_notice").getString();
        graphics.text(this.font, footer, left, this.height - 17, 0xFF64748B, true);
    }

    private void renderTopFlipsTab(
            GuiGraphicsExtractor graphics,
            int left,
            int panelWidth,
            int mouseX,
            int mouseY,
            ServiceState state
    ) {
        List<FlipCandidate> flips = state.topFlips();
        graphics.text(this.font, "Budget:", left, 58, 0xFFCBD5E1, true);
        graphics.text(this.font, "Tax %:", left + 138, 58, 0xFFCBD5E1, true);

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
                boolean selected = inspectedProductIdOverride == null && i == selectedFlipIndex;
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

            int inspectorY = TABLE_TOP + flips.size() * ROW_HEIGHT + 6;
            if (inspectedProductIdOverride != null) {
                renderOverrideOrderBook(graphics, left, panelWidth, inspectorY, inspectedProductIdOverride);
            } else if (selectedFlipIndex >= 0 && selectedFlipIndex < flips.size()) {
                renderFlipInspector(graphics, left, panelWidth, inspectorY, flips.get(selectedFlipIndex));
            }
        }
    }

    private void renderOverrideOrderBook(
            GuiGraphicsExtractor graphics,
            int left,
            int panelWidth,
            int topY,
            String productId
    ) {
        BazaarApiResponse api = service.getLatestResponse();
        BazaarProduct product = api != null ? api.safeProducts().get(productId) : null;
        if (product == null || product.quickStatus() == null) {
            graphics.text(this.font, "Order book unavailable for " + productId, left + 6, topY + 6, 0xFFF87171, true);
            return;
        }
        QuickStatus qs = product.quickStatus();
        String title = NumberFormatUtil.prettifyProductId(productId) + " (" + productId + ")  |  Order Book Focus";
        if (highlightedOrder != null) {
            title += "  |  My " + highlightedOrder.orderType().label() + ": "
                    + NumberFormatUtil.formatCoins(highlightedOrder.pricePerUnit());
        }
        renderOrderBookBox(graphics, left, panelWidth, topY, title,
                limit(product.safeSellSummary(), 5),
                limit(product.safeBuySummary(), 5),
                "7d Vol (B/S): " + NumberFormatUtil.formatCompactLong(qs.sellMovingWeek())
                        + " / " + NumberFormatUtil.formatCompactLong(qs.buyMovingWeek()),
                "Book Vol: " + NumberFormatUtil.formatCompactLong(qs.sellVolume())
                        + " / " + NumberFormatUtil.formatCompactLong(qs.buyVolume()),
                "Active Orders: " + qs.sellOrders() + " / " + qs.buyOrders(),
                "Public book cannot prove ownership.",
                highlightedOrder);
    }

    private void renderFlipInspector(
            GuiGraphicsExtractor graphics,
            int left,
            int panelWidth,
            int topY,
            FlipCandidate sel
    ) {
        String title = sel.displayName() + " (" + sel.productId() + ")  |  Capital "
                + NumberFormatUtil.formatCoins(sel.capitalUsed())
                + "  |  Net/unit " + NumberFormatUtil.formatCoins(sel.netProfitPerUnit());
        renderOrderBookBox(graphics, left, panelWidth, topY, title,
                sel.topBuyOrders(),
                sel.topSellOffers(),
                String.format("Margin %.1f | Buy %.1f | Sell %.1f", sel.marginScore(), sel.buyActivityScore(), sel.sellActivityScore()),
                "Liquidity Factor: " + String.format("%.2fx", sel.liquidityPenaltyFactor()),
                "Book Vol: " + NumberFormatUtil.formatCompactLong(sel.sellVolume())
                        + " / " + NumberFormatUtil.formatCompactLong(sel.buyVolume()),
                "Active Orders: " + sel.sellOrders() + " / " + sel.buyOrders(),
                null);
    }

    private void renderOrderBookBox(
            GuiGraphicsExtractor graphics,
            int left,
            int panelWidth,
            int topY,
            String headerText,
            List<OrderLevel> buyBook,
            List<OrderLevel> sellBook,
            String line1,
            String line2,
            String line3,
            String line4,
            TrackedOrder highlight
    ) {
        int availableHeight = this.height - 22 - topY;
        if (availableHeight < 42) {
            return;
        }
        int panelHeight = Math.min(92, availableHeight);
        graphics.fill(left, topY, left + panelWidth, topY + panelHeight, 0xFF131922);
        graphics.outline(left, topY, panelWidth, panelHeight, 0xFF232C3B);

        graphics.text(this.font, truncate(headerText, 118), left + 6, topY + 5, 0xFFE0A639, true);

        int colWidth = (panelWidth - 24) / 3;
        int col1X = left + 6;
        int col2X = col1X + colWidth + 6;
        int col3X = col2X + colWidth + 6;
        int subY = topY + 18;

        graphics.text(this.font, "Buy Orders (sell_summary)", col1X, subY, 0xFF4ADE80, true);
        graphics.text(this.font, "Sell Offers (buy_summary)", col2X, subY, 0xFFE0A639, true);
        graphics.text(this.font, "Metrics", col3X, subY, 0xFF94A3B8, true);

        int maxRows = Math.min(5, Math.max(1, (panelHeight - 32) / 11));
        renderOrderColumn(graphics, col1X, subY + 12, maxRows, buyBook, highlight, OrderType.BUY_ORDER);
        renderOrderColumn(graphics, col2X, subY + 12, maxRows, sellBook, highlight, OrderType.SELL_OFFER);

        graphics.text(this.font, line1, col3X, subY + 12, 0xFFE6EDF3, true);
        if (panelHeight >= 56) graphics.text(this.font, line2, col3X, subY + 23, 0xFFCBD5E1, true);
        if (panelHeight >= 67) graphics.text(this.font, line3, col3X, subY + 34, 0xFF94A3B8, true);
        if (panelHeight >= 78 && line4 != null) graphics.text(this.font, line4, col3X, subY + 45, 0xFF94A3B8, true);
    }

    private void renderOrderColumn(
            GuiGraphicsExtractor graphics,
            int x,
            int startY,
            int maxRows,
            List<OrderLevel> levels,
            TrackedOrder highlight,
            OrderType side
    ) {
        if (levels == null || levels.isEmpty()) {
            graphics.text(this.font, "No active orders", x, startY, 0xFF64748B, true);
            return;
        }
        int rows = Math.min(maxRows, levels.size());
        for (int i = 0; i < rows; i++) {
            OrderLevel lvl = levels.get(i);
            boolean match = highlight != null
                    && highlight.orderType() == side
                    && Math.abs(lvl.pricePerUnit() - highlight.pricePerUnit()) <= HIGHLIGHT_EPSILON;
            String line = NumberFormatUtil.formatCoins(lvl.pricePerUnit())
                    + "  x" + NumberFormatUtil.formatCompactLong(lvl.amount())
                    + " (" + lvl.orders() + ")"
                    + (match ? "  <-- price" : "");
            if (match) {
                graphics.fill(x - 2, startY + i * 11 - 1, x + 210, startY + i * 11 + 9, 0x44E0A639);
            }
            graphics.text(this.font, line, x, startY + i * 11, match ? 0xFFFDE68A : 0xFFCBD5E1, true);
        }
    }

    private void renderMyOrdersTab(
            GuiGraphicsExtractor graphics,
            int left,
            int panelWidth,
            int mouseX,
            int mouseY,
            ServiceState state
    ) {
        List<OrderEvaluation> all = state.trackedOrders();
        int active = 0, buys = 0, sells = 0, topPrice = 0, outbid = 0, undercut = 0, uncertain = 0;
        for (OrderEvaluation e : all) {
            if (e.order().remainingQuantity() > 0) active++;
            if (e.order().orderType() == OrderType.BUY_ORDER) buys++;
            else sells++;
            switch (e.status()) {
                case TOP_PRICE -> topPrice++;
                case OUTBID -> outbid++;
                case UNDERCUT -> undercut++;
                case SAME_PRICE -> uncertain++;
                default -> {}
            }
        }

        // Summary counters bar
        graphics.fill(left, 76, left + panelWidth, 94, 0xFF161D28);
        String summary = "Active: " + active + "  |  Buy: " + buys + "  |  Sell: " + sells
                + "  |  Top Price: " + topPrice + "  |  Outbid: " + outbid
                + "  |  Undercut: " + undercut + "  |  Uncertain Queue: " + uncertain;
        graphics.text(this.font, summary, left + 6, 81, 0xFFCBD5E1, true);

        List<OrderEvaluation> visible = filteredAndSortedOrders();
        if (visible.isEmpty()) {
            String msg = all.isEmpty()
                    ? "No tracked orders yet. Click '+ Add Order' to track a Buy Order or Sell Offer (Manual entry)."
                    : "No orders match the current filter.";
            graphics.text(this.font, msg, left + 6, 114, 0xFF94A3B8, true);
            graphics.text(this.font, "Note: Public Hypixel Bazaar API does not reveal personal order ownership.", left + 6, 128, 0xFF64748B, true);
            return;
        }

        int listTop = 102;
        int maxVisible = Math.max(1, (this.height - 26 - listTop) / ORDER_ROW_HEIGHT);
        int count = Math.min(maxVisible, visible.size());

        for (int i = 0; i < count; i++) {
            OrderEvaluation eval = visible.get(i);
            TrackedOrder o = eval.order();
            int rowY = listTop + i * ORDER_ROW_HEIGHT;
            boolean selected = i == selectedOrderIndex;
            boolean hovered = mouseX >= left && mouseX <= left + panelWidth
                    && mouseY >= rowY && mouseY < rowY + ORDER_ROW_HEIGHT;

            graphics.fill(left, rowY, left + panelWidth, rowY + ORDER_ROW_HEIGHT - 2,
                    selected ? 0xFF1D2736 : (hovered ? 0xFF17202D : 0xFF111722));
            if (selected) {
                graphics.outline(left, rowY, panelWidth, ORDER_ROW_HEIGHT - 2, 0xFF334155);
            }

            // Line 1: Status, Item, Source, Prices, Diff, Qty & Progress Bar
            graphics.text(this.font, eval.status().label(), left + 6, rowY + 3, eval.status().argbColor(), true);
            String title = truncate(eval.displayName(), 22) + " [" + o.orderType().label() + " · " + o.source().label() + "]";
            graphics.text(this.font, title, left + 82, rowY + 3, 0xFFE6EDF3, true);

            String priceLine = "My " + NumberFormatUtil.formatCoins(o.pricePerUnit())
                    + " | Best " + (eval.bestCompetingPrice() > 0 ? NumberFormatUtil.formatCoins(eval.bestCompetingPrice()) : "n/a")
                    + " | Diff " + NumberFormatUtil.formatCoins(eval.priceDifference());
            graphics.text(this.font, priceLine, left + 350, rowY + 3, 0xFFCBD5E1, true);

            // Progress bar on right
            int barX = left + panelWidth - 96;
            int barY = rowY + 4;
            int barW = 54;
            int fillW = (int) Math.round((o.fillPercent() / 100.0) * barW);
            graphics.fill(barX, barY, barX + barW, barY + 6, 0xFF1E293B);
            if (fillW > 0) {
                graphics.fill(barX, barY, barX + fillW, barY + 6, eval.status().argbColor());
            }
            graphics.text(this.font, Math.round(o.fillPercent()) + "%", barX + barW + 4, rowY + 3, 0xFFCBD5E1, true);

            // Line 2: Competition message + filled/remaining + queue & honest time estimate
            String queueLine = "Qty " + NumberFormatUtil.formatCompactLong(o.filledQuantity())
                    + "/" + NumberFormatUtil.formatCompactLong(o.originalQuantity())
                    + " (rem " + NumberFormatUtil.formatCompactLong(o.remainingQuantity()) + ")"
                    + " | Ahead ~" + NumberFormatUtil.formatCompactLong(eval.estimatedAheadQty())
                    + " | First " + OrderEvaluation.formatEstimateMinutes(eval.estimatedFirstFillMinutes())
                    + " | Full " + OrderEvaluation.formatEstimateMinutes(eval.estimatedFullFillMinutes())
                    + "  —  " + truncate(eval.statusMessage(), 44);
            graphics.text(this.font, queueLine, left + 6, rowY + 15, 0xFF94A3B8, true);
        }
    }

    private List<OrderLevel> limit(List<OrderLevel> list, int max) {
        if (list == null || list.isEmpty()) return List.of();
        return List.copyOf(list.subList(0, Math.min(max, list.size())));
    }

    private String truncate(String text, int maxChars) {
        if (text == null || text.length() <= maxChars) return text == null ? "" : text;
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
