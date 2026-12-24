package com.bazaarflipper.chat;

import com.bazaarflipper.config.ModConfig;
import com.bazaarflipper.ranking.FlipCandidate;
import com.bazaarflipper.service.BazaarService.ServiceState;
import com.bazaarflipper.util.NumberFormatUtil;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Formats Bazaar flip rankings for clean client-side chat display via /bazaarflip chat [count].
 * Read-only: never executes server commands or places orders.
 */
public final class BazaarChatFormatter {
    private BazaarChatFormatter() {}

    public static List<Component> formatRankings(ServiceState state, ModConfig config, int requestedCount) {
        List<Component> lines = new ArrayList<>();
        if (state.lastError() != null && state.topFlips().isEmpty()) {
            lines.add(Component.literal("[BazaarFlip] API error: " + state.lastError())
                    .withStyle(ChatFormatting.RED));
            return lines;
        }

        List<FlipCandidate> flips = state.topFlips();
        if (flips.isEmpty()) {
            lines.add(Component.literal("[BazaarFlip] Still loading official Bazaar API data...")
                    .withStyle(ChatFormatting.GRAY));
            return lines;
        }

        int count = Math.min(Math.max(1, requestedCount), flips.size());
        lines.add(Component.literal("Top " + count + " Bazaar Flips (Budget "
                        + NumberFormatUtil.formatCoins(config.investmentBudget)
                        + ", Tax " + config.sellTaxPercent + "%):")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

        for (int i = 0; i < count; i++) {
            FlipCandidate f = flips.get(i);
            MutableComponent line = Component.literal((i + 1) + ". ")
                    .withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(f.displayName()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("  +" + NumberFormatUtil.formatCoins(f.estimatedTotalProfit())
                            + " (" + NumberFormatUtil.formatPercent(f.roiPercent()) + ")")
                            .withStyle(ChatFormatting.GREEN))
                    .append(Component.literal("  " + NumberFormatUtil.formatCoins(f.targetBuyOrderPrice())
                            + "/" + NumberFormatUtil.formatCoins(f.targetSellOfferPrice())
                            + " x" + NumberFormatUtil.formatCompactLong(f.recommendedQuantity()))
                            .withStyle(ChatFormatting.DARK_GRAY));
            lines.add(line);
        }

        lines.add(Component.literal("Tip: Press B or run /bazaarflip for full buy/sell orders and HUD settings.")
                .withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }
}
