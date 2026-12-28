package com.lime.backpacks;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public final class BackpackLantern {
    private static final String ENABLED_KEY = "limesbackpacks:lantern_enabled";
    private static final String TYPE_KEY = "limesbackpacks:lantern";
    private static final Map<String, Item> TYPES = new HashMap<>();

    static {
        TYPES.put("lantern", Items.LANTERN);
        TYPES.put("soul_lantern", Items.SOUL_LANTERN);
        for (Item item : java.util.List.of(Items.COPPER_LANTERN.unaffected(), Items.COPPER_LANTERN.exposed(), Items.COPPER_LANTERN.weathered(), Items.COPPER_LANTERN.oxidized(), Items.COPPER_LANTERN.waxed(), Items.COPPER_LANTERN.waxedExposed(), Items.COPPER_LANTERN.waxedWeathered(), Items.COPPER_LANTERN.waxedOxidized())) {
            TYPES.put(BuiltInRegistries.ITEM.getKey(item).getPath(), item);
        }
    }

    private BackpackLantern() {}

    public static boolean accepts(Item item) {
        return TYPES.containsValue(item);
    }

    public static Item item(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return Items.LANTERN;
        return TYPES.getOrDefault(data.copyTag().getStringOr(TYPE_KEY, "lantern"), Items.LANTERN);
    }

    static void attach(ItemStack stack, Item item) {
        if (!hasLantern(stack) || !accepts(item)) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (item == Items.LANTERN) tag.remove(TYPE_KEY);
            else tag.putString(TYPE_KEY, BuiltInRegistries.ITEM.getKey(item).getPath());
        });
    }

    static BlockState placedLight(BlockState state, ItemStack stack) {
        Item type = hasLantern(stack) ? item(stack) : Items.LANTERN;
        return state.setValue(BackpackBlock.LIT, isEnabled(stack))
                .setValue(BackpackBlock.SOUL, type == Items.SOUL_LANTERN)
                .setValue(BackpackBlock.COPPER, type != Items.LANTERN && type != Items.SOUL_LANTERN);
    }

    public static boolean hasLantern(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BackpackItem backpack
                && (backpack.getTier() == BackpackTier.DIAMOND || backpack.getTier() == BackpackTier.NETHERITE);
    }

    /** Existing and newly crafted lantern backpacks default to on. */
    public static boolean isEnabled(ItemStack stack) {
        if (!hasLantern(stack)) return false;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null || data.copyTag().getBooleanOr(ENABLED_KEY, true);
    }

    public static void toggle(ItemStack stack) {
        if (!hasLantern(stack)) return;
        boolean enabled = isEnabled(stack);
        var data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag nbt = data == null ? new CompoundTag() : data.copyTag();
        nbt.putBoolean(ENABLED_KEY, !enabled);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
    }

    public static ItemStack findEquipped(Container back) {
        if (back != null) {
            for (int i = 0; i < back.getContainerSize(); i++) {
                if (hasLantern(back.getItem(i))) return back.getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    public static ItemStack selectTarget(ItemStack equipped, ItemStack mainHand, ItemStack offHand) {
        if (hasLantern(equipped)) return equipped;
        if (hasLantern(mainHand)) return mainHand;
        return hasLantern(offHand) ? offHand : ItemStack.EMPTY;
    }

    /** Resolve ownership on the server; the client cannot name arbitrary items or players. */
    public static void toggleFor(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        Container back = FabricLoader.getInstance().isModLoaded("trinkets")
                ? TrinketsCompat.getBackInventory(player) : null;
        ItemStack equipped = findEquipped(back);
        ItemStack target = selectTarget(equipped, player.getMainHandItem(), player.getOffhandItem());
        if (target.isEmpty()) return;
        toggle(target);
        if (target == equipped && back != null) {
            back.setChanged();
            TrinketsCompat.syncQuiver(back);
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        player.inventoryMenu.broadcastChanges();
    }
}
