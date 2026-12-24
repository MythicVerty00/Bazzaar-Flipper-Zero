package com.bazaarflipper;

import com.bazaarflipper.config.ModConfig;
import com.bazaarflipper.gui.BazaarFlipScreen;
import com.bazaarflipper.service.BazaarService;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side Fabric entrypoint for BazaarFlip Assistant (Minecraft 26.2+, Java 25).
 * Opens the read-only recommendation GUI with keybind 'B' or command '/bazaarflip'.
 */
public class BazaarFlipperClient implements ClientModInitializer {
    public static final String MOD_ID = "bazaarflipper";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final KeyMapping.Category KEY_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "general"));

    private static BazaarService bazaarService;
    private static KeyMapping openGuiKeyMapping;

    @Override
    public void onInitializeClient() {
        ModConfig config = ModConfig.load();
        bazaarService = new BazaarService(config);
        bazaarService.start();

        openGuiKeyMapping = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bazaarflipper.open_gui",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_B,
                KEY_CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openGuiKeyMapping.consumeClick()) {
                openScreen(client);
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, commandBuildContext) ->
                dispatcher.register(ClientCommands.literal("bazaarflip")
                        .executes(ctx -> {
                            Minecraft client = Minecraft.getInstance();
                            client.execute(() -> openScreen(client));
                            return Command.SINGLE_SUCCESS;
                        }))
        );

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (bazaarService != null) {
                bazaarService.shutdown();
            }
        });

        LOGGER.info("BazaarFlip Assistant initialized for MC 26.2+ (public API mode, no key required).");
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
