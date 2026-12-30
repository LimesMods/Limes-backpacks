package com.lime.backpacks.client;

import com.lime.backpacks.BackpackVisibility.Preference;
import com.lime.backpacks.ModScreenHandlers;
import com.lime.backpacks.ModBlocks;
import com.lime.backpacks.OpenBackpackPayload;
import com.lime.backpacks.ToggleBackpackLanternPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class LimesBackpacksClient implements ClientModInitializer {
    public static KeyBinding OPEN_BACKPACK_KEY;
    public static KeyBinding TOGGLE_LANTERN_KEY;

    private static final KeyBinding.Category BACKPACK_CATEGORY =
            KeyBinding.Category.create(Identifier.of("limesbackpacks", "backpacks"));

    private boolean sentHidden;

    private void syncVisibility(MinecraftClient client) {
        // Channel discovery can run while Minecraft still uses the configuration
        // encoder. Wait for a live play connection before sending a play packet.
        if (client.player == null || client.world == null || client.player.networkHandler != client.getNetworkHandler()) return;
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
        HandledScreens.register(ModScreenHandlers.BACKPACK_SCREEN_HANDLER, BackpackScreen::new);
        BackpackTerrainModel.register();
        BlockEntityRendererFactories.register(ModBlocks.BACKPACK_BLOCK_ENTITY, BackpackBlockEntityRenderer::new);
        TOGGLE_LANTERN_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.limesbackpacks.toggle_lantern", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G, BACKPACK_CATEGORY));

        OPEN_BACKPACK_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.limesbackpacks.open_backpack",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_B,
                BACKPACK_CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            syncVisibility(client);
            LanternSwing.tick(client);
            RemoteLanternLights.tick(client);
            while (TOGGLE_LANTERN_KEY.wasPressed()) {
                if (client.player != null && client.currentScreen == null
                        && ClientPlayNetworking.canSend(ToggleBackpackLanternPayload.ID)) {
                    ClientPlayNetworking.send(new ToggleBackpackLanternPayload());
                }
            }
            while (OPEN_BACKPACK_KEY.wasPressed()) {
                if (client.player != null && client.currentScreen == null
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
