package com.lime.backpacks;

import java.util.ArrayDeque;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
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
        // Updating a block inside BLOCK_ENTITY_LOAD can wait on the very chunk being loaded.
        var pendingRepairs = new ArrayDeque<BackpackBlockEntity>();
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof BackpackBlockEntity bag) pendingRepairs.addLast(bag);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // Neighbor updates may load more chunks. Handle those on the next tick.
            for (int remaining = pendingRepairs.size(); remaining > 0; remaining--) {
                BackpackBlockEntity bag = pendingRepairs.removeFirst();
                var level = bag.getLevel();
                var pos = bag.getBlockPos();
                if (!bag.isRemoved() && level != null && level.hasChunkAt(pos)
                        && level.getBlockEntity(pos) == bag) {
                    bag.syncTier();
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> pendingRepairs.clear());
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
