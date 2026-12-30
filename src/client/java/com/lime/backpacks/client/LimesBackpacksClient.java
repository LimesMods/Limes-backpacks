package com.lime.backpacks.client;

import com.lime.backpacks.BackpackVisibility.Preference;
import com.lime.backpacks.ModScreenHandlers;
import com.lime.backpacks.ModBlocks;
import com.lime.backpacks.OpenBackpackPayload;
import com.lime.backpacks.ToggleBackpackLanternPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class LimesBackpacksClient implements ClientModInitializer {
    public static KeyMapping OPEN_BACKPACK_KEY;
    public static KeyMapping TOGGLE_LANTERN_KEY;

    private static final KeyMapping.Category BACKPACK_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("limesbackpacks", "backpacks"));

    private boolean sentHidden;

    private void syncVisibility(Minecraft client) {
        // Channel discovery can run while Minecraft still uses the configuration
        // encoder. Wait for a live play connection before sending a play packet.
        if (client.player == null || client.level == null || client.player.connection != client.getConnection()) return;
        boolean hidden = BackpackClientOptions.hideWornBackpack();
        if (hidden != sentHidden && ClientPlayNetworking.canSend(Preference.ID)) {
            ClientPlayNetworking.send(new Preference(hidden));
            sentHidden = hidden;
        }
    }

    @Override
    public void onInitializeClient() {
        // A newly connected player is visible until they opt in.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> sentHidden = false);
        MenuScreens.register(ModScreenHandlers.BACKPACK_SCREEN_HANDLER, BackpackScreen::new);
        BackpackTerrainModel.register();
        BlockEntityRenderers.register(ModBlocks.BACKPACK_BLOCK_ENTITY, BackpackBlockEntityRenderer::new);
        TOGGLE_LANTERN_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.limesbackpacks.toggle_lantern", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_G, BACKPACK_CATEGORY));

        OPEN_BACKPACK_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.limesbackpacks.open_backpack",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_B,
                BACKPACK_CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            syncVisibility(client);
            LanternSwing.tick(client);
            RemoteLanternLights.tick(client);
            while (TOGGLE_LANTERN_KEY.consumeClick()) {
                if (client.player != null && client.gui.screen() == null
                        && ClientPlayNetworking.canSend(ToggleBackpackLanternPayload.ID)) {
                    ClientPlayNetworking.send(new ToggleBackpackLanternPayload());
                }
            }
            while (OPEN_BACKPACK_KEY.consumeClick()) {
                if (client.player != null && client.gui.screen() == null
                        && ClientPlayNetworking.canSend(OpenBackpackPayload.ID)) {
                    ClientPlayNetworking.send(new OpenBackpackPayload());
                }
            }
        });

        if (FabricLoader.getInstance().isModLoaded("trinkets")) {
            TrinketsClientCompat.registerRenderers();
        }
    }
}
