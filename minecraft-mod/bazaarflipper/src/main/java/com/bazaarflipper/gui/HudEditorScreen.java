package com.bazaarflipper.gui;

import com.bazaarflipper.config.ModConfig;
import com.bazaarflipper.hud.BazaarHudOverlay;
import com.bazaarflipper.hud.BazaarHudOverlay.HudBounds;
import com.bazaarflipper.service.BazaarService;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Interactive free-form HUD Editor screen for Minecraft 26.2+.
 * Drag the HUD anywhere on screen with optional center/edge alignment guides,
 * adjust HUD scale (50%-200%), background-only opacity (0%-100%), background visibility,
 * item count (1/3/5/10), prices, and ROI with live preview.
 */
public class HudEditorScreen extends Screen {
    private static final int[] HUD_COUNT_PRESETS = {1, 3, 5, 10};
    private static final int SNAP_DISTANCE = 6;

    private final BazaarService service;
    private final Screen parent;
    private final ModConfig config;

    // Backup snapshot for Cancel
    private final boolean origEnabled;
    private final int origItemCount;
    private final boolean origShowPrices;
    private final boolean origShowRoi;
    private final double origRelX;
    private final double origRelY;
    private final float origScale;
    private final int origOpacity;
    private final boolean origShowBg;
    private final boolean origSnapGuides;

    private boolean dragging = false;
    private double dragOffsetX = 0.0;
    private double dragOffsetY = 0.0;
    private boolean snappedX = false;
    private boolean snappedY = false;

    private AbstractSliderButton scaleSlider;
    private AbstractSliderButton opacitySlider;
    private Button bgToggleBtn;
    private Button hudToggleBtn;
    private Button countBtn;
    private Button pricesBtn;
    private Button roiBtn;
    private Button guidesBtn;

    public HudEditorScreen(BazaarService service, Screen parent) {
        super(Component.literal("HUD Position & Appearance Editor"));
        this.service = service;
        this.parent = parent;
        this.config = service.getConfig();

        this.origEnabled = config.hudEnabled;
        this.origItemCount = config.hudItemCount;
        this.origShowPrices = config.hudShowPrices;
        this.origShowRoi = config.hudShowRoi;
        this.origRelX = config.hudRelativeX;
        this.origRelY = config.hudRelativeY;
        this.origScale = config.hudScale;
        this.origOpacity = config.hudBgOpacityPercent;
        this.origShowBg = config.hudShowBackground;
        this.origSnapGuides = config.hudSnapGuides;
    }

