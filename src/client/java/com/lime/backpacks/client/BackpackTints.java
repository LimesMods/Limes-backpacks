package com.lime.backpacks.client;

import com.lime.backpacks.BackpackColors;
import com.lime.backpacks.BackpackItem;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

public final class BackpackTints {
    private BackpackTints() {}

    // DyeColor ID order, from white to black. Muted highlights leave the shadows
    // and seams in the grayscale sprites instead of flattening the fabric.
    private static final int[] CLOTH = {
        0xeee9dd, 0xd89059, 0xc07fb6, 0x83b2cc,
        0xddbf67, 0xa2bd66, 0xda9aab, 0x73787b,
        0xb6b8b2, 0x609fa2, 0x9679b6, 0x657faf,
        0x997458, 0x788e56, 0xbf6961, 0x41404a
    };

    private static int cloth(int id) {
        return id >= 0 && id < CLOTH.length ? CLOTH[id] : 0xffffff;
    }

    // The first 26.3 dye builds saved the vanilla trim description RGB.
    // Use it as a key for the original sprites, never as a tint on those sprites.
    private static String metalSuffix(int trim) {
        return switch (trim) {
            case 0xb4684d -> "_copper";
            case 0xececec -> "_iron";
            case 0xdeb12d -> "_gold";
            case 0x6eecd2 -> "_diamond";
            case 0x625859 -> "_netherite";
            case 0x9a5cc6 -> "_amethyst";
            case 0x11a036 -> "_emerald";
            case 0x416e97 -> "_lapis";
            case 0xe3d4c4 -> "_quartz";
            case 0x971607 -> "_redstone";
            case 0xfc7812 -> "_resin";
            default -> "";
        };
    }

    /** Apply after quiver and lantern selection. Never overwrite the real item's model data. */
    public static ItemStack render(ItemStack stack) {
        if (!(stack.getItem() instanceof BackpackItem)) return stack;
        var colors = BackpackColors.read(stack);
        var id = stack.get(DataComponents.ITEM_MODEL);
        if (colors.mask() == 0 || id == null || !id.getNamespace().equals("limesbackpacks")
                || !id.getPath().contains("_backpack") || id.getPath().contains("/")) return stack;
        var copy = stack.copy();
        copy.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("limesbackpacks",
                "dyed/" + id.getPath() + "_" + colors.mask() + metalSuffix(colors.trim())));
        copy.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(),
                List.of(cloth(colors.fabric()), cloth(colors.roll()), colors.trim() & 0xffffff)));
        return copy;
    }
}
