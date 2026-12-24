package com.bazaarflipper.gui;

import com.bazaarflipper.orders.TrackedOrder;
import com.bazaarflipper.orders.TrackedOrder.OrderSource;
import com.bazaarflipper.orders.TrackedOrder.OrderType;
import com.bazaarflipper.service.BazaarService;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Add / Edit dialog for manually tracked personal Bazaar orders.
 * Clearly notes that public API cannot expose personal order ownership.
 */
public class OrderFormScreen extends Screen {
    private final BazaarService service;
    private final Screen parent;
    private final TrackedOrder existing;

    private OrderType orderType;
    private EditBox productField;
    private EditBox priceField;
    private EditBox origQtyField;
    private EditBox remQtyField;
    private String errorMessage = "";

    public OrderFormScreen(BazaarService service, Screen parent, TrackedOrder existing) {
        super(Component.literal(existing == null ? "Add Tracked Order (Manual)" : "Edit Tracked Order (Manual)"));
        this.service = service;
        this.parent = parent;
        this.existing = existing;
        this.orderType = existing != null ? existing.orderType() : OrderType.BUY_ORDER;
    }

    @Override
    protected void init() {
        int boxW = 300;
        int left = Math.max(16, (this.width - boxW) / 2);
        int top = Math.max(24, (this.height - 210) / 2);

        this.productField = new EditBox(this.font, left, top + 38, boxW, 18, Component.literal("Product ID"));
        this.productField.setMaxLength(48);
        this.productField.setValue(existing != null ? existing.productId() : "ENCHANTED_DIAMOND");
        this.addRenderableWidget(this.productField);

        this.addRenderableWidget(Button.builder(typeLabel(), btn -> {
            orderType = orderType == OrderType.BUY_ORDER ? OrderType.SELL_OFFER : OrderType.BUY_ORDER;
            btn.setMessage(typeLabel());
        }).bounds(left, top + 64, 150, 20).build());

        this.priceField = new EditBox(this.font, left, top + 102, 144, 18, Component.literal("Order Price"));
        this.priceField.setMaxLength(16);
        this.priceField.setValue(existing != null ? String.valueOf(existing.pricePerUnit()) : "100.0");
        this.addRenderableWidget(this.priceField);

        this.origQtyField = new EditBox(this.font, left + 156, top + 102, 144, 18, Component.literal("Original Qty"));
        this.origQtyField.setMaxLength(12);
        this.origQtyField.setValue(existing != null ? String.valueOf(existing.originalQuantity()) : "1000");
        this.addRenderableWidget(this.origQtyField);

        this.remQtyField = new EditBox(this.font, left, top + 138, 144, 18, Component.literal("Remaining Qty"));
        this.remQtyField.setMaxLength(12);
        this.remQtyField.setValue(existing != null ? String.valueOf(existing.remainingQuantity()) : "1000");
        this.addRenderableWidget(this.remQtyField);

        this.addRenderableWidget(Button.builder(Component.literal("Save Order"), btn -> saveOrder())
                .bounds(left, top + 172, 92, 20)
                .build());

        if (existing != null) {
            this.addRenderableWidget(Button.builder(Component.literal("Delete"), btn -> {
                service.removeTrackedOrder(existing.id());
                onClose();
            }).bounds(left + 98, top + 172, 74, 20).build());
        }

        this.addRenderableWidget(Button.builder(Component.literal("Cancel"), btn -> onClose())
                .bounds(left + boxW - 76, top + 172, 76, 20)
                .build());
    }

    private Component typeLabel() {
        return Component.literal("Type: " + orderType.label());
    }

    private void saveOrder() {
        String rawId = TrackedOrder.normalizeProductId(productField.getValue());
        if (rawId.isEmpty()) {
            errorMessage = "Enter a valid Hypixel product ID (e.g. ENCHANTED_DIAMOND).";
            return;
        }
        try {
            double price = Double.parseDouble(priceField.getValue().replace(",", "").trim());
            long origQty = Long.parseLong(origQtyField.getValue().replace(",", "").trim());
            long remQty = Long.parseLong(remQtyField.getValue().replace(",", "").trim());
            if (!Double.isFinite(price) || price <= 0.0) {
                errorMessage = "Price must be greater than 0.";
                return;
            }
            if (origQty < 1L) {
                errorMessage = "Original quantity must be at least 1.";
                return;
            }
            if (remQty < 0L || remQty > origQty) {
                errorMessage = "Remaining quantity must be between 0 and original quantity.";
                return;
            }

            if (existing == null) {
                service.addTrackedOrder(TrackedOrder.createManual(rawId, orderType, price, origQty, remQty));
            } else {
                service.updateTrackedOrder(new TrackedOrder(
                        existing.id(),
                        rawId,
                        orderType,
                        price,
                        origQty,
                        remQty,
                        OrderSource.MANUAL,
                        existing.createdAtEpochMs()
                ));
            }
            onClose();
        } catch (NumberFormatException e) {
            errorMessage = "Please enter valid numeric values for price and quantities.";
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        int boxW = 300;
        int left = Math.max(16, (this.width - boxW) / 2);
        int top = Math.max(24, (this.height - 210) / 2);
        graphics.fill(left - 12, top - 10, left + boxW + 12, top + 206, 0xEC0D1117);
        graphics.outline(left - 12, top - 10, boxW + 24, 216, 0xFF232C3B);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int boxW = 300;
        int left = Math.max(16, (this.width - boxW) / 2);
        int top = Math.max(24, (this.height - 210) / 2);

        graphics.text(this.font, this.title, left, top, 0xFFE0A639, true);
        graphics.text(this.font, "Source: Manual entry (public API hides private orders)", left, top + 12, 0xFF94A3B8, true);

        graphics.text(this.font, "Product ID (e.g. ENCHANTED_DIAMOND):", left, top + 28, 0xFFCBD5E1, true);
        graphics.text(this.font, "Price per unit:", left, top + 92, 0xFFCBD5E1, true);
        graphics.text(this.font, "Original Qty:", left + 156, top + 92, 0xFFCBD5E1, true);
        graphics.text(this.font, "Remaining Qty:", left, top + 128, 0xFFCBD5E1, true);

        if (!errorMessage.isEmpty()) {
            graphics.text(this.font, errorMessage, left, top + 160, 0xFFF87171, true);
        }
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
