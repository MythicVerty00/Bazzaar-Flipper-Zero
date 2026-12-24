package com.bazaarflipper;

import com.bazaarflipper.chat.BazaarChatFormatter;
import com.bazaarflipper.config.ModConfig;
import com.bazaarflipper.gui.BazaarFlipScreen;
import com.bazaarflipper.hud.BazaarHudOverlay;
import com.bazaarflipper.service.BazaarService;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side Fabric entrypoint for BazaarFlip Assistant (Minecraft 26.2+, Java 25).
 *
 * Display modes:
 *  1. Full GUI: keybind 'B' or '/bazaarflip' (includes all HUD & scoring settings + order book)
 *  2. On-screen HUD: persistent overlay registered via HudElementRegistry (customizable in GUI)
 *  3. Chat & commands: '/bazaarflip chat [count]', '/bazaarflip hud [on|off|count <n>]'
 */
public class BazaarFlipperClient implements ClientModInitializer {
    public static final String MOD_ID = "bazaarflipper";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final KeyMapping.Category KEY_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "general"));

    private static BazaarService bazaarService;
    private static KeyMapping openGuiKeyMapping;
    private static KeyMapping toggleHudKeyMapping;

    @Override
    public void onInitializeClient() {
        ModConfig config = ModConfig.load();
        bazaarService = new BazaarService(config);
        bazaarService.start();

        BazaarHudOverlay.register(bazaarService);

        openGuiKeyMapping = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bazaarflipper.open_gui",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_B,
                KEY_CATEGORY
        ));

        toggleHudKeyMapping = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bazaarflipper.toggle_hud",
                InputConstants.Type.KEYSYM,
                -1, // Unbound by default; players can bind any key in Controls
                KEY_CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openGuiKeyMapping.consumeClick()) {
                openScreen(client);
            }
            while (toggleHudKeyMapping.consumeClick()) {
                config.hudEnabled = !config.hudEnabled;
                config.save();
                if (client.player != null) {
                    client.player.sendSystemMessage(Component.literal(
                            "[BazaarFlip] HUD " + (config.hudEnabled ? "enabled" : "disabled") + ".")
                            .withStyle(config.hudEnabled ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
                }
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, commandBuildContext) ->
                dispatcher.register(ClientCommands.literal("bazaarflip")
                        .executes(ctx -> {
                            Minecraft client = Minecraft.getInstance();
                            client.execute(() -> openScreen(client));
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(ClientCommands.literal("chat")
                                .executes(ctx -> sendChatRankings(ctx.getSource(), config.hudItemCount))
                                .then(ClientCommands.argument("count", IntegerArgumentType.integer(1, 10))
                                        .executes(ctx -> sendChatRankings(
                                                ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "count")))))
                        .then(ClientCommands.literal("hud")
                                .executes(ctx -> setHudEnabled(ctx.getSource(), config, !config.hudEnabled))
                                .then(ClientCommands.literal("on")
                                        .executes(ctx -> setHudEnabled(ctx.getSource(), config, true)))
                                .then(ClientCommands.literal("off")
                                        .executes(ctx -> setHudEnabled(ctx.getSource(), config, false)))
                                .then(ClientCommands.literal("count")
                                        .then(ClientCommands.argument("items", IntegerArgumentType.integer(1, 10))
                                                .executes(ctx -> {
                                                    int items = IntegerArgumentType.getInteger(ctx, "items");
                                                    config.hudItemCount = items;
                                                    config.save();
                                                    ctx.getSource().sendFeedback(Component.literal(
                                                            "[BazaarFlip] HUD item count set to Top " + items + ".")
                                                            .withStyle(ChatFormatting.GOLD));
                                                    return Command.SINGLE_SUCCESS;
                                                })))))
        );

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (bazaarService != null) {
                bazaarService.shutdown();
            }
        });

        LOGGER.info("BazaarFlip Assistant initialized for MC 26.2+ (GUI, HUD, and chat modes ready).");
    }

    private static int sendChatRankings(FabricClientCommandSource source, int count) {
        for (Component line : BazaarChatFormatter.formatRankings(
                bazaarService.getState(), bazaarService.getConfig(), count)) {
            source.sendFeedback(line);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int setHudEnabled(FabricClientCommandSource source, ModConfig config, boolean enabled) {
        config.hudEnabled = enabled;
        config.save();
        source.sendFeedback(Component.literal(
                "[BazaarFlip] On-screen HUD " + (enabled ? "enabled" : "disabled") + ".")
                .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        return Command.SINGLE_SUCCESS;
    }

    public static BazaarService getBazaarService() {
        return bazaarService;
    }

    private static void openScreen(Minecraft client) {
        if (client != null && bazaarService != null) {
            client.gui.setScreen(new BazaarFlipScreen(bazaarService, client.gui.screen()));
        }
    }
}
