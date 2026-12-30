package com.lime.backpacks;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public class LimesBackpacks implements ModInitializer {
    @Override
    public void onInitialize() {
        ModItems.register();
        ModBlocks.register();
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof BackpackBlockEntity bag) bag.syncTier();
        });
        ModItemGroups.register();
        ModRecipes.register();
        ModScreenHandlers.register();
        BackpackVisibility.register();
        UseBlockCallback.EVENT.register(LanternInteraction::use);
        UseBlockCallback.EVENT.register(BackpackColors::wash);
        UseBlockCallback.EVENT.register(BackpackPlacement::onUseBlock);
        if (FabricLoader.getInstance().isModLoaded("trinkets")) BackpackEquipSounds.register();

        PayloadTypeRegistry.serverboundPlay().register(OpenBackpackPayload.ID, OpenBackpackPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(OpenBackpackPayload.ID, (payload, context) ->
                context.server().execute(() -> openBackpack(context.player())));
        PayloadTypeRegistry.serverboundPlay().register(ToggleBackpackLanternPayload.ID, ToggleBackpackLanternPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ToggleBackpackLanternPayload.ID, (payload, context) ->
                context.server().execute(() -> BackpackLantern.toggleFor(context.player())));
    }

    private static void openBackpack(ServerPlayer player) {
        // Try Trinkets back slot first
        if (FabricLoader.getInstance().isModLoaded("trinkets")) {
            if (TrinketsCompat.openEquippedBackpack(player)) return;
        }

        // Search all inventory slots (main + offhand)
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.getItem() instanceof BackpackItem backpackItem) {
                BackpackInventory inventory = new BackpackInventory(stack, backpackItem.getTier().getSlotCount());
                player.openMenu(backpackItem.createScreenFactory(stack, inventory));
                return;
            }
        }
    }
}