    @Override
    protected void init() {
        int barW = Math.min(600, this.width - 20);
        int barLeft = Math.max(10, (this.width - barW) / 2);
        int row1Y = this.height - 76;
        int row2Y = this.height - 52;
        int row3Y = this.height - 28;

        double scaleNorm = (config.hudScale - 0.5f) / 1.5f;
        this.scaleSlider = this.addRenderableWidget(new AbstractSliderButton(
                barLeft, row1Y, 180, 20,
                Component.literal("Scale: " + Math.round(config.hudScale * 100f) + "%"),
                clamp01(scaleNorm)
        ) {
            @Override
            protected void updateMessage() {
                setMessage(Component.literal("Scale: " + Math.round(config.hudScale * 100f) + "%"));
            }

            @Override
            protected void applyValue() {
                config.hudScale = 0.5f + (float) (this.value * 1.5);
                config.sanitize();
            }
        });

        this.opacitySlider = this.addRenderableWidget(new AbstractSliderButton(
                barLeft + 186, row1Y, 196, 20,
                Component.literal("BG Opacity: " + config.hudBgOpacityPercent + "%"),
                config.hudBgOpacityPercent / 100.0
        ) {
            @Override
            protected void updateMessage() {
                setMessage(Component.literal("BG Opacity: " + config.hudBgOpacityPercent + "%"));
            }

            @Override
            protected void applyValue() {
                config.hudBgOpacityPercent = (int) Math.round(this.value * 100.0);
                config.sanitize();
            }
        });

        this.bgToggleBtn = this.addRenderableWidget(Button.builder(bgLabel(), btn -> {
            config.hudShowBackground = !config.hudShowBackground;
            btn.setMessage(bgLabel());
        }).bounds(barLeft + 388, row1Y, 82, 20).build());

        this.guidesBtn = this.addRenderableWidget(Button.builder(guidesLabel(), btn -> {
            config.hudSnapGuides = !config.hudSnapGuides;
            btn.setMessage(guidesLabel());
        }).bounds(barLeft + 476, row1Y, 98, 20).build());

        // Row 2: Content toggles
        this.hudToggleBtn = this.addRenderableWidget(Button.builder(hudLabel(), btn -> {
            config.hudEnabled = !config.hudEnabled;
            btn.setMessage(hudLabel());
        }).bounds(barLeft, row2Y, 92, 20).build());

        this.countBtn = this.addRenderableWidget(Button.builder(countLabel(), btn -> {
            config.hudItemCount = nextCount(config.hudItemCount);
            btn.setMessage(countLabel());
        }).bounds(barLeft + 98, row2Y, 102, 20).build());

        this.pricesBtn = this.addRenderableWidget(Button.builder(pricesLabel(), btn -> {
            config.hudShowPrices = !config.hudShowPrices;
            btn.setMessage(pricesLabel());
        }).bounds(barLeft + 206, row2Y, 98, 20).build());

        this.roiBtn = this.addRenderableWidget(Button.builder(roiLabel(), btn -> {
            config.hudShowRoi = !config.hudShowRoi;
            btn.setMessage(roiLabel());
        }).bounds(barLeft + 310, row2Y, 82, 20).build());

        // Row 3: Save, Reset Position, Cancel
        this.addRenderableWidget(Button.builder(Component.literal("Save"), btn -> {
            config.save();
            closeToParent();
        }).bounds(barLeft, row3Y, 88, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Reset Position"), btn -> {
            config.hudRelativeX = ModConfig.DEFAULT_HUD_RELATIVE_X;
            config.hudRelativeY = ModConfig.DEFAULT_HUD_RELATIVE_Y;
            config.hudScale = ModConfig.DEFAULT_HUD_SCALE;
            config.hudBgOpacityPercent = ModConfig.DEFAULT_HUD_BG_OPACITY;
            config.hudShowBackground = true;
            config.sanitize();
            this.clearWidgets();
            this.init();
        }).bounds(barLeft + 94, row3Y, 120, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Cancel"), btn -> {
            restoreBackup();
            closeToParent();
        }).bounds(barLeft + 220, row3Y, 88, 20).build());
    }

    private void restoreBackup() {
        config.hudEnabled = origEnabled;
        config.hudItemCount = origItemCount;
        config.hudShowPrices = origShowPrices;
        config.hudShowRoi = origShowRoi;
        config.hudRelativeX = origRelX;
        config.hudRelativeY = origRelY;
        config.hudScale = origScale;
        config.hudBgOpacityPercent = origOpacity;
        config.hudShowBackground = origShowBg;
        config.hudSnapGuides = origSnapGuides;
    }

    private Component bgLabel() {
        return Component.literal("BG: " + (config.hudShowBackground ? "ON" : "OFF"));
    }

    private Component guidesLabel() {
        return Component.literal("Guides: " + (config.hudSnapGuides ? "ON" : "OFF"));
    }

    private Component hudLabel() {
        return Component.literal("HUD: " + (config.hudEnabled ? "ON" : "OFF"));
    }

    private Component countLabel() {
        return Component.literal("Items: Top " + config.hudItemCount);
    }

    private Component pricesLabel() {
        return Component.literal("Prices: " + (config.hudShowPrices ? "ON" : "OFF"));
    }

    private Component roiLabel() {
        return Component.literal("ROI: " + (config.hudShowRoi ? "ON" : "OFF"));
    }

    private int nextCount(int current) {
        for (int i = 0; i < HUD_COUNT_PRESETS.length; i++) {
            if (HUD_COUNT_PRESETS[i] == current) {
                return HUD_COUNT_PRESETS[(i + 1) % HUD_COUNT_PRESETS.length];
            }
        }
        return 5;
    }

    private double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() == 0) {
            HudBounds bounds = BazaarHudOverlay.measureBounds(
                    this.font, service, config, this.width, this.height, true);
            if (bounds.contains(event.x(), event.y())) {
                dragging = true;
                dragOffsetX = event.x() - bounds.x();
                dragOffsetY = event.y() - bounds.y();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging) {
            dragging = false;
            snappedX = false;
            snappedY = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        // Subtle dim backdrop so alignment guides & live HUD contrast clearly.
        graphics.fill(0, 0, this.width, this.height, 0x55000000);

        // Docked control tray background
        int barW = Math.min(600, this.width - 20);
        int barLeft = Math.max(10, (this.width - barW) / 2);
        graphics.fill(barLeft - 6, this.height - 84, barLeft + barW + 6, this.height - 4, 0xE60D1117);
        graphics.outline(barLeft - 6, this.height - 84, barW + 12, 80, 0xFF232C3B);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (dragging) {
            HudBounds bounds = BazaarHudOverlay.measureBounds(
                    this.font, service, config, this.width, this.height, true);
            int maxX = Math.max(0, this.width - bounds.width());
            int maxY = Math.max(0, this.height - bounds.height());

            double targetX = Math.max(0.0, Math.min(maxX, mouseX - dragOffsetX));
            double targetY = Math.max(0.0, Math.min(maxY, mouseY - dragOffsetY));
            snappedX = false;
            snappedY = false;

            if (config.hudSnapGuides) {
                double centerX = (this.width - bounds.width()) / 2.0;
                double centerY = (this.height - bounds.height()) / 2.0;
                if (Math.abs(targetX - centerX) <= SNAP_DISTANCE) {
                    targetX = centerX;
                    snappedX = true;
                } else if (Math.abs(targetX - 8.0) <= SNAP_DISTANCE) {
                    targetX = 8.0;
                    snappedX = true;
                } else if (Math.abs(targetX - (maxX - 8.0)) <= SNAP_DISTANCE) {
                    targetX = Math.max(0.0, maxX - 8.0);
                    snappedX = true;
                }

                if (Math.abs(targetY - centerY) <= SNAP_DISTANCE) {
                    targetY = centerY;
                    snappedY = true;
                } else if (Math.abs(targetY - 8.0) <= SNAP_DISTANCE) {
                    targetY = 8.0;
                    snappedY = true;
                } else if (Math.abs(targetY - (maxY - 8.0)) <= SNAP_DISTANCE) {
                    targetY = Math.max(0.0, maxY - 8.0);
                    snappedY = true;
                }
            }

            config.hudRelativeX = maxX > 0 ? clamp01(targetX / maxX) : 0.0;
            config.hudRelativeY = maxY > 0 ? clamp01(targetY / maxY) : 0.0;
        }

        // Draw background + docked editor controls first so HUD preview stays crisp and undimmed.
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        // Draw optional alignment guides behind HUD preview
        if (config.hudSnapGuides) {
            int centerScreenX = this.width / 2;
            int centerScreenY = this.height / 2;
            int vColor = snappedX ? 0xFFE0A639 : 0x5594A3B8;
            int hColor = snappedY ? 0xFFE0A639 : 0x5594A3B8;
            graphics.fill(centerScreenX, 0, centerScreenX + 1, this.height - 86, vColor);
            graphics.fill(0, centerScreenY, this.width, centerScreenY + 1, hColor);
        }

        // Render 1:1 live HUD preview at current relative position/scale/opacity
        BazaarHudOverlay.renderAt(graphics, this.font, service, config, true);

        // Top instruction banner & coordinates readout
        String hint = "Drag the highlighted HUD anywhere on screen  |  Relative: "
                + Math.round(config.hudRelativeX * 100.0) + "%, "
                + Math.round(config.hudRelativeY * 100.0) + "%";
        int hintW = this.font.width(hint);
        int hintX = Math.max(8, (this.width - hintW) / 2);
        graphics.fill(hintX - 6, 4, hintX + hintW + 6, 18, 0xCC0D1117);
        graphics.text(this.font, hint, hintX, 7, 0xFFE6EDF3, true);
    }

    private void closeToParent() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }

    @Override
    public void onClose() {
        restoreBackup();
        closeToParent();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
